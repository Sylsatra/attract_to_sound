package com.example.soundattract.platform.event.tick;

import com.example.soundattract.platform.eventbus.api.Event;
import net.minecraft.server.MinecraftServer;

public class ServerTickEvent {
    private ServerTickEvent() {
    }

    public static class Pre extends Event {
        private final MinecraftServer subject;

        public Pre(MinecraftServer subject) {
            this.subject = subject;
        }

        public MinecraftServer getServer() {
            return subject;
        }
    }

    public static class Post extends Event {
        private final MinecraftServer subject;

        public Post(MinecraftServer subject) {
            this.subject = subject;
        }

        public MinecraftServer getServer() {
            return subject;
        }
    }
}
