package com.example.soundattract.mixin.taczhostiles;

import com.example.soundattract.integration.taczhostiles.TaczHostilesTracking;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.tslat.smartbrainlib.api.core.behaviour.custom.target.SetPlayerLookTarget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.corrinedev.tachostiles.common.entity.AbstractScavEntity", remap = false)
public abstract class TaczHostilesTrackingMixin {
    @Inject(method = "hasLineOfSight(Lnet/minecraft/world/entity/LivingEntity;)Z",
            at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void soundattract$hideInvisiblePlayer(LivingEntity target, CallbackInfoReturnable<Boolean> callback) {
        if (TaczHostilesTracking.hidesPlayerFrom((Mob) (Object) this, target)) {
            callback.setReturnValue(false);
        }
    }

    @Inject(method = "acquireTarget(Lnet/minecraft/world/entity/LivingEntity;)V",
            at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void soundattract$rejectInvisiblePlayer(LivingEntity target, CallbackInfo callback) {
        if (TaczHostilesTracking.hidesPlayerFrom((Mob) (Object) this, target)) {
            callback.cancel();
        }
    }

    @Inject(method = "acquireTarget(Lnet/minecraft/world/entity/LivingEntity;)V",
            at = @At("RETURN"), remap = false, require = 0)
    private void soundattract$dropRefusedTarget(LivingEntity target, CallbackInfo callback) {
        TaczHostilesTracking.dropRefusedTarget((Mob) (Object) this, target);
    }

    // Refresh runs before the brain tick. Facing also runs independently of the brain tick.
    @Inject(method = {"checkForCloserTarget()V", "forceLockRotationOnTarget()V"},
            at = @At("HEAD"), remap = false, require = 0)
    private void soundattract$forgetInvisiblePlayers(CallbackInfo callback) {
        TaczHostilesTracking.forgetInvisiblePlayers((Mob) (Object) this);
    }

    @Redirect(method = "getIdleTasks", at = @At(value = "NEW",
            target = "net/tslat/smartbrainlib/api/core/behaviour/custom/target/SetPlayerLookTarget"),
            remap = false, require = 0)
    private SetPlayerLookTarget<Mob> soundattract$ignoreInvisiblePlayersWhenIdle() {
        return new TaczHostilesTracking.VisiblePlayerLookTarget();
    }
}
