package com.example.soundattract.platform.event.level;

import com.example.soundattract.platform.eventbus.api.Event;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.chunk.ChunkAccess;

/** About one chunk. */
public class ChunkEvent {
    public static class Unload extends Event {
        private final LevelAccessor level;
        private final ChunkAccess chunk;

        public Unload(LevelAccessor level, ChunkAccess chunk) {
            this.level = level;
            this.chunk = chunk;
        }

        public LevelAccessor getLevel() {
            return level;
        }

        public ChunkAccess getChunk() {
            return chunk;
        }
    }
}
