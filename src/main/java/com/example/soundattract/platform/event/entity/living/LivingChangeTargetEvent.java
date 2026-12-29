package com.example.soundattract.platform.event.entity.living;

import com.example.soundattract.platform.eventbus.api.CancelableEvent;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

/** A mob is about to attack someone else, or nobody. */
public class LivingChangeTargetEvent extends CancelableEvent {
    public enum LivingTargetType {
        /** Through {@code Mob#setTarget}. */
        MOB_TARGET,
        /** Through the attack memory of a mob with a brain. */
        BEHAVIOR_TARGET
    }

    private final LivingEntity entity;
    private final LivingEntity target;
    private final LivingTargetType type;

    public LivingChangeTargetEvent(LivingEntity entity, @Nullable LivingEntity target, LivingTargetType type) {
        this.entity = entity;
        this.target = target;
        this.type = type;
    }

    public LivingEntity getEntity() {
        return entity;
    }

    @Nullable
    public LivingEntity getNewAboutToBeSetTarget() {
        return target;
    }

    @Nullable
    public LivingEntity getOriginalAboutToBeSetTarget() {
        return target;
    }

    public LivingTargetType getTargetType() {
        return type;
    }
}
