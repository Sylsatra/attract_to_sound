package com.example.soundattract.integration.aeronautics;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

final class Leap {
    static final double UNAIDED_HEIGHT = 1.25;
    static final int THROW_RELEASE_TICKS = 5;
    private static final double GRAVITY = 0.08;
    private static final double MAX_SIDE_SPEED = 0.5;
    private static final int MIN_TICKS = 5;
    private static final double HOP = 0.4;

    private final CraftGripEntity grip;
    private final Vec3 from;
    private final GripSelector.Grip to;
    private final int length;
    private int ticks;

    Leap(CraftGripEntity grip, GripSelector.Grip to, Vec3 target, int delay) {
        this.grip = grip;
        this.from = grip.position();
        this.to = to;
        Vec3 way = target.subtract(from);
        double rise = Math.sqrt(2 * Math.max(0, way.y) / GRAVITY);
        this.length = (int) Math.ceil(Math.max(MIN_TICKS, Math.max(rise, way.horizontalDistance() / MAX_SIDE_SPEED)));
        this.ticks = -delay;
    }

    boolean tick(CraftSwarm swarm) {
        if (grip.isRemoved() || !(grip.getFirstPassenger() instanceof Mob mob) || !mob.isAlive()) {
            swarm.cancelReservation(to);
            return true;
        }
        if (++ticks <= 0) return false;
        if (ticks == 1) grip.setLeaping(true);
        double progress = ticks / (double) length;
        if (progress < 1) {
            grip.setPos(along(from, swarm.riderFeet(to, mob), progress));
            return false;
        }
        swarm.cancelReservation(to);
        swarm.hang(mob, to);
        grip.discard();
        return true;
    }

    static Vec3 along(Vec3 from, Vec3 to, double progress) {
        double rise = to.y - from.y;
        double height = rise > HOP ? rise * progress * (2 - progress) : rise * progress + HOP * 4 * progress * (1 - progress);
        return new Vec3(from.x + (to.x - from.x) * progress, from.y + height, from.z + (to.z - from.z) * progress);
    }

    void cancel(CraftSwarm swarm) {
        swarm.cancelReservation(to);
        grip.discard();
    }
}
