package com.example.soundattract.platform.event.level;

import com.example.soundattract.platform.eventbus.api.Event;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;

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

    public static class BreakEvent extends BlockEvent {
        public BreakEvent(LevelAccessor level, BlockPos pos) {
            super(level, pos);
        }
    }

    public static class NeighborNotifyEvent extends BlockEvent {
        public NeighborNotifyEvent(LevelAccessor level, BlockPos pos) {
            super(level, pos);
        }
    }
}
