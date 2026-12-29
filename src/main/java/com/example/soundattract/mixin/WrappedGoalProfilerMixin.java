package com.example.soundattract.mixin;

import com.example.soundattract.ai.GoalProfiler;
import com.example.soundattract.config.GoalArbitrationConfig;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WrappedGoal.class)
public abstract class WrappedGoalProfilerMixin {
    @Unique private long soundattract$canUseStartedAt;
    @Unique private long soundattract$canContinueStartedAt;
    @Unique private long soundattract$tickStartedAt;

    @Inject(method = "canUse", at = @At("HEAD"))
    private void soundattract$beginCanUse(CallbackInfoReturnable<Boolean> cir) {
        if (!GoalProfiler.isActive()) return;
        WrappedGoal wrapped = (WrappedGoal) (Object) this;
        GoalProfiler.enterGoal(wrapped);
        soundattract$canUseStartedAt = GoalProfiler.begin(wrapped);
    }

    @Inject(method = "canUse", at = @At("RETURN"))
    private void soundattract$endCanUse(CallbackInfoReturnable<Boolean> cir) {
        if (!GoalProfiler.isActive()) return;
        GoalProfiler.end((WrappedGoal) (Object) this, "canUse", soundattract$canUseStartedAt);
        soundattract$canUseStartedAt = 0L;
        GoalProfiler.exitGoal();
    }

    @Inject(method = "canContinueToUse", at = @At("HEAD"))
    private void soundattract$beginContinue(CallbackInfoReturnable<Boolean> cir) {
        if (!GoalProfiler.isActive()) return;
        WrappedGoal wrapped = (WrappedGoal) (Object) this;
        GoalProfiler.enterGoal(wrapped);
        soundattract$canContinueStartedAt = GoalProfiler.begin(wrapped);
    }

    @Inject(method = "canContinueToUse", at = @At("RETURN"))
    private void soundattract$endContinue(CallbackInfoReturnable<Boolean> cir) {
        if (!GoalProfiler.isActive()) return;
        GoalProfiler.end((WrappedGoal) (Object) this, "canContinueToUse", soundattract$canContinueStartedAt);
        soundattract$canContinueStartedAt = 0L;
        GoalProfiler.exitGoal();
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void soundattract$beginTick(CallbackInfo ci) {
        if (!GoalProfiler.isActive()) return;
        WrappedGoal wrapped = (WrappedGoal) (Object) this;
        GoalProfiler.enterGoal(wrapped);
        soundattract$tickStartedAt = GoalProfiler.begin(wrapped);
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void soundattract$endTick(CallbackInfo ci) {
        if (!GoalProfiler.isActive()) return;
        GoalProfiler.end((WrappedGoal) (Object) this, "tick", soundattract$tickStartedAt);
        soundattract$tickStartedAt = 0L;
        GoalProfiler.exitGoal();
    }

    @Inject(method = "start", at = @At("HEAD"))
    private void soundattract$goalStarted(CallbackInfo ci) {
        if (!GoalProfiler.isActive()) return;
        WrappedGoal wrapped = (WrappedGoal) (Object) this;
        GoalProfiler.enterGoal(wrapped);
        GoalProfiler.recordLifecycle(wrapped, "start");
        GoalProfiler.exitGoal();
    }

    @Inject(method = "stop", at = @At("HEAD"))
    private void soundattract$goalStopped(CallbackInfo ci) {
        if (!GoalProfiler.isActive()) return;
        WrappedGoal wrapped = (WrappedGoal) (Object) this;
        GoalProfiler.enterGoal(wrapped);
        GoalProfiler.recordLifecycle(wrapped, "stop");
        GoalProfiler.exitGoal();
    }

    @Inject(method = "canBeReplacedBy", at = @At("HEAD"), cancellable = true)
    private void soundattract$applyYieldRule(WrappedGoal candidate, CallbackInfoReturnable<Boolean> cir) {
        WrappedGoal current = (WrappedGoal) (Object) this;
        if (!GoalProfiler.needsContext()) return;
        var mob = GoalProfiler.currentMob();
        if (mob == null) return;
        boolean currentIsSoundAttract = current.getGoal().getClass().getName().startsWith("com.example.soundattract.");
        if (GoalArbitrationConfig.shouldYield(mob, current, candidate)) {
            GoalProfiler.recordReplacement(current, candidate, currentIsSoundAttract, "rule_yield");
            cir.setReturnValue(currentIsSoundAttract);
            return;
        }
        if (!GoalProfiler.isActive() || !GoalArbitrationConfig.shouldAdaptiveYield(mob, current, candidate)) return;
        GoalProfiler.recordReplacement(current, candidate, currentIsSoundAttract, "adaptive_yield");
        cir.setReturnValue(currentIsSoundAttract);
    }

    @Inject(method = "canBeReplacedBy", at = @At("RETURN"))
    private void soundattract$recordNaturalConflict(WrappedGoal candidate, CallbackInfoReturnable<Boolean> cir) {
        WrappedGoal current = (WrappedGoal) (Object) this;
        var mob = GoalProfiler.currentMob();
        if (mob != null && GoalProfiler.isActive()
                && !GoalArbitrationConfig.shouldYield(mob, current, candidate)) {
            GoalProfiler.recordReplacement(current, candidate, cir.getReturnValue(), "goal_conflict");
        }
    }
}
