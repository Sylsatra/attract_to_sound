package com.example.soundattract.integration.aeronautics;

import com.example.soundattract.ai.WallMounds;
import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.config.separate.IntegrationConfig;
import com.example.soundattract.integration.vehicle.ThrowMobGoal;
import com.example.soundattract.integration.vehicle.VehicleCompat;
import com.example.soundattract.integration.vehicle.VehicleSwarms;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.mixinterface.entity.entities_stick_sublevels.EntityStickExtension;
import dev.ryanhcode.sable.neoforge.event.ForgeSablePrePhysicsTickEvent;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Requires Sable. Load only through AeronauticsCompat. */
final class SableHooks {
    static final boolean HAS_CREATE = ModList.get().isLoaded("create");

    private static final int HULL_CHECKS = 5;

    private SableHooks() {}

    static void register() {
        WallMounds.leaveOut(SwarmManager::isRecruited);
        NeoForge.EVENT_BUS.register(SableHooks.class);
        VehicleSwarms.addFinder(SableVehicles::find);
        VehicleCompat.listen();
        if (HAS_CREATE) RotorBlades.register();
    }

    static Vec3 toWorld(Level level, Vec3 position) {
        SubLevel craft = Sable.HELPER.getContaining(level, position);
        return craft == null ? position : craft.logicalPose().transformPosition(position);
    }

    static void forgetPlaceOnHull(Entity entity) {
        ((EntityStickExtension) entity).sable$setPlotPosition(null);
    }

    static boolean isInHull(Level level, Vec3 place, AABB body) {
        SubLevel craft = Sable.HELPER.getContaining(level, place);
        if (craft == null) return false;
        for (double x : new double[]{body.minX, (body.minX + body.maxX) / 2, body.maxX}) {
            for (double z : new double[]{body.minZ, (body.minZ + body.maxZ) / 2, body.maxZ}) {
                for (int step = 0; step <= HULL_CHECKS; step++) {
                    Vec3 at = craft.logicalPose().transformPositionInverse(new Vec3(x, Mth.lerp(step / (double) HULL_CHECKS, body.minY, body.maxY), z));
                    BlockPos pos = BlockPos.containing(at);
                    for (AABB box : level.getBlockState(pos).getCollisionShape(level, pos).toAabbs()) {
                        if (box.move(pos).contains(at)) return true;
                    }
                }
            }
        }
        return false;
    }

    static Vec3 raise(Level level, Vec3 position, double lift) {
        SubLevel craft = Sable.HELPER.getContaining(level, position);
        if (craft == null) return position.add(0, lift, 0);
        return craft.logicalPose().transformPositionInverse(craft.logicalPose().transformPosition(position).add(0, lift, 0));
    }

    static float worldYaw(Entity grip) {
        SubLevel craft = Sable.HELPER.getContaining(grip.level(), grip.position());
        if (craft == null) return grip.getYRot();
        Vec3 facing = craft.logicalPose().transformNormal(Vec3.directionFromRotation(0, grip.getYRot()));
        return (float) Math.toDegrees(Math.atan2(-facing.x, facing.z));
    }

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        if (!AeronauticsCompat.isActive() || !SoundAttractConfig.isConfigReady()) return;
        try {
            if (IntegrationConfig.ENABLE_CRAFT_NOISE.get()
                    && event.getServer().getTickCount() % CraftNoiseEmitter.INTERVAL_TICKS == 0) {
                for (ServerLevel level : event.getServer().getAllLevels()) CraftNoiseEmitter.tick(level);
            }
            SwarmManager.tick(event.getServer());
            if (HAS_CREATE) RotorBlades.tick(event.getServer());
        } catch (LinkageError e) {
            AeronauticsCompat.disable(e);
        }
    }

    @SubscribeEvent
    static void onPhysicsTick(ForgeSablePrePhysicsTickEvent event) {
        if (!AeronauticsCompat.isActive()) return;
        try {
            SwarmManager.applyForces(event.getPhysicsSystem(), event.getTimeStep());
        } catch (LinkageError e) {
            AeronauticsCompat.disable(e);
        }
    }

    @SubscribeEvent
    static void onDamaged(LivingDamageEvent.Post event) {
        if (AeronauticsCompat.isActive() && CraftGripEntity.isClinging(event.getEntity()) && event.getEntity() instanceof Mob mob) {
            SwarmManager.onHurt(mob, event.getNewDamage());
        }
    }

    @SubscribeEvent
    static void onServerStopping(ServerStoppingEvent event) {
        SwarmManager.releaseAll();
        CraftWatch.clear();
        WaitAtLandingGoal.clear();
        CraftBreaker.clear();
        ThrowMobGoal.clear();
        ChaseCraftGoal.clear();
    }

    @SubscribeEvent
    static void onJoin(EntityJoinLevelEvent event) {
        if (!AeronauticsCompat.isActive() || event.getLevel().isClientSide || !(event.getEntity() instanceof Mob mob)) return;
        if (!SoundAttractConfig.isConfigReady() || !SwarmManager.isSwarmType(mob)) return;
        if (mob.goalSelector.getAvailableGoals().stream().noneMatch(goal -> goal.getGoal() instanceof BreakCraftGoal)) {
            mob.goalSelector.addGoal(1, new BreakCraftGoal(mob));
            mob.goalSelector.addGoal(0, new ThrowAtCraftGoal(mob));
            mob.goalSelector.addGoal(1, new ChaseCraftGoal(mob));
            mob.goalSelector.addGoal(4, new WaitAtLandingGoal(mob));
        }
    }

    @SubscribeEvent
    static void onRegisterCommands(RegisterCommandsEvent event) {
        SwarmCommands.register(event.getDispatcher());
    }
}
