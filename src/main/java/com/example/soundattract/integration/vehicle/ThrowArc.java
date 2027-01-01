package com.example.soundattract.integration.vehicle;

import net.minecraft.world.phys.Vec3;

public record ThrowArc(Vec3 speed, int ticks, Vec3 meetsAt) {
    public static final double GRAVITY = 0.08;
    public static final double DRAG = 0.91;
    public static final double FALL_DRAG = 0.98;
    private static final int SHORTEST = 6;
    private static final int LONGEST = 30;
    private static final double PACE = 4;

    public static ThrowArc to(Vec3 from, Vec3 target, Vec3 targetSpeed, double maxSpeed) {
        return to(from, target, targetSpeed, maxSpeed, 0);
    }

    public static ThrowArc to(Vec3 from, Vec3 target, Vec3 targetSpeed, double maxSpeed, double arriving) {
        ThrowArc best = null;
        double least = Double.MAX_VALUE;
        for (int ticks = SHORTEST; ticks <= LONGEST; ticks++) {
            Vec3 meeting = target.add(targetSpeed.scale(ticks));
            Vec3 speed = speedFor(meeting.subtract(from), ticks);
            if (speed.lengthSqr() > maxSpeed * maxSpeed) continue;
            double off = riseAfter(speed.y, ticks) - targetSpeed.y - arriving;
            double cost = speed.lengthSqr() + PACE * off * off;
            if (cost < least) {
                least = cost;
                best = new ThrowArc(speed, ticks, meeting);
            }
        }
        return best;
    }

    static double riseAfter(double speed, int ticks) {
        for (int i = 0; i < ticks; i++) speed = (speed - GRAVITY) * FALL_DRAG;
        return speed;
    }

    static Vec3 speedFor(Vec3 way, int ticks) {
        double sideways = (1 - Math.pow(DRAG, ticks)) / (1 - DRAG);
        double upward = (1 - Math.pow(FALL_DRAG, ticks)) / (1 - FALL_DRAG);
        double fallen = 0;
        double falling = 0;
        for (int i = 0; i < ticks; i++) {
            fallen += falling;
            falling = (falling + GRAVITY) * FALL_DRAG;
        }
        return new Vec3(way.x / sideways, (way.y + fallen) / upward, way.z / sideways);
    }
}
