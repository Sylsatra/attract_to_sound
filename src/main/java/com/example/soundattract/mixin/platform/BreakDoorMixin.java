package com.example.soundattract.mixin.platform;

import com.example.soundattract.platform.event.ForgeEventFactory;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.BreakDoorGoal;
import net.minecraft.world.entity.ai.goal.DoorInteractGoal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BreakDoorGoal.class)
public abstract class BreakDoorMixin extends DoorInteractGoal {
    private BreakDoorMixin(Mob mob) {
        super(mob);
    }

    @ModifyReturnValue(method = "canUse", at = @At("RETURN"))
    private boolean soundattract$mayBreak(boolean canUse) {
        return canUse && ForgeEventFactory.onEntityDestroyBlock(mob, doorPos, mob.level().getBlockState(doorPos));
    }
}
