package com.example.soundattract.mixin;

import com.example.soundattract.config.WorldServerRules;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ServerLifecycleHooks.class, remap = false)
public abstract class ServerLifecycleHooksMixin {
    // NeoForge has no event with the server between world selection and config loading.
    @Inject(method = "handleServerAboutToStart", at = @At("HEAD"), require = 0)
    private static void soundattract$prepareWorldRules(MinecraftServer server, CallbackInfo ci) {
        WorldServerRules.prepare(server);
    }
}
