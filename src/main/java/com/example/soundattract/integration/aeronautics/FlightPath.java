package com.example.soundattract.integration.aeronautics;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Deque;

final class FlightPath {
    private static final int SAMPLES = 5;
    private static final int MIN_SAMPLES = 3;
    private static final double MIN_SPEED = 1;
    private static final double STRAIGHT = Math.cos(Math.toRadians(35));

    private record Sample(Vec3 at, int tick) {}

    private final Deque<Sample> samples = new ArrayDeque<>();

    void add(Vec3 at, int tick) {
        if (!samples.isEmpty() && samples.getLast().tick() >= tick) return;
        samples.addLast(new Sample(at, tick));
        if (samples.size() > SAMPLES) samples.removeFirst();
    }

    Vec3 steadyVelocity() {
        if (samples.size() < MIN_SAMPLES) return null;
        Sample[] all = samples.toArray(Sample[]::new);
        Sample middle = all[all.length / 2];
        Vec3 whole = velocity(all[0], all[all.length - 1]);
        if (whole.horizontalDistance() * 20 < MIN_SPEED) return null;
        Vec3 before = velocity(all[0], middle).multiply(1, 0, 1);
        Vec3 after = velocity(middle, all[all.length - 1]).multiply(1, 0, 1);
        if (before.dot(after) < STRAIGHT * before.length() * after.length()) return null;
        return whole;
    }

    private static Vec3 velocity(Sample from, Sample to) {
        return to.at().subtract(from.at()).scale(1.0 / (to.tick() - from.tick()));
    }
}
