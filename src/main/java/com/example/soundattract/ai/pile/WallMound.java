package com.example.soundattract.ai.pile;

import com.example.soundattract.network.PilePoseMessage.Role;
import com.example.soundattract.pathfinding.PathTaskScheduler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class WallMound {
    private static final int MAX_WALKERS = 48;
    private static final int MAX_STRAGGLERS = 3;
    private static final int MIN_CLIMBERS = 6;
    private static final int SLOTS_PER_EXTRA_CLIMBER = 4;
    private static final int CROSSING_INTERVAL = 4;
    private static final int CROSSING_RESERVE = 60;
    private static final double CLIMB_SPEED = 0.22;
    private static final double WALK_SPEED = 1.25;
    private static final int WALK_INTERVAL = 10;
    private static final int REPATH_INTERVAL = 40;
    private static final int WALK_TIMEOUT = 300;
    private static final int REST_TICKS = 100;
    private static final double MOUNT_DISTANCE = 2.5;
    private static final double MAX_HEIGHT_DIFFERENCE = 3;
    private static final double SHARE_OF_HORDE = 0.65;
    private static final double FROM_WALL = 0.45;
    private static final double CROSSING_SPREAD = 1.1;
    private static final double GROUND_REACH = 0.7;
    private static final int SUPPORT_INTERVAL = 5;
    private static final double SUPPORT_SIDEWAYS = 1.7;
    private static final int UNSUPPORTED_CHECKS = 2;
    private static final int MAX_STUCK_TICKS = 60;
    private static final int KNOCKED_OFF_HURT_TIME = 9;

    private static final Map<UUID, WallMound> HELD = new ConcurrentHashMap<>();

    private static final class Body {
        final Mob mob;
        PileLayout.Slot slot;
        Deque<Vec3> path;
        Vec3 place;
        int unsupported;
        int stuckTicks;

        Body(Mob mob, PileLayout.Slot slot, Deque<Vec3> path, Vec3 place) {
            this.mob = mob;
            this.slot = slot;
            this.path = path;
            this.place = place;
        }

        boolean isSettled() {
            return path.isEmpty();
        }
    }

    private final Vec3 base;
    private final Vec3 gathering;
    private final BlockPos foot;
    private final BlockPos landing;
    private final Direction towardsWall;
    private final PileLayout layout;
    private final PileSurface surface;
    private final List<PileLayout.Slot> openSlots = new ArrayList<>();
    private final List<PileLayout.Slot> terrain = new ArrayList<>();
    private final Set<PileLayout.Slot> grounded = new HashSet<>();
    private final List<Body> bodies = new ArrayList<>();
    private final Map<Mob, Integer> walkers = new HashMap<>();
    private final Map<UUID, Long> resting = new HashMap<>();
    private final List<Mob> spare = new ArrayList<>();
    private final int maxClimbers;
    private boolean surfaceChanged = true;
    private boolean complete;
    private long progressAt;
    private long wantedAt;
    private int crossed;

    public WallMound(ServerLevel level, BlockPos foot, BlockPos landing, Direction towardsWall, int maxBodies, int horde) {
        this.foot = foot;
        this.landing = landing;
        this.towardsWall = towardsWall;
        this.base = Vec3.atBottomCenterOf(foot).add(new Vec3(towardsWall.step()).scale(0.5 - FROM_WALL));
        int height = landing.getY() - foot.getY();
        int bodies = Math.min(maxBodies, (int) (horde * SHARE_OF_HORDE));
        this.layout = PileLayout.against(height, outwards(), level.random);
        this.surface = new PileSurface(layout.layers());
        this.gathering = base.subtract(new Vec3(towardsWall.step()).scale(layout.footprint() + 1));
        findSlots(level);
        sortSlots();
        for (int i = openSlots.size() - 1; i >= 0 && openSlots.size() > bodies; i--) if (!openSlots.get(i).isCore()) openSlots.remove(i);
        this.maxClimbers = MIN_CLIMBERS + openSlots.size() / SLOTS_PER_EXTRA_CLIMBER;
        this.progressAt = level.getGameTime();
        this.wantedAt = progressAt;
    }

    private void findSlots(ServerLevel level) {
        List<PileLayout.Slot> below = new ArrayList<>();
        for (int layer = 0; layer < layout.layers(); layer++) {
            List<PileLayout.Slot> here = new ArrayList<>();
            for (PileLayout.Slot slot : layout.slots()) {
                if (slot.layer() != layer) continue;
                Vec3 feet = base.add(slot.feet());
                if (!HeldMobs.isFree(level, feet)) {
                    terrain.add(slot);
                } else if (isOnGround(level, feet) || below.stream().anyMatch(other -> holdsUp(other, slot))) {
                    openSlots.add(slot);
                    if (isOnGround(level, feet)) grounded.add(slot);
                } else {
                    continue;
                }
                here.add(slot);
            }
            below = here;
        }
    }

    private static boolean holdsUp(PileLayout.Slot below, PileLayout.Slot slot) {
        return below.feet().subtract(slot.feet()).horizontalDistanceSqr() < SUPPORT_SIDEWAYS * SUPPORT_SIDEWAYS;
    }

    public static boolean holds(Mob mob) {
        return !HELD.isEmpty() && HELD.containsKey(mob.getUUID());
    }

    public static void letGo(Mob mob) {
        WallMound mound = HELD.get(mob.getUUID());
        if (mound != null) mound.remove(mob);
    }

    static void forgetAll() {
        HELD.clear();
    }

    public static int bodiesFor(int height) {
        return PileLayout.bodiesFor(height);
    }

    public static WallMound of(Mob mob) {
        return HELD.get(mob.getUUID());
    }

    public void keepWanted(long now) {
        wantedAt = now;
    }

    public long wantedAt() {
        return wantedAt;
    }

    public Vec3 base() {
        return base;
    }

    public BlockPos foot() {
        return foot;
    }

    public Direction towardsWall() {
        return towardsWall;
    }

    public BlockPos landing() {
        return landing;
    }

    public List<Mob> climbers() {
        return bodies.stream().filter(body -> !body.isSettled()).map(body -> body.mob).toList();
    }

    public int size() {
        return bodies.size();
    }

    public int crossed() {
        return crossed;
    }

    public boolean isComplete() {
        return complete;
    }

    public int height() {
        return layout.layers();
    }

    public long progressAt() {
        return progressAt;
    }

    public boolean isEmpty() {
        return bodies.isEmpty() && walkers.isEmpty();
    }

    public void forgetOffers() {
        spare.clear();
    }

    public void offer(List<Mob> mobs) {
        spare.addAll(mobs);
    }

    public int room() {
        return openSlots.size() + CROSSING_RESERVE;
    }

    public boolean isBelow(Mob mob) {
        return isLevel(mob.getY(), base.y);
    }

    public static boolean isLevel(double height, double ground) {
        return Math.abs(height - ground) < MAX_HEIGHT_DIFFERENCE;
    }

    public void tick(ServerLevel level) {
        long now = level.getGameTime();
        prune(now);
        recruit(now);
        walk(level, now);
        if (spare.isEmpty() && (walkers.isEmpty() || complete && walkers.size() <= MAX_STRAGGLERS)) wearDown(level, now);
        if (surfaceChanged) {
            surfaceChanged = false;
            surface.clear(false);
            terrain.forEach(surface::add);
            for (Body body : bodies) if (body.slot != null && body.isSettled()) surface.add(body.slot);
        }
        for (Body body : List.copyOf(bodies)) {
            if (!body.isSettled()) climb(level, body, now);
            hold(level, body);
        }
        if (now % SUPPORT_INTERVAL == 0) dropUnsupported();
        complete = openSlots.stream().noneMatch(PileLayout.Slot::isCore)
                && bodies.stream().noneMatch(body -> body.slot != null && body.slot.isCore() && !body.isSettled());
    }

    private void recruit(long now) {
        if (walkers.size() >= MAX_WALKERS) return;
        resting.values().removeIf(until -> until <= now);
        for (Mob mob : spare) {
            if (walkers.size() >= MAX_WALKERS) return;
            if (!isPresent(mob) || HELD.containsKey(mob.getUUID()) || resting.containsKey(mob.getUUID()) || PillarMound.isPiledUp(mob) || !isBelow(mob)) continue;
            HELD.put(mob.getUUID(), this);
            walkers.put(mob, 0);
        }
    }

    private void walk(ServerLevel level, long now) {
        long climbing = bodies.stream().filter(body -> body.slot != null && !body.isSettled()).count();
        for (Map.Entry<Mob, Integer> walker : List.copyOf(walkers.entrySet())) {
            Mob mob = walker.getKey();
            int ticks = walker.getValue();
            walkers.put(mob, ticks + 1);
            if (ticks > WALK_TIMEOUT) {
                rest(mob, now);
                continue;
            }
            boolean isClose = mob.position().subtract(base).horizontalDistance() < MOUNT_DISTANCE + layout.footprint() && isBelow(mob);
            if (!isClose) {
                if ((ticks == 0 || (ticks + mob.getId()) % WALK_INTERVAL == 0) && (mob.getNavigation().isDone() || ticks % REPATH_INTERVAL < WALK_INTERVAL)
                        && PathTaskScheduler.tryConsumePathAttempt(level, PathTaskScheduler.Priority.COMMITTED)) {
                    mob.getNavigation().moveTo(gathering.x, gathering.y, gathering.z, WALK_SPEED);
                }
            } else if (!openSlots.isEmpty() && climbing < maxClimbers) {
                PileLayout.Slot slot = openSlots.remove(0);
                mount(mob, slot, wayUp(slot), now);
                climbing++;
            } else if (complete && now % CROSSING_INTERVAL == 0) {
                mount(mob, null, wayOver(level), now);
                return;
            } else {
                mob.getNavigation().stop();
            }
        }
    }

    private void mount(Mob mob, PileLayout.Slot slot, List<Vec3> path, long now) {
        walkers.remove(mob);
        bodies.add(new Body(mob, slot, new ArrayDeque<>(path), mob.position().subtract(base)));
        MobRoles.set(mob, Role.MOUND);
        progressAt = now;
    }

    private void sortSlots() {
        openSlots.sort(Comparator.comparingInt(PileLayout.Slot::order).thenComparingDouble(slot -> -slot.feet().dot(new Vec3(towardsWall.step()))));
    }

    private double outwards() {
        return Math.atan2(-towardsWall.getStepZ(), -towardsWall.getStepX());
    }

    private List<Vec3> wayUp(PileLayout.Slot slot) {
        double turn = Math.IEEEremainder(slot.angle() - outwards(), Math.PI * 2);
        double angle = outwards() + Math.max(-CROSSING_SPREAD, Math.min(CROSSING_SPREAD, turn));
        return layout.climb(new PileLayout.Slot(slot.feet(), angle, slot.layer(), slot.ring()));
    }

    private List<Vec3> wayOver(ServerLevel level) {
        double angle = outwards() + (level.random.nextDouble() * 2 - 1) * CROSSING_SPREAD;
        int top = layout.layers() - 1;
        List<Vec3> path = new ArrayList<>(layout.climb(new PileLayout.Slot(Vec3.ZERO, angle, top, 0)));
        path.remove(path.size() - 1);
        path.add(new Vec3(0, layout.layers() * PileLayout.LAYER_HEIGHT, 0));
        path.add(Vec3.atBottomCenterOf(landing).subtract(base));
        return path;
    }

    private void climb(ServerLevel level, Body body, long now) {
        if (HeldMobs.isBehind(body.mob, base.add(body.place))) {
            if (++body.stuckTicks > MAX_STUCK_TICKS) rest(body.mob, now);
            return;
        }
        double left = CLIMB_SPEED;
        while (left > 0 && !body.path.isEmpty()) {
            boolean isLast = body.path.size() == 1 || body.slot == null && body.path.size() == 2;
            Vec3 next = isLast ? body.path.peek() : surface.hug(body.path.peek());
            if (next == null || !isLast && !HeldMobs.isFree(level, base.add(next)) && HeldMobs.isFree(level, base.add(body.place))) {
                if (++body.stuckTicks > MAX_STUCK_TICKS) rest(body.mob, now);
                else if (next != null) body.path.poll();
                return;
            }
            Vec3 step = next.subtract(body.place);
            double distance = step.length();
            if (distance <= left) {
                body.place = next;
                body.path.poll();
                left -= distance;
            } else {
                body.place = body.place.add(step.scale(left / distance));
                left = 0;
            }
        }
        body.stuckTicks = 0;
        progressAt = now;
        if (!body.isSettled()) return;
        surfaceChanged = true;
        if (body.slot == null) {
            crossed++;
            body.mob.setPos(base.add(body.place));
            remove(body.mob);
        }
    }

    private void hold(ServerLevel level, Body body) {
        Mob mob = body.mob;
        if (HELD.get(mob.getUUID()) != this) return;
        Vec3 at = base.add(body.place);
        HeldMobs.move(level, mob, at, body.isSettled());
        mob.noPhysics = true;
        mob.setDeltaMovement(Vec3.ZERO);
        mob.fallDistance = 0;
        mob.getNavigation().stop();
        Vec3 inwards = body.slot == null && body.path.size() < 2 ? new Vec3(towardsWall.step()) : new Vec3(-body.place.x, 0, -body.place.z);
        float yaw = (float) Math.toDegrees(Math.atan2(-inwards.x, inwards.z)) + mob.getId() * 37 % 61 - 30;
        mob.setYRot(yaw);
        mob.setYBodyRot(yaw);
        mob.setYHeadRot(yaw);
    }

    private void wearDown(ServerLevel level, long now) {
        if (now % CROSSING_INTERVAL != 0) return;
        if (!complete) {
            if (bodies.stream().allMatch(Body::isSettled)) release();
            return;
        }
        Body outermost = null;
        for (Body body : bodies) {
            if (body.slot == null || !body.isSettled() || body.slot.isCore()) continue;
            if (outermost == null || body.slot.order() > outermost.slot.order()) outermost = body;
        }
        if (outermost == null) {
            if (walkers.isEmpty() && bodies.stream().allMatch(Body::isSettled)) release();
            return;
        }
        List<Vec3> path = wayOver(level);
        outermost.path = new ArrayDeque<>(path.subList(Math.min(outermost.slot.layer(), path.size() - 2), path.size()));
        outermost.slot = null;
        surfaceChanged = true;
    }

    private void dropUnsupported() {
        List<List<PileLayout.Slot>> solid = new ArrayList<>();
        for (int i = 0; i < layout.layers(); i++) solid.add(new ArrayList<>());
        for (PileLayout.Slot slot : terrain) solid.get(slot.layer()).add(slot);
        List<Body> settled = new ArrayList<>();
        for (Body body : bodies) if (body.slot != null && body.isSettled()) settled.add(body);
        settled.sort(Comparator.comparingInt(body -> body.slot.layer()));
        for (Body body : settled) {
            int layer = body.slot.layer();
            boolean isSupported = grounded.contains(body.slot) || layer > 0 && solid.get(layer - 1).stream().anyMatch(below -> holdsUp(below, body.slot));
            body.unsupported = isSupported ? 0 : body.unsupported + 1;
            if (body.unsupported < UNSUPPORTED_CHECKS) solid.get(layer).add(body.slot);
            else remove(body.mob);
        }
    }

    private void prune(long now) {
        for (Body body : List.copyOf(bodies)) {
            if (!isPresent(body.mob)) remove(body.mob);
            else if (!body.isSettled() && body.mob.hurtTime >= KNOCKED_OFF_HURT_TIME) rest(body.mob, now);
        }
        for (Mob mob : List.copyOf(walkers.keySet())) if (!isPresent(mob)) remove(mob);
    }

    private void rest(Mob mob, long now) {
        resting.put(mob.getUUID(), now + REST_TICKS);
        remove(mob);
    }

    public void release() {
        for (Body body : List.copyOf(bodies)) remove(body.mob);
        for (Mob mob : List.copyOf(walkers.keySet())) remove(mob);
        spare.clear();
    }

    private void remove(Mob mob) {
        HELD.remove(mob.getUUID(), this);
        walkers.remove(mob);
        bodies.removeIf(body -> {
            if (body.mob != mob) return false;
            mob.noPhysics = false;
            mob.fallDistance = (float) -Math.max(0, body.place.y + 1);
            MobRoles.set(mob, Role.NONE);
            surfaceChanged = true;
            if (body.slot != null) {
                openSlots.add(body.slot);
                sortSlots();
            }
            return true;
        });
    }

    private static boolean isPresent(Mob mob) {
        return mob.isAlive() && !mob.isRemoved() && !mob.isPassenger();
    }

    private static boolean isOnGround(ServerLevel level, Vec3 feet) {
        return !PillarMound.isClearOfBlocks(level, null, new AABB(feet.x - 0.25, feet.y - GROUND_REACH, feet.z - 0.25, feet.x + 0.25, feet.y - 0.01, feet.z + 0.25));
    }
}
