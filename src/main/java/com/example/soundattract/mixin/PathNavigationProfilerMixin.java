package com.example.soundattract.mixin;

import com.example.soundattract.ai.GoalProfiler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.pathfinder.Path;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PathNavigation.class)
public abstract class PathNavigationProfilerMixin {
    @Shadow @Final protected Mob mob;

    @Inject(method = "moveTo(Lnet/minecraft/world/level/pathfinder/Path;D)Z", at = @At("HEAD"))
    private void soundattract$recordPathRequest(Path path, double speed, CallbackInfoReturnable<Boolean> cir) {
        if (!GoalProfiler.isActive()) return;
        if (GoalProfiler.currentMob() == mob) {
            BlockPos target = path == null ? null : path.getTarget();
            GoalProfiler.recordNavigation("navigation_move", target);
        }
    }

    @Inject(method = "stop", at = @At("HEAD"))
    private void soundattract$recordNavigationStop(CallbackInfo ci) {
        if (!GoalProfiler.isActive()) return;
        if (GoalProfiler.currentMob() == mob) GoalProfiler.recordNavigation("navigation_stop", null);
    }
}
