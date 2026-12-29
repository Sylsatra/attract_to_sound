package com.example.soundattract.platform.event.entity.living;

import com.example.soundattract.platform.eventbus.api.Event;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

public class LivingDamageEvent {
    /** The damage after armour and enchantments, before absorption. */
    public static class Pre extends Event {
        private final LivingEntity entity;
        private final DamageSource source;
        private float amount;

        public Pre(LivingEntity entity, DamageSource source, float amount) {
            this.entity = entity;
            this.source = source;
            this.amount = amount;
        }

        public LivingEntity getEntity() {
            return entity;
        }

        public DamageSource getSource() {
            return source;
        }

        public float getNewDamage() {
            return amount;
        }

        public void setNewDamage(float amount) {
            this.amount = amount;
        }
    }
}
