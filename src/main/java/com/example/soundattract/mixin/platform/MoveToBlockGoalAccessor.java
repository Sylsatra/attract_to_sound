package com.example.soundattract.mixin.platform;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.MoveToBlockGoal;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(MoveToBlockGoal.class)
public interface MoveToBlockGoalAccessor {
    @org.spongepowered.asm.mixin.gen.Accessor("blockPos")
    BlockPos soundattract$blockPos();
}
