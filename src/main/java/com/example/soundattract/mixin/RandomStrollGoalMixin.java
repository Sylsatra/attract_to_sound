package com.example.soundattract.mixin;

import com.example.soundattract.event.StealthDetectionEvents;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RandomStrollGoal.class)
public abstract class RandomStrollGoalMixin {
    @Shadow @Final protected PathfinderMob mob;

    @Inject(method = {"canUse", "canContinueToUse"}, at = @At("HEAD"), cancellable = true)
    private void soundattract_keepIdleStrollOutOfElevatedPursuit(CallbackInfoReturnable<Boolean> cir) {
        if (StealthDetectionEvents.shouldRetainUnreachableTarget(mob, mob.getTarget())) {
            cir.setReturnValue(false);
        }
    }
}
