package com.example.soundattract.integration.vehicle;

import net.minecraft.world.level.block.state.BlockState;
import com.example.soundattract.config.separate.IntegrationConfig;
import com.example.soundattract.integration.aeronautics.TurnPath;
import com.example.soundattract.perception.PerceptionProfiles;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Server thread only. */
final class VehicleChase {
    private static final double KEEP_UP = 1.25;
    private static final int LOST_TICKS = 100;
    private static final int STEP_TICKS = 20;
    private static final double RUN = 0.17;
    private static final double AT_HAND = 3;
    private static final double STANDS_STILL = 0.5;
    private static final double[] HIT_REACHES = {0.7, 1.3, 1.9};
    private static final int HIT_DIRECTIONS = 8;
    private static final double OWN_SOUNDS = 2;
    private static final double[] HIT_HEIGHTS = {0.8, 1.4, 2};
    private static final double HEARD_UP_AND_DOWN = 12;
    private static final double BESIDE = 1.2;
    private static final double SPREAD = 2.5;
    private static final double MAX_LEG = 24;
    private static final int NEAR_SURFACE = 6;

    private static final Map<Mob, VehicleChase> CHASERS = new HashMap<>();

    private final VehicleHull hull;
    private final TurnPath path = new TurnPath();
    private final Set<Mob> chasers = new HashSet<>();
    private final Map<Mob, Integer> lostAt = new HashMap<>();
    private Vec3[] way = new Vec3[0];
    private Vec3 heading = Vec3.ZERO;
    private double halfWidth, halfLength;

    VehicleChase(VehicleHull hull) {
        this.hull = hull;
    }

    static VehicleChase of(Mob mob) {
        return CHASERS.isEmpty() ? null : CHASERS.get(mob);
    }

    static void giveUp(Mob mob) {
        VehicleChase chase = CHASERS.remove(mob);
        if (chase == null) return;
        chase.chasers.remove(mob);
        chase.lostAt.remove(mob);
    }

    int size() {
        return chasers.size();
    }

    boolean isWantedBy(Mob mob) {
        LivingEntity target = mob.getTarget();
        return target == null || hull.carries(target);
    }

    Vec3 center() {
        return hull.bounds().getCenter();
    }

    void hear(int now) {
        AABB bounds = hull.bounds();
        Vec3 at = bounds.getBottomCenter();
        path.add(at, now);
        way = path.ahead(STEP_TICKS, (int) (IntegrationConfig.SWARM_PREDICT_SECONDS.get() * 20 / STEP_TICKS));
        if (path.heading() != Vec3.ZERO) heading = path.heading();
        if (halfWidth == 0) measure();
        double range = IntegrationConfig.VEHICLE_NOISE_RANGE.get();
        for (Iterator<Mob> all = chasers.iterator(); all.hasNext(); ) {
            Mob mob = all.next();
            if (isNear(mob, at, range * KEEP_UP)) lostAt.remove(mob);
            else lostAt.putIfAbsent(mob, now);
            if (!mob.isAlive() || mob.isRemoved() || mob.level() != hull.level() || now - lostAt.getOrDefault(mob, now) > LOST_TICKS) {
                all.remove();
                lostAt.remove(mob);
                CHASERS.remove(mob);
            }
        }
        notice(at, range);
    }

    private void measure() {
        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (Iterator<BlockPos> blocks = hull.blocks(); blocks.hasNext(); ) {
            BlockPos pos = blocks.next();
            if (hull.shape(pos).isEmpty()) continue;
            minX = Math.min(minX, pos.getX());
            maxX = Math.max(maxX, pos.getX());
            minZ = Math.min(minZ, pos.getZ());
            maxZ = Math.max(maxZ, pos.getZ());
        }
        boolean empty = maxX < minX;
        halfWidth = empty ? 1 : (Math.min(maxX - minX, maxZ - minZ) + 1) / 2.0;
        halfLength = empty ? 1 : (Math.max(maxX - minX, maxZ - minZ) + 1) / 2.0;
    }

    private void notice(Vec3 at, double range) {
        int room = IntegrationConfig.SWARM_MAX_CHASERS.get() - chasers.size();
        if (room <= 0 || range <= 0) return;
        List<Mob> found = hull.level().getEntitiesOfClass(Mob.class, new AABB(at, at).inflate(range, HEARD_UP_AND_DOWN, range), mob -> {
            VehicleChase already = CHASERS.get(mob);
            if (already == this || already != null && !isMuchCloser(mob, at, already)) return false;
            return SwarmMobs.isFree(mob) && isWantedBy(mob) && (mob.getTarget() != null || !ChaseVehicleGoal.isDistracted(mob))
                    && isNear(mob, at, range * Math.min(1, PerceptionProfiles.hearing(mob)));
        });
        if (found.size() > room) found.sort(Comparator.comparingDouble(mob -> flat(mob, at)));
        for (Mob mob : found.subList(0, Math.min(room, found.size()))) {
            giveUp(mob);
            chasers.add(mob);
            CHASERS.put(mob, this);
        }
    }

    private static boolean isMuchCloser(Mob mob, Vec3 at, VehicleChase other) {
        return other.way.length > 0 && flat(mob, at) < flat(mob, other.way[0]) * 0.6;
    }

    private static boolean isNear(Mob mob, Vec3 at, double range) {
        return flat(mob, at) <= range && Math.abs(at.y - mob.getY()) <= HEARD_UP_AND_DOWN;
    }

    private static double flat(Mob mob, Vec3 at) {
        return Math.hypot(mob.getX() - at.x, mob.getZ() - at.z);
    }

    Vec3 destination(Mob mob, double share, double behind) {
        if (way.length == 0) return null;
        Vec3 to = null;
        if (lostAt.containsKey(mob)) {
            to = mob.position().add(heading.scale(MAX_LEG));
        } else {
            for (int i = 0; i < way.length && to == null; i++) {
                Vec3 there = beside(mob, i, share, behind);
                if (flat(mob, there) <= i * STEP_TICKS * RUN + AT_HAND) to = there;
            }
            if (to == null) to = beside(mob, Math.min(2, way.length - 1), share, behind);
        }
        Vec3 leg = to.subtract(mob.position()).multiply(1, 0, 1);
        double length = leg.length();
        if (length < 1) return null;
        if (length > MAX_LEG) to = mob.position().add(leg.scale(MAX_LEG / length));
        ServerLevel level = hull.level();
        if (!level.hasChunk(Mth.floor(to.x) >> 4, Mth.floor(to.z) >> 4)) return null;
        double height = way[0].y;
        int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(to.x), Mth.floor(to.z));
        return new Vec3(to.x, Math.abs(surface - height) <= NEAR_SURFACE ? surface : height, to.z);
    }

    boolean isFromVehicle(BlockPos sound) {
        return hull.bounds().inflate(OWN_SOUNDS).contains(Vec3.atCenterOf(sound));
    }

    BlockState blockAt(Vec3 at) {
        return hull.state(BlockPos.containing(hull.toLocal(at)));
    }

    Vec3 partToHit(Mob mob) {
        if (way.length == 0 || way[0].distanceTo(way[way.length - 1]) > STANDS_STILL) return null;
        if (!hull.bounds().inflate(HIT_REACHES[HIT_REACHES.length - 1]).intersects(mob.getBoundingBox())) return null;
        Vec3 ahead = center().subtract(mob.position()).multiply(1, 0, 1).normalize();
        for (double reach : HIT_REACHES) {
            for (int direction = 0; direction < HIT_DIRECTIONS; direction++) {
                Vec3 to = ahead.yRot((float) (Math.PI * 2 * direction / HIT_DIRECTIONS)).scale(reach);
                for (double up : HIT_HEIGHTS) {
                    Vec3 at = mob.position().add(to.x, up, to.z);
                    if (!hull.shape(BlockPos.containing(hull.toLocal(at))).isEmpty()) return at;
                }
            }
        }
        return null;
    }

    private Vec3 beside(Mob mob, int step, double share, double behind) {
        Vec3 at = way[step];
        Vec3 along = step + 1 < way.length ? way[step + 1].subtract(at) : step > 0 ? at.subtract(way[step - 1]) : heading;
        along = along.multiply(1, 0, 1).normalize();
        if (along == Vec3.ZERO) along = heading.multiply(1, 0, 1).normalize();
        if (along == Vec3.ZERO) return at;
        Vec3 side = new Vec3(-along.z, 0, along.x);
        double out = halfWidth + BESIDE + share * SPREAD;
        if (mob.position().subtract(at).dot(side) < 0) out = -out;
        return at.add(side.scale(out)).add(along.scale(behind * Math.max(SPREAD, halfLength)));
    }

    void end() {
        chasers.forEach(CHASERS::remove);
        chasers.clear();
        lostAt.clear();
    }
}
