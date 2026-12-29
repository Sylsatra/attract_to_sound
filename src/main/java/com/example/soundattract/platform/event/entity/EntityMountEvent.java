package com.example.soundattract.platform.event.entity;

import com.example.soundattract.platform.eventbus.api.CancelableEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/** An entity is about to get on another one. */
public class EntityMountEvent extends CancelableEvent {
    private final Entity entityMounting;
    private final Entity entityBeingMounted;

    public EntityMountEvent(Entity entityMounting, Entity entityBeingMounted) {
        this.entityMounting = entityMounting;
        this.entityBeingMounted = entityBeingMounted;
    }

    public Entity getEntityMounting() {
        return entityMounting;
    }

    public Entity getEntityBeingMounted() {
        return entityBeingMounted;
    }

    public Level getLevel() {
        return entityMounting.level();
    }

    public boolean isMounting() {
        return true;
    }
}
