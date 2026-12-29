package com.example.soundattract.platform.event.tick;

import com.example.soundattract.platform.eventbus.api.Event;
import net.minecraft.world.entity.player.Player;

/** A player ticks, on either side. */
public class PlayerTickEvent {
    private PlayerTickEvent() {
    }

    /** At the start of the tick. */
    public static class Pre extends Event {
        private final Player subject;

        public Pre(Player subject) {
            this.subject = subject;
        }

        public Player getEntity() {
            return subject;
        }
    }

    /** At the end of the tick. */
    public static class Post extends Event {
        private final Player subject;

        public Post(Player subject) {
            this.subject = subject;
        }

        public Player getEntity() {
            return subject;
        }
    }
}
