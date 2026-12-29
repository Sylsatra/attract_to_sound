package com.example.soundattract.mixin;

import com.example.soundattract.ai.pile.PillarMound;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** More than 24 mobs in one place crush each other to death, and a pile is exactly that. */
@Mixin(LivingEntity.class)
public abstract class PiledUpMobMixin {
    @Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
    private void soundattract$standFirmInPile(CallbackInfoReturnable<Boolean> cir) {
        if (PillarMound.isPiledUp((LivingEntity) (Object) this)) cir.setReturnValue(false);
    }

    @Inject(method = "pushEntities", at = @At("HEAD"), cancellable = true)
    private void soundattract$doNotCrushInPile(CallbackInfo ci) {
        if (PillarMound.isPiledUp((LivingEntity) (Object) this)) ci.cancel();
    }
}
