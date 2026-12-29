package com.example.soundattract.platform.event.level;

import com.example.soundattract.platform.eventbus.api.Event;
import net.minecraft.world.level.LevelAccessor;

/** About a whole world, on either side. */
public class LevelEvent {
    public static class Unload extends Event {
        private final LevelAccessor level;

        public Unload(LevelAccessor level) {
            this.level = level;
        }

        public LevelAccessor getLevel() {
            return level;
        }
    }
}
