package com.example.soundattract.mixin;

import com.example.soundattract.component.ModComponents;
import com.example.soundattract.camo.CamouflageCapability;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Snowball.class)
public abstract class SnowballMixin {

    @Inject(method = "onHitEntity", at = @At("HEAD"))
    private void soundattract$onSnowballHit(EntityHitResult result, CallbackInfo ci) {
        if (result.getEntity() instanceof net.minecraft.world.entity.LivingEntity entity) {
            CamouflageCapability camo = com.example.soundattract.component.ModComponents.CAMOUFLAGE.get(entity);
            camo.onSnowballed(entity);
        }
    }
}
