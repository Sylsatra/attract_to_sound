package com.example.soundattract.mixin;

import com.example.soundattract.ai.LivingBridgeMotionDiagnostics;
import com.example.soundattract.component.ModComponents;
import com.example.soundattract.camo.CamouflageCapability;
import com.example.soundattract.config.separate.LivingWallConfig;
import com.example.soundattract.pathfinding.HazardClassifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class EntityMixin {

    @Inject(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"))
    private void soundattract$logBridgeCollisionPair(Entity other, CallbackInfo ci) {
        Entity entity = (Entity) (Object) this;
        if (!entity.level().isClientSide() && soundattract$motionDiagnosticsEnabled()) {
            LivingBridgeMotionDiagnostics.recordPair(entity, other);
        }
    }

    @Inject(method = "push(DDD)V", at = @At("HEAD"), cancellable = true)
    private void soundattract$preventHazardPush(double x, double y, double z, CallbackInfo ci) {
        Entity entity = (Entity) (Object) this;
        var level = entity.level();
        if (level.isClientSide()) return;

        boolean blocked = false;
        if (x * x + z * z >= 1.0E-5D && entity instanceof Mob mob
                && !HazardClassifier.isSafeGround(level, mob.blockPosition())) {
            Vec3 position = mob.position();
            blocked = HazardClassifier.isDangerous(level, mob, position.add(x * 5.0D, 0.0D, z * 5.0D))
                    || HazardClassifier.isDangerous(level, mob, position.add(x * 10.0D, 0.0D, z * 10.0D));
        }
        if (soundattract$motionDiagnosticsEnabled()) {
            LivingBridgeMotionDiagnostics.recordVector(entity, x, y, z, blocked);
        }
        if (blocked) ci.cancel();
    }

    @Unique
    private static boolean soundattract$motionDiagnosticsEnabled() {
        return LivingWallConfig.ENABLE_MOTION_DIAGNOSTICS != null && LivingWallConfig.ENABLE_MOTION_DIAGNOSTICS.get();
    }

    @Inject(method = "doWaterSplashEffect", at = @At("HEAD"))
    private void soundattract$onWaterSplash(CallbackInfo ci) {
        Entity entity = (Entity) (Object) this;
        if (entity instanceof Player player) {
            CamouflageCapability camo = com.example.soundattract.component.ModComponents.CAMOUFLAGE.get(player);
            camo.onWaterSplashed(player, false);
        }
    }
}
