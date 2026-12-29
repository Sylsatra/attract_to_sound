package com.example.soundattract.integration.vehicle;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Iterator;
import java.util.List;

/** A vehicle made of blocks. "Local" positions are those its blocks have, wherever the vehicle is and however it is turned. */
public interface VehicleHull {
    /** The craft or contraption itself, which stays the same for as long as the vehicle exists. */
    Object key();

    ServerLevel level();

    boolean isGone();

    Vec3 toWorld(Vec3 local);

    Vec3 toLocal(Vec3 world);

    float toWorldYaw(float localYaw);

    AABB bounds();

    Iterator<BlockPos> blocks();

    VoxelShape shape(BlockPos local);

    boolean isSeat(BlockPos local);

    /** A wheel or its axle. Its model is much bigger than its block. */
    boolean isWheel(BlockPos local);

    boolean carries(Entity entity);

    /** Puts a mob's hold on the hull, where it then moves along by itself. */
    void place(CraftGripEntity grip, HullGrips.Grip at);

    /**
     * Called every tick while mobs hang on.
     *
     * @param share     0 changes nothing, 1 would be a standstill
     * @param freeSpeed blocks per tick it made before anyone got on
     */
    void slow(double share, double freeSpeed);

    /** Something else already makes the noise of this vehicle. */
    default boolean isHeardAlready() {
        return false;
    }

    /** Gives all holds away, for example to the swarm that drags aircraft down. Returns whether it did. */
    default boolean handOver(List<CraftGripEntity> grips, List<HullGrips.Grip> places) {
        return false;
    }
}
