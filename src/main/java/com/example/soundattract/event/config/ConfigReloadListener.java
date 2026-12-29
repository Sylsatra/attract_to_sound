package com.example.soundattract.event.config;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.event.SoundAttractionEvents;
import com.example.soundattract.worker.WorkSchedulerManager;
import com.example.soundattract.platform.eventbus.api.SubscribeEvent;
import com.example.soundattract.platform.fml.common.EventBusSubscriber;
import com.example.soundattract.platform.fml.event.config.ModConfigEvent;

@EventBusSubscriber(modid = SoundAttractMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public class ConfigReloadListener {
    @SubscribeEvent
    public static void onConfigLoad(ModConfigEvent.Loading event) {
    }
    @SubscribeEvent
    public static void onConfigReload(ModConfigEvent.Reloading event) {
        if (event.getConfig().getModId().equals(SoundAttractMod.MOD_ID) && SoundAttractConfig.isConfigReady()) {
            SoundAttractConfig.bakeConfig();
            SoundAttractionEvents.invalidateCachedEntityTypes();
            WorkSchedulerManager.refresh();
        }
    }
}
