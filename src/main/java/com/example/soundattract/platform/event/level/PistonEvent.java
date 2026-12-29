package com.example.soundattract.platform.event.level;

import com.example.soundattract.platform.eventbus.api.Event;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;

/** A piston starts to move blocks. */
public abstract class PistonEvent extends Event {
    private final LevelAccessor level;
    private final BlockPos pos;
    private final BlockPos faceOffsetPos;

    protected PistonEvent(LevelAccessor level, BlockPos pos, BlockPos faceOffsetPos) {
        this.level = level;
        this.pos = pos;
        this.faceOffsetPos = faceOffsetPos;
    }

    public LevelAccessor getLevel() {
        return level;
    }

    public BlockPos getPos() {
        return pos;
    }

    public BlockPos getFaceOffsetPos() {
        return faceOffsetPos;
    }

    public static class Post extends PistonEvent {
        public Post(LevelAccessor level, BlockPos pos, BlockPos faceOffsetPos) {
            super(level, pos, faceOffsetPos);
        }
    }
}
