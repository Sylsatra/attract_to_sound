package com.example.soundattract.mixin;

import com.example.soundattract.integration.vehicle.CraftGripEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A clinging mob is carried by its grip, so moving and pushing would be wasted work. */
@Mixin(LivingEntity.class)
public abstract class ClingingLivingEntityMixin {
    @Inject(method = "travel", at = @At("HEAD"), cancellable = true)
    private void soundattract$skipTravelWhileClinging(Vec3 input, CallbackInfo ci) {
        if (CraftGripEntity.isClinging((LivingEntity) (Object) this)) ci.cancel();
    }

    @Inject(method = "pushEntities", at = @At("HEAD"), cancellable = true)
    private void soundattract$skipPushingWhileClinging(CallbackInfo ci) {
        if (CraftGripEntity.isClinging((LivingEntity) (Object) this)) ci.cancel();
    }
}
