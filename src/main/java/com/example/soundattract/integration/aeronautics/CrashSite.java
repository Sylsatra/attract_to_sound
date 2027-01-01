package com.example.soundattract.integration.aeronautics;

import dev.ryanhcode.sable.api.SubLevelHelper;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

final class CrashSite {
    private static final double TOUCH = 1;
    private static final int RIM_POINTS = 48;

    private CrashSite() {}

    static Vec3 find(ServerSubLevel craft) {
        Collection<? extends SubLevel> parts = SubLevelHelper.getConnectedChain(craft);
        List<SubLevel> others = others(craft, parts);
        List<Vec3> touching = touching(craft, others);
        if (!touching.isEmpty()) return nearest(touching, middle(touching));
        for (SubLevel part : parts) if (part != craft && !part.isRemoved()) touching.addAll(touching(part, others));
        if (touching.isEmpty()) return null;
        List<Vec3> hull = new ArrayList<>();
        forEachBlock(craft, local -> hull.add(craft.logicalPose().transformPosition(local)));
        return nearest(hull, middle(touching));
    }

    private static List<SubLevel> others(ServerSubLevel craft, Collection<? extends SubLevel> parts) {
        List<SubLevel> others = new ArrayList<>();
        var container = SubLevelContainer.getContainer(craft.getLevel());
        if (container == null) return others;
        AABB box = craft.boundingBox().toMojang().inflate(TOUCH);
        for (SubLevel other : container.queryIntersecting(new BoundingBox3d(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ))) {
            if (!other.isRemoved() && !parts.contains(other)) others.add(other);
        }
        return others;
    }

    private static List<Vec3> touching(SubLevel part, List<SubLevel> others) {
        ServerLevel level = (ServerLevel) part.getLevel();
        List<Vec3> touching = new ArrayList<>();
        forEachBlock(part, local -> {
            Vec3 at = part.logicalPose().transformPosition(local);
            if (isSolid(level, at) || isSolid(level, part.lastPose().transformPosition(local)) || others.stream().anyMatch(other -> isSolid(level, other.logicalPose().transformPositionInverse(at)))) {
                touching.add(at);
            }
        });
        return touching;
    }

    static boolean touches(ServerLevel level, RotorDisc rotor) {
        for (int i = 0; i < RIM_POINTS; i++) if (isSolid(level, rotor.rim(i * 2 * Math.PI / RIM_POINTS))) return true;
        return false;
    }

    private static boolean isSolid(ServerLevel level, Vec3 at) {
        AABB reach = AABB.ofSize(at, TOUCH * 2, TOUCH * 2, TOUCH * 2);
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(reach.minX, reach.minY, reach.minZ),
                BlockPos.containing(reach.maxX, reach.maxY, reach.maxZ))) {
            if (!level.hasChunkAt(pos)) continue;
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) continue;
            VoxelShape shape = state.getCollisionShape(level, pos);
            if (!shape.isEmpty() && shape.bounds().move(pos).intersects(reach)) return true;
        }
        return false;
    }

    private static void forEachBlock(SubLevel part, Consumer<Vec3> action) {
        ServerLevel level = (ServerLevel) part.getLevel();
        var box = part.getPlot().getBoundingBox();
        if (box.maxX() < box.minX()) return;
        SectionPos.betweenClosedStream(box.minX() >> 4, box.minY() >> 4, box.minZ() >> 4, box.maxX() >> 4, box.maxY() >> 4, box.maxZ() >> 4)
                .forEach(section -> {
                    if (!level.hasChunk(section.x(), section.z())) return;
                    var chunk = level.getChunk(section.x(), section.z());
                    int index = chunk.getSectionIndexFromSectionY(section.y());
                    if (index < 0 || index >= chunk.getSectionsCount() || chunk.getSection(index).hasOnlyAir()) return;
                    for (BlockPos pos : BlockPos.betweenClosed(
                            Math.max(box.minX(), section.minBlockX()), Math.max(box.minY(), section.minBlockY()), Math.max(box.minZ(), section.minBlockZ()),
                            Math.min(box.maxX(), section.maxBlockX()), Math.min(box.maxY(), section.maxBlockY()), Math.min(box.maxZ(), section.maxBlockZ()))) {
                        if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
                            action.accept(Vec3.atCenterOf(pos));
                        }
                    }
                });
    }

    private static Vec3 middle(List<Vec3> points) {
        Vec3 sum = Vec3.ZERO;
        for (Vec3 point : points) sum = sum.add(point);
        return sum.scale(1.0 / points.size());
    }

    private static Vec3 nearest(List<Vec3> points, Vec3 to) {
        return points.stream().min(Comparator.comparingDouble(to::distanceToSqr)).orElse(null);
    }
}
