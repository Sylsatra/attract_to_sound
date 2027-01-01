package com.example.soundattract;

import com.example.soundattract.client.AwarenessHud;
import com.example.soundattract.client.AwarenessKeybinds;
import com.example.soundattract.client.particle.WindScentWispParticle;
import com.example.soundattract.network.SoundAttractNetwork;
import com.example.soundattract.platform.FabricClientEvents;
import com.example.soundattract.platform.Subscribers;
import com.example.soundattract.platform.network.ClientChannel;
import com.example.soundattract.registration.ModEntities;
import com.example.soundattract.registration.ModParticles;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.renderer.entity.NoopRenderer;

public class SoundAttractClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        FabricClientEvents.register();
        Subscribers.registerClient();
        ClientChannel.listen(SoundAttractNetwork.INSTANCE);
        ParticleFactoryRegistry.getInstance().register(ModParticles.WIND_SCENT_WISP.get(), WindScentWispParticle.Provider::new);
        EntityRendererRegistry.register(ModEntities.CRAFT_GRIP.get(), NoopRenderer::new);
        AwarenessHud.register();
        com.example.soundattract.platform.common.MinecraftForge.EVENT_BUS.register(com.example.soundattract.client.acting.FistThumps.class);
        AwarenessKeybinds.register();
    }
}
