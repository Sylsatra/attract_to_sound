package com.example.soundattract.testing;

import com.example.soundattract.ai.FollowScentGoal;
import com.example.soundattract.ai.MobGroupManager;
import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.event.ArrowInvestigationEvents;
import com.example.soundattract.event.ScentEvents;
import com.example.soundattract.pathfinding.FlowFieldManager;
import com.example.soundattract.platform.event.TickEvent;
import com.example.soundattract.platform.event.entity.EntityLeaveLevelEvent;
import com.example.soundattract.platform.event.entity.ProjectileImpactEvent;
import com.example.soundattract.platform.event.entity.player.PlayerEvent;
import com.example.soundattract.platform.event.level.LevelEvent;
import com.example.soundattract.platform.event.server.ServerStoppedEvent;
import com.example.soundattract.raid.RaidReinforcementManager;
import com.example.soundattract.scents.ScentManager;
import com.example.soundattract.scents.ScentNode;
import com.example.soundattract.tracking.SoundTracker;
import com.github.benmanes.caffeine.cache.Cache;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** What tests need to see of the mod's private state, so that the mod itself carries no methods made for tests. */
public final class Internals {
    private Internals() {
    }

    /** What mobs see of a player is worked out once per tick; tests change the player several times within one. */
    public static void forgetStealth() {
        Map<UUID, ?> seen = field(com.example.soundattract.event.StealthDetectionEvents.class, null, "PLAYER_STEALTH_CACHE");
        seen.clear();
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(Class<?> owner, Object instance, String name) {
        try {
            Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return (T) field.get(instance);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T call(Class<?> owner, Object instance, String name, Class<?>[] types, Object... arguments) {
        try {
            Method method = owner.getDeclaredMethod(name, types);
            method.setAccessible(true);
            return (T) method.invoke(instance, arguments);
        } catch (InvocationTargetException e) {
            throw new AssertionError(e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    public static List<SoundTracker.SoundRecord> sounds() {
        return List.copyOf(Internals.<Collection<SoundTracker.SoundRecord>>field(SoundTracker.class, null, "RECENT_SOUNDS"));
    }

    public static int soundCount() {
        return sounds().size();
    }

    /** A goal that smells the scents of this manager instead of those of the level. */
    public static FollowScentGoal followScent(PathfinderMob mob, ScentManager scents) {
        FollowScentGoal goal = new FollowScentGoal(mob);
        try {
            Field field = FollowScentGoal.class.getDeclaredField("scentManager");
            field.setAccessible(true);
            field.set(goal, scents);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
        return goal;
    }

    public static boolean acquireScent(FollowScentGoal goal) {
        return Internals.<Boolean>call(FollowScentGoal.class, goal, "findScentTrail", new Class<?>[0]);
    }

    public static boolean scanPending(Mob mob, Vec3 target) {
        Mob leader = MobGroupManager.getLeader(mob);
        String key = call(FlowFieldManager.class, null, "getKey", new Class<?>[]{Mob.class, int.class, Vec3.class},
                mob, leader != null ? leader.getId() : mob.getId(), target);
        return Internals.<Map<String, ?>>field(FlowFieldManager.class, null, "PENDING_SCANS").containsKey(key);
    }

    public static int pendingScans() {
        return Internals.<Map<String, ?>>field(FlowFieldManager.class, null, "PENDING_SCANS").size();
    }

    public static int maxPendingScans() {
        return Internals.<Integer>field(FlowFieldManager.class, null, "MAX_PENDING_SCANS");
    }

    public static long groupGeneration() {
        return Internals.<AtomicLong>field(MobGroupManager.class, null, "serverGeneration").get();
    }

    public static ArrowInvestigationEvents.ArrowState arrow(ServerLevel level, int entityId) {
        return ArrowInvestigationEvents.ARROWS.get(new ArrowInvestigationEvents.ArrowKey(level.dimension().location(), entityId));
    }

    public static TickEvent.ServerTickEvent serverTick(ServerLevel level) {
        return new TickEvent.ServerTickEvent(TickEvent.Phase.END, level.getServer());
    }

    public static LevelEvent.Unload unload(ServerLevel level) {
        return new LevelEvent.Unload(level);
    }

    public static ServerStoppedEvent stopped(ServerLevel level) {
        return new ServerStoppedEvent(level.getServer());
    }

    /** Removes everything this owner has left behind. */
    public static void forgetScents(ScentManager scents, UUID owner) {
        if (scents == null) return;
        scents.replaceWindNodes(owner, List.of());
        for (String map : List.of("scentMap", "transientScentMap")) {
            Internals.<Map<?, Collection<ScentNode>>>field(ScentManager.class, scents, map).values()
                    .forEach(nodes -> nodes.removeIf(node -> owner.equals(node.getOwnerUUID())));
        }
        Internals.<Cache<?, ?>>field(ScentManager.class, scents, "areaQueryCache").invalidateAll();
    }

    /** One tick of a walking player that leaves a scent every so many blocks. */
    public static void walk(ServerPlayer player, double interval) {
        var common = SoundAttractConfig.COMMON;
        boolean enabled = common.enableScentSystem.get();
        double before = common.scentCreationIntervalBlocks.get();
        try {
            common.enableScentSystem.set(true);
            common.scentCreationIntervalBlocks.set(interval);
            ScentEvents.onPlayerTick(playerTick(player));
        } finally {
            common.enableScentSystem.set(enabled);
            common.scentCreationIntervalBlocks.set(before);
        }
    }

    public static TickEvent.PlayerTickEvent playerTick(ServerPlayer player) {
        return new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player);
    }

    public static TickEvent.LevelTickEvent levelTick(ServerLevel level) {
        return new TickEvent.LevelTickEvent(TickEvent.Phase.END, level);
    }

    public static PlayerEvent.PlayerLoggedOutEvent loggedOut(ServerPlayer player) {
        return new PlayerEvent.PlayerLoggedOutEvent(player);
    }

    private static Cache<UUID, Long> arrowCooldowns() {
        return field(ArrowInvestigationEvents.class, null, "COOLDOWNS");
    }

    public static void clearArrowCooldown(UUID mob) {
        arrowCooldowns().invalidate(mob);
    }

    public static Long arrowCooldownEnd(UUID mob) {
        return arrowCooldowns().getIfPresent(mob);
    }

    /** Runs with mobs investigating exactly where the arrow came from, whatever they are doing. */
    private static void investigate(Runnable action) {
        var common = SoundAttractConfig.COMMON;
        boolean enabled = common.enableArrowInvestigation.get(), respect = common.arrowInvestigationRespectCurrentTarget.get();
        int offset = common.arrowInvestigationOffset.get();
        try {
            common.enableArrowInvestigation.set(true);
            common.arrowInvestigationRespectCurrentTarget.set(false);
            common.arrowInvestigationOffset.set(0);
            action.run();
        } finally {
            common.enableArrowInvestigation.set(enabled);
            common.arrowInvestigationRespectCurrentTarget.set(respect);
            common.arrowInvestigationOffset.set(offset);
        }
    }

    public static void arrowImpact(Projectile projectile, HitResult hit) {
        investigate(() -> new ArrowInvestigationEvents().onProjectileImpact(new ProjectileImpactEvent(projectile, hit)));
    }

    public static void arrowTick(ServerLevel level, double radius) {
        double before = SoundAttractConfig.COMMON.arrowNearMissRadius.get();
        try {
            SoundAttractConfig.COMMON.arrowNearMissRadius.set(radius);
            investigate(() -> new ArrowInvestigationEvents().onServerTick(levelTick(level)));
        } finally {
            SoundAttractConfig.COMMON.arrowNearMissRadius.set(before);
        }
    }

    public static void arrowGone(Projectile projectile) {
        new ArrowInvestigationEvents().onEntityLeave(new EntityLeaveLevelEvent(projectile, projectile.level()));
    }

    public static void setArrowPrevious(ServerLevel level, int entityId, Vec3 position) {
        var state = arrow(level, entityId);
        if (state == null) return;
        try {
            Field field = state.getClass().getDeclaredField("prevPos");
            field.setAccessible(true);
            field.set(state, position);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    public static Vec3 arrowPrevious(ArrowInvestigationEvents.ArrowState state) {
        return field(state.getClass(), state, "prevPos");
    }

    /** Where the last arrow sent the mobs. */
    public static BlockPos investigated() {
        BlockPos last = null;
        for (SoundTracker.SoundRecord record : sounds()) {
            if (record instanceof SoundTracker.VirtualSoundRecord sound && "arrow_investigation".equals(sound.animationClass)) last = record.pos;
        }
        return last;
    }

    private static final Map<Mob, List<Mob>> REINFORCEMENTS = new WeakHashMap<>();

    /** The mod copies a random mob near the leader; this asks until that was one of the wanted type, or it is clear that none comes. */
    public static void reinforce(ServerLevel level, Mob leader, BlockPos target, EntityType<?> type) {
        Cache<Mob, Object> states = field(RaidReinforcementManager.class, null, "STATES");
        var caps = SoundAttractConfig.COMMON.raidReinforcementCaps;
        List<? extends String> before = caps.get();
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
        AABB area = leader.getBoundingBox().inflate(40);
        Set<Mob> known = new HashSet<>(level.getEntitiesOfClass(Mob.class, area));
        try {
            caps.set(before.stream().filter(entry -> entry.startsWith(id + ",")).toList());
            put(RaidReinforcementManager.class, null, "cachedCaps", null);
            for (int attempt = 0; attempt < 200; attempt++) {
                Object state = states.getIfPresent(leader);
                if (state != null) put(state.getClass(), state, "lastSpawnTick", level.getGameTime() - 10000L);
                RaidReinforcementManager.trySpawnReinforcement(level, leader, target);
                for (Mob mob : level.getEntitiesOfClass(Mob.class, area)) {
                    if (known.contains(mob)) continue;
                    REINFORCEMENTS.computeIfAbsent(leader, ignored -> new ArrayList<>()).add(mob);
                    return;
                }
            }
        } finally {
            caps.set(before);
            put(RaidReinforcementManager.class, null, "cachedCaps", null);
        }
    }

    public static List<Mob> reinforcements(Mob leader) {
        Cache<Mob, Object> states = field(RaidReinforcementManager.class, null, "STATES");
        return states.getIfPresent(leader) == null ? List.of() : List.copyOf(REINFORCEMENTS.getOrDefault(leader, List.of()));
    }

    private static void put(Class<?> owner, Object instance, String name, Object value) {
        try {
            Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            field.set(instance, value);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }
}
