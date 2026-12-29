package com.example.soundattract.integration.tacz;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.platform.event.server.ServerStartedEvent;
import com.example.soundattract.platform.eventbus.api.SubscribeEvent;
import com.example.soundattract.platform.fml.common.Mod;

@Mod.EventBusSubscriber(modid = SoundAttractMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class TaczIntegrationDiagnostics {
    private TaczIntegrationDiagnostics() {
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
    }
}
