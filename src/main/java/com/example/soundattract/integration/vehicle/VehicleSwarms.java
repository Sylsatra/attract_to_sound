package com.example.soundattract.integration.vehicle;

import com.example.soundattract.config.separate.IntegrationConfig;
import com.example.soundattract.integration.aeronautics.CraftGripEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Server thread only. */
public final class VehicleSwarms {
    private static final int LOOK_INTERVAL_TICKS = 5;
    private static final int GONE_TICKS = 12;
    private static final int REST_TICKS = 60;

    private static final List<BiConsumer<ServerLevel, Consumer<VehicleHull>>> FINDERS = new ArrayList<>();
    private static final Map<Object, VehicleSwarm> SWARMS = new HashMap<>();
    private static final Map<Mob, Integer> FELL_OFF = new WeakHashMap<>();

    private VehicleSwarms() {}

    public static void addFinder(BiConsumer<ServerLevel, Consumer<VehicleHull>> finder) {
        FINDERS.add(finder);
    }

    static void tick(MinecraftServer server) {
        if (FINDERS.isEmpty()) return;
        if (!IntegrationConfig.ENABLE_VEHICLE_CLING.get()) {
            releaseAll();
            return;
        }
        int now = server.getTickCount();
        if (now % LOOK_INTERVAL_TICKS == 0) {
            for (ServerLevel level : server.getAllLevels()) {
                for (var finder : FINDERS) {
                    finder.accept(level, hull -> SWARMS.computeIfAbsent(hull.key(), key -> new VehicleSwarm(hull)).lastSeen = now);
                }
            }
        }
        for (Iterator<VehicleSwarm> all = SWARMS.values().iterator(); all.hasNext(); ) {
            VehicleSwarm swarm = all.next();
            if (now - swarm.lastSeen > GONE_TICKS || swarm.hull.isGone()
                    || !swarm.hull.level().isPositionEntityTicking(BlockPos.containing(swarm.hull.bounds().getCenter()))) {
                swarm.release();
                all.remove();
            } else {
                swarm.tick();
            }
        }
    }

    static boolean any() {
        return !SWARMS.isEmpty();
    }

    static VehicleSwarm find(ServerLevel level, Predicate<VehicleSwarm> wanted) {
        for (VehicleSwarm swarm : SWARMS.values()) {
            if (swarm.hull.level() == level && wanted.test(swarm)) return swarm;
        }
        return null;
    }

    static boolean justFellOff(Mob mob) {
        Integer at = FELL_OFF.get(mob);
        return at != null && mob.tickCount - at < REST_TICKS;
    }

    static void fellOff(Mob mob) {
        FELL_OFF.put(mob, mob.tickCount);
    }

    static boolean isShielded(LivingEntity victim, Mob mob) {
        if (SWARMS.isEmpty() || !SwarmMobs.isSwarmType(mob)) return false;
        for (VehicleSwarm swarm : SWARMS.values()) {
            if (swarm.isVehicle() && swarm.hull.level() == victim.level() && swarm.hull.carries(victim) && !swarm.isWithinArmsReach(mob, victim)) return true;
        }
        return false;
    }

    static void onHurt(Mob mob, float damage) {
        if (!(mob.getVehicle() instanceof CraftGripEntity grip) || damage < IntegrationConfig.SWARM_SHAKE_OFF_DAMAGE.get()) return;
        for (VehicleSwarm swarm : SWARMS.values()) {
            if (swarm.holds(grip)) {
                swarm.letGo(grip);
                return;
            }
        }
    }

    public static boolean holds(CraftGripEntity grip) {
        for (VehicleSwarm swarm : SWARMS.values()) {
            if (swarm.holds(grip)) return true;
        }
        return false;
    }

    public static int clingers(Object vehicle) {
        VehicleSwarm swarm = SWARMS.get(vehicle);
        return swarm == null ? 0 : swarm.clingers();
    }

    public static int chasers(Object vehicle) {
        VehicleSwarm swarm = SWARMS.get(vehicle);
        return swarm == null ? 0 : swarm.chase.size();
    }

    static void releaseAll() {
        SWARMS.values().forEach(VehicleSwarm::release);
        SWARMS.clear();
    }

    static void clear() {
        releaseAll();
        FELL_OFF.clear();
        ChaseVehicleGoal.clear();
        ThrowMobGoal.clear();
    }
}
