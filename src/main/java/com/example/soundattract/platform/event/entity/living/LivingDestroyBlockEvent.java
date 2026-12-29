package com.example.soundattract.platform.event.entity.living;

import com.example.soundattract.platform.eventbus.api.CancelableEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;

/** A mob is about to destroy a block. */
public class LivingDestroyBlockEvent extends CancelableEvent {
    private final LivingEntity entity;
    private final BlockPos pos;

    public LivingDestroyBlockEvent(LivingEntity entity, BlockPos pos) {
        this.entity = entity;
        this.pos = pos;
    }

    public LivingEntity getEntity() {
        return entity;
    }

    public BlockPos getPos() {
        return pos;
    }
}
