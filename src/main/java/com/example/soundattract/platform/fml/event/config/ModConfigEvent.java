package com.example.soundattract.platform.fml.event.config;

import com.example.soundattract.platform.eventbus.api.Event;
import net.minecraftforge.fml.config.ModConfig;

/** A settings file of this mod was read. */
public class ModConfigEvent {
    public static class Loading extends Event {
        private final ModConfig config;

        public Loading(ModConfig config) {
            this.config = config;
        }

        public ModConfig getConfig() {
            return config;
        }
    }

    public static class Reloading extends Event {
        private final ModConfig config;

        public Reloading(ModConfig config) {
            this.config = config;
        }

        public ModConfig getConfig() {
            return config;
        }
    }
}
