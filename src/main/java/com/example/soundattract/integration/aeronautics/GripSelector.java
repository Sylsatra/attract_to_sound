package com.example.soundattract.integration.aeronautics;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Predicate;

final class GripSelector {
    private static final double BODY_HEIGHT = 1.8;

    /** Positions are in plot space. {@code host} is the mob to hold on to, or null for the hull. */
    record Grip(Vec3 feet, float yaw, BlockPos hold, double drop, CraftGripEntity host) {
        Grip(Vec3 feet, float yaw, BlockPos hold, double drop) {
            this(feet, yaw, hold, drop, null);
        }
    }

    private GripSelector() {}

    static Grip next(List<Grip> grips, Vec3 from, List<Vec3> taken, double spacing, double pickiness, RandomSource random,
                     Predicate<Grip> usable) {
        Grip best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Grip grip : grips) {
            double distance = grip.feet().distanceToSqr(from) + random.nextDouble() * pickiness;
            if (distance < bestDistance && isFree(grip.feet(), taken, spacing * spacing) && usable.test(grip)) {
                best = grip;
                bestDistance = distance;
            }
        }
        return best;
    }

    private static boolean isFree(Vec3 feet, List<Vec3> taken, double spacingSqr) {
        for (Vec3 other : taken) {
            if (Math.abs(other.y - feet.y) < BODY_HEIGHT
                    && other.subtract(feet).horizontalDistanceSqr() < spacingSqr) return false;
        }
        return true;
    }
}
