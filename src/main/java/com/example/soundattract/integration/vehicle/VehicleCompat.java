package com.example.soundattract.integration.vehicle;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.integration.aeronautics.CraftGripEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Safe to call without Create or Sable. Must not reference their classes. */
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
        } catch (LinkageError e) {
            disableCreate(e);
        }
    }

    public static void listen() {
        if (listening) return;
        listening = true;
        NeoForge.EVENT_BUS.register(VehicleCompat.class);
    }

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
    static void onServerTick(ServerTickEvent.Post event) {
        if (!SoundAttractConfig.isConfigReady()) return;
        try {
            VehicleSwarms.tick(event.getServer());
        } catch (LinkageError e) {
            disableCreate(e);
        }
    }

    @SubscribeEvent
    static void onAttacked(LivingIncomingDamageEvent event) {
        if (event.getSource().getDirectEntity() instanceof Mob mob && VehicleSwarms.isShielded(event.getEntity(), mob)) event.setCanceled(true);
    }

    @SubscribeEvent
    static void onDamaged(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof Mob mob && CraftGripEntity.isClinging(mob)) VehicleSwarms.onHurt(mob, event.getNewDamage());
    }

    @SubscribeEvent
    static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof Mob mob)) return;
        if (!SoundAttractConfig.isConfigReady() || !SwarmMobs.isSwarmType(mob)) return;
        if (mob.goalSelector.getAvailableGoals().stream().noneMatch(goal -> goal.getGoal() instanceof ChaseVehicleGoal)) {
            mob.goalSelector.addGoal(0, new ThrowAtVehicleGoal(mob));
            mob.goalSelector.addGoal(1, new ChaseVehicleGoal(mob));
        }
    }

    @SubscribeEvent
    static void onServerStopping(ServerStoppingEvent event) {
        VehicleSwarms.clear();
    }
}
