package com.example.soundattract.platform.event.entity.living;

import com.example.soundattract.platform.eventbus.api.CancelableEvent;
import net.minecraft.world.entity.LivingEntity;

/** Something is about to be knocked back. */
public class LivingKnockBackEvent extends CancelableEvent {
    private final LivingEntity entity;
    private float strength;
    private double ratioX;
    private double ratioZ;

    public LivingKnockBackEvent(LivingEntity entity, float strength, double ratioX, double ratioZ) {
        this.entity = entity;
        this.strength = strength;
        this.ratioX = ratioX;
        this.ratioZ = ratioZ;
    }

    public LivingEntity getEntity() {
        return entity;
    }

    public float getStrength() {
        return strength;
    }

    public void setStrength(float strength) {
        this.strength = strength;
    }

    public double getRatioX() {
        return ratioX;
    }

    public void setRatioX(double ratioX) {
        this.ratioX = ratioX;
    }

    public double getRatioZ() {
        return ratioZ;
    }

    public void setRatioZ(double ratioZ) {
        this.ratioZ = ratioZ;
    }
}
