package com.example.soundattract.ai.pile;

import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PileSurfaceTest {
    @Test
    void climbersWaitUntilSomebodyIsBelowThem() {
        PileSurface surface = new PileSurface(11);
        assertNotNull(surface.hug(new Vec3(5, 0, 0)));
        assertNull(surface.hug(new Vec3(5, 1, 0)));
        surface.clear(true);
        assertEquals(0.5, surface.hug(new Vec3(5, 1, 0)).horizontalDistance(), 1e-9);
    }

    @Test
    void climbersOfAHalfBuiltPileStayCloseToTheBodies() {
        PileLayout pile = new PileLayout(11, 700, RandomSource.create(5));
        List<PileLayout.Slot> built = pile.slots().stream().filter(slot -> slot.ring() <= 1).toList();
        PileSurface surface = new PileSurface(pile.layers());
        built.forEach(surface::add);
        int checked = 0;
        for (PileLayout.Slot slot : pile.slots()) {
            List<Vec3> path = pile.climb(slot);
            for (Vec3 point : path.subList(1, path.size() - 1)) {
                Vec3 at = surface.hug(point);
                if (at == null) continue;
                checked++;
                assertEquals(point.y, at.y);
                assertTrue(built.stream().anyMatch(body -> Math.abs(body.feet().y - at.y) < 1.4
                        && body.feet().subtract(at).horizontalDistance() < 1.3), "in the air at " + at);
            }
        }
        assertTrue(checked > 500);
    }
}
