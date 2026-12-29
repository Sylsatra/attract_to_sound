package com.example.soundattract.mixin.platform;

import com.example.soundattract.platform.client.event.RenderLivingEvent;
import com.example.soundattract.platform.common.MinecraftForge;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Environment(EnvType.CLIENT)
@Mixin(LivingEntityRenderer.class)
public abstract class LivingRenderMixin {
    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"))
    private void soundattract$before(LivingEntity entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers,
                                     int light, CallbackInfo ci) {
        MinecraftForge.EVENT_BUS.post(new RenderLivingEvent.Pre(entity));
    }

    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("TAIL"))
    private void soundattract$after(LivingEntity entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers,
                                    int light, CallbackInfo ci) {
        MinecraftForge.EVENT_BUS.post(new RenderLivingEvent.Post(entity));
    }
}
