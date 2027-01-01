package com.example.soundattract.integration.aeronautics;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Client only. */
final class CraftLight {
    private CraftLight() {}

    static boolean hasEyesInHull(Entity entity, float partialTick) {
        Vec3 eyes = Sable.HELPER.getEyePositionInterpolated(entity, partialTick);
        BlockPos block = BlockPos.containing(eyes);
        for (SubLevel craft : Sable.HELPER.getAllIntersecting(entity.level(), new BoundingBox3d(block))) {
            if (isHull((ClientSubLevel) craft, eyes) || isHull((ClientSubLevel) craft, Vec3.atCenterOf(block))) return true;
        }
        return false;
    }

    private static boolean isHull(ClientSubLevel craft, Vec3 inWorld) {
        BlockPos inPlot = BlockPos.containing(craft.renderPose().transformPositionInverse(inWorld));
        return craft.getLevel().getBlockState(inPlot).canOcclude();
    }
}
