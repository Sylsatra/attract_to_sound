package com.example.soundattract.mixin.platform;

import com.example.soundattract.platform.event.ForgeEventFactory;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.RemoveBlockGoal;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(RemoveBlockGoal.class)
public abstract class RemoveBlockMixin {
    @Shadow
    @Final
    private Mob removerMob;

    @ModifyReturnValue(method = "canUse", at = @At("RETURN"))
    private boolean soundattract$mayBreak(boolean canUse) {
        BlockPos pos = ((MoveToBlockGoalAccessor) this).soundattract$blockPos();
        return canUse && ForgeEventFactory.onEntityDestroyBlock(removerMob, pos, removerMob.level().getBlockState(pos));
    }
}
