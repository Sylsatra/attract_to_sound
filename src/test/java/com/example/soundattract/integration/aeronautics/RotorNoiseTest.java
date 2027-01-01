package com.example.soundattract.integration.aeronautics;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RotorNoiseTest {
    @Test
    void idleOrInvalidThrustIsSilent() {
        assertNull(RotorNoise.of(0, 24, 64, 5, 12));
        assertNull(RotorNoise.of(-5, 24, 64, 5, 12));
        assertNull(RotorNoise.of(Double.NaN, 24, 64, 5, 12));
    }

    @Test
    void halfwayThrustGivesTheMiddleOfTheRange() {
        RotorNoise noise = RotorNoise.of(RotorNoise.HALF_THRUST, 24, 64, 5, 12);
        assertEquals(44, noise.range(), 1e-9);
        assertEquals(8.5, noise.weight(), 1e-9);
    }

    @Test
    void moreThrustIsLouderButNeverAboveTheMaximum() {
        double previous = 0;
        for (double thrust : new double[]{1, 100, 1_000, 10_000, 1e12}) {
            RotorNoise noise = RotorNoise.of(thrust, 24, 64, 5, 12);
            assertTrue(noise.range() > previous && noise.range() <= 64);
            assertTrue(noise.weight() >= 5 && noise.weight() <= 12);
            previous = noise.range();
        }
    }

    @Test
    void swappedLimitsStillGiveASaneResult() {
        RotorNoise noise = RotorNoise.of(1e12, 64, 24, 12, 5);
        assertEquals(64, noise.range(), 1e-3);
        assertEquals(12, noise.weight(), 1e-3);
    }
}
