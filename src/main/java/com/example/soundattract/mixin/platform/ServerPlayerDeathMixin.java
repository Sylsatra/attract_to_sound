package com.example.soundattract.mixin.platform;

import com.example.soundattract.platform.common.MinecraftForge;
import com.example.soundattract.platform.event.entity.living.LivingDeathEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A server player has its own death code that never reaches the one of other living things. */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerDeathMixin {
    @Inject(method = "die", at = @At("HEAD"))
    private void soundattract$death(DamageSource source, CallbackInfo ci) {
        MinecraftForge.EVENT_BUS.post(new LivingDeathEvent((ServerPlayer) (Object) this, source));
    }
}
