package com.example.soundattract.integration.aeronautics;

import com.example.soundattract.ai.pile.PileLayout;
import com.example.soundattract.config.separate.IntegrationConfig;
import com.example.soundattract.integration.vehicle.SwarmMobs;
import com.example.soundattract.integration.vehicle.VehicleSwarms;
import dev.ryanhcode.sable.api.SubLevelHelper;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Server thread only. */
final class SwarmManager {
    private static final int TIMING_WINDOW_TICKS = 100;
    private static final List<CraftSwarm> SWARMS = new ArrayList<>();
    static final int LOOK_INTERVAL_TICKS = 10;
    private static final int REST_AFTER_CRASH_TICKS = 400;
    private static final double MAX_CRAFT_SPEED = 4;
    private static final double HOVER_SPEED = 1;
    static final double MIN_HULL_HEIGHT = 2;
    private static final int CAMP_INTERVAL_TICKS = 100;
    private static final Map<ServerSubLevel, Integer> RESTING = new WeakHashMap<>();
    private static long windowNanos;
    private static int windowTicks;
    private static double averageMicros;

    private SwarmManager() {}

    static CraftSwarm swarmFor(ServerSubLevel craft, Vec3 approachInWorld) {
        for (CraftSwarm swarm : SWARMS) {
            if (swarm.craft() == craft) return swarm;
        }
        if (!IntegrationConfig.ENABLE_CRAFT_SWARM.get() || SWARMS.size() >= IntegrationConfig.SWARM_MAX_CRAFT.get()) {
            return null;
        }
        CraftSwarm swarm = new CraftSwarm(craft, approachInWorld);
        SWARMS.add(swarm);
        return swarm;
    }

    static boolean canThrowAt(ServerSubLevel craft) {
        if (craft.isRemoved() || RESTING.getOrDefault(craft, 0) > craft.getLevel().getServer().getTickCount()) return false;
        for (CraftSwarm swarm : SWARMS) {
            if (swarm.craft() == craft) return swarm.hasRoom();
        }
        return SWARMS.size() < IntegrationConfig.SWARM_MAX_CRAFT.get();
    }

    static boolean isUnderAttack(ServerSubLevel craft) {
        for (CraftSwarm swarm : SWARMS) {
            if (swarm.craft() == craft) return true;
        }
        return false;
    }

    static List<CraftSwarm> swarms() {
        return List.copyOf(SWARMS);
    }

    static double maxHullHeight() {
        int layers = 1;
        while (PileLayout.bodiesFor(layers + 1) <= IntegrationConfig.SWARM_MAX_PILE.get()) layers++;
        return (layers - 1) * PileLayout.LAYER_HEIGHT + PileLayout.LEAP_HEIGHT + HullGripScanner.BELOW_DROP;
    }

    static int layersFor(double hullHeight) {
        return PileLayout.layersFor(hullHeight - HullGripScanner.BELOW_DROP);
    }

    static boolean isFree(Mob mob) {
        return SwarmMobs.isFree(mob);
    }

    static boolean isSwarmType(Mob mob) {
        return SwarmMobs.isSwarmType(mob);
    }

    static boolean isRecruited(Mob mob) {
        for (CraftSwarm swarm : SWARMS) {
            if (swarm.pile() != null && swarm.pile().contains(mob)) return true;
        }
        return false;
    }

    static boolean isNeededInPile(Mob mob) {
        for (CraftSwarm swarm : SWARMS) {
            if (swarm.pile() != null && swarm.pile().contains(mob)) return swarm.pile().strength() <= PileLayout.bodiesFor(swarm.pile().layers());
        }
        return false;
    }

    private static void lookForCraft(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
            if (container == null) continue;
            for (ServerSubLevel craft : container.getAllSubLevels()) {
                if (!craft.isRemoved()) consider(level, craft, server.getTickCount());
            }
        }
    }

    private static boolean isMainPart(ServerSubLevel craft, Collection<SubLevel> parts) {
        if (isUnderAttack(craft)) return true;
        double mass = craft.getMassTracker().getMass();
        for (SubLevel each : parts) {
            ServerSubLevel part = (ServerSubLevel) each;
            if (part == craft || part.isRemoved()) continue;
            double other = part.getMassTracker().getMass();
            if (isUnderAttack(part) || other > mass || other == mass && part.getUniqueId().compareTo(craft.getUniqueId()) > 0) return false;
        }
        return true;
    }

    private static void consider(ServerLevel level, ServerSubLevel craft, int now) {
        var bounds = craft.boundingBox();
        double x = (bounds.minX() + bounds.maxX()) / 2;
        double z = (bounds.minZ() + bounds.maxZ()) / 2;
        Vec3 bottom = new Vec3(x, bounds.minY(), z);
        if (!level.isPositionEntityTicking(net.minecraft.core.BlockPos.containing(bottom))) return;
        var parts = SubLevelHelper.getConnectedChain(craft);
        if (!isMainPart(craft, parts)) return;
        double thrust = 0;
        for (SubLevel part : parts) thrust += CraftNoiseEmitter.totalThrust((ServerSubLevel) part);
        if (thrust <= 0) return;
        int ground = CraftWatch.ground(level, bottom);
        double hullHeight = bounds.minY() - ground;
        boolean resting = RESTING.getOrDefault(craft, 0) > now;
        CraftWatch.look(level, craft, bottom, hullHeight, now, !resting);
        CraftSwarm swarm = null;
        for (CraftSwarm other : SWARMS) {
            if (other.craft() == craft) swarm = other;
        }
        CraftChase.hear(level, craft, bottom, hullHeight, thrust, swarm == null || swarm.pile() == null ? null : swarm.pile().base(), now);
        if (swarm == null && SWARMS.size() >= IntegrationConfig.SWARM_MAX_CRAFT.get()) return;
        if (swarm != null && swarm.clingers() >= IntegrationConfig.SWARM_MAX_CLINGERS.get()) return;
        if (resting) return;
        SwarmPile pile = swarm == null ? null : swarm.pile();
        Vec3 base = new Vec3(x, ground, z);
        int arrival = 0;
        if (pile != null) {
            base = pile.base();
        } else {
            CraftWatch.Meeting meeting = CraftWatch.meet(level, craft, bottom);
            if (meeting != null) {
                base = meeting.base();
                hullHeight = meeting.hullHeight();
                arrival = meeting.ticks();
            } else if (craft.latestLinearVelocity.length() > MAX_CRAFT_SPEED) {
                return;
            }
            double reachable = hullHeight + CraftWatch.hullOffset(craft);
            if (reachable < MIN_HULL_HEIGHT || reachable > maxHullHeight()) return;
        }

        int layers = layersFor(hullHeight + CraftWatch.hullOffset(craft));
        int spareLayers = arrival >= CraftWatch.buildTicks(layers + 1) ? 1 : 0;
        Vec3 middle = base;
        double radius = IntegrationConfig.SWARM_GATHER_RADIUS.get();
        List<Mob> horde = level.getEntitiesOfClass(Mob.class, AABB.ofSize(base, radius * 2, 16, radius * 2),
                mob -> isFree(mob) && !isElsewhere(mob, craft));
        if (pile != null) {
            int wanted = IntegrationConfig.SWARM_MAX_PILE.get() - pile.strength();
            for (Mob mob : horde) {
                if (pile.contains(mob)) continue;
                if (wanted-- <= 0) break;
                pile.addRecruit(mob);
            }
            if (swarm.clingers() == 0) keepUp(swarm, bottom);
            return;
        }
        if (horde.size() < Math.max(IntegrationConfig.SWARM_MIN_HORDE.get(), PileLayout.bodiesFor(layers))) return;
        if (horde.size() >= PileLayout.bodiesFor(layers + spareLayers)) layers += spareLayers;
        if (craft.latestLinearVelocity.length() <= HOVER_SPEED) {
            int close = PileLayout.layersFor(hullHeight + CraftWatch.hullOffset(craft) - HullGripScanner.BELOW_DROP, PileLayout.SHORT_LEAP_HEIGHT);
            int most = Math.min(horde.size() / 2, IntegrationConfig.SWARM_MAX_PILE.get());
            while (layers < close && PileLayout.bodiesFor(layers + 1) <= most) layers++;
        }
        horde.sort(java.util.Comparator.comparingDouble(mob -> mob.distanceToSqr(middle)));
        if (swarm == null) swarm = swarmFor(craft, base);
        if (swarm != null) {
            swarm.startPile(new SwarmPile(level, base, layers,
                    horde.subList(0, Math.min(horde.size(), IntegrationConfig.SWARM_MAX_PILE.get()))), arrival);
        }
    }

    private static void keepUp(CraftSwarm swarm, Vec3 bottom) {
        SwarmPile pile = swarm.pile();
        CraftWatch.Meeting pass = CraftWatch.passing(swarm.craft(), bottom, pile.base());
        if (pass == null) pass = CraftWatch.hovering(swarm.craft(), bottom, pile.base());
        if (pass == null || pass.hullHeight() > maxHullHeight()) return;
        int layers = layersFor(pass.hullHeight());
        while (layers > pile.layers() && (PileLayout.bodiesFor(layers) > pile.strength()
                || pass.ticks() < (layers - pile.layers()) * CraftWatch.TICKS_PER_LAYER)) layers--;
        if (layers > pile.layers()) pile.raise(layers);
    }

    private static boolean isElsewhere(Mob mob, ServerSubLevel craft) {
        for (CraftSwarm other : SWARMS) {
            if (other.craft() != craft && other.pile() != null && other.pile().contains(mob)) return true;
        }
        var target = mob.getTarget();
        return target != null && !craft.boundingBox().toMojang().inflate(3).contains(target.position());
    }

    static void onHurt(Mob mob, float damage) {
        if (damage < IntegrationConfig.SWARM_SHAKE_OFF_DAMAGE.get()
                || !(mob.getVehicle() instanceof CraftGripEntity grip)) return;
        for (CraftSwarm swarm : SWARMS) {
            if (swarm.holds(grip)) {
                swarm.letGo(mob);
                return;
            }
        }
        if (!VehicleSwarms.holds(grip)) grip.discard();
    }

    static void tick(MinecraftServer server) {
        long start = System.nanoTime();
        if (IntegrationConfig.ENABLE_CRAFT_SWARM.get() && server.getTickCount() % LOOK_INTERVAL_TICKS == 0) {
            lookForCraft(server);
            CraftChase.forget(server.getTickCount());
        }
        if (IntegrationConfig.ENABLE_CRAFT_SWARM.get() && server.getTickCount() % CAMP_INTERVAL_TICKS == 0) {
            for (ServerLevel level : server.getAllLevels()) CraftWatch.camp(level);
        }
        if (!SWARMS.isEmpty()) tickSwarms(server);
        windowNanos += System.nanoTime() - start;
        if (++windowTicks >= TIMING_WINDOW_TICKS) {
            averageMicros = windowNanos / 1_000.0 / windowTicks;
            windowNanos = 0;
            windowTicks = 0;
        }
    }

    private static void tickSwarms(MinecraftServer server) {
        if (!IntegrationConfig.ENABLE_CRAFT_SWARM.get()) {
            releaseAll();
            return;
        }
        for (Iterator<CraftSwarm> all = SWARMS.iterator(); all.hasNext(); ) {
            CraftSwarm swarm = all.next();
            if (!swarm.craft().isRemoved() && swarm.isInLoadedArea()) swarm.tick();
            else swarm.release();
            if (!swarm.isFinished()) continue;
            if (swarm.hasCrashed()) RESTING.put(swarm.craft(), server.getTickCount() + REST_AFTER_CRASH_TICKS);
            swarm.release();
            all.remove();
            if (swarm.hasCrashed()) CrashBlast.explode(swarm.craft(), swarm.crashSite());
        }
    }

    static void applyForces(SubLevelPhysicsSystem physics, double seconds) {
        if (SWARMS.isEmpty()) return;
        long start = System.nanoTime();
        for (CraftSwarm swarm : SWARMS) {
            if (swarm.craft().getLevel() == physics.getLevel() && !swarm.craft().isRemoved()) {
                swarm.applyForces(physics.getPhysicsHandle(swarm.craft()), seconds);
            }
        }
        windowNanos += System.nanoTime() - start;
    }

    static void releaseAll() {
        SWARMS.forEach(CraftSwarm::release);
        SWARMS.clear();
        CraftChase.clear();
    }

    static double averageMicros() {
        return averageMicros;
    }
}
