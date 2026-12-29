package com.example.soundattract.camo;

import com.example.soundattract.component.ModComponents;
import com.example.soundattract.camo.CamouflageCapability;
import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.event.StealthDetectionEvents;
import com.example.soundattract.platform.event.entity.player.PlayerEvent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.LivingEntity;
import com.example.soundattract.platform.event.tick.LevelTickEvent;
import com.example.soundattract.platform.event.tick.PlayerTickEvent;
import com.example.soundattract.platform.event.tick.ServerTickEvent;
import com.example.soundattract.platform.event.entity.living.LivingDamageEvent;
import com.example.soundattract.platform.eventbus.api.SubscribeEvent;
import com.example.soundattract.platform.fml.common.EventBusSubscriber;
@EventBusSubscriber(modid = SoundAttractMod.MOD_ID)
public class CamoEvents {

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity().level().isClientSide) return;

        Player player = event.getEntity();
        CamouflageCapability camo = com.example.soundattract.component.ModComponents.CAMOUFLAGE.get(player);

        StealthDetectionEvents.StealthPerfTier tier = StealthDetectionEvents.getPerfTier(player.level());
        camo.tickDegradation(player, player.level(), tier);
    }

    @SubscribeEvent
    public static void onLivingDamage(LivingDamageEvent.Pre event) {
        if (!event.getEntity().level().isClientSide) {
            CamouflageCapability camo = com.example.soundattract.component.ModComponents.CAMOUFLAGE.get(event.getEntity());
            camo.onDamage(event.getEntity(), event.getNewDamage());
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!event.getEntity().level().isClientSide) {
            CamouflageCapability camo = com.example.soundattract.component.ModComponents.CAMOUFLAGE.get(event.getEntity());
            camo.sync(event.getEntity());
        }
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (!event.getEntity().level().isClientSide) {
            if (event.getTarget() instanceof LivingEntity target) {
                CamouflageCapability camo = com.example.soundattract.component.ModComponents.CAMOUFLAGE.get(target);
                camo.sync(target);
            }
        }
    }
}
