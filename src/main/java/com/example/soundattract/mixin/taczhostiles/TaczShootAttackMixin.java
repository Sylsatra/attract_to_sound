package com.example.soundattract.mixin.taczhostiles;

import com.example.soundattract.integration.taczhostiles.TaczHostilesTargetGate;
import com.corrinedev.tachostiles.common.entity.AbstractScavEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.corrinedev.tachostiles.common.entity.behavior.TaczShootAttack", remap = false)
public abstract class TaczShootAttackMixin {
    @Shadow private LivingEntity target;

    private boolean soundattract$targetIsSuppressed(AbstractScavEntity mob) {
        return TaczHostilesTargetGate.shouldSuppress(mob, target);
    }

    @Inject(method="checkExtraStartConditions(Lnet/minecraft/server/level/ServerLevel;Lcom/corrinedev/tachostiles/common/entity/AbstractScavEntity;)Z", at=@At("RETURN"), cancellable=true, remap=false)
    private void soundattract$gateStart(ServerLevel level, AbstractScavEntity mob, CallbackInfoReturnable<Boolean> ci) {
        if (soundattract$targetIsSuppressed(mob)) {
            ci.setReturnValue(false);
        }
    }
    @Inject(method="shouldKeepRunning(Lcom/corrinedev/tachostiles/common/entity/AbstractScavEntity;)Z", at=@At("HEAD"), cancellable=true, remap=false)
    private void soundattract$gateKeep(AbstractScavEntity mob, CallbackInfoReturnable<Boolean> ci) {
        if (soundattract$targetIsSuppressed(mob)) {
            ci.setReturnValue(false);
        }
    }
    @Inject(method="tick(Lcom/corrinedev/tachostiles/common/entity/AbstractScavEntity;)V", at=@At("HEAD"), cancellable=true, remap=false)
    private void soundattract$gateTick(AbstractScavEntity mob, CallbackInfo ci) {
        if (soundattract$targetIsSuppressed(mob)) {
            ci.cancel();
        }
    }
}
