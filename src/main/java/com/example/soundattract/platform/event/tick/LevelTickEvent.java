package com.example.soundattract.platform.event.tick;

import com.example.soundattract.platform.eventbus.api.Event;
import net.minecraft.world.level.Level;

public class LevelTickEvent {
    private LevelTickEvent() {
    }

    public static class Pre extends Event {
        private final Level subject;

        public Pre(Level subject) {
            this.subject = subject;
        }

        public Level getLevel() {
            return subject;
        }
    }

    public static class Post extends Event {
        private final Level subject;

        public Post(Level subject) {
            this.subject = subject;
        }

        public Level getLevel() {
            return subject;
        }
    }
}
