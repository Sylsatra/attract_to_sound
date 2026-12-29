package com.example.soundattract.mixin.platform;

import com.example.soundattract.platform.event.ForgeEventFactory;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(WitherBoss.class)
public abstract class WitherBreakMixin {
    @WrapOperation(method = "customServerAiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;destroyBlock(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/entity/Entity;)Z"))
    private boolean soundattract$destroy(Level level, BlockPos pos, boolean drop, Entity breaker, Operation<Boolean> original) {
        return ForgeEventFactory.onEntityDestroyBlock((WitherBoss) (Object) this, pos, level.getBlockState(pos))
                && original.call(level, pos, drop, breaker);
    }
}
