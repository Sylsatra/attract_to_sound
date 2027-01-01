package com.example.soundattract.integration.aeronautics;

import com.example.soundattract.ai.pile.HangingPlace;
import dev.ryanhcode.sable.companion.math.BoundingBox3ic;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

final class HullGripScanner {
    static final int BLOCKS_PER_TICK = 256;
    private static final int ENOUGH_GRIPS = 256;
    private static final double HALF_WIDTH = 0.32;
    static final double BELOW_DROP = 2.0;

    private final ServerLevel level;
    private final BoundingBox3ic bounds;
    private final List<GripSelector.Grip> grips = new ArrayList<>();
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private final BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
    private int index;
    private final int total;

    HullGripScanner(ServerSubLevel craft) {
        level = craft.getLevel();
        bounds = craft.getPlot().getBoundingBox();
        total = bounds == null ? 0 : sizeX() * sizeZ() * (bounds.maxY() - bounds.minY() + 1);
    }

    boolean isDone() {
        return index >= total || grips.size() >= ENOUGH_GRIPS;
    }

    List<GripSelector.Grip> grips() {
        return grips;
    }

    void step(int budget) {
        for (int i = 0; i < budget && !isDone(); i++, index++) {
            int layer = sizeX() * sizeZ();
            cursor.set(bounds.minX() + index % sizeX(),
                    bounds.minY() + index / layer,
                    bounds.minZ() + index % layer / sizeX());
            if (isOpen(cursor)) continue;
            addBelow();
            for (Direction side : Direction.Plane.HORIZONTAL) addSide(side);
        }
    }

    private void addSide(Direction side) {
        AABB shape = shape();
        HangingPlace place = HangingPlace.on(cursor, side, side.getAxis() == Direction.Axis.X ? shape.getZsize() : shape.getXsize());
        probe.setWithOffset(cursor, side).move(Direction.UP);
        double drop = isOpen(probe) ? place.drop() : Math.max(place.drop(), HangingPlace.HEAD_CLEAR);
        double top = shape.maxY - drop;
        probe.setWithOffset(cursor, side);
        for (int y = 0; y >= Mth.floor(top); y--, probe.move(Direction.DOWN)) {
            if (!isOpen(probe)) return;
        }
        Vec3 middle = shape.getCenter();
        double x = side.getStepX() == 0 ? middle.x : (side.getStepX() > 0 ? shape.maxX : shape.minX) + side.getStepX() * HALF_WIDTH;
        double z = side.getStepZ() == 0 ? middle.z : (side.getStepZ() > 0 ? shape.maxZ : shape.minZ) + side.getStepZ() * HALF_WIDTH;
        x += side.getStepZ() * place.aside();
        z += side.getStepX() * place.aside();
        if (!HangingPlace.isTouched(level.getBlockState(cursor).getCollisionShape(level, cursor), new Vec3(x, shape.maxY, z))) return;
        grips.add(new GripSelector.Grip(new Vec3(cursor.getX() + x, cursor.getY() + top, cursor.getZ() + z),
                side.getOpposite().toYRot() + place.turn(), cursor.immutable(), drop));
    }

    private void addBelow() {
        probe.setWithOffset(cursor, Direction.DOWN);
        if (!isOpen(probe) || !isOpen(probe.move(Direction.DOWN))) return;
        AABB shape = shape();
        Vec3 middle = shape.getCenter();
        float yaw = Direction.from2DDataValue((cursor.getX() * 31 + cursor.getZ()) & 3).toYRot();
        grips.add(new GripSelector.Grip(new Vec3(cursor.getX() + middle.x, cursor.getY() + shape.minY - BELOW_DROP,
                cursor.getZ() + middle.z), yaw, cursor.immutable(), BELOW_DROP));
    }

    private AABB shape() {
        return level.getBlockState(cursor).getCollisionShape(level, cursor).bounds();
    }

    private boolean isOpen(BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    private int sizeX() {
        return bounds.maxX() - bounds.minX() + 1;
    }

    private int sizeZ() {
        return bounds.maxZ() - bounds.minZ() + 1;
    }
}
