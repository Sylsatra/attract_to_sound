package com.example.soundattract.platform.client.event;

import com.mojang.blaze3d.vertex.PoseStack;
import com.example.soundattract.platform.eventbus.api.Event;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;

/** Part of the world was drawn. */
public class RenderLevelStageEvent extends Event {
    public enum Stage {
        AFTER_TRANSLUCENT_BLOCKS
    }

    private final Stage stage;
    private final PoseStack poseStack;
    private final DeltaTracker partialTick;
    private final Camera camera;

    public RenderLevelStageEvent(Stage stage, PoseStack poseStack, DeltaTracker partialTick, Camera camera) {
        this.stage = stage;
        this.poseStack = poseStack;
        this.partialTick = partialTick;
        this.camera = camera;
    }

    public Stage getStage() {
        return stage;
    }

    public PoseStack getPoseStack() {
        return poseStack;
    }

    public DeltaTracker getPartialTick() {
        return partialTick;
    }

    public Camera getCamera() {
        return camera;
    }
}
