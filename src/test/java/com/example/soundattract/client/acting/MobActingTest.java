package com.example.soundattract.client.acting;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MobActingTest {
    private static HumanoidModel<?> model() {
        return new HumanoidModel<>(LayerDefinition.create(HumanoidModel.createMesh(CubeDeformation.NONE, 0), 64, 64).bakeRoot());
    }

    @Test
    void theNextMobGetsTheModelAsItWas() {
        HumanoidModel<?> shared = model();
        shared.head.zRot = 0.1F;
        float[] pose = new float[PoseClip.SIZE];
        Arrays.fill(pose, 1.5F);
        MobActing.borrow(shared);
        MobActing.write(shared, pose);
        MobActing.giveBack(model());
        assertEquals(1.5F, shared.body.zRot);
        MobActing.giveBack(shared);
        assertEquals(0.1F, shared.head.zRot);
        assertEquals(0.1F, shared.hat.zRot);
        assertEquals(0, shared.body.zRot);
        assertEquals(0, shared.leftArm.xRot);
        shared.body.zRot = 0.7F;
        MobActing.giveBack(shared);
        assertEquals(0.7F, shared.body.zRot);
    }
}
