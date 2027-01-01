package com.example.soundattract.registration;

import com.example.soundattract.SoundAttractMod;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import com.example.soundattract.platform.registries.DeferredRegister;
import com.example.soundattract.platform.registries.RegistryObject;

public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(BuiltInRegistries.SOUND_EVENT, SoundAttractMod.MOD_ID);

    public static final RegistryObject<SoundEvent> WOODEN_FLOOR_CREEK =
            SOUND_EVENTS.register("wooden_floor_creek",
                    () -> SoundEvent.createVariableRangeEvent(
                            new ResourceLocation(SoundAttractMod.MOD_ID, "wooden_floor_creek")));

    public static final RegistryObject<SoundEvent> FIST_THUMP =
            SOUND_EVENTS.register("fist_thump",
                    () -> SoundEvent.createVariableRangeEvent(
                            new ResourceLocation(SoundAttractMod.MOD_ID, "fist_thump")));

    public static void register() {
        SOUND_EVENTS.register();
    }

    private ModSounds() {}
}