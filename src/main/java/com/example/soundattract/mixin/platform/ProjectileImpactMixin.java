package com.example.soundattract.mixin.platform;

import com.example.soundattract.platform.common.MinecraftForge;
import com.example.soundattract.platform.event.entity.ProjectileImpactEvent;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Projectile.class)
public abstract class ProjectileImpactMixin {
    @Inject(method = "onHit", at = @At("HEAD"))
    private void soundattract$impact(HitResult hit, CallbackInfo ci) {
        MinecraftForge.EVENT_BUS.post(new ProjectileImpactEvent((Projectile) (Object) this, hit));
    }
}
