package com.example.soundattract.mixin;

import com.example.soundattract.client.acting.MobActing;
import com.example.soundattract.integration.vehicle.CraftGripEntity;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
public abstract class ClingerPoseMixin {
    @Shadow
    public abstract EntityModel<?> getModel();

    @ModifyExpressionValue(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;isPassenger()Z"))
    private boolean soundattract$doNotSitOnGrip(boolean isPassenger, @Local(argsOnly = true) LivingEntity mob) {
        return isPassenger && !(mob.getVehicle() instanceof CraftGripEntity);
    }

    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V",
                    shift = At.Shift.AFTER))
    private void soundattract$poseClinger(LivingEntity mob, float entityYaw, float partialTick, PoseStack poseStack,
                                          MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (getModel() instanceof HumanoidModel<?> model) MobActing.pose(mob, model, poseStack, partialTick);
    }

    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("RETURN"))
    private void soundattract$giveModelBack(LivingEntity mob, float entityYaw, float partialTick, PoseStack poseStack,
                                          MultiBufferSource buffers, int light, CallbackInfo ci) {
        MobActing.giveBack(getModel());
    }
}
