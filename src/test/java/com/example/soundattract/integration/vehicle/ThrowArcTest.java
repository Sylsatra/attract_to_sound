package com.example.soundattract.integration.vehicle;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ThrowArcTest {
    private static Vec3 flyFor(Vec3 from, Vec3 speed, int ticks) {
        for (int i = 0; i < ticks; i++) {
            from = from.add(speed);
            speed = new Vec3(speed.x * 0.91, (speed.y - 0.08) * 0.98, speed.z * 0.91);
        }
        return from;
    }

    @Test
    void meetsAMovingTarget() {
        Vec3 from = new Vec3(3, 66, -2);
        Vec3 target = new Vec3(12, 73, 2);
        Vec3 speed = new Vec3(-0.6, 0.05, 0.1);
        ThrowArc arc = ThrowArc.to(from, target, speed, 1.4);
        assertNotNull(arc);
        assertTrue(flyFor(from, arc.speed(), arc.ticks()).distanceTo(target.add(speed.scale(arc.ticks()))) < 1e-6);
        assertTrue(arc.speed().length() <= 1.4);
    }

    @Test
    void risesToTheTargetInsteadOfFallingOntoIt() {
        Vec3 target = new Vec3(4, 9, 0);
        ThrowArc arc = ThrowArc.to(Vec3.ZERO, target, Vec3.ZERO, 1.4);
        assertNotNull(arc);
        for (int i = 0; i <= arc.ticks(); i++) assertTrue(flyFor(Vec3.ZERO, arc.speed(), i).y < target.y + 0.5);
    }

    @Test
    void refusesWhatIsTooFarOrTooFast() {
        assertNull(ThrowArc.to(Vec3.ZERO, new Vec3(60, 10, 0), Vec3.ZERO, 1.4));
        assertNull(ThrowArc.to(Vec3.ZERO, new Vec3(0, 14, 0), Vec3.ZERO, 1.4));
        assertNull(ThrowArc.to(Vec3.ZERO, new Vec3(15, 10, 0), new Vec3(2, 0, 0), 1.4));
    }

    @Test
    void forceFollowsTheHeight() {
        double last = 0;
        for (int height = 3; height <= 9; height += 2) {
            ThrowArc arc = ThrowArc.to(Vec3.ZERO, new Vec3(2, height, 0), Vec3.ZERO, 1.4);
            assertNotNull(arc);
            assertTrue(arc.speed().length() > last, height + " blocks");
            last = arc.speed().length();
            assertTrue(Math.abs(ThrowArc.riseAfter(arc.speed().y, arc.ticks())) < 0.2, "arrives too fast at " + height);
        }
    }

    @Test
    void holdsOnWithoutAJolt() {
        Vec3 from = new Vec3(1.5, -1, 0.5), speed = new Vec3(-0.3, 0.1, 0);
        assertTrue(Flight.easeIn(from, speed, 6, 0).distanceTo(from) < 1e-9);
        assertTrue(Flight.easeIn(from, speed, 6, 6).length() < 1e-9);
        Vec3 before = from;
        for (int tick = 1; tick <= 6; tick++) {
            Vec3 now = Flight.easeIn(from, speed, 6, tick);
            assertTrue(now.distanceTo(before) < 0.6, "tick " + tick);
            before = now;
        }
        assertTrue(Flight.easeIn(from, speed, 6, 5).length() < 0.2);
    }
}
