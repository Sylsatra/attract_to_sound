package com.example.soundattract.registration;

import com.example.soundattract.SoundAttractMod;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import com.example.soundattract.platform.registries.DeferredRegister;
import com.example.soundattract.platform.registries.DeferredHolder;

public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(BuiltInRegistries.SOUND_EVENT, SoundAttractMod.MOD_ID);

    public static final DeferredHolder<SoundEvent, SoundEvent> WOODEN_FLOOR_CREEK =
            SOUND_EVENTS.register("wooden_floor_creek",
                    () -> SoundEvent.createVariableRangeEvent(
                            ResourceLocation.fromNamespaceAndPath(SoundAttractMod.MOD_ID, "wooden_floor_creek")));

    public static void register() {
        SOUND_EVENTS.register();
    }

    private ModSounds() {}
}
