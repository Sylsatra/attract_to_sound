package com.example.soundattract.camo;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.event.StealthDetectionEvents;
import com.example.soundattract.platform.event.entity.player.PlayerEvent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.LivingEntity;
import com.example.soundattract.platform.event.TickEvent;
import com.example.soundattract.platform.event.entity.living.LivingDamageEvent;
import com.example.soundattract.platform.eventbus.api.SubscribeEvent;
import com.example.soundattract.platform.fml.common.Mod;

@Mod.EventBusSubscriber(modid = SoundAttractMod.MOD_ID)
public class CamoEvents {

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide) return;

        Player player = event.player;
        CamouflageCapability.of(player).ifPresent(camo -> {

            StealthDetectionEvents.StealthPerfTier tier = StealthDetectionEvents.getPerfTier(player.level());
            camo.tickDegradation(player, player.level(), tier);
        });
    }

    @SubscribeEvent
    public static void onLivingDamage(LivingDamageEvent event) {
        if (!event.getEntity().level().isClientSide) {
            CamouflageCapability.of(event.getEntity()).ifPresent(camo -> {
                camo.onDamage(event.getEntity(), event.getAmount());
            });
        }
    }

    /** Leaving the End makes a new player object; camouflage is only lost on death. */
    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (event.isWasDeath()) return;
        Player original = event.getOriginal();
        CamouflageCapability.of(original).ifPresent(old ->
                CamouflageCapability.of(event.getEntity()).ifPresent(camo -> camo.setLayers(old.getLayers())));
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!event.getEntity().level().isClientSide) {
            CamouflageCapability.of(event.getEntity()).ifPresent(camo -> {
                camo.sync(event.getEntity());
            });
        }
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (!event.getEntity().level().isClientSide) {
            CamouflageCapability.of(event.getTarget()).ifPresent(camo -> {
                camo.sync(event.getTarget() instanceof LivingEntity le ? le : null);
            });
        }
    }
}