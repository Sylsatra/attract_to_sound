package com.example.soundattract.mixin.platform;

import com.example.soundattract.platform.common.MinecraftForge;
import com.example.soundattract.platform.event.entity.living.LivingChangeTargetEvent;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.behavior.StartAttacking;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Mobs with a brain pick their target here instead of through {@code Mob#setTarget}. */
@Mixin(StartAttacking.class)
public abstract class StartAttackingMixin {
    @WrapOperation(method = "method_47123", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Mob;canAttack(Lnet/minecraft/world/entity/LivingEntity;)Z"))
    private static boolean soundattract$changeTarget(Mob mob, LivingEntity target, Operation<Boolean> original) {
        return original.call(mob, target) && !MinecraftForge.EVENT_BUS.post(new LivingChangeTargetEvent(mob, target,
                LivingChangeTargetEvent.LivingTargetType.BEHAVIOR_TARGET));
    }
}
