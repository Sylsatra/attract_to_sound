package com.example.soundattract.platform.event.entity;

import com.example.soundattract.platform.eventbus.api.Event;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/** An entity was removed from a world or unloaded. */
public class EntityLeaveLevelEvent extends Event {
    private final Entity entity;
    private final Level level;

    public EntityLeaveLevelEvent(Entity entity, Level level) {
        this.entity = entity;
        this.level = level;
    }

    public Entity getEntity() {
        return entity;
    }

    public Level getLevel() {
        return level;
    }
}
