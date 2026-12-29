package com.example.soundattract.platform.event.tick;

import com.example.soundattract.platform.eventbus.api.Event;
import net.minecraft.world.level.Level;

/** A world ticks, on either side. */
public class LevelTickEvent {
    private LevelTickEvent() {
    }

    /** At the start of the tick. */
    public static class Pre extends Event {
        private final Level subject;

        public Pre(Level subject) {
            this.subject = subject;
        }

        public Level getLevel() {
            return subject;
        }
    }

    /** At the end of the tick. */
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
