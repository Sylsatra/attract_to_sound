package com.example.soundattract.mixin.platform;

import com.example.soundattract.platform.event.ForgeEventFactory;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EnderDragon.class)
public abstract class DragonBreakMixin {
    @WrapOperation(method = "checkWalls", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;removeBlock(Lnet/minecraft/core/BlockPos;Z)Z"))
    private boolean soundattract$destroy(Level level, BlockPos pos, boolean moving, Operation<Boolean> original) {
        return ForgeEventFactory.onEntityDestroyBlock((EnderDragon) (Object) this, pos, level.getBlockState(pos))
                && original.call(level, pos, moving);
    }
}
