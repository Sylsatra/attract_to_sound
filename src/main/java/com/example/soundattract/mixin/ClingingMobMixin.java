package com.example.soundattract.mixin;

import com.example.soundattract.integration.vehicle.CraftGripEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pauses goals, navigation and senses while clinging. Nothing is stored on the mob, so nothing needs restoring. */
@Mixin(Mob.class)
public abstract class ClingingMobMixin {
    @Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true)
    private void soundattract$skipAiWhileClinging(CallbackInfo ci) {
        if (CraftGripEntity.isClinging((Mob) (Object) this)) ci.cancel();
    }
}
