package com.example.soundattract.platform.event;

import com.example.soundattract.platform.eventbus.api.Event;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A sound is played in a world, on either side. */
public class PlayLevelSoundEvent extends Event {
    private final Level level;
    private final Holder<SoundEvent> sound;
    private final float volume;

    protected PlayLevelSoundEvent(Level level, Holder<SoundEvent> sound, float volume) {
        this.level = level;
        this.sound = sound;
        this.volume = volume;
    }

    public Level getLevel() {
        return level;
    }

    public Holder<SoundEvent> getSound() {
        return sound;
    }

    public float getNewVolume() {
        return volume;
    }

    public static class AtEntity extends PlayLevelSoundEvent {
        private final Entity entity;

        public AtEntity(Entity entity, Holder<SoundEvent> sound, float volume) {
            super(entity.level(), sound, volume);
            this.entity = entity;
        }

        public Entity getEntity() {
            return entity;
        }
    }

    public static class AtPosition extends PlayLevelSoundEvent {
        private final Vec3 position;

        public AtPosition(Level level, Vec3 position, Holder<SoundEvent> sound, float volume) {
            super(level, sound, volume);
            this.position = position;
        }

        public Vec3 getPosition() {
            return position;
        }
    }
}
