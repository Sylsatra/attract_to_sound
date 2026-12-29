package com.example.soundattract.mixin.platform;

import com.example.soundattract.platform.client.event.ClientPlayerNetworkEvent;
import com.example.soundattract.platform.common.MinecraftForge;
import com.example.soundattract.platform.event.level.LevelEvent;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Environment(EnvType.CLIENT)
@Mixin(Minecraft.class)
public abstract class MinecraftLevelMixin {
    @Shadow
    @Nullable
    public ClientLevel level;

    @Inject(method = "setLevel", at = @At("HEAD"))
    private void soundattract$changeLevel(ClientLevel next, CallbackInfo ci) {
        if (level != null) MinecraftForge.EVENT_BUS.post(new LevelEvent.Unload(level));
    }

    @Inject(method = "clearLevel(Lnet/minecraft/client/gui/screens/Screen;)V", at = @At("HEAD"))
    private void soundattract$leave(Screen screen, CallbackInfo ci) {
        MinecraftForge.EVENT_BUS.post(new ClientPlayerNetworkEvent.LoggingOut());
        if (level != null) MinecraftForge.EVENT_BUS.post(new LevelEvent.Unload(level));
    }
}
