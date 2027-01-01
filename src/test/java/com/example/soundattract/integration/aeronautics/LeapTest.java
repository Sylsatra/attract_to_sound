package com.example.soundattract.integration.aeronautics;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LeapTest {
    @Test
    void aJumpSlowsDownTowardsTheHold() {
        Vec3 to = new Vec3(1, 2.5, 0);
        assertEquals(to, Leap.along(Vec3.ZERO, to, 1));
        double first = Leap.along(Vec3.ZERO, to, 0.25).y;
        double last = to.y - Leap.along(Vec3.ZERO, to, 0.75).y;
        assertTrue(first > 3 * last, first + " " + last);
    }

    @Test
    void aJumpDownStartsWithAHop() {
        Vec3 to = new Vec3(2, -1, 0);
        assertTrue(Leap.along(Vec3.ZERO, to, 0.2).y > 0);
        assertEquals(-1, Leap.along(Vec3.ZERO, to, 1).y, 1e-9);
    }
}
