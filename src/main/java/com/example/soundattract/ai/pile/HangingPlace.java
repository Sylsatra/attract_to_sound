package com.example.soundattract.ai.pile;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

public record HangingPlace(double drop, double aside, float turn) {
    public static final double LOWEST = 2.0;
    public static final double HIGHEST = 1.35;
    public static final double HEAD_CLEAR = 1.95;
    private static final double MAX_ASIDE = 0.18;
    private static final double HANDS = 0.3;
    private static final double ARM_REACH = 0.38;
    private static final float MAX_TURN = 12;

    public static HangingPlace on(BlockPos block, Direction side, double width) {
        RandomSource random = RandomSource.create(Mth.getSeed(block) + side.ordinal() * 7919L);
        return new HangingPlace(Mth.lerp(random.nextDouble(), HIGHEST, LOWEST),
                (random.nextDouble() * 2 - 1) * Mth.clamp(width / 2 - HANDS, 0, MAX_ASIDE), (random.nextFloat() * 2 - 1) * MAX_TURN);
    }

    public static boolean isTouched(VoxelShape block, Vec3 hands) {
        return block.closestPointTo(hands).filter(point -> point.distanceTo(hands) <= ARM_REACH).isPresent();
    }
}
