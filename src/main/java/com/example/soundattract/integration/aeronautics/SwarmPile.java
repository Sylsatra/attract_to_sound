package com.example.soundattract.integration.aeronautics;

import com.example.soundattract.ai.pile.PileLayout;
import com.example.soundattract.ai.pile.PileSurface;
import com.example.soundattract.registration.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;

final class SwarmPile {
    private static final int MIN_CLIMBERS = 4;
    private static final int SLOTS_PER_EXTRA_CLIMBER = 20;
    private static final int BIG_PILE = 100;
    private static final int BIG_PILE_SLOTS_PER_CLIMBER = 6;
    private static final double LEAP_SLACK = 1.4;
    private static final double CLIMB_SPEED = 0.22;
    private static final double MOUNT_DISTANCE = 3.0;
    private static final double PASSING_SPEED = 4;
    private static final int PASSING_LEAP_DELAY = 3;
    private static final double MAX_LEAP_SIDEWAYS = 5;
    private static final double MAX_SLOPE = 3;
    private static final int SUPPORT_INTERVAL = 3;
    private static final int UNSUPPORTED_CHECKS = 2;
    private static final int MAX_HOLD_TICKS = 60;
    private static final double THROWER_REACH = 2;
    private static final int MAX_THROWERS = 2;
    private static final int MAX_TOP_WAIT_TICKS = 80;
    private static final double SUPPORT_SIDEWAYS = 1.6;
    private static final double SUPPORT_BELOW = 2;
    private static final double MAX_FALL_TO_MOUNT = 1.5;
    private static final int WALK_INTERVAL = 10;
    private static final double WALK_SPEED = 1.25;

    private static final class Body {
        final CraftGripEntity grip;
        PileLayout.Slot slot;
        Deque<Vec3> path;
        int unsupported;
        int holdTicks;

        Body(CraftGripEntity grip, PileLayout.Slot slot, Deque<Vec3> path) {
            this.grip = grip;
            this.slot = slot;
            this.path = path;
        }
    }

    private final ServerLevel level;
    private final Vec3 base;
    private PileLayout layout;
    private PileSurface surface;
    private boolean reachedTop;
    private int topWait;
    private int layers;
    private final List<PileLayout.Slot> openSlots;
    private final List<PileLayout.Slot> covered = new ArrayList<>();
    private final List<Mob> recruits;
    private final List<Body> bodies = new ArrayList<>();
    private final List<Leap> leaps = new ArrayList<>();
    private int age;
    private int leapDelay;
    private int idleTicks;
    private int maxClimbers;

    SwarmPile(ServerLevel level, Vec3 base, int layers, Collection<Mob> horde) {
        this.level = level;
        this.base = base;
        this.recruits = new ArrayList<>(horde);
        this.openSlots = new ArrayList<>();
        plan(layers);
    }

    private void plan(int layers) {
        this.layers = layers;
        layout = new PileLayout(layers, size() + recruits.size(), level.random);
        surface = new PileSurface(layers);
        reachedTop = false;
        openSlots.clear();
        covered.clear();
        layout.slots().stream().map(this::onTheGround).filter(slot -> !isBlocked(base.add(slot.feet()))).forEach(openSlots::add);
        maxClimbers = MIN_CLIMBERS + openSlots.size() / SLOTS_PER_EXTRA_CLIMBER
                + Math.max(0, openSlots.size() - BIG_PILE) / BIG_PILE_SLOTS_PER_CLIMBER;
    }

    int layers() {
        return layers;
    }

    int strength() {
        return size() + recruits.size();
    }

    void raise(int newLayers) {
        plan(newLayers);
        List<Body> waiting = new ArrayList<>(bodies);
        while (!waiting.isEmpty() && !openSlots.isEmpty()) {
            PileLayout.Slot slot = takeNextSlot();
            Vec3 goal = base.add(slot.feet());
            Body nearest = waiting.get(0);
            for (Body body : waiting) {
                if (body.grip.distanceToSqr(goal) < nearest.grip.distanceToSqr(goal)) nearest = body;
            }
            waiting.remove(nearest);
            int at = Mth.clamp((int) Math.round((nearest.grip.getY() - base.y) / PileLayout.LAYER_HEIGHT), 0, slot.layer());
            nearest.path = route(at == slot.layer() ? List.of(slot.feet()) : layout.climb(slot).subList(at, slot.layer() + 2));
            nearest.slot = slot;
        }
        for (Body body : waiting) {
            bodies.remove(body);
            body.grip.discard();
        }
        idleTicks = 0;
    }

    Vec3 base() {
        return base;
    }

    int size() {
        return bodies.size() + leaps.size();
    }

    boolean contains(Mob mob) {
        return recruits.contains(mob);
    }

    void addRecruit(Mob mob) {
        recruits.add(mob);
    }

    boolean isSpent() {
        return recruits.isEmpty() && bodies.isEmpty() && leaps.isEmpty();
    }

    int idleTicks() {
        return idleTicks;
    }

    void tick(CraftSwarm swarm) {
        age++;
        idleTicks++;
        recruits.removeIf(mob -> !SwarmManager.isFree(mob));
        bodies.removeIf(body -> {
            if (isHeld(body.grip)) return false;
            openSlots.add(body.slot);
            return true;
        });
        walkAndMount();
        surface.clear(false);
        for (Body body : bodies) if (body.path == null) surface.add(body.slot);
        int climbing = 0;
        for (Body body : bodies) {
            if (body.path != null) {
                if (climb(body)) idleTicks = 0;
                if (body.slot.isCore()) climbing++;
            }
        }
        if (age % SUPPORT_INTERVAL == 0) dropUnsupported();
        leaps.removeIf(leap -> leap.tick(swarm));
        if (--leapDelay <= 0 && (climbing < maxClimbers || openSlots.stream().noneMatch(PileLayout.Slot::isCore))) startLeap(swarm);
    }

    private void dropUnsupported() {
        bodies.removeIf(body -> {
            body.unsupported = isSupported(body) && body.holdTicks < MAX_HOLD_TICKS ? 0 : body.unsupported + 1;
            if (body.unsupported < UNSUPPORTED_CHECKS) return false;
            Mob mob = (Mob) body.grip.getFirstPassenger();
            body.grip.discard();
            openSlots.add(body.slot);
            recruits.add(mob);
            return true;
        });
    }

    private boolean isSupported(Body body) {
        double height = body.grip.getY() - base.y;
        if (body.slot.layer() == 0 || height < PileLayout.LAYER_HEIGHT / 2) return true;
        for (Body other : bodies) {
            double below = body.grip.getY() - other.grip.getY();
            if (below > PileLayout.LAYER_HEIGHT / 3 && below < SUPPORT_BELOW
                    && other.grip.position().subtract(body.grip.position()).horizontalDistanceSqr() < SUPPORT_SIDEWAYS * SUPPORT_SIDEWAYS) return true;
        }
        return false;
    }

    private void walkAndMount() {
        if (reachedTop) sendUpFromTheEdge();
        long climbing = bodies.stream().filter(body -> body.path != null).count();
        for (int i = recruits.size() - 1; i >= 0; i--) {
            Mob mob = recruits.get(i);
            boolean close = mob.fallDistance < MAX_FALL_TO_MOUNT && mob.position().subtract(base).horizontalDistance() < MOUNT_DISTANCE + layout.footprint()
                    && Math.abs(mob.getY() - base.y) < 3;
            if (close && openSlots.isEmpty()) {
                mob.getNavigation().stop();
            } else if (close && climbing < maxClimbers) {
                if (mount(mob, takeNextSlot())) {
                    recruits.remove(i);
                    climbing++;
                }
            } else if ((age + i) % WALK_INTERVAL == 0) {
                mob.getNavigation().moveTo(base.x, base.y, base.z, WALK_SPEED);
            }
        }
        if (!reachedTop && climbing < maxClimbers) sendUpFromTheEdge();
    }

    private void sendUpFromTheEdge() {
        PileLayout.Slot open = null;
        for (PileLayout.Slot slot : openSlots) {
            if (slot.isCore() && (open == null || slot.layer() < open.layer())) open = slot;
        }
        if (open == null) return;
        Vec3 goal = base.add(open.feet());
        Body nearest = null;
        for (Body body : bodies) {
            if (body.path != null || body.slot.isCore() || body.slot.layer() > open.layer()) continue;
            if (nearest == null || body.grip.distanceToSqr(goal) < nearest.grip.distanceToSqr(goal)) nearest = body;
        }
        if (nearest == null) return;
        List<Vec3> path = layout.climb(open);
        nearest.path = route(path.subList(nearest.slot.layer(), path.size()));
        openSlots.remove(open);
        openSlots.add(nearest.slot);
        nearest.slot = open;
    }

    private PileLayout.Slot takeNextSlot() {
        int next = 0;
        for (int i = 1; i < openSlots.size(); i++) {
            if (rank(openSlots.get(i)) < rank(openSlots.get(next))) next = i;
        }
        return openSlots.remove(next);
    }

    private int rank(PileLayout.Slot slot) {
        return reachedTop && slot.isCore() ? slot.layer() - layers : slot.order();
    }

    private boolean mount(Mob mob, PileLayout.Slot slot) {
        CraftGripEntity grip = new CraftGripEntity(ModEntities.CRAFT_GRIP.get(), level);
        float yaw = (float) Math.toDegrees(Math.atan2(slot.feet().x, -slot.feet().z)) + level.random.nextInt(61) - 30;
        grip.setInPile(true);
        grip.moveTo(mob.getX(), mob.getY(), mob.getZ(), yaw, 0);
        if (!level.addFreshEntity(grip)) return false;
        if (!mob.startRiding(grip, true)) {
            grip.discard();
            openSlots.add(slot);
            return false;
        }
        bodies.add(new Body(grip, slot, route(layout.climb(slot))));
        return true;
    }

    private Deque<Vec3> route(List<Vec3> path) {
        Deque<Vec3> route = new ArrayDeque<>();
        for (int i = 0; i < path.size(); i++) {
            if (i == path.size() - 1 || !isBlocked(base.add(path.get(i)))) route.add(path.get(i));
        }
        return route;
    }

    private boolean climb(Body body) {
        double left = CLIMB_SPEED;
        Vec3 at = body.grip.position();
        while (left > 0 && !body.path.isEmpty()) {
            Vec3 next = body.path.size() > 1 ? surface.hug(body.path.peek()) : body.path.peek();
            if (next == null) {
                body.holdTicks++;
                return false;
            }
            Vec3 step = base.add(next).subtract(at);
            double distance = step.length();
            if (distance <= left) {
                at = at.add(step);
                left -= distance;
                body.path.poll();
            } else {
                at = at.add(step.scale(left / distance));
                left = 0;
            }
        }
        body.holdTicks = 0;
        body.grip.setPos(at);
        if (body.path.isEmpty()) {
            body.path = null;
            if (body.slot.layer() == layers - 1) reachedTop = true;
        }
        return true;
    }

    private void startLeap(CraftSwarm swarm) {
        Body top = null;
        for (Body body : bodies) {
            if (body.path == null && (top == null || body.grip.getY() > top.grip.getY())) top = body;
        }
        if (top == null) return;
        boolean passing = swarm.craft().latestLinearVelocity.length() > PASSING_SPEED;
        if (!passing && top.slot.layer() < highestFreeLayer() && ++topWait < MAX_TOP_WAIT_TICKS) return;
        Vec3 from = top.grip.position();
        GripSelector.Grip target = swarm.reserveGrip(from, PileLayout.LEAP_HEIGHT + LEAP_SLACK, MAX_LEAP_SIDEWAYS);
        if (target == null) return;
        Vec3 to = top.grip.getFirstPassenger() instanceof Mob mob ? swarm.riderFeet(target, mob) : swarm.toWorld(target.feet());
        boolean boosted = to.y - from.y > Leap.UNAIDED_HEIGHT;
        if (boosted) {
            List<Body> throwers = throwersFor(top, passing);
            if (throwers.isEmpty()) {
                swarm.cancelReservation(target);
                return;
            }
            for (Body thrower : throwers) thrower.grip.playThrow();
        }
        bodies.remove(top);
        openSlots.add(top.slot);
        leaps.add(new Leap(top.grip, target, to, boosted && !passing ? Leap.THROW_RELEASE_TICKS : 0));
        idleTicks = 0;
        topWait = 0;
        leapDelay = passing ? PASSING_LEAP_DELAY
                : level.random.nextIntBetweenInclusive(CraftSwarm.MIN_GRAB_DELAY, CraftSwarm.MAX_GRAB_DELAY);
    }

    private List<Body> throwersFor(Body jumper, boolean hurried) {
        Vec3 below = jumper.grip.position().subtract(0, PileLayout.LAYER_HEIGHT, 0);
        return bodies.stream()
                .filter(body -> body != jumper && body.path == null && body.slot.layer() <= jumper.slot.layer())
                .filter(body -> hurried || !body.grip.isThrowing())
                .filter(body -> body.grip.distanceToSqr(below) < THROWER_REACH * THROWER_REACH)
                .sorted(Comparator.comparingDouble(body -> body.grip.distanceToSqr(below)))
                .limit(MAX_THROWERS)
                .toList();
    }

    boolean isCrowded(Vec3 feet) {
        for (Body body : bodies) if (MobChains.isCrowded(feet, body.grip.position())) return true;
        return false;
    }

    private int highestFreeLayer() {
        int highest = 0;
        for (PileLayout.Slot slot : openSlots) highest = Math.max(highest, slot.layer());
        for (Body body : bodies) highest = Math.max(highest, body.slot.layer());
        return highest;
    }

    void crushBelow(AABB hull) {
        covered.removeIf(slot -> !isCovered(slot, hull) && openSlots.add(slot));
        bodies.removeIf(body -> {
            if (body.path != null || !isCovered(body.slot, hull)) return false;
            body.grip.discard();
            covered.add(body.slot);
            return true;
        });
    }

    private boolean isCovered(PileLayout.Slot slot, AABB hull) {
        Vec3 feet = base.add(slot.feet());
        return slot.layer() > 0 && feet.y + 1 > hull.minY && feet.x > hull.minX && feet.x < hull.maxX && feet.z > hull.minZ && feet.z < hull.maxZ;
    }

    void release(CraftSwarm swarm) {
        bodies.forEach(body -> body.grip.discard());
        leaps.forEach(leap -> leap.cancel(swarm));
        bodies.clear();
        leaps.clear();
        recruits.clear();
    }

    private PileLayout.Slot onTheGround(PileLayout.Slot slot) {
        if (slot.isCore() || slot.layer() > 0) return slot;
        Vec3 feet = slot.feet();
        double drop = CraftWatch.ground(level, base.add(feet)) - base.y;
        if (drop == 0 || Math.abs(drop) > MAX_SLOPE) return slot;
        return new PileLayout.Slot(feet.add(0, drop, 0), slot.angle(), slot.layer(), slot.ring());
    }

    private boolean isBlocked(Vec3 feet) {
        BlockPos pos = BlockPos.containing(feet.x, feet.y + 0.5, feet.z);
        return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    private static boolean isHeld(CraftGripEntity grip) {
        return !grip.isRemoved() && grip.getFirstPassenger() instanceof Mob mob && mob.isAlive();
    }
}
