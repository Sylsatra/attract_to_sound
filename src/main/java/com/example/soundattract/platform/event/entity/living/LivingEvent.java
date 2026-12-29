package com.example.soundattract.platform.event.entity.living;

import com.example.soundattract.platform.eventbus.api.Event;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

public class LivingEvent extends Event {
    private final LivingEntity entity;

    protected LivingEvent(LivingEntity entity) {
        this.entity = entity;
    }

    public LivingEntity getEntity() {
        return entity;
    }

    /** How well something is seen by whoever looks for it, from 0 to 1. */
    public static class LivingVisibilityEvent extends LivingEvent {
        private final Entity looker;
        private double visibility;

        public LivingVisibilityEvent(LivingEntity entity, @Nullable Entity looker, double visibility) {
            super(entity);
            this.looker = looker;
            this.visibility = visibility;
        }

        @Nullable
        public Entity getLookingEntity() {
            return looker;
        }

        public double getVisibilityModifier() {
            return visibility;
        }

        public void modifyVisibility(double factor) {
            visibility *= factor;
        }
    }
}
