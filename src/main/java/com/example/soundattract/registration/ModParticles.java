package com.example.soundattract.registration;

import com.example.soundattract.SoundAttractMod;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import com.example.soundattract.platform.registries.DeferredRegister;
import com.example.soundattract.platform.registries.DeferredHolder;

public final class ModParticles {
    public static final DeferredRegister<ParticleType<?>> PARTICLE_TYPES =
            DeferredRegister.create(BuiltInRegistries.PARTICLE_TYPE, SoundAttractMod.MOD_ID);

    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> WIND_SCENT_WISP =
            PARTICLE_TYPES.register("wind_scent_wisp", () -> net.fabricmc.fabric.api.particle.v1.FabricParticleTypes.simple());

    private ModParticles() {
    }

    public static void register() {
        PARTICLE_TYPES.register();
    }
}
