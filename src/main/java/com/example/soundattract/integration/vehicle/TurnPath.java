package com.example.soundattract.integration.vehicle;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Guesses where a vehicle will be while it keeps its speed and goes on turning as it does now. Heights are ignored. */
final class TurnPath {
    private static final int SAMPLES = 5;
    /** Blocks per tick below which it stands. */
    private static final double STANDING = 0.05;
    /** Radians per tick. Less is a vehicle swaying on a straight way, more is one tumbling about. */
    private static final double MIN_TURN = 0.003;
    private static final double MAX_TURN = 0.08;

    private record Sample(Vec3 at, int tick) {}

    private final List<Sample> samples = new ArrayList<>();

    void add(Vec3 at, int tick) {
        if (!samples.isEmpty() && samples.get(samples.size() - 1).tick() >= tick) return;
        samples.add(new Sample(at, tick));
        if (samples.size() > SAMPLES) samples.remove(0);
    }

    /** Blocks per tick over the last second. */
    private Vec3 velocity(int from, int to) {
        Sample first = samples.get(from);
        Sample last = samples.get(to);
        return last.at().subtract(first.at()).multiply(1, 0, 1).scale(1.0 / (last.tick() - first.tick()));
    }

    private Vec3 speed() {
        int last = samples.size() - 1;
        return last < 1 ? Vec3.ZERO : velocity(Math.max(0, last - 2), last);
    }

    /** The direction it was last seen going in, or zero while it stands. */
    Vec3 heading() {
        Vec3 speed = speed();
        return speed.length() < STANDING ? Vec3.ZERO : speed.normalize();
    }

    /** Radians per tick, positive from the x axis towards the z axis. */
    double turn() {
        if (samples.size() < SAMPLES) return 0;
        Vec3 before = velocity(0, 2);
        Vec3 now = velocity(2, 4);
        if (before.length() < STANDING || now.length() < STANDING) return 0;
        double angle = Math.atan2(before.x * now.z - before.z * now.x, before.dot(now));
        double turn = angle * 2 / (samples.get(4).tick() - samples.get(0).tick());
        return Math.abs(turn) < MIN_TURN ? 0 : Mth.clamp(turn, -MAX_TURN, MAX_TURN);
    }

    /** Its place now and after each step. */
    Vec3[] ahead(int stepTicks, int steps) {
        if (samples.isEmpty()) return new Vec3[0];
        Vec3[] way = new Vec3[steps + 1];
        way[0] = samples.get(samples.size() - 1).at();
        Vec3 speed = speed();
        if (speed.length() < STANDING) speed = Vec3.ZERO;
        double turn = turn();
        double angle = Math.atan2(speed.z, speed.x) + turn * (10 + stepTicks / 2.0);
        double chord = turn == 0 ? stepTicks : 2 * Math.sin(turn * stepTicks / 2) / turn;
        for (int i = 1; i <= steps; i++) {
            way[i] = way[i - 1].add(Math.cos(angle) * speed.length() * chord, 0, Math.sin(angle) * speed.length() * chord);
            angle += turn * stepTicks;
        }
        return way;
    }
}
