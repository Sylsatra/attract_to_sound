package com.example.soundattract.integration.aeronautics;

import com.example.soundattract.ai.pile.PileLayout;
import com.example.soundattract.config.separate.IntegrationConfig;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

final class CraftWatch {
    private static final double LANDED_HEIGHT = 3;
    private static final double LANDED_SPEED = 2;
    private static final int LANDED_LOOKS = 4;
    private static final double GONE_HEIGHT = 6;
    private static final double CRASHED_HEIGHT = 4;
    private static final double SPOT_WIDTH = 8;
    private static final double HOVER_SPEED = 1;
    private static final double HOVER_WIDTH = 3;
    private static final double LANDING_SLOWDOWN = 1.75;
    private static final double SPOT_PILE_HEIGHT = 5;
    private static final int PILE_WIDTH = 2;
    private static final int CLIMB_TICKS = 60;
    private static final int LOWEST_GRIPS = 4;
    private static final int SEEN_TICKS = 25;
    private static final int SOON_TICKS = 120;
    private static final double SLOW = 0.1;
    private static final int GUESS_STEP_TICKS = 10;
    private static final double MAX_SPEED_UP = 1.25;
    private static final double WALK_SPEED = 0.12;
    private static final double CLOSE = 5;
    private static final double CAMP_RADIUS = 48;
    private static final double CAMP_HEIGHT = 12;
    private static final double CAMP_EDGE = 14;
    private static final int CAMPERS_PER_SPOT = 40;
    private static final int WALKERS_PER_ROUND = 6;

    record Meeting(Vec3 base, double hullHeight, int ticks) {}

    private static final class Track {
        final FlightPath path = new FlightPath();
        HullGripScanner lowest;
        double hullOffset;
        int landedLooks;
        boolean landed;
        int lastSeen;
        double hullHeight;
    }

    private static final Map<ServerSubLevel, Track> TRACKS = new WeakHashMap<>();

    private CraftWatch() {}

    static void clear() {
        TRACKS.clear();
    }

    static void look(ServerLevel level, ServerSubLevel craft, Vec3 bottom, double hullHeight, int now, boolean countLandings) {
        Track track = TRACKS.computeIfAbsent(craft, key -> new Track());
        track.path.add(bottom, now);
        track.lastSeen = now;
        track.hullHeight = hullHeight;
        measure(craft, track);
        if (!countLandings || !IntegrationConfig.SWARM_REMEMBER_LANDINGS.get()) return;
        if (track.landed) {
            if (hullHeight > GONE_HEIGHT) {
                track.landed = false;
                track.landedLooks = 0;
            }
            return;
        }
        boolean down = hullHeight < LANDED_HEIGHT && craft.latestLinearVelocity.length() < LANDED_SPEED;
        track.landedLooks = down ? track.landedLooks + 1 : 0;
        if (track.landedLooks < LANDED_LOOKS) return;
        track.landed = true;
        LandingSpots.of(level).visit(new Vec3(bottom.x, bottom.y - hullHeight, bottom.z), level.getGameTime());
    }

    static List<ServerSubLevel> running(ServerLevel level) {
        if (TRACKS.isEmpty()) return List.of();
        int now = level.getServer().getTickCount();
        List<ServerSubLevel> running = new java.util.ArrayList<>();
        TRACKS.forEach((craft, track) -> {
            if (craft.getLevel() == level && !craft.isRemoved() && now - track.lastSeen <= SEEN_TICKS) running.add(craft);
        });
        return running;
    }

    static boolean comesNear(ServerSubLevel craft, Vec3 from, double reach, int needed) {
        Track track = TRACKS.get(craft);
        var speed = craft.latestLinearVelocity;
        if (track == null || track.hullHeight + track.hullOffset < SwarmManager.MIN_HULL_HEIGHT
                || speed.length() > IntegrationConfig.SWARM_PREDICT_MAX_SPEED.get()) return false;
        var center = craft.logicalPose().position();
        Vec3 way = new Vec3(center.x() - from.x, 0, center.z() - from.z);
        double height = holdHeight(craft) - from.y;
        if (height > reach) return false;
        Vec3 perTick = new Vec3(speed.x, 0, speed.z).scale(0.05);
        double closest = perTick.lengthSqr() < SLOW * SLOW ? 0 : Math.clamp(-way.dot(perTick) / perTick.lengthSqr(), 0, SOON_TICKS);
        if (closest < needed && perTick.length() > SLOW) return false;
        return way.add(perTick.scale(closest)).lengthSqr() + height * height <= reach * reach;
    }

    private static void measure(ServerSubLevel craft, Track track) {
        if (track.lowest == null) track.lowest = new HullGripScanner(craft);
        var grips = track.lowest.grips();
        if (grips.size() >= LOWEST_GRIPS || track.lowest.isDone()) return;
        track.lowest.step(HullGripScanner.BLOCKS_PER_TICK);
        if (grips.isEmpty()) return;
        double hold = grips.get(Math.min(LOWEST_GRIPS, grips.size()) - 1).feet().y + HullGripScanner.BELOW_DROP;
        track.hullOffset = Math.max(0, hold - craft.getPlot().getBoundingBox().minY());
    }

    static double hullOffset(ServerSubLevel craft) {
        Track track = TRACKS.get(craft);
        return track == null ? 0 : track.hullOffset;
    }

    static boolean isNearGround(ServerSubLevel craft) {
        var bounds = craft.boundingBox();
        Vec3 bottom = new Vec3((bounds.minX() + bounds.maxX()) / 2, bounds.minY(), (bounds.minZ() + bounds.maxZ()) / 2);
        return bottom.y - ground(craft.getLevel(), bottom) < CRASHED_HEIGHT;
    }

    static double holdHeight(ServerSubLevel craft) {
        return craft.boundingBox().minY() + hullOffset(craft);
    }

    static final int TICKS_PER_LAYER = 26;

    static int buildTicks(int layers) {
        return 20 + TICKS_PER_LAYER * layers;
    }

    static Meeting meet(ServerLevel level, ServerSubLevel craft, Vec3 bottom) {
        if (!IntegrationConfig.SWARM_PREDICT_PATH.get()) return null;
        Track track = TRACKS.get(craft);
        Vec3 velocity = track == null ? null : track.path.steadyVelocity();
        if (velocity == null) return null;
        double speedNow = craft.latestLinearVelocity.length();
        if (speedNow > IntegrationConfig.SWARM_PREDICT_MAX_SPEED.get() || speedNow > velocity.length() * 20 * MAX_SPEED_UP + 1) return null;
        int limit = (int) (IntegrationConfig.SWARM_PREDICT_SECONDS.get() * 20);
        double reach = IntegrationConfig.SWARM_GATHER_RADIUS.get();
        List<Mob> horde = level.getEntitiesOfClass(Mob.class, new AABB(bottom, bottom.add(velocity.scale(limit)))
                .inflate(reach, SwarmManager.maxHullHeight() + 8, reach), SwarmManager::isFree);
        if (horde.size() < IntegrationConfig.SWARM_MIN_HORDE.get()) return null;
        double offset = track.hullOffset;
        Meeting atSpot = meetAtSpot(level, bottom, offset, velocity, limit, horde);
        if (atSpot != null) return atSpot;
        double highest = SwarmManager.maxHullHeight();
        Meeting best = null;
        int most = 0;
        for (int ticks = GUESS_STEP_TICKS; ticks <= limit; ticks += GUESS_STEP_TICKS) {
            Vec3 there = bottom.add(velocity.x * ticks, rise(velocity, ticks), velocity.z * ticks);
            if (!isTicking(level, there)) break;
            int ground = ground(level, there);
            double hullHeight = there.y - ground;
            if (hullHeight + offset < SwarmManager.MIN_HULL_HEIGHT) {
                if (velocity.y > 0 || hullHeight + offset > 0) continue;
                break;
            }
            Vec3 base = new Vec3(there.x, ground, there.z);
            if (hullHeight + offset > highest) continue;
            int ready = readyFor(horde, base, SwarmManager.layersFor(hullHeight + offset), ticks);
            if (ready <= most || !isEvenGround(level, base)) continue;
            most = ready;
            best = new Meeting(base, hullHeight, ticks);
        }
        return best != null && best.ticks() > limit - GUESS_STEP_TICKS ? null : best;
    }

    static Meeting passing(ServerSubLevel craft, Vec3 bottom, Vec3 base) {
        Track track = TRACKS.get(craft);
        Vec3 velocity = track == null ? null : track.path.steadyVelocity();
        if (velocity == null) return null;
        Vec3 way = base.subtract(bottom).multiply(1, 0, 1);
        Vec3 heading = velocity.multiply(1, 0, 1).normalize();
        double ahead = way.dot(heading);
        if (ahead <= 0 || way.subtract(heading.scale(ahead)).length() > SPOT_WIDTH) return null;
        int ticks = (int) (ahead / velocity.horizontalDistance());
        return new Meeting(base, bottom.y + rise(velocity, ticks) + track.hullOffset - base.y, ticks);
    }

    static Meeting hovering(ServerSubLevel craft, Vec3 bottom, Vec3 base) {
        if (craft.latestLinearVelocity.length() > HOVER_SPEED || bottom.subtract(base).horizontalDistance() > HOVER_WIDTH) return null;
        return new Meeting(base, holdHeight(craft) - base.y, Integer.MAX_VALUE);
    }

    private static double rise(Vec3 velocity, int ticks) {
        return velocity.y * (velocity.y > 0 ? Math.min(ticks, CLIMB_TICKS) : ticks);
    }

    private static boolean canBeReady(List<Mob> horde, Vec3 base, int layers, double ticks) {
        return readyFor(horde, base, layers, ticks) > 0;
    }

    private static int readyFor(List<Mob> horde, Vec3 base, int layers, double ticks) {
        double spare = ticks - buildTicks(layers);
        if (spare < 0) return 0;
        double radius = IntegrationConfig.SWARM_GATHER_RADIUS.get();
        double first = Math.min(CLOSE + spare * WALK_SPEED, radius);
        double later = Math.min(first + TICKS_PER_LAYER * layers / 2.0 * WALK_SPEED, radius);
        int needed = Math.max(IntegrationConfig.SWARM_MIN_HORDE.get(), PileLayout.bodiesFor(layers));
        int near = 0;
        int all = 0;
        for (Mob mob : horde) {
            double distance = mob.distanceToSqr(base);
            if (distance <= first * first) near++;
            if (distance <= later * later) all++;
        }
        return near * 2 >= needed && all >= needed ? near + all : 0;
    }

    private static Meeting meetAtSpot(ServerLevel level, Vec3 bottom, double offset, Vec3 velocity, int limit, List<Mob> horde) {
        if (!IntegrationConfig.SWARM_REMEMBER_LANDINGS.get()) return null;
        double speed = velocity.horizontalDistance();
        Vec3 heading = velocity.multiply(1, 0, 1).normalize();
        Meeting best = null;
        for (LandingSpots.Spot spot : LandingSpots.of(level).known(IntegrationConfig.SWARM_LANDING_VISITS.get(), level.getGameTime())) {
            Vec3 way = spot.at.subtract(bottom).multiply(1, 0, 1);
            double ahead = way.dot(heading);
            double ticks = ahead / speed;
            if (ahead < SPOT_WIDTH || ticks > limit || way.subtract(heading.scale(ahead)).length() > SPOT_WIDTH) continue;
            if (bottom.y + velocity.y * ticks - spot.at.y > SwarmManager.maxHullHeight()) continue;
            if (!isTicking(level, spot.at) || best != null && best.ticks() <= ticks) continue;
            double hullHeight = Mth.clamp(bottom.y + velocity.y * ticks - spot.at.y, SwarmManager.MIN_HULL_HEIGHT, SPOT_PILE_HEIGHT);
            Vec3 base = new Vec3(spot.at.x, ground(level, spot.at), spot.at.z);
            if (canBeReady(horde, base, SwarmManager.layersFor(hullHeight + offset), ticks * LANDING_SLOWDOWN)) {
                best = new Meeting(base, hullHeight, (int) (ticks * LANDING_SLOWDOWN));
            }
        }
        return best;
    }

    static void camp(ServerLevel level) {
        if (!IntegrationConfig.SWARM_REMEMBER_LANDINGS.get()) return;
        for (LandingSpots.Spot spot : LandingSpots.of(level).known(IntegrationConfig.SWARM_LANDING_VISITS.get(), level.getGameTime())) {
            if (!isTicking(level, spot.at)) continue;
            List<Mob> near = level.getEntitiesOfClass(Mob.class,
                    AABB.ofSize(spot.at, CAMP_RADIUS * 2, CAMP_HEIGHT * 2, CAMP_RADIUS * 2), SwarmManager::isFree);
            long waiting = near.stream().filter(mob -> distance(mob, spot) <= CAMP_EDGE).count();
            int walkers = WALKERS_PER_ROUND;
            for (Mob mob : near) {
                if (waiting >= CAMPERS_PER_SPOT || walkers == 0) break;
                if (distance(mob, spot) <= CAMP_EDGE || mob.getTarget() != null || WaitAtLandingGoal.isSent(mob)) continue;
                double angle = level.random.nextDouble() * Math.PI * 2;
                double away = 6 + level.random.nextDouble() * 6;
                WaitAtLandingGoal.send(mob, spot.at.add(Math.cos(angle) * away, 0, Math.sin(angle) * away));
                waiting++;
                walkers--;
            }
        }
    }

    private static double distance(Mob mob, LandingSpots.Spot spot) {
        return mob.position().subtract(spot.at).horizontalDistance();
    }

    private static boolean isEvenGround(ServerLevel level, Vec3 base) {
        BlockPos ground = BlockPos.containing(base).below();
        if (!level.getFluidState(ground).isEmpty()) return false;
        for (int x = -PILE_WIDTH; x <= PILE_WIDTH; x += PILE_WIDTH) {
            for (int z = -PILE_WIDTH; z <= PILE_WIDTH; z += PILE_WIDTH) {
                if (Math.abs(ground(level, base.add(x, 0, z)) - base.y) > PILE_WIDTH) return false;
            }
        }
        return true;
    }

    private static boolean isTicking(ServerLevel level, Vec3 at) {
        return level.isPositionEntityTicking(BlockPos.containing(at));
    }

    static int ground(ServerLevel level, Vec3 at) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(at.x), Mth.floor(at.z));
    }
}
