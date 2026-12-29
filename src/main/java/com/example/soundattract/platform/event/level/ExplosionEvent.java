package com.example.soundattract.platform.event.level;

import com.example.soundattract.platform.eventbus.api.Event;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/** An explosion. */
public class ExplosionEvent {
    /** The blocks it will destroy are known. */
    public static class Detonate extends Event {
        private final Level level;
        private final List<BlockPos> affectedBlocks;

        public Detonate(Level level, List<BlockPos> affectedBlocks) {
            this.level = level;
            this.affectedBlocks = affectedBlocks;
        }

        public Level getLevel() {
            return level;
        }

        public List<BlockPos> getAffectedBlocks() {
            return affectedBlocks;
        }
    }
}
