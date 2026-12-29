package com.example.soundattract.mixin.tacznpcs;

import com.example.soundattract.integration.taczhostiles.TaczHostilesTargetGate;
import com.example.soundattract.integration.taczhostiles.TaczHostilesTracking;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** SmartBrainLib stores the target in the brain even when the mob was refused it, so a gunner would aim at it forever. */
@Pseudo
@Mixin(targets = "net.tslat.smartbrainlib.util.BrainUtils", remap = false)
public abstract class BrainTargetMixin {
    @Inject(method = "setTargetOfEntity(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/LivingEntity;)V",
            at = @At("RETURN"), remap = false, require = 0)
    private static void soundattract$dropRefusedTarget(LivingEntity entity, LivingEntity target, CallbackInfo callback) {
        if (target != null && entity instanceof Mob mob && TaczHostilesTargetGate.isShooter(mob)) {
            TaczHostilesTracking.dropRefusedTarget(mob, target);
        }
    }
}
