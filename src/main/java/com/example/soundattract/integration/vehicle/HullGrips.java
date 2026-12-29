package com.example.soundattract.integration.vehicle;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.function.Predicate;

/** Places to hold on to a vehicle: the outside of its walls, and its roof. Looks at a few blocks per tick. */
public final class HullGrips {
    private static final int BLOCKS_PER_TICK = 256;
    private static final int ENOUGH = 512;
    private static final double HALF_WIDTH = 0.32;
    /** Feet below the top of the held block, so that raised hands reach its edge. */
    private static final double SIDE_DROP = 1.95;
    private static final double SPACING = 0.8;
    private static final double BODY_HEIGHT = 1.8;
    /** A place on the roof has to be this much closer, in square blocks, to be taken before one on a wall. */
    private static final double ROOF_LAST = 6;
    /** Nothing this far away belongs to the same room any more. */
    private static final int ROOM_SIZE = 16;
    /** How far a tire reaches beyond the block it is mounted on. */
    private static final double TIRE_ASIDE = 1;
    private static final double TIRE_ABOVE = 0.6;
    private static final double TIRE_BELOW = 1;
    /** A body may brush against the hull. */
    private static final double BRUSH = 0.05;

    /** Where the feet go, the way the mob faces, and the block it holds. All local. */
    public record Grip(Vec3 feet, float yaw, BlockPos hold, boolean roof) {}

    private final VehicleHull hull;
    private final Iterator<BlockPos> blocks;
    private final List<Grip> grips = new ArrayList<>();
    private final List<AABB> tires = new ArrayList<>();

    HullGrips(VehicleHull hull) {
        this.hull = hull;
        this.blocks = hull.blocks();
    }

    boolean isDone() {
        return !blocks.hasNext() || grips.size() >= ENOUGH;
    }

    int count() {
        return grips.size();
    }

    void step() {
        for (int i = 0; i < BLOCKS_PER_TICK && !isDone(); i++) {
            BlockPos pos = blocks.next().immutable();
            VoxelShape shape = hull.shape(pos);
            if (hull.isWheel(pos)) {
                AABB mount = new AABB(pos);
                tires.add(new AABB(mount.minX - TIRE_ASIDE, mount.minY - TIRE_BELOW, mount.minZ - TIRE_ASIDE,
                        mount.maxX + TIRE_ASIDE, mount.maxY + TIRE_ABOVE, mount.maxZ + TIRE_ASIDE));
                continue;
            }
            if (shape.isEmpty()) continue;
            AABB box = shape.bounds();
            for (Direction side : Direction.Plane.HORIZONTAL) addSide(pos, box, side);
            addRoof(pos, box);
        }
    }

    private void addSide(BlockPos pos, AABB box, Direction side) {
        double top = box.maxY - SIDE_DROP;
        BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos().setWithOffset(pos, side);
        for (int y = 0; y >= Mth.floor(top); y--, probe.move(Direction.DOWN)) {
            if (!isOpen(probe)) return;
        }
        if (isBesideWheel(pos.relative(side)) || !isOutside(pos.relative(side))) return;
        Vec3 middle = box.getCenter();
        double x = side.getStepX() == 0 ? middle.x : (side.getStepX() > 0 ? box.maxX : box.minX) + side.getStepX() * HALF_WIDTH;
        double z = side.getStepZ() == 0 ? middle.z : (side.getStepZ() > 0 ? box.maxZ : box.minZ) + side.getStepZ() * HALF_WIDTH;
        grips.add(new Grip(new Vec3(pos.getX() + x, pos.getY() + top, pos.getZ() + z), side.getOpposite().toYRot(), pos, false));
    }

    private void addRoof(BlockPos pos, AABB box) {
        if (hull.isSeat(pos) || !isOpen(pos.above()) || !isOpen(pos.above(2)) || !isOutside(pos.above())) return;
        Vec3 middle = box.getCenter();
        float yaw = Direction.from2DDataValue((pos.getX() * 31 + pos.getZ()) & 3).toYRot();
        grips.add(new Grip(new Vec3(pos.getX() + middle.x, pos.getY() + box.maxY, pos.getZ() + middle.z), yaw, pos, true));
    }

    /** Whether one can step straight off the vehicle from here. If not, this is a cabin or a hold, with or without a lid. */
    private boolean isOutside(BlockPos from) {
        BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
        for (Direction way : Direction.Plane.HORIZONTAL) {
            probe.set(from);
            int steps = 0;
            while (steps < ROOM_SIZE && isOpen(probe)) {
                probe.move(way);
                steps++;
            }
            if (steps == ROOM_SIZE) return true;
        }
        return false;
    }

    /** Whether a body with its feet here, in local coordinates, is inside neither the hull nor a tire. */
    boolean hasRoom(Vec3 feet, double width, double height) {
        AABB body = new AABB(feet.x - width / 2, feet.y, feet.z - width / 2, feet.x + width / 2, feet.y + height, feet.z + width / 2).deflate(BRUSH);
        for (AABB tire : tires) {
            if (tire.intersects(body)) return false;
        }
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(body.minX, body.minY, body.minZ), BlockPos.containing(body.maxX, body.maxY, body.maxZ))) {
            VoxelShape shape = hull.shape(pos);
            if (shape.isEmpty()) continue;
            for (AABB box : shape.toAabbs()) {
                if (box.move(pos).intersects(body)) return false;
            }
        }
        return true;
    }

    /** Whether a body hanging down from this block would be inside a wheel. */
    private boolean isBesideWheel(BlockPos body) {
        for (BlockPos near : BlockPos.betweenClosed(body.offset(-1, -2, -1), body.offset(1, 0, 1))) {
            if (hull.isWheel(near)) return true;
        }
        return false;
    }

    private boolean isOpen(BlockPos pos) {
        return hull.shape(pos).isEmpty();
    }

    Grip nearest(Vec3 from, Collection<Grip> taken, Predicate<Grip> usable) {
        Grip best = null;
        double bestScore = Double.MAX_VALUE;
        for (Grip grip : grips) {
            double score = grip.feet().distanceToSqr(from) + (grip.roof() ? ROOF_LAST : 0);
            if (score < bestScore && isFree(grip, taken) && usable.test(grip)) {
                best = grip;
                bestScore = score;
            }
        }
        return best;
    }

    private static boolean isFree(Grip grip, Collection<Grip> taken) {
        for (Grip other : taken) {
            Vec3 apart = other.feet().subtract(grip.feet());
            if (Math.abs(apart.y) < BODY_HEIGHT && apart.horizontalDistanceSqr() < SPACING * SPACING) return false;
        }
        return true;
    }
}
