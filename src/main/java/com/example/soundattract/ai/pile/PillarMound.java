package com.example.soundattract.ai.pile;

import com.example.soundattract.network.PilePoseMessage.Role;
import com.example.soundattract.pathfinding.PathTaskScheduler;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.DoubleFunction;

public final class PillarMound {
    private static final int MIN_BODIES = 6;
    private static final int MAX_CLIMBERS = 6;
    private static final int MAX_WALKERS = 10;
    private static final double CLIMB_SPEED = 0.22;
    private static final double WALK_SPEED = 1.25;
    private static final int WALK_INTERVAL = 10;
    private static final int WALK_TIMEOUT = 200;
    private static final double MOUNT_DISTANCE = 2.5;
    private static final double MAX_RECRUIT_DISTANCE = 20;
    private static final double MAX_HEIGHT_DIFFERENCE = 3;
    private static final int RELEASE_INTERVAL = 4;
    private static final int SLIP_INTERVAL = 25;
    private static final double HOLD_DISTANCE = 0.9;
    private static final double STAND_IN_DISTANCE = 2;

    private static final Map<UUID, PillarMound> HELD = new ConcurrentHashMap<>();

    private static final class Body {
        final Mob mob;
        final PileLayout.Slot slot;
        final Deque<Vec3> path;
        Vec3 place;

        Body(Mob mob, PileLayout.Slot slot, Deque<Vec3> path, Vec3 place) {
            this.mob = mob;
            this.slot = slot;
            this.path = path;
            this.place = place;
        }
    }

    private final List<Body> bodies = new ArrayList<>();
    private final Map<Mob, Integer> walkers = new HashMap<>();
    private final Set<UUID> gaveUp = new HashSet<>();
    private final Set<UUID> pillar = new HashSet<>();
    private List<PileLayout.Slot> openSlots;
    private PileLayout layout;
    private PileSurface surface;
    private Vec3 base;
    private boolean overGap;

    public static boolean holds(Mob mob) {
        return isHeld(mob) || WallMound.holds(mob);
    }

    public static boolean isHeld(Mob mob) {
        return !HELD.isEmpty() && HELD.containsKey(mob.getUUID());
    }

    public static boolean isPiledUp(Entity entity) {
        return MobRoles.isBody(entity);
    }

    /** Must be called before any other goal or grip takes control of the mob. */
    public static void letGo(Mob mob) {
        PillarMound mound = HELD.get(mob.getUUID());
        if (mound != null) mound.remove(mob);
        WallMound.letGo(mob);
    }

    public static void forgetAll() {
        HELD.clear();
        WallMound.forgetAll();
        MobRoles.clear();
    }

    public int size() {
        return bodies.size();
    }

    public boolean isGrowing() {
        return !walkers.isEmpty() || bodies.stream().anyMatch(body -> !body.path.isEmpty());
    }

    public void grow(ServerLevel level, Vec3 foot, List<Mob> spare, int maxBodies, double pillarHeight, double builtHeight,
                     boolean atGap) {
        if (layout == null) {
            if (maxBodies < MIN_BODIES) return;
            base = foot;
            layout = PileLayout.around(Math.max(1, (int) (pillarHeight / PileLayout.LAYER_HEIGHT)), maxBodies, level.random);
            surface = new PileSurface(layout.layers());
            openSlots = new ArrayList<>(layout.slots());
            overGap = atGap;
            if (atGap) openSlots.removeIf(slot -> !isHeld(level, slot));
            openSlots.removeIf(slot -> layout.climb(slot).stream().anyMatch(point -> !HeldMobs.isFree(level, base.add(point))));
            openSlots.sort(Comparator.comparingInt(PileLayout.Slot::order));
        }
        prune();
        recruit(level, spare, builtHeight);
        walk(level, builtHeight);
        surface.clear(true);
        for (Body body : bodies) if (body.path.isEmpty()) surface.add(body.slot);
        for (Body body : bodies) climb(body);
        hold(level, height -> base.add(0, height, 0));
    }

    public void lean(ServerLevel level, DoubleFunction<Vec3> pillarAt) {
        for (Mob mob : List.copyOf(walkers.keySet())) remove(mob);
        prune();
        hold(level, pillarAt);
    }

    public void slip(ServerLevel level) {
        if (bodies.isEmpty() || level.random.nextInt(SLIP_INTERVAL) != 0) return;
        Mob mob = bodies.get(level.random.nextInt(bodies.size())).mob;
        if (!hasGround(level, mob.position())) remove(mob);
    }

    public void crumble(ServerLevel level, long time, DoubleFunction<Vec3> pillarAt) {
        lean(level, pillarAt);
        if (time % RELEASE_INTERVAL != 0) return;
        bodies.stream().filter(body -> !overGap || hasGround(level, body.mob.position())).min(Comparator.comparingDouble(body -> body.mob.getY())).ifPresent(body -> remove(body.mob));
    }

    public Mob standIn(Vec3 place) {
        Mob nearest = bodies.stream().map(body -> body.mob).filter(mob -> mob.isAlive() && !mob.isRemoved())
                .min(Comparator.comparingDouble(mob -> mob.position().distanceToSqr(place))).orElse(null);
        if (nearest == null || nearest.position().distanceToSqr(place) > STAND_IN_DISTANCE * STAND_IN_DISTANCE) return null;
        remove(nearest);
        return nearest;
    }

    public void release() {
        for (Body body : List.copyOf(bodies)) remove(body.mob);
        for (Mob mob : List.copyOf(walkers.keySet())) remove(mob);
        layout = null;
    }

    public void posePillar(ServerLevel level, Collection<UUID> mobs, Role role, Vec3 towards) {
        pillar.removeIf(id -> {
            if (mobs.contains(id)) return false;
            MobRoles.set(level.getEntity(id), id, Role.NONE);
            return true;
        });
        for (UUID id : mobs) {
            if (!(level.getEntity(id) instanceof Mob mob)) continue;
            pillar.add(id);
            MobRoles.set(mob, role);
            face(mob, towards, role == Role.SPAN ? mob.getId() * 73 % 51 - 25 : mob.getId() * 73 % 81 - 40);
        }
    }

    private void recruit(ServerLevel level, List<Mob> spare, double builtHeight) {
        long climbing = bodies.stream().filter(body -> !body.path.isEmpty()).count();
        long wanted = openSlots.stream().filter(slot -> isReachable(slot, builtHeight)).count() - walkers.size();
        for (Mob mob : spare) {
            if (wanted <= 0 || walkers.size() >= MAX_WALKERS || climbing >= MAX_CLIMBERS) return;
            if (gaveUp.contains(mob.getUUID()) || HELD.containsKey(mob.getUUID())
                    || mob.distanceToSqr(base) > MAX_RECRUIT_DISTANCE * MAX_RECRUIT_DISTANCE
                    || Math.abs(mob.getY() - base.y) > MAX_HEIGHT_DIFFERENCE) continue;
            HELD.put(mob.getUUID(), this);
            walkers.put(mob, 0);
            wanted--;
        }
    }

    private void walk(ServerLevel level, double builtHeight) {
        long climbing = bodies.stream().filter(body -> !body.path.isEmpty()).count();
        for (Map.Entry<Mob, Integer> walker : List.copyOf(walkers.entrySet())) {
            Mob mob = walker.getKey();
            int ticks = walker.getValue();
            if (ticks > WALK_TIMEOUT) {
                gaveUp.add(mob.getUUID());
                remove(mob);
            } else if (mob.position().subtract(base).horizontalDistance() < MOUNT_DISTANCE + layout.footprint()
                    && Math.abs(mob.getY() - base.y) < MAX_HEIGHT_DIFFERENCE) {
                if (climbing >= MAX_CLIMBERS || openSlots.isEmpty() || !isReachable(openSlots.get(0), builtHeight)) {
                    mob.getNavigation().stop();
                    continue;
                }
                PileLayout.Slot slot = openSlots.remove(0);
                walkers.remove(mob);
                bodies.add(new Body(mob, slot, new ArrayDeque<>(layout.climb(slot)), mob.position().subtract(base)));
                MobRoles.set(mob, Role.MOUND);
                climbing++;
            } else {
                walkers.put(mob, ticks + 1);
                if (ticks % WALK_INTERVAL == 0
                        && PathTaskScheduler.tryConsumePathAttempt(level, PathTaskScheduler.Priority.OPTIONAL)) {
                    mob.getNavigation().moveTo(base.x, base.y, base.z, WALK_SPEED);
                }
            }
        }
    }

    private static boolean isReachable(PileLayout.Slot slot, double builtHeight) {
        return slot.layer() * PileLayout.LAYER_HEIGHT < Math.max(builtHeight, PileLayout.LAYER_HEIGHT);
    }

    private void climb(Body body) {
        double left = CLIMB_SPEED;
        while (left > 0 && !body.path.isEmpty()) {
            Vec3 next = body.path.size() > 1 ? surface.hug(body.path.peek()) : body.path.peek();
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
    }

    private void hold(ServerLevel level, DoubleFunction<Vec3> pillarAt) {
        for (Body body : bodies) {
            Vec3 middle = pillarAt.apply(body.place.y);
            Vec3 at = middle.add(body.place.x, 0, body.place.z);
            Mob mob = body.mob;
            HeldMobs.move(level, mob, at, false);
            mob.noPhysics = true;
            mob.setDeltaMovement(Vec3.ZERO);
            mob.fallDistance = 0;
            mob.getNavigation().stop();
            face(mob, middle.subtract(mob.position()), mob.getId() * 37 % 61 - 30);
        }
    }

    private static void face(Mob mob, Vec3 direction, float turn) {
        float yaw = (float) Math.toDegrees(Math.atan2(-direction.x, direction.z)) + turn;
        mob.setYRot(yaw);
        mob.setYBodyRot(yaw);
        mob.setYHeadRot(yaw);
    }

    public static boolean isClearOfBlocks(net.minecraft.world.level.Level level, @Nullable Entity entity, AABB box) {
        return !level.getBlockCollisions(entity, box).iterator().hasNext();
    }

    private boolean isHeld(ServerLevel level, PileLayout.Slot slot) {
        List<Vec3> way = List.copyOf(layout.climb(slot));
        Vec3 place = way.get(way.size() - 1);
        return slot.layer() > 0 && place.horizontalDistance() < HOLD_DISTANCE || hasGround(level, base.add(place.x, 0, place.z));
    }

    private static boolean hasGround(ServerLevel level, Vec3 feet) {
        return !isClearOfBlocks(level, null, new AABB(feet.x - 0.25, feet.y - 0.6, feet.z - 0.25, feet.x + 0.25, feet.y - 0.01, feet.z + 0.25));
    }

    private void prune() {
        for (Body body : List.copyOf(bodies)) if (!isPresent(body.mob)) remove(body.mob);
        for (Mob mob : List.copyOf(walkers.keySet())) if (!isPresent(mob)) remove(mob);
    }

    private static boolean isPresent(Mob mob) {
        return mob.isAlive() && !mob.isRemoved() && !mob.isPassenger();
    }

    private void remove(Mob mob) {
        HELD.remove(mob.getUUID(), this);
        walkers.remove(mob);
        bodies.removeIf(body -> {
            if (body.mob != mob) return false;
            mob.noPhysics = false;
            mob.fallDistance = (float) -Math.max(0, body.place.y + 1);
            MobRoles.set(mob, Role.NONE);
            if (openSlots != null) {
                openSlots.add(body.slot);
                openSlots.sort(Comparator.comparingInt(PileLayout.Slot::order));
            }
            return true;
        });
    }
}
