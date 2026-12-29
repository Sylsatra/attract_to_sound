package com.example.soundattract.platform.client.event;

import com.example.soundattract.platform.eventbus.api.Event;
import net.minecraft.world.entity.LivingEntity;

/** Something alive is drawn. */
public class RenderLivingEvent {
    public static class Pre<T, M> extends Event {
        private final LivingEntity entity;

        public Pre(LivingEntity entity) {
            this.entity = entity;
        }

        public LivingEntity getEntity() {
            return entity;
        }
    }

    public static class Post<T, M> extends Event {
        private final LivingEntity entity;

        public Post(LivingEntity entity) {
            this.entity = entity;
        }

        public LivingEntity getEntity() {
            return entity;
        }
    }
}
