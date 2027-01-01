package com.example.soundattract.ai;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BridgeMotionTest {
    @Test
    void aPillarFallsFasterTheFurtherItLeans() {
        for (double angle : new double[]{0.3, 0.8, 1.57, 2.4}) {
            assertEquals(0, LivingWallCoordinator.toppleProgress(0, angle), 1e-9);
            assertTrue(LivingWallCoordinator.toppleProgress(1, angle) == 1, "the bridge would never land");
            double before = 0, step = 0;
            for (int tick = 1; tick <= 60; tick++) {
                double now = LivingWallCoordinator.toppleProgress(tick / 60.0, angle);
                assertTrue(now - before > step, "slower at " + tick);
                step = now - before;
                before = now;
            }
        }
        assertTrue(LivingWallCoordinator.toppleProgress(0.5, Math.PI / 2) < 0.2);
    }

    @Test
    void aBridgeSagsMostUnderItsLoadAndNeverMoreThanThereIsRoomFor() {
        assertEquals(0, LivingWallCoordinator.loadShare(0.5, List.of()));
        List<Double> few = List.of(0.3), many = List.of(0.2, 0.3, 0.3, 0.4, 0.5, 0.6, 0.9);
        assertTrue(LivingWallCoordinator.loadShare(0.3, few) > LivingWallCoordinator.loadShare(0.6, few));
        for (int i = 0; i <= 20; i++) {
            double at = i / 20.0;
            assertTrue(LivingWallCoordinator.loadShare(at, many) <= 4 * at * (1 - at) + 1e-9);
            if (i > 0 && i < 20) assertTrue(LivingWallCoordinator.loadShare(at, many) > LivingWallCoordinator.loadShare(at, few));
        }
    }
}
