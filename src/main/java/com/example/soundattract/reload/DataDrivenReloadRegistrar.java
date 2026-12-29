package com.example.soundattract.reload;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.platform.event.AddReloadListenerEvent;
import com.example.soundattract.platform.eventbus.api.SubscribeEvent;
import com.example.soundattract.platform.fml.common.EventBusSubscriber;
import com.example.soundattract.platform.server.ServerLifecycleHooks;

@EventBusSubscriber(modid = SoundAttractMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public class DataDrivenReloadRegistrar {

    @SubscribeEvent
    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new SoundDefinitionsReloadListener());
        event.addListener(new ArmorColorsReloadListener());
        event.addListener(new MobProfilesReloadListener(event.getRegistryAccess()));
        event.addListener(new PlayerProfilesReloadListener(event.getRegistryAccess()));
        event.addListener(new TaczGunsReloadListener());
        event.addListener(new PointBlankGunsReloadListener());
        event.addListener(new com.example.soundattract.perception.PerceptionProfiles());
        event.addListener(new com.example.soundattract.perception.SoundResponses());
    }
}
