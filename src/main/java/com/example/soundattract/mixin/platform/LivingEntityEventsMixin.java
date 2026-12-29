package com.example.soundattract.mixin.platform;

import com.example.soundattract.platform.common.MinecraftForge;
import com.example.soundattract.platform.event.entity.living.LivingAttackEvent;
import com.example.soundattract.platform.event.entity.living.LivingDamageEvent;
import com.example.soundattract.platform.event.entity.living.LivingDeathEvent;
import com.example.soundattract.platform.event.entity.living.LivingEvent;
import com.example.soundattract.platform.event.entity.living.LivingKnockBackEvent;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityEventsMixin {
    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    private void soundattract$attack(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (MinecraftForge.EVENT_BUS.post(new LivingAttackEvent((LivingEntity) (Object) this, source, amount))) cir.setReturnValue(false);
    }

    @ModifyVariable(method = "actuallyHurt", ordinal = 1, at = @At(value = "INVOKE", ordinal = 0, shift = At.Shift.AFTER,
            target = "Lnet/minecraft/world/entity/LivingEntity;setAbsorptionAmount(F)V"))
    private float soundattract$damage(float amount, DamageSource source) {
        LivingDamageEvent event = new LivingDamageEvent((LivingEntity) (Object) this, source, amount);
        MinecraftForge.EVENT_BUS.post(event);
        return event.getAmount();
    }

    @Inject(method = "die", at = @At("HEAD"))
    private void soundattract$death(DamageSource source, CallbackInfo ci) {
        MinecraftForge.EVENT_BUS.post(new LivingDeathEvent((LivingEntity) (Object) this, source));
    }

    @ModifyReturnValue(method = "getVisibilityPercent", at = @At("RETURN"))
    private double soundattract$visibility(double visibility, @Nullable Entity looker) {
        LivingEvent.LivingVisibilityEvent event = new LivingEvent.LivingVisibilityEvent((LivingEntity) (Object) this, looker, visibility);
        MinecraftForge.EVENT_BUS.post(event);
        return Math.max(0, event.getVisibilityModifier());
    }

    @WrapMethod(method = "knockback")
    private void soundattract$knockback(double strength, double x, double z, Operation<Void> original) {
        LivingKnockBackEvent event = new LivingKnockBackEvent((LivingEntity) (Object) this, (float) strength, x, z);
        if (!MinecraftForge.EVENT_BUS.post(event)) original.call((double) event.getStrength(), event.getRatioX(), event.getRatioZ());
    }
}
