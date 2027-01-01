package com.example.soundattract.integration.aeronautics;

import com.example.soundattract.ai.pile.PileLayout;
import com.example.soundattract.config.separate.IntegrationConfig;
import com.example.soundattract.perception.PerceptionProfiles;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** Server thread only. */
final class CraftChase {
    private static final double KEEP_UP = 1.25;
    private static final int LOST_TICKS = 160;
    private static final double SEEN = 1.5;
    private static final double ALARM = 48;
    private static final int WAY_STEP_TICKS = 20;
    private static final double RUN = 0.17;
    private static final double AT_HAND = 3;
    private static final double STRAIGHT = 0.012;
    private static final int SETTLE_TICKS = 20;
    private static final double SWITCH = 0.6;
    private static final double MAX_DEPTH = 12;
    private static final double MIN_SPREAD = 1.5;
    private static final double SPREAD = 0.8;
    private static final double MAX_LEG = 24;

    private static final class Hunt {
        final ServerSubLevel craft;
        final TurnPath path = new TurnPath();
        final Map<Mob, Chaser> chasers = new HashMap<>();
        Vec3[] way = new Vec3[0];
        Vec3 heading = Vec3.ZERO;
        int pileStep;
        double noiseWeight;
        double hullHeight;
        int lastHeard;

        Hunt(ServerSubLevel craft) {
            this.craft = craft;
        }
    }

    private static final class Chaser {
        final Hunt hunt;
        int lostAt = -1;

        Chaser(Hunt hunt) {
            this.hunt = hunt;
        }
    }

    private static final Map<ServerSubLevel, Hunt> HUNTS = new HashMap<>();
    private static final Map<Mob, Chaser> CHASERS = new HashMap<>();

    private CraftChase() {}

    static void clear() {
        HUNTS.clear();
        CHASERS.clear();
    }

    static boolean isChasing(Mob mob) {
        return !CHASERS.isEmpty() && CHASERS.containsKey(mob);
    }

    static ServerSubLevel craftOf(Mob mob) {
        Chaser chaser = CHASERS.get(mob);
        return chaser == null ? null : chaser.hunt.craft;
    }

    static double noiseWeight(Mob mob) {
        Chaser chaser = CHASERS.get(mob);
        return chaser == null ? 0 : chaser.hunt.noiseWeight;
    }

    static void giveUp(Mob mob) {
        Chaser chaser = CHASERS.remove(mob);
        if (chaser != null) chaser.hunt.chasers.remove(mob);
    }

    static boolean wantsToChase(Mob mob) {
        Chaser chaser = CHASERS.get(mob);
        if (chaser == null) return false;
        LivingEntity target = mob.getTarget();
        return target == null || isAboard(chaser.hunt.craft, target) && chaser.hunt.hullHeight >= SwarmManager.MIN_HULL_HEIGHT;
    }

    private static boolean isAboard(ServerSubLevel craft, LivingEntity target) {
        return !craft.isRemoved() && craft.boundingBox().toMojang().inflate(3).contains(target.position());
    }

    static void hear(ServerLevel level, ServerSubLevel craft, Vec3 bottom, double hullHeight, double thrust, Vec3 pile, int now) {
        if (!IntegrationConfig.SWARM_CHASE_CRAFT.get()) return;
        RotorNoise noise = RotorNoise.of(thrust, IntegrationConfig.CRAFT_NOISE_MIN_RANGE.get(), IntegrationConfig.CRAFT_NOISE_MAX_RANGE.get(),
                IntegrationConfig.CRAFT_NOISE_MIN_WEIGHT.get(), IntegrationConfig.CRAFT_NOISE_MAX_WEIGHT.get());
        if (noise == null) return;
        Hunt hunt = HUNTS.computeIfAbsent(craft, Hunt::new);
        hunt.lastHeard = now;
        hunt.noiseWeight = noise.weight();
        hunt.hullHeight = hullHeight;
        hunt.path.add(bottom, now);
        hunt.way = hunt.path.ahead(WAY_STEP_TICKS, (int) (IntegrationConfig.SWARM_PREDICT_SECONDS.get() * 20 / WAY_STEP_TICKS));
        hunt.heading = hunt.path.heading();
        hunt.pileStep = pileStep(hunt, craft, hullHeight);
        double range = IntegrationConfig.SWARM_CHASE_RANGE.get();
        double height = noise.range() * SEEN;
        for (Iterator<Map.Entry<Mob, Chaser>> all = hunt.chasers.entrySet().iterator(); all.hasNext(); ) {
            var entry = all.next();
            Mob mob = entry.getKey();
            Chaser chaser = entry.getValue();
            if (isNear(mob, bottom, range * KEEP_UP, height * KEEP_UP) || pile != null && flat(mob, pile) <= ALARM * KEEP_UP) chaser.lostAt = -1;
            else if (chaser.lostAt < 0) chaser.lostAt = now;
            if (!mob.isAlive() || mob.isRemoved() || mob.level() != level || chaser.lostAt >= 0 && now - chaser.lostAt > LOST_TICKS) {
                all.remove();
                CHASERS.remove(mob);
            }
        }
        if (now / SwarmManager.LOOK_INTERVAL_TICKS % 2 == 0) {
            if (pile != null) notice(level, hunt, pile, ALARM, height);
            notice(level, hunt, bottom, range, height);
        }
    }

    private static int pileStep(Hunt hunt, ServerSubLevel craft, double hullHeight) {
        double height = hullHeight + CraftWatch.hullOffset(craft);
        if (!IntegrationConfig.SWARM_PREDICT_PATH.get() || height > SwarmManager.maxHullHeight() || height < SwarmManager.MIN_HULL_HEIGHT
                || hunt.heading == Vec3.ZERO || Math.abs(hunt.path.turn()) > STRAIGHT) return 0;
        int layers = SwarmManager.layersFor(height);
        if (hunt.chasers.size() < Math.max(IntegrationConfig.SWARM_MIN_HORDE.get(), PileLayout.bodiesFor(layers))) return 0;
        int step = (CraftWatch.buildTicks(layers) + SETTLE_TICKS) / WAY_STEP_TICKS + 1;
        return step < hunt.way.length ? step : 0;
    }

    private static void notice(ServerLevel level, Hunt hunt, Vec3 around, double range, double height) {
        int room = IntegrationConfig.SWARM_MAX_CHASERS.get() - hunt.chasers.size();
        if (room <= 0) return;
        List<Mob> found = level.getEntitiesOfClass(Mob.class, new AABB(around, around).inflate(range, height + MAX_DEPTH, range), mob -> {
            Chaser already = CHASERS.get(mob);
            if (already != null && (already.hunt == hunt || !isMuchCloser(mob, around, already.hunt))) return false;
            if (!SwarmManager.isFree(mob)) return false;
            LivingEntity target = mob.getTarget();
            if (target == null && ChaseCraftGoal.isDistracted(mob)) return false;
            if (target != null && !isAboard(hunt.craft, target)) return false;
            double hearing = PerceptionProfiles.hearing(mob);
            return isNear(mob, around, range * Math.min(1, hearing), height * hearing)
                    && mob.getY() > CraftWatch.ground(level, mob.position()) - MAX_DEPTH;
        });
        if (found.size() > room) found.sort(Comparator.comparingDouble(mob -> flat(mob, around)));
        for (Mob mob : found.subList(0, Math.min(room, found.size()))) {
            giveUp(mob);
            Chaser chaser = new Chaser(hunt);
            hunt.chasers.put(mob, chaser);
            CHASERS.put(mob, chaser);
        }
    }

    private static boolean isMuchCloser(Mob mob, Vec3 bottom, Hunt other) {
        return other.way.length > 0 && flat(mob, bottom) < flat(mob, other.way[0]) * SWITCH;
    }

    private static boolean isNear(Mob mob, Vec3 bottom, double range, double height) {
        return flat(mob, bottom) <= range && bottom.y - mob.getY() <= height;
    }

    private static double flat(Mob mob, Vec3 at) {
        return Math.hypot(mob.getX() - at.x, mob.getZ() - at.z);
    }

    static void forget(int now) {
        if (HUNTS.isEmpty()) return;
        boolean off = !IntegrationConfig.SWARM_CHASE_CRAFT.get();
        HUNTS.values().removeIf(hunt -> {
            if (!off && now - hunt.lastHeard <= LOST_TICKS) return false;
            hunt.chasers.keySet().forEach(CHASERS::remove);
            return true;
        });
    }

    static Vec3 destination(Mob mob, double angle, double share) {
        Chaser chaser = CHASERS.get(mob);
        if (chaser == null || chaser.hunt.way.length == 0) return null;
        Hunt hunt = chaser.hunt;
        double spread = MIN_SPREAD + SPREAD * Math.sqrt(hunt.chasers.size()) * Math.sqrt(share);
        Vec3 offset = new Vec3(Math.cos(angle) * spread, 0, Math.sin(angle) * spread);
        Vec3 to = null;
        if (chaser.lostAt >= 0) {
            to = mob.position().add(hunt.heading.scale(MAX_LEG));
        } else {
            to = firstInTime(mob, hunt, offset, hunt.pileStep, hunt.way.length);
            if (to == null) to = firstInTime(mob, hunt, offset, 0, hunt.pileStep);
            if (to == null) to = hunt.way[Math.min(1, hunt.way.length - 1)].add(offset);
        }
        Vec3 leg = to.subtract(mob.position()).multiply(1, 0, 1);
        double length = leg.length();
        if (length < 1) return null;
        if (length > MAX_LEG) to = mob.position().add(leg.scale(MAX_LEG / length));
        ServerLevel level = (ServerLevel) mob.level();
        if (!level.hasChunk(Mth.floor(to.x) >> 4, Mth.floor(to.z) >> 4)) return null;
        return new Vec3(to.x, CraftWatch.ground(level, to), to.z);
    }

    private static Vec3 firstInTime(Mob mob, Hunt hunt, Vec3 offset, int from, int to) {
        for (int i = from; i < to; i++) {
            Vec3 there = hunt.way[i].add(offset);
            if (flat(mob, there) <= i * WAY_STEP_TICKS * RUN + AT_HAND) return there;
        }
        return null;
    }

    static List<Mob> chasers(ServerSubLevel craft) {
        Hunt hunt = HUNTS.get(craft);
        return hunt == null ? List.of() : new ArrayList<>(hunt.chasers.keySet());
    }
}
