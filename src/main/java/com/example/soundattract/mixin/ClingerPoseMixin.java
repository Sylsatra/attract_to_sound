package com.example.soundattract.mixin;

import com.example.soundattract.ai.pile.ClingerPose;
import com.example.soundattract.network.PilePoseMessage;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Runs after the model's own animation, so zombies climb with their hands up instead of reaching forward. */
@Mixin(LivingEntityRenderer.class)
public abstract class ClingerPoseMixin {
    @Unique
    private static final double PILLAR_SWAY = 0.2;

    @Shadow
    public abstract EntityModel<?> getModel();

    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V",
                    shift = At.Shift.AFTER))
    private void soundattract$poseClinger(LivingEntity mob, float entityYaw, float partialTick, PoseStack poseStack,
                                          MultiBufferSource buffers, int light, CallbackInfo ci) {
        PilePoseMessage.Role role = PilePoseMessage.roleOf(mob);
        if (role == PilePoseMessage.Role.NONE || !(getModel() instanceof HumanoidModel<?> model)) return;
        if (role == PilePoseMessage.Role.PILLAR) {
            // Mobs standing exactly on each other's heads look like a pole, so each one is drawn a little off-centre.
            double angle = mob.getId() * 2.4;
            poseStack.translate(Math.cos(angle) * PILLAR_SWAY, 0, Math.sin(angle) * PILLAR_SWAY);
        }
        ClingerPose pose = ClingerPose.inPile(mob.tickCount + partialTick, mob.getId());
        model.head.xRot = pose.headX();
        model.rightArm.xRot = pose.rightArmX();
        model.leftArm.xRot = pose.leftArmX();
        model.rightArm.yRot = 0;
        model.leftArm.yRot = 0;
        model.rightArm.zRot = pose.armSpread();
        model.leftArm.zRot = -pose.armSpread();
        model.rightLeg.xRot = 0;
        model.leftLeg.xRot = 0;
        model.hat.copyFrom(model.head);
    }
}
