package com.example.soundattract.integration.aeronautics;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TurnPathTest {
    private static Vec3 onCircle(double tick) {
        return new Vec3(30 * Math.cos(tick * 0.4 / 30), 90, 30 * Math.sin(tick * 0.4 / 30));
    }

    @Test
    void followsACircleAllTheWayRound() {
        TurnPath path = new TurnPath();
        for (int tick = 0; tick <= 60; tick += 10) path.add(onCircle(tick), tick);
        Vec3[] way = path.ahead(20, 12);
        for (int i = 0; i < way.length; i++) {
            assertTrue(way[i].subtract(onCircle(60 + i * 20)).horizontalDistance() < 1.5, "step " + i + " is at " + way[i]);
        }
    }

    @Test
    void goesStraightOn() {
        TurnPath path = new TurnPath();
        for (int tick = 0; tick <= 40; tick += 10) path.add(new Vec3(tick * 0.5, 80, 3), tick);
        assertEquals(20 + 0.5 * 100, path.ahead(20, 5)[5].x, 1e-6);
        assertEquals(3, path.ahead(20, 5)[5].z, 1e-6);
    }

    @Test
    void staysWhereItHovers() {
        TurnPath path = new TurnPath();
        for (int tick = 0; tick <= 40; tick += 10) path.add(new Vec3(0.1 * (tick / 10 % 2), 80, 0), tick);
        assertEquals(0, path.ahead(20, 5)[5].subtract(path.ahead(20, 5)[0]).length(), 1e-9);
        assertEquals(Vec3.ZERO, path.heading());
    }
}
