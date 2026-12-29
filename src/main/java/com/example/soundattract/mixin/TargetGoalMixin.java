package com.example.soundattract.mixin;

import com.example.soundattract.event.StealthDetectionEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TargetGoal.class)
public abstract class TargetGoalMixin {
    @Shadow @Final protected Mob mob;

    @Inject(method = "canContinueToUse", at = @At("HEAD"), cancellable = true)
    private void soundattract_retainUnreachableElevatedTarget(CallbackInfoReturnable<Boolean> cir) {
        LivingEntity target = mob.getTarget();
        if (StealthDetectionEvents.shouldRetainUnreachableTarget(mob, target)) {
            cir.setReturnValue(true);
        }
    }
}
