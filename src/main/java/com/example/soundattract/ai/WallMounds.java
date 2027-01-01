package com.example.soundattract.ai;

import com.example.soundattract.ai.pile.PillarMound;
import com.example.soundattract.ai.pile.WallMound;
import com.example.soundattract.config.separate.LivingWallConfig;
import com.example.soundattract.pathfinding.PathTaskScheduler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

public final class WallMounds {
    private static final int SCAN_INTERVAL = 20;
    private static final int MAX_LOOKS = 24;
    private static final int LOOK_AHEAD = 24;
    private static final int LOOK_SIDEWAYS = 2;
    private static final int MIN_WALL_HEIGHT = 4;
    private static final int OPEN_SIDE = 5;
    private static final int FOOT_WIDTH = 4;
    private static final double MAX_GOAL_DISTANCE = 96;
    private static final double GATHER_DISTANCE = 38;
    private static final double MOUND_DISTANCE = 13;
    private static final int[] BESIDE = {15, -15, 30, -30};
    private static final int GIVE_UP_TICKS = 300;
    private static final int AVOID_TICKS = 1200;
    private static final int WAY_AROUND_TICKS = 200;
    private static final int FORGET_TICKS = 200;

    private record Horde(BlockPos goal, List<Mob> mobs) {}

    private record Site(BlockPos foot, BlockPos landing, Direction towardsWall) {}

    private static final class State {
        final List<WallMound> mounds = new ArrayList<>();
        final Map<BlockPos, Long> avoided = new HashMap<>();
        final Map<Long, Long> wayAround = new HashMap<>();
        Set<UUID> busy = Set.of();
    }

    private static final Map<ResourceKey<Level>, State> STATES = new ConcurrentHashMap<>();

    private static final List<Predicate<Mob>> BUSY_ELSEWHERE = new ArrayList<>();

    private WallMounds() {}

    public static void leaveOut(Predicate<Mob> busy) {
        BUSY_ELSEWHERE.add(busy);
    }

    static boolean needs(Mob mob) {
        State state = STATES.get(mob.level().dimension());
        return state != null && !state.mounds.isEmpty() && (state.busy.contains(mob.getUUID()) || WallMound.holds(mob));
    }

    public static List<WallMound> in(ServerLevel level) {
        State state = STATES.get(level.dimension());
        return state == null ? List.of() : List.copyOf(state.mounds);
    }

    static void forgetAll() {
        STATES.clear();
    }

    static void clear(ServerLevel level) {
        State state = STATES.remove(level.dimension());
        if (state != null) state.mounds.forEach(WallMound::release);
    }

    static void tick(ServerLevel level) {
        if (!LivingWallConfig.WALL_MOUNDS.get()) {
            clear(level);
            return;
        }
        State state = STATES.computeIfAbsent(level.dimension(), key -> new State());
        long now = level.getGameTime();
        if (now % SCAN_INTERVAL == 0) scan(level, state, now);
        for (Iterator<WallMound> mounds = state.mounds.iterator(); mounds.hasNext(); ) {
            WallMound mound = mounds.next();
            boolean isStuck = now - mound.progressAt() > GIVE_UP_TICKS;
            if (isStuck || !level.isPositionEntityTicking(mound.landing())) {
                if (isStuck && !mound.isComplete()) state.avoided.put(mound.landing(), now + AVOID_TICKS);
                mound.release();
                mounds.remove();
                continue;
            }
            mound.tick(level);
        }
    }

    private static void scan(ServerLevel level, State state, long now) {
        state.avoided.values().removeIf(until -> until <= now);
        state.wayAround.values().removeIf(until -> until <= now);
        for (Iterator<WallMound> mounds = state.mounds.iterator(); mounds.hasNext(); ) {
            WallMound mound = mounds.next();
            mound.forgetOffers();
            if (isStandable(level, mound.landing()) && now - mound.wantedAt() < FORGET_TICKS) continue;
            mound.release();
            mounds.remove();
        }
        Set<UUID> busy = new HashSet<>();
        for (Horde horde : hordes(level, !state.mounds.isEmpty())) gather(level, state, horde, busy, now);
        state.busy = busy;
    }

    private static List<Horde> hordes(ServerLevel level, boolean remember) {
        Map<BlockPos, List<Mob>> byGoal = new HashMap<>();
        Map<SectionPos, List<Mob>> aimless = new HashMap<>();
        for (Mob mob : level.getEntities(EntityTypeTest.forClass(Mob.class), WallMounds::canJoin)) {
            BlockPos goal = LivingWallCoordinator.groupDestination(mob, remember);
            if (goal != null) byGoal.computeIfAbsent(goal, key -> new ArrayList<>()).add(mob);
            else aimless.computeIfAbsent(SectionPos.of(mob.getBlockX() >> 5, mob.getBlockY() >> 5, mob.getBlockZ() >> 5), key -> new ArrayList<>()).add(mob);
        }
        for (List<Mob> mobs : aimless.values()) {
            BlockPos goal = LivingWallCoordinator.resolveEffectiveThreat(level, mobs, null, remember);
            if (goal != null) byGoal.computeIfAbsent(goal, key -> new ArrayList<>()).addAll(mobs);
        }
        List<BlockPos> goals = new ArrayList<>(byGoal.keySet());
        goals.sort(Comparator.comparingInt(goal -> -byGoal.get(goal).size()));
        List<Horde> hordes = new ArrayList<>();
        for (BlockPos goal : goals) {
            List<Mob> mobs = byGoal.get(goal);
            mobs.removeIf(mob -> mob.blockPosition().distSqr(goal) > MAX_GOAL_DISTANCE * MAX_GOAL_DISTANCE);
            hordes.stream().filter(horde -> horde.goal().distSqr(goal) < GATHER_DISTANCE * GATHER_DISTANCE).findFirst()
                    .ifPresentOrElse(horde -> horde.mobs().addAll(mobs), () -> hordes.add(new Horde(goal, mobs)));
        }
        return hordes;
    }

    private static void gather(ServerLevel level, State state, Horde horde, Set<UUID> busy, long now) {
        List<Mob> free = new ArrayList<>();
        for (Mob mob : horde.mobs()) {
            WallMound mound = WallMound.of(mob);
            if (mound == null) free.add(mob);
            else mound.keepWanted(now);
        }
        share(state, free, true, busy, now);
        startMound(level, state, horde, free, busy, now);
        share(state, free, false, busy, now);
    }

    private static void share(State state, List<Mob> free, boolean onlyAsNeeded, Set<UUID> busy, long now) {
        Map<WallMound, List<Mob>> nearest = new HashMap<>();
        for (Mob mob : free) {
            WallMound best = null;
            for (WallMound mound : state.mounds) {
                if (isNear(mob, mound) && (best == null || mob.distanceToSqr(mound.base()) < mob.distanceToSqr(best.base()))) best = mound;
            }
            if (best != null) nearest.computeIfAbsent(best, key -> new ArrayList<>()).add(mob);
        }
        nearest.forEach((mound, mobs) -> offer(mound, free, mobs, onlyAsNeeded ? mound.room() : Integer.MAX_VALUE, busy, now));
    }

    private static void offer(WallMound mound, List<Mob> free, List<Mob> mobs, int most, Set<UUID> busy, long now) {
        mobs.sort(Comparator.comparingDouble(mob -> mob.distanceToSqr(mound.base())));
        List<Mob> chosen = mobs.size() > most ? mobs.subList(0, most) : mobs;
        if (chosen.isEmpty()) return;
        mound.offer(chosen);
        mound.keepWanted(now);
        free.removeAll(new HashSet<>(chosen));
        chosen.forEach(mob -> busy.add(mob.getUUID()));
    }

    private static boolean isNear(Mob mob, WallMound mound) {
        return mound.isBelow(mob) && mob.position().subtract(mound.base()).horizontalDistance() < GATHER_DISTANCE;
    }

    private static void startMound(ServerLevel level, State state, Horde horde, List<Mob> free, Set<UUID> busy, long now) {
        if (free.size() < LivingWallConfig.WALL_MOUND_MIN_HORDE.get() || state.mounds.size() >= LivingWallConfig.WALL_MOUND_MAX_COUNT.get()
                || state.wayAround.containsKey(ChunkPos.asLong(horde.goal()))) return;
        Site site = findSite(level, state, free, horde.goal());
        if (site == null) return;
        if (canWalkTo(level, free, site, horde.goal())) {
            state.wayAround.put(ChunkPos.asLong(horde.goal()), now + WAY_AROUND_TICKS);
            return;
        }
        WallMound mound = new WallMound(level, site.foot(), site.landing(), site.towardsWall(), LivingWallConfig.WALL_MOUND_MAX_BODIES.get(),
                countNear(free, site.foot(), GATHER_DISTANCE));
        state.mounds.add(mound);
        share(state, free, true, busy, now);
    }

    private static boolean canJoin(Mob mob) {
        return mob.isAlive() && !mob.isPassenger() && !mob.isNoAi() && !mob.isInWater() && !mob.isLeashed() && LivingWallCoordinator.isEligible(mob)
                && !PillarMound.isHeld(mob) && !LivingWallCoordinator.isBridging(mob) && BUSY_ELSEWHERE.stream().noneMatch(busy -> busy.test(mob));
    }

    private static boolean canWalkTo(ServerLevel level, List<Mob> horde, Site site, BlockPos goal) {
        Mob nearest = horde.stream().min(Comparator.comparingDouble(mob -> mob.blockPosition().distSqr(site.foot()))).orElseThrow();
        if (!PathTaskScheduler.tryConsumePathAttempt(level, PathTaskScheduler.Priority.OPTIONAL)) return false;
        Path path = nearest.getNavigation().createPath(goal, 1);
        return path != null && path.canReach();
    }

    private static Site findSite(ServerLevel level, State state, List<Mob> horde, BlockPos goal) {
        List<Site> sites = new ArrayList<>();
        int step = Math.max(1, horde.size() / MAX_LOOKS);
        for (int i = 0; i < horde.size(); i += step) {
            Mob mob = horde.get(i);
            Site wall = mob.onGround() ? findWall(level, mob.blockPosition(), goal) : null;
            if (wall != null) sites.add(wall);
        }
        for (WallMound mound : state.mounds) sites.add(new Site(mound.foot(), mound.landing(), mound.towardsWall()));
        for (Site wall : List.copyOf(sites)) {
            if (!isTaken(state, wall)) continue;
            for (int beside : BESIDE) {
                Site site = siteAt(level, wall.foot().relative(wall.towardsWall().getClockWise(), beside), wall.towardsWall());
                if (site != null) sites.add(site);
            }
        }
        sites.removeIf(site -> isTaken(state, site));
        Site best = null;
        int most = -1;
        for (Site site : sites) {
            int crowd = countNear(horde, site.foot(), MOUND_DISTANCE);
            int all = countNear(horde, site.foot(), GATHER_DISTANCE);
            int height = site.landing().getY() - site.foot().getY();
            if (!isStraight(level, site)) crowd /= 4;
            if (all < Math.max(LivingWallConfig.WALL_MOUND_MIN_HORDE.get(), WallMound.bodiesFor(height)) || crowd <= most) continue;
            most = crowd;
            best = site;
        }
        return best;
    }

    private static int countNear(List<Mob> mobs, BlockPos foot, double distance) {
        int count = 0;
        for (Mob mob : mobs) if (WallMound.isLevel(mob.getY(), foot.getY()) && mob.blockPosition().distSqr(foot) < distance * distance) count++;
        return count;
    }

    private static boolean isStraight(ServerLevel level, Site site) {
        Direction along = site.towardsWall().getClockWise();
        BlockPos middle = site.foot().atY(site.landing().getY() - 2);
        for (int i = -OPEN_SIDE; i <= OPEN_SIDE; i++) if (!isEmpty(level, middle.relative(along, i))) return false;
        return true;
    }

    private static boolean isTaken(State state, Site site) {
        return state.avoided.keySet().stream().anyMatch(pos -> pos.distSqr(site.landing()) < MOUND_DISTANCE * MOUND_DISTANCE)
                || state.mounds.stream().anyMatch(mound -> mound.landing().distSqr(site.landing()) < MOUND_DISTANCE * MOUND_DISTANCE);
    }

    private static Site findWall(ServerLevel level, BlockPos from, BlockPos target) {
        int dx = target.getX() - from.getX();
        int dz = target.getZ() - from.getZ();
        if (dx == 0 && dz == 0) return null;
        Direction ahead = Math.abs(dx) >= Math.abs(dz) ? dx > 0 ? Direction.EAST : Direction.WEST : dz > 0 ? Direction.SOUTH : Direction.NORTH;
        BlockPos feet = from;
        int distance = Math.min(LOOK_AHEAD, Math.max(Math.abs(dx), Math.abs(dz)) + 1);
        for (int i = 0; i < distance; i++) {
            BlockPos next = feet.relative(ahead);
            BlockPos step = isStandable(level, next) ? next : isStandable(level, next.above()) ? next.above() : isStandable(level, next.below()) ? next.below() : null;
            if (step != null) {
                feet = step;
                continue;
            }
            return isFree(level, next) ? null : siteAt(level, feet, ahead);
        }
        return null;
    }

    private static Site siteAt(ServerLevel level, BlockPos foot, Direction ahead) {
        Site lowest = null;
        for (int sideways = 0; sideways <= LOOK_SIDEWAYS * 2; sideways++) {
            int offset = sideways % 2 == 0 ? sideways / 2 : -(sideways + 1) / 2;
            BlockPos start = foot.relative(ahead.getClockWise(), offset);
            for (int up = 0; up < FOOT_WIDTH && !isStandable(level, start); up++) start = start.above();
            if (!isStandable(level, start)) continue;
            BlockPos landing = topOf(level, start, ahead);
            if (landing == null) continue;
            if (lowest == null || landing.getY() < lowest.landing().getY()) lowest = new Site(start, landing, ahead);
        }
        if (lowest == null) return null;
        BlockPos ground = lowestGround(level, lowest.foot(), ahead.getOpposite());
        return lowest.landing().getY() - ground.getY() >= MIN_WALL_HEIGHT ? new Site(ground, lowest.landing(), ahead) : null;
    }

    private static BlockPos lowestGround(ServerLevel level, BlockPos foot, Direction away) {
        BlockPos ground = foot;
        for (int i = 1; i <= FOOT_WIDTH; i++) {
            BlockPos next = ground.relative(away);
            if (isStandable(level, next.below())) ground = next.below();
            else if (isStandable(level, next)) ground = next;
            else break;
        }
        return foot.atY(ground.getY());
    }

    private static BlockPos topOf(ServerLevel level, BlockPos foot, Direction ahead) {
        BlockPos.MutableBlockPos pos = foot.relative(ahead).mutable();
        BlockPos.MutableBlockPos outside = foot.mutable();
        if (isFree(level, pos)) return null;
        for (int height = 0; height <= LivingWallConfig.WALL_MOUND_MAX_HEIGHT.get(); height++) {
            if (!isEmpty(level, outside)) return null;
            if (height > 0 && isStandable(level, pos)) return isFree(level, outside) ? pos.immutable() : null;
            pos.move(Direction.UP);
            outside.move(Direction.UP);
        }
        return null;
    }

    private static boolean isStandable(ServerLevel level, BlockPos feet) {
        return isFree(level, feet) && !isEmpty(level, feet.below()) && level.getFluidState(feet).isEmpty();
    }

    private static boolean isFree(ServerLevel level, BlockPos feet) {
        return isEmpty(level, feet) && isEmpty(level, feet.above());
    }

    private static boolean isEmpty(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }
}
