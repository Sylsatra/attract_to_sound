package com.example.soundattract.event;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.ai.LivingWallCoordinator;
import net.minecraft.world.entity.Mob;
import com.example.soundattract.platform.eventbus.api.SubscribeEvent;
import com.example.soundattract.platform.fml.common.EventBusSubscriber;
import com.example.soundattract.platform.event.entity.EntityMountEvent;
import com.example.soundattract.platform.event.entity.living.LivingIncomingDamageEvent;

@EventBusSubscriber(modid = SoundAttractMod.MOD_ID)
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
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof Mob victim && event.getSource().getEntity() instanceof Mob attacker
                && victim != attacker && LivingWallCoordinator.isControlled(victim) && LivingWallCoordinator.isControlled(attacker)) {
            event.setCanceled(true);
        }
    }
}
