package com.example.soundattract.platform.event.tick;

import com.example.soundattract.platform.eventbus.api.Event;
import net.minecraft.server.MinecraftServer;

/** The server ticks. */
public class ServerTickEvent {
    private ServerTickEvent() {
    }

    /** At the start of the tick. */
    public static class Pre extends Event {
        private final MinecraftServer subject;

        public Pre(MinecraftServer subject) {
            this.subject = subject;
        }

        public MinecraftServer getServer() {
            return subject;
        }
    }

    /** At the end of the tick. */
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
