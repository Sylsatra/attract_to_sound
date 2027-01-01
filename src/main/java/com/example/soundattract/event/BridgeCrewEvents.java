package com.example.soundattract.event;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.ai.LivingWallCoordinator;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;

@Mod.EventBusSubscriber(modid = SoundAttractMod.MOD_ID)
public final class BridgeCrewEvents {
    private BridgeCrewEvents() {
    }

    @SubscribeEvent
    public static void onMount(EntityMountEvent event) {
        if (event.isMounting() && !event.getLevel().isClientSide()
                && event.getEntityMounting() instanceof Mob rider && event.getEntityBeingMounted() instanceof Mob carrier
                && (LivingWallCoordinator.isControlled(rider) || LivingWallCoordinator.isControlled(carrier))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onDamage(LivingAttackEvent event) {
        if (event.getEntity() instanceof Mob victim && event.getSource().getEntity() instanceof Mob attacker
                && victim != attacker && LivingWallCoordinator.isControlled(victim) && LivingWallCoordinator.isControlled(attacker)) {
            event.setCanceled(true);
        }
    }
}
