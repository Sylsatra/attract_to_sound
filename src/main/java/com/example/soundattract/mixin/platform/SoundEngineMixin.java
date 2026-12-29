package com.example.soundattract.mixin.platform;

import com.example.soundattract.platform.client.event.sound.PlaySoundEvent;
import com.example.soundattract.platform.common.MinecraftForge;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Environment(EnvType.CLIENT)
@Mixin(SoundEngine.class)
public abstract class SoundEngineMixin {
    @Inject(method = "play", at = @At("HEAD"))
    private void soundattract$play(SoundInstance sound, CallbackInfo ci) {
        if (sound != null) MinecraftForge.EVENT_BUS.post(new PlaySoundEvent(sound));
    }
}
