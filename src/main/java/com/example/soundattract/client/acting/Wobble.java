package com.example.soundattract.client.acting;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

final class Wobble {
    private static final double IDLE = 0.035;
    private static final double SHAKEN = 0.11;
    private static final double SHAKE_RADIUS = 4;
    private static final int SHAKE_TICKS = 30;
    private static final int MAX_SHAKES = 24;
    private static final double ROOM = 0.2;

    private record Shake(Vec3 at, double strength, double time) {}

    private static final List<Shake> SHAKES = new ArrayList<>();

    private Wobble() {}

    static void shake(Vec3 at, double strength, double time) {
        SHAKES.removeIf(shake -> time - shake.time > SHAKE_TICKS || time < shake.time || shake.at.distanceToSqr(at) < 0.25);
        if (SHAKES.size() < MAX_SHAKES) SHAKES.add(new Shake(at, strength, time));
    }

    static void clear() {
        SHAKES.clear();
    }

    static double strengthAt(Vec3 at, double time) {
        double shaken = 0;
        for (Shake shake : SHAKES) {
            double age = time - shake.time, distance = shake.at.distanceTo(at);
            if (age < 0 || age > SHAKE_TICKS || distance > SHAKE_RADIUS) continue;
            shaken = Math.max(shaken, shake.strength * (1 - age / SHAKE_TICKS) * (1 - distance / SHAKE_RADIUS));
        }
        return IDLE + SHAKEN * shaken;
    }

    static boolean hasRoom(Entity mob) {
        AABB box = mob.getBoundingBox().inflate(ROOM, 0, ROOM).expandTowards(0, -ROOM, 0);
        return com.example.soundattract.ai.pile.PillarMound.isClearOfBlocks(mob.level(), null, box);
    }

    static Vec3 offset(Vec3 at, double time, double strength) {
        double along = at.x * 0.45 + at.z * 0.45 + at.y * 0.35;
        double x = 0.65 * Math.sin(time * 0.11 + along) + 0.35 * Math.sin(time * 0.29 - along * 1.7);
        double z = 0.65 * Math.cos(time * 0.09 - along) + 0.35 * Math.sin(time * 0.31 + along * 1.4);
        double y = 0.5 * Math.sin(time * 0.17 + along * 1.2);
        return new Vec3(x, y, z).scale(strength);
    }
}
