package com.example.soundattract.platform.event.tick;

import com.example.soundattract.platform.eventbus.api.Event;
import net.minecraft.world.entity.player.Player;

public class PlayerTickEvent {
    private PlayerTickEvent() {
    }

    public static class Pre extends Event {
        private final Player subject;

        public Pre(Player subject) {
            this.subject = subject;
        }

        public Player getEntity() {
            return subject;
        }
    }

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
