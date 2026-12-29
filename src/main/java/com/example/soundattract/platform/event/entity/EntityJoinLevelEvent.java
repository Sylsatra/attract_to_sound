package com.example.soundattract.platform.event.entity;

import com.example.soundattract.platform.eventbus.api.CancelableEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/** An entity is about to be added to a world; cancelling keeps it out. */
public class EntityJoinLevelEvent extends CancelableEvent {
    private final Entity entity;
    private final Level level;
    private final boolean loadedFromDisk;

    public EntityJoinLevelEvent(Entity entity, Level level, boolean loadedFromDisk) {
        this.entity = entity;
        this.level = level;
        this.loadedFromDisk = loadedFromDisk;
    }

    public Entity getEntity() {
        return entity;
    }

    public Level getLevel() {
        return level;
    }

    public boolean loadedFromDisk() {
        return loadedFromDisk;
    }
}
