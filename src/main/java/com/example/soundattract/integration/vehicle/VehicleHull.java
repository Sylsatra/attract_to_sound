package com.example.soundattract.integration.vehicle;

import net.minecraft.world.level.block.state.BlockState;
import com.example.soundattract.integration.aeronautics.CraftGripEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Iterator;
import java.util.List;

public interface VehicleHull {
    Object key();

    ServerLevel level();

    boolean isGone();

    /** Minimum block count; smaller structures are treated as debris. */
    default int leastBlocks() {
        return 0;
    }

    Vec3 toWorld(Vec3 local);

    default Vec3 riderFeet(Vec3 localFeet, double eyeHeight) {
        return toWorld(localFeet);
    }

    default boolean isUpright() {
        return true;
    }

    Vec3 toLocal(Vec3 world);

    float toWorldYaw(float localYaw);

    AABB bounds();

    Iterator<BlockPos> blocks();

    BlockState state(BlockPos local);

    VoxelShape shape(BlockPos local);

    boolean isSeat(BlockPos local);

    boolean isWheel(BlockPos local);

    boolean carries(Entity entity);

    void place(CraftGripEntity grip, HullGrips.Grip at);

    void slow(double share, double freeSpeed);

    default boolean isHeardAlready() {
        return false;
    }

    default boolean handOver(List<CraftGripEntity> grips, List<HullGrips.Grip> places) {
        return false;
    }
}
