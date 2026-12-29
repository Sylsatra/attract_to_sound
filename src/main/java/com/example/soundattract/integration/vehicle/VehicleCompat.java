package com.example.soundattract.integration.vehicle;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.config.separate.IntegrationConfig;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import com.example.soundattract.platform.eventbus.api.SubscribeEvent;
import com.example.soundattract.platform.fml.ModList;
import com.example.soundattract.platform.common.MinecraftForge;
import com.example.soundattract.platform.event.entity.EntityJoinLevelEvent;
import com.example.soundattract.platform.event.entity.living.LivingDamageEvent;
import com.example.soundattract.platform.event.server.ServerStoppingEvent;
import com.example.soundattract.platform.event.TickEvent;

/** Entry point for mobs that cling to vehicles. Safe to call without Create or Sable, which must never be imported here. */
public final class VehicleCompat {
    private static volatile boolean create;
    private static boolean listening;

    private VehicleCompat() {}

    public static void init() {
        if (!ModList.get().isLoaded("create")) return;
        try {
            CreateVehicles.register();
            create = true;
            listen();
            SoundAttractMod.LOGGER.info("Create detected. Mobs can cling to trains and minecart contraptions.");
        } catch (LinkageError e) {
            disableCreate(e);
        }
    }

    /** Called by every mod support that adds vehicles. */
    public static void listen() {
        if (listening) return;
        listening = true;
        MinecraftForge.EVENT_BUS.register(VehicleCompat.class);
    }

    /** Where a place on a contraption is in the world now, on either side; null when it cannot be told. */
    public static Vec3 toWorld(Entity vehicle, Vec3 local) {
        if (!create) return null;
        try {
            return CreateVehicles.toWorld(vehicle, local);
        } catch (LinkageError e) {
            disableCreate(e);
            return null;
        }
    }

    public static float toWorldYaw(Entity vehicle, float localYaw) {
        if (!create) return localYaw;
        try {
            return CreateVehicles.toWorldYaw(vehicle, localYaw);
        } catch (LinkageError e) {
            disableCreate(e);
            return localYaw;
        }
    }

    private static void disableCreate(LinkageError cause) {
        create = false;
        SoundAttractMod.LOGGER.error("This Create version is not compatible. Mobs will not cling to trains and contraptions.", cause);
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !IntegrationConfig.SPEC.isLoaded()) return;
        try {
            VehicleSwarms.tick(event.getServer());
        } catch (LinkageError e) {
            disableCreate(e);
        }
    }

    @SubscribeEvent
    public static void onDamaged(LivingDamageEvent event) {
        if (event.getEntity() instanceof Mob mob && CraftGripEntity.isClinging(mob)) VehicleSwarms.onHurt(mob, event.getAmount());
    }

    /** The goal costs next to nothing while there is no vehicle. */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof Mob mob)) return;
        if (!IntegrationConfig.SPEC.isLoaded() || !SwarmMobs.isSwarmType(mob)) return;
        if (mob.goalSelector.getAvailableGoals().stream().noneMatch(goal -> goal.getGoal() instanceof ChaseVehicleGoal)) {
            mob.goalSelector.addGoal(1, new ChaseVehicleGoal(mob));
        }
    }

    /** Before the world is saved: a mob riding an unsaved grip would otherwise be lost. */
    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        VehicleSwarms.clear();
    }
}
