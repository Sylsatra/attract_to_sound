package com.example.soundattract.platform.client.event.sound;

import com.example.soundattract.platform.eventbus.api.Event;
import net.minecraft.client.resources.sounds.SoundInstance;

/** The sound engine is asked to play something. */
public class PlaySoundEvent extends Event {
    private final SoundInstance sound;

    public PlaySoundEvent(SoundInstance sound) {
        this.sound = sound;
    }

    public SoundInstance getSound() {
        return sound;
    }
}
