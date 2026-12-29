package com.example.soundattract.platform.event.level;

import com.example.soundattract.platform.eventbus.api.Event;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;

/** A block changed or is about to. */
public class BlockEvent extends Event {
    private final LevelAccessor level;
    private final BlockPos pos;

    protected BlockEvent(LevelAccessor level, BlockPos pos) {
        this.level = level;
        this.pos = pos;
    }

    public LevelAccessor getLevel() {
        return level;
    }

    public BlockPos getPos() {
        return pos;
    }

    /** A player breaks a block. */
    public static class BreakEvent extends BlockEvent {
        public BreakEvent(LevelAccessor level, BlockPos pos) {
            super(level, pos);
        }
    }

    /** A block tells its neighbours that it changed; nearly every change does. */
    public static class NeighborNotifyEvent extends BlockEvent {
        public NeighborNotifyEvent(LevelAccessor level, BlockPos pos) {
            super(level, pos);
        }
    }
}
