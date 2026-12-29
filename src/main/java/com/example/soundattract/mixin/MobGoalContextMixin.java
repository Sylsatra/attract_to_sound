package com.example.soundattract.mixin;

import com.example.soundattract.ai.GoalProfiler;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mob.class)
public abstract class MobGoalContextMixin {
    @Inject(method = "serverAiStep", at = @At("HEAD"))
    private void soundattract$enterAiContext(CallbackInfo ci) {
        GoalProfiler.enterMob((Mob) (Object) this);
    }

    @Inject(method = "serverAiStep", at = @At("RETURN"))
    private void soundattract$exitAiContext(CallbackInfo ci) {
        GoalProfiler.exitMob();
    }
}
