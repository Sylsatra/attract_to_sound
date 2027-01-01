package com.example.soundattract.integration.immersive_melodies;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.platform.common.MinecraftForge;
import com.example.soundattract.platform.fml.ModList;

public class ImmersiveMelodiesIntegration {
    public static void init() {
        if (ModList.get().isLoaded("immersive_melodies")) {
            try {
                Class.forName("immersive_melodies.Items");
            } catch (ClassNotFoundException e) {
                SoundAttractMod.LOGGER.warn("[ImmersiveMelodies] Failed to find Items interface for prodding: {}", e.getMessage());
            }

            MinecraftForge.EVENT_BUS.register(ImmersiveMelodiesEvents.class);
        }
    }
}