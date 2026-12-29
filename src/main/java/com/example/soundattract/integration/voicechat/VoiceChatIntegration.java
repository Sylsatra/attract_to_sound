package com.example.soundattract.integration.voicechat;

import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.ClientSoundEvent;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import com.example.soundattract.platform.api.distmarker.Dist;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import com.example.soundattract.platform.fml.DistExecutor;

public class VoiceChatIntegration implements VoicechatPlugin {

    private static final String VOICE_CHAT_PLUGIN_ID = "soundattract_vc_integration";

    @Override
    public String getPluginId() {
        return VOICE_CHAT_PLUGIN_ID;
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
            registration.registerEvent(ClientSoundEvent.class, event -> {
                ClientHandler.handle(event);
            });
        });
    }

    @Environment(EnvType.CLIENT)
    private static class ClientHandler {
        static void handle(ClientSoundEvent event) {
            com.example.soundattract.integration.voicechat.VoiceChatIntegrationClient.handleClientSound(event);
        }
    }
}