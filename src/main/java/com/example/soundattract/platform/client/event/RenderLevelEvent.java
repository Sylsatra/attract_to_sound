package com.example.soundattract.platform.client.event;

import com.example.soundattract.platform.eventbus.api.Event;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;

/** The world is drawn up to and including its see-through blocks. */
public class RenderLevelEvent extends Event {
    private final PoseStack poseStack;
    private final float partialTick;
    private final Camera camera;

    public RenderLevelEvent(PoseStack poseStack, float partialTick, Camera camera) {
        this.poseStack = poseStack;
        this.partialTick = partialTick;
        this.camera = camera;
    }

    public PoseStack getPoseStack() {
        return poseStack;
    }

    public float getPartialTick() {
        return partialTick;
    }

    public Camera getCamera() {
        return camera;
    }
}
