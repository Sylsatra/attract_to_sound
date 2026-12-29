package com.example.soundattract.platform;

import com.example.soundattract.platform.common.NeoForge;
import com.example.soundattract.platform.eventbus.api.IEventBus;
import com.example.soundattract.platform.fml.ModBus;
import java.util.List;

/**
 * The classes marked with {@code @EventBusSubscriber}. Fabric does not look for such classes, so they are listed here;
 * SubscribersTest fails when the list and the marks differ.
 */
public final class Subscribers {
    static final List<String> GAME = List.of(
            "ai.BlockBreakerManager",
            "ai.MobGroupManager",
            "ai.ClueDirector",
            "ai.GroupTargetSharingManager",
            "ai.LivingBridgeRouteData",
            "ai.LivingWallCoordinator",
            "ai.RaidManager",
            "ai.ServerTickTiming",
            "ai.pile.PillarMound",
            "async.AsyncManager",
            "camo.CamoApplyHandler",
            "camo.CamoEvents",
            "event.AIModificationEvents",
            "event.ArrowScentEvents",
            "event.AwarenessServerEvents",
            "event.BridgeCrewEvents",
            "event.FovEvents",
            "event.FromTheFogEquipmentSyncEvents",
            "event.GoalProfileCommands",
            "event.ScentEvents",
            "event.SoundAttractionEvents",
            "event.StealthDetectionEvents",
            "event.WindScentEvents",
            "integration.tacz.TaczIntegrationDiagnostics",
            "integration.immersive_melodies.ImmersiveMelodiesEvents",
            "integration.vanilla.VanillaIntegrationEvents",
            "los.OptimizedLOS",
            "pathfinding.FlowFieldManager",
            "perception.ProfileSoundEvents",
            "quantified.QuantifiedCacheCompat",
            "reload.DataDrivenReloadRegistrar",
            "spatial.SpatialLifecycleEvents",
            "tracking.SoundTracker",
            "util.EnvironmentalCamoColor",
            "worker.WorkSchedulerManager");
    static final List<String> MOD = List.of(
            "event.config.ConfigReloadListener");
    static final List<String> CLIENT_GAME = List.of(
            "camo.CamoRuntimeEvents",
            "camo.CamoValidationEvents",
            "client.AttractionClientEvents",
            "client.FromTheFogVisualCompat",
            "client.MobAlertRenderer",
            "event.client.SoundAttractClientEvents");
    static final List<String> CLIENT_MOD = List.of(
            "camo.CamoClientEvents");

    private Subscribers() {
    }

    public static void register() {
        add(GAME, NeoForge.EVENT_BUS);
        add(MOD, ModBus.INSTANCE);
    }

    public static void registerClient() {
        add(CLIENT_GAME, NeoForge.EVENT_BUS);
        add(CLIENT_MOD, ModBus.INSTANCE);
    }

    private static void add(List<String> names, IEventBus bus) {
        for (String name : names) {
            try {
                bus.register(Class.forName("com.example.soundattract." + name));
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
