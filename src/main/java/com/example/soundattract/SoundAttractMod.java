package com.example.soundattract;

import com.example.soundattract.ai.ClueDirector;
import com.example.soundattract.ai.GroupTargetSharingManager;
import com.example.soundattract.config.ConfigHelper;
import com.example.soundattract.config.DebugLoggingConfig;
import com.example.soundattract.config.GoalArbitrationConfig;
import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.enchantment.ModEnchantments;
import com.example.soundattract.event.ArrowInvestigationEvents;
import com.example.soundattract.event.FloorCreekEvents;
import com.example.soundattract.event.FovEvents;
import com.example.soundattract.event.ScentEvents;
import com.example.soundattract.event.SoundAttractionEvents;
import com.example.soundattract.event.StealthDetectionEvents;
import com.example.soundattract.integration.immersive_melodies.ImmersiveMelodiesIntegration;
import com.example.soundattract.integration.spoiled.SpoiledScentIntegration;
import com.example.soundattract.integration.toughasnails.ToughAsNailsIntegration;
import com.example.soundattract.integration.vanilla.VanillaIntegrationEvents;
import com.example.soundattract.integration.vehicle.VehicleCompat;
import com.example.soundattract.integration.voicechat.PlasmoVoiceBootstrap;
import com.example.soundattract.loot.ModLootModifiers;
import com.example.soundattract.network.SoundAttractNetwork;
import com.example.soundattract.platform.FabricEvents;
import com.example.soundattract.platform.Subscribers;
import com.example.soundattract.platform.common.MinecraftForge;
import com.example.soundattract.platform.event.server.ServerAboutToStartEvent;
import com.example.soundattract.platform.eventbus.api.SubscribeEvent;
import com.example.soundattract.platform.fml.ModBus;
import com.example.soundattract.platform.fml.ModList;
import com.example.soundattract.platform.fml.event.config.ModConfigEvent;
import com.example.soundattract.quantified.QuantifiedIntegration;
import com.example.soundattract.registration.ModEntities;
import com.example.soundattract.registration.ModParticles;
import com.example.soundattract.registration.ModSounds;
import com.example.soundattract.worker.WorkSchedulerManager;
import com.mojang.logging.LogUtils;
import fuzs.forgeconfigapiport.api.config.v2.ForgeConfigRegistry;
import fuzs.forgeconfigapiport.api.config.v2.ModConfigEvents;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;

public class SoundAttractMod implements ModInitializer {
    public static final String MOD_ID = "soundattract";
    public static final Logger LOGGER = LogUtils.getLogger();
    private static boolean immersiveMelodiesReady;

    @Override
    public void onInitialize() {
        ModEnchantments.register();
        ModEntities.register();
        ModLootModifiers.register();
        ModParticles.register();
        ModSounds.register();

        // The settings files are read here, except the one of the world, which is read when a server starts.
        ConfigHelper.register(ForgeConfigRegistry.INSTANCE);

        FabricEvents.register();
        Subscribers.register();
        MinecraftForge.EVENT_BUS.register(new FovEvents());
        MinecraftForge.EVENT_BUS.register(new StealthDetectionEvents());
        GroupTargetSharingManager.setConfirmedSightListener(sight -> ClueDirector.onConfirmedSight(
                sight.level(), sight.position(), sight.seenTick(), sight.sourceId(), sight.targetId()));
        MinecraftForge.EVENT_BUS.register(new PlasmoVoiceBootstrap());
        MinecraftForge.EVENT_BUS.register(new VanillaIntegrationEvents());
        MinecraftForge.EVENT_BUS.register(new ScentEvents());
        MinecraftForge.EVENT_BUS.register(new FloorCreekEvents());
        MinecraftForge.EVENT_BUS.register(new ArrowInvestigationEvents());
        MinecraftForge.EVENT_BUS.register(this);

        QuantifiedIntegration.bootstrap();
        ModBus.INSTANCE.addListener(ModConfigEvent.Loading.class, event -> refreshSettings());
        ModBus.INSTANCE.addListener(ModConfigEvent.Reloading.class, event -> refreshSettings());
        ModConfigEvents.loading(MOD_ID).register(config -> ModBus.INSTANCE.post(new ModConfigEvent.Loading(config)));
        ModConfigEvents.reloading(MOD_ID).register(config -> ModBus.INSTANCE.post(new ModConfigEvent.Reloading(config)));
        refreshSettings();
        SoundAttractionEvents.invalidateCachedEntityTypes();
        WorkSchedulerManager.refresh();

        SoundAttractNetwork.register();
        registerToughAsNails();
        SpoiledScentIntegration.logStatus();
        registerTacz();
        VehicleCompat.init();
    }

    private static void refreshSettings() {
        SoundAttractConfig.bakeConfig();
        SoundAttractConfig.parseAndCachePlayerActionConfig();
        GoalArbitrationConfig.refreshRules();
    }

    @SubscribeEvent
    public void onServerAboutToStart(ServerAboutToStartEvent event) {
        SoundAttractConfig.migrateCommonToServerIfNeeded();
        // Not earlier, because this loads the items of Immersive Melodies, which it has to register itself.
        if (!immersiveMelodiesReady) {
            immersiveMelodiesReady = true;
            ImmersiveMelodiesIntegration.init();
        }
    }

    private static void registerToughAsNails() {
        if (!ModList.get().isLoaded("toughasnails") || !SoundAttractConfig.COMMON.enableToughAsNailsIntegration.get()) {
            return;
        }
        try {
            ToughAsNailsIntegration.registerIfPresent(MinecraftForge.EVENT_BUS);
        } catch (LinkageError e) {
            LOGGER.error("Failed to register ToughAsNails integration. ToughAsNails support will be disabled.", e);
        }
    }

    private static void registerTacz() {
        if (!ModList.get().isLoaded("tacz") || !SoundAttractConfig.TACZ_ENABLED_CACHE) {
            if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.TACZ)) {
                LOGGER.info("Tacz integration is disabled or mod not found.");
            }
            return;
        }
        try {
            com.example.soundattract.integration.tacz.TaczIntegrationHandler.register();
        } catch (LinkageError e) {
            LOGGER.error("Failed to register Tacz integration events. The Tacz API might be missing or has changed.", e);
        }
    }
}
