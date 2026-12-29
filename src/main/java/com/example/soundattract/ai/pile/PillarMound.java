package com.example.soundattract.ai.pile;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.network.PilePoseMessage;
import com.example.soundattract.network.PilePoseMessage.Role;
import com.example.soundattract.network.SoundAttractNetwork;
import com.example.soundattract.pathfinding.PathTaskScheduler;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import com.example.soundattract.platform.eventbus.api.SubscribeEvent;
import com.example.soundattract.platform.fml.common.Mod;
import com.example.soundattract.platform.event.entity.player.PlayerEvent;
import com.example.soundattract.platform.network.PacketDistributor;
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

/**
 * The mobs heaped up around the pillar of a tilting living bridge. They carry nothing: the bridge stands, tilts and is
 * crossed exactly as it would without them, and any of them can be taken away at any moment.
 */
@Mod.EventBusSubscriber(modid = SoundAttractMod.MOD_ID)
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
    private static final double STAND_IN_DISTANCE = 2;

    /** Every mob in a mound or on its way to one. Goals ask from their own ticks, so this has to be cheap. */
    private static final Map<UUID, PillarMound> HELD = new ConcurrentHashMap<>();
    private static final Map<UUID, Role> ROLES = new ConcurrentHashMap<>();

    private static final class Body {
        final Mob mob;
        final PileLayout.Slot slot;
        final Deque<Vec3> path;
        /** Relative to the pillar's foot, as if the pillar were still upright. */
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
    private Vec3 base;

    public static boolean holds(Mob mob) {
        return !HELD.isEmpty() && HELD.containsKey(mob.getUUID());
    }

    /** In the mound or part of the pillar. */
    public static boolean isPiledUp(Entity entity) {
        return !ROLES.isEmpty() && ROLES.containsKey(entity.getUUID());
    }

    /** Must be called before anything else takes control of the mob, so that it starts from its normal state. */
    public static void letGo(Mob mob) {
        PillarMound mound = HELD.get(mob.getUUID());
        if (mound != null) mound.remove(mob);
    }

    public static void forgetAll() {
        HELD.clear();
        ROLES.clear();
    }

    public int size() {
        return bodies.size();
    }

    public boolean isGrowing() {
        return !walkers.isEmpty() || bodies.stream().anyMatch(body -> !body.path.isEmpty());
    }

    /**
     * Sends spare mobs up the pillar.
     *
     * @param spare        mobs the bridge does not need right now, nearest first
     * @param maxBodies    how many mobs the mound may consist of; decides its shape
     * @param pillarHeight how tall the pillar will be when it is finished
     * @param builtHeight  how tall it is now; the mound never rises above it
     */
    public void grow(ServerLevel level, Vec3 foot, List<Mob> spare, int maxBodies, double pillarHeight, double builtHeight) {
        if (layout == null) {
            if (maxBodies < MIN_BODIES) return;
            base = foot;
            layout = PileLayout.around(Math.max(1, (int) (pillarHeight / PileLayout.LAYER_HEIGHT)), maxBodies, level.random);
            openSlots = new ArrayList<>(layout.slots());
            openSlots.removeIf(slot -> layout.climb(slot).stream().anyMatch(point -> !isFree(level, base.add(point))));
            openSlots.sort(Comparator.comparingInt(PileLayout.Slot::order));
        }
        prune();
        recruit(level, spare, builtHeight);
        walk(level, builtHeight);
        for (Body body : bodies) climb(body);
        hold(level, height -> base.add(0, height, 0));
    }

    /** Keeps everybody where they are on a pillar that has started to lean. */
    public void lean(ServerLevel level, DoubleFunction<Vec3> pillarAt) {
        for (Mob mob : List.copyOf(walkers.keySet())) remove(mob);
        prune();
        hold(level, pillarAt);
    }

    /** Lets one mob after another get up and leave, starting at the foot. */
    public void crumble(ServerLevel level, long time, DoubleFunction<Vec3> pillarAt) {
        lean(level, pillarAt);
        if (time % RELEASE_INTERVAL != 0) return;
        bodies.stream().min(Comparator.comparingDouble(body -> body.mob.getY())).ifPresent(body -> remove(body.mob));
    }

    /** Lets go of the mob nearest to a place in the pillar, so that it can fill that place. Null if nobody is close enough. */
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

    /** Which mobs make up the pillar itself; they are only posed here, the bridge moves them. */
    public void posePillar(ServerLevel level, Collection<UUID> mobs, Vec3 towards) {
        pillar.removeIf(id -> {
            if (mobs.contains(id)) return false;
            setRole(level.getEntity(id), id, Role.NONE);
            return true;
        });
        for (UUID id : mobs) {
            if (!(level.getEntity(id) instanceof Mob mob)) continue;
            if (pillar.add(id)) setRole(mob, id, Role.PILLAR);
            face(mob, towards, mob.getId() * 73 % 141 - 70);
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
                setRole(mob, mob.getUUID(), Role.MOUND);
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

    private static void climb(Body body) {
        double left = CLIMB_SPEED;
        while (left > 0 && !body.path.isEmpty()) {
            Vec3 step = body.path.peek().subtract(body.place);
            double distance = step.length();
            if (distance <= left) {
                body.place = body.path.poll();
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
            if (isFree(level, at) || !isFree(level, mob.position())) mob.setPos(at);
            else mob.setPos(mob.position());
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

    private static boolean isFree(ServerLevel level, Vec3 feet) {
        return isClearOfBlocks(level, null, new AABB(feet.x - 0.25, feet.y + 0.2, feet.z - 0.25, feet.x + 0.25, feet.y + 1.8, feet.z + 0.25));
    }

    public static boolean isClearOfBlocks(ServerLevel level, @Nullable Entity entity, AABB box) {
        return !level.getBlockCollisions(entity, box).iterator().hasNext();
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
            setRole(mob, mob.getUUID(), Role.NONE);
            if (openSlots != null) {
                openSlots.add(body.slot);
                openSlots.sort(Comparator.comparingInt(PileLayout.Slot::order));
            }
            return true;
        });
    }

    private static void setRole(Entity mob, UUID id, Role role) {
        if (role == Role.NONE) ROLES.remove(id);
        else ROLES.put(id, role);
        if (mob != null && !mob.isRemoved()) {
            SoundAttractNetwork.INSTANCE.send(PacketDistributor.TRACKING_ENTITY.with(() -> mob), new PilePoseMessage(mob.getId(), role));
        }
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        Role role = ROLES.get(event.getTarget().getUUID());
        if (role != null && event.getEntity() instanceof ServerPlayer player) {
            SoundAttractNetwork.INSTANCE.send(PacketDistributor.PLAYER.with(() -> player), new PilePoseMessage(event.getTarget().getId(), role));
        }
    }
}
