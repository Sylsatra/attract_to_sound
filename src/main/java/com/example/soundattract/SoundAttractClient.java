package com.example.soundattract;

import com.example.soundattract.client.AwarenessHud;
import com.example.soundattract.client.AwarenessKeybinds;
import com.example.soundattract.client.particle.WindScentWispParticle;
import com.example.soundattract.platform.FabricClientEvents;
import com.example.soundattract.platform.Subscribers;
import com.example.soundattract.registration.ModParticles;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;

public class SoundAttractClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        FabricClientEvents.register();
        Subscribers.registerClient();
        ParticleFactoryRegistry.getInstance().register(ModParticles.WIND_SCENT_WISP.get(), WindScentWispParticle.Provider::new);
        AwarenessHud.register();
        AwarenessKeybinds.register();
    }
}
