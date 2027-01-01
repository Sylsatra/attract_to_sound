package com.example.soundattract.integration.aeronautics;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** World coordinates. Unit axis; spin in radians per second, right-handed. */
final class RotorDisc {
    private static final double HALF_BLOCK = 0.5;

    private final Vec3 hub;
    private final Vec3 axis;
    private final Vec3 zero;
    private final Vec3 quarter;
    private final double spin;
    private final double radius;
    private final double[][] blocks;

    private RotorDisc(Vec3 hub, Vec3 axis, double spin, double radius, List<Vec3> blocks) {
        this.hub = hub;
        this.axis = axis;
        this.spin = spin;
        zero = axis.cross(Math.abs(axis.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0)).normalize();
        quarter = axis.cross(zero);
        if (blocks == null) {
            this.radius = radius;
            this.blocks = null;
            return;
        }
        this.blocks = new double[blocks.size()][];
        double most = 0;
        for (int i = 0; i < this.blocks.length; i++) {
            double[] at = around(blocks.get(i));
            this.blocks[i] = at;
            most = Math.max(most, at[1]);
        }
        this.radius = most + HALF_BLOCK;
    }

    static RotorDisc ofBlocks(Vec3 hub, Vec3 axis, double spin, List<Vec3> blocks) {
        return new RotorDisc(hub, axis, spin, 0, blocks);
    }

    static RotorDisc full(Vec3 hub, Vec3 axis, double spin, double radius) {
        return new RotorDisc(hub, axis, spin, radius, null);
    }

    double radius() {
        return radius;
    }

    Vec3 rim(double angle) {
        return hub.add(zero.scale(Math.cos(angle) * radius)).add(quarter.scale(Math.sin(angle) * radius));
    }

    double tipSpeed() {
        return Math.abs(spin) * radius;
    }

    private double[] around(Vec3 at) {
        Vec3 way = at.subtract(hub);
        double x = way.dot(zero), y = way.dot(quarter);
        return new double[]{way.dot(axis), Math.sqrt(x * x + y * y), Math.atan2(y, x)};
    }

    double speedThrough(AABB body, double seconds) {
        double tall = body.getYsize() / 2, wide = (body.getXsize() + body.getZsize()) / 4, upright = Math.abs(axis.y);
        double along = tall * upright + wide * (1 - upright), across = wide * upright + tall * (1 - upright);
        double[] at = around(body.getCenter());
        double speed = Math.abs(spin) * Math.min(at[1], radius);
        if (at[1] > radius + across) return 0;
        if (blocks == null) return Math.abs(at[0]) <= HALF_BLOCK + along ? speed : 0;
        double sweep = Math.abs(spin) * seconds / 2 + (HALF_BLOCK + across) / Math.max(at[1], HALF_BLOCK);
        for (double[] block : blocks) {
            if (Math.abs(block[0] - at[0]) <= HALF_BLOCK + along && Math.abs(block[1] - at[1]) <= HALF_BLOCK + across
                    && Math.abs(Mth.wrapDegrees(Math.toDegrees(block[2] - at[2]))) <= Math.toDegrees(sweep)) return speed;
        }
        return 0;
    }

    Vec3 heading(Vec3 at) {
        return axis.cross(at.subtract(hub)).normalize().scale(Math.signum(spin));
    }

    AABB bounds() {
        double x = Math.sqrt(1 - axis.x * axis.x) * radius, y = Math.sqrt(1 - axis.y * axis.y) * radius, z = Math.sqrt(1 - axis.z * axis.z) * radius;
        double low = 0, high = 0;
        if (blocks != null) {
            for (double[] block : blocks) {
                low = Math.min(low, block[0]);
                high = Math.max(high, block[0]);
            }
        }
        return new AABB(hub.add(axis.scale(low)), hub.add(axis.scale(high))).inflate(x + 1, y + 1, z + 1);
    }
}
