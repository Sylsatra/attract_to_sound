package com.example.soundattract.event;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.ai.LivingWallCoordinator;
import net.minecraft.world.entity.Mob;
import com.example.soundattract.platform.eventbus.api.SubscribeEvent;
import com.example.soundattract.platform.fml.common.EventBusSubscriber;
import com.example.soundattract.platform.event.entity.EntityMountEvent;
import com.example.soundattract.platform.event.entity.living.LivingIncomingDamageEvent;

/** Keeps mobs that a living bridge is using from getting in each other's way. */
@EventBusSubscriber(modid = SoundAttractMod.MOD_ID)
public final class BridgeCrewEvents {
    private BridgeCrewEvents() {
    }

    /**
     * Mobs that pick each other up to throw them (this mod's own goal, and Enhanced AI's) must leave these alone:
     * a carried mob is put back on its carrier every tick and can never reach its place.
     */
    @SubscribeEvent
    public static void onMount(EntityMountEvent event) {
        if (event.isMounting() && !event.getLevel().isClientSide()
                && event.getEntityMounting() instanceof Mob rider && event.getEntityBeingMounted() instanceof Mob carrier
                && (LivingWallCoordinator.isControlled(rider) || LivingWallCoordinator.isControlled(carrier))) {
            event.setCanceled(true);
        }
    }

    /** Standing in each other they hit one another by accident, and one hit back would end in a fight to the death. */
    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof Mob victim && event.getSource().getEntity() instanceof Mob attacker
                && victim != attacker && LivingWallCoordinator.isControlled(victim) && LivingWallCoordinator.isControlled(attacker)) {
            event.setCanceled(true);
        }
    }
}
