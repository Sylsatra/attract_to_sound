package com.example.soundattract.mixin;

import com.example.soundattract.integration.aeronautics.AeronauticsCompat;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.LightLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Uses the world light around the craft; Sable samples plot blocks, which are dark inside a hull. The priority orders this after Sable's mixin. */
@Mixin(value = EntityRenderer.class, priority = 1100)
public abstract class CraftEntityLightMixin {
    @Inject(method = "getPackedLightCoords", at = @At("RETURN"), cancellable = true)
    private void soundattract$lightMobsInsideAHull(Entity entity, float partialTick, CallbackInfoReturnable<Integer> cir) {
        int light = cir.getReturnValueI();
        if (!AeronauticsCompat.isActive() || LightTexture.sky(light) > 0 || !(entity instanceof Mob)) return;
        int worldSky = entity.level().getBrightness(LightLayer.SKY, BlockPos.containing(entity.getEyePosition(partialTick)));
        if (worldSky > 0 && AeronauticsCompat.hasEyesInHull(entity, partialTick)) {
            cir.setReturnValue(LightTexture.pack(LightTexture.block(light), worldSky));
        }
    }
}
