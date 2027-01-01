package com.example.soundattract.ai.pile;

import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PileLayoutTest {
    @Test
    void bodiesMatchTheHeightsPromisedInTheConfig() {
        assertEquals(40, PileLayout.bodiesFor(9));
        for (int layers = 1; layers < 20; layers++) {
            assertEquals(PileLayout.bodiesFor(layers), new PileLayout(layers, 0, RandomSource.create(1)).slots().size());
        }
    }

    @Test
    void enoughLayersAreChosenToReachTheGrip() {
        for (double grip = 0; grip < 20; grip += 0.3) {
            int layers = PileLayout.layersFor(grip);
            assertTrue(new PileLayout(layers, 0, RandomSource.create(1)).topHeight() + PileLayout.LEAP_HEIGHT >= grip - 1e-9);
        }
    }

    @Test
    void pileIsWiderBelowThanAbove() {
        List<PileLayout.Slot> slots = new PileLayout(9, 40, RandomSource.create(1)).slots();
        assertTrue(slots.get(0).feet().horizontalDistance() > slots.get(slots.size() - 1).feet().horizontalDistance() + 0.3);
        assertTrue(slots.get(0).feet().y < 1 && slots.get(slots.size() - 1).feet().y > 7);
    }

    @Test
    void climbersGoUpTheOutsideInSmallSteps() {
        PileLayout layout = new PileLayout(9, 40, RandomSource.create(1));
        PileLayout.Slot top = layout.slots().get(layout.slots().size() - 1);
        List<Vec3> path = layout.climb(top);
        assertEquals(0, path.get(0).y);
        assertEquals(top.feet(), path.get(path.size() - 1));
        for (int i = 1; i < path.size(); i++) assertTrue(path.get(i).distanceTo(path.get(i - 1)) < 1.6);
    }

    @Test
    void heapAroundAPillarUsesEveryBodyAndTapers() {
        for (int bodies = 6; bodies < 80; bodies++) {
            List<PileLayout.Slot> slots = PileLayout.around(10, bodies, RandomSource.create(1)).slots();
            assertEquals(bodies, slots.size());
            int below = Integer.MAX_VALUE;
            for (int half = 0; half < 2; half++) {
                int from = half * 5;
                int count = (int) slots.stream().filter(slot -> slot.layer() >= from && slot.layer() < from + 5).count();
                assertTrue(count < below);
                below = count;
            }
        }
    }

    @Test
    void heapsAtAWallAreHalfAConeWithoutGaps() {
        for (int layers = 6; layers <= 18; layers++) {
            List<PileLayout.Slot> slots = PileLayout.against(layers, Math.PI, RandomSource.create(1)).slots();
            assertTrue(slots.stream().allMatch(slot -> slot.feet().x < 0.1), "a body is behind the wall");
            for (PileLayout.Slot slot : slots) {
                assertTrue(slot.layer() == 0 || slots.stream().anyMatch(below -> below.layer() == slot.layer() - 1
                        && below.feet().subtract(slot.feet()).horizontalDistance() < 1.2), layers + " layers have a body in the air");
            }
            int top = layers - 1;
            int bottom = (int) slots.stream().filter(slot -> slot.layer() == 0).count();
            assertTrue(bottom >= slots.stream().filter(slot -> slot.layer() == top).count() * 3, layers + " layers have only " + bottom + " at the bottom");
        }
    }

    @Test
    void lowPilesOfABigHordeAreMounds() {
        for (int layers = 1; layers <= 6; layers++) {
            List<PileLayout.Slot> slots = new PileLayout(layers, 40, RandomSource.create(1)).slots();
            assertTrue(slots.size() >= 24 && slots.size() <= 40, layers + " layers hold " + slots.size());
            for (int layer = 1; layer < layers; layer++) {
                int at = layer;
                assertTrue(slots.stream().filter(slot -> slot.layer() == at).count()
                        <= slots.stream().filter(slot -> slot.layer() == at - 1).count());
            }
        }
    }

    @Test
    void spareBodiesWidenTheLowerLayersOnly() {
        PileLayout wide = new PileLayout(7, 60, RandomSource.create(1));
        assertTrue(wide.slots().size() > PileLayout.bodiesFor(7) && wide.slots().size() <= 60);
        assertTrue(wide.footprint() > new PileLayout(7, 0, RandomSource.create(1)).footprint() + 0.5);
        assertTrue(wide.slots().stream().filter(slot -> !slot.isCore()).allMatch(slot -> slot.layer() < 4));
        assertEquals(PileLayout.bodiesFor(7), wide.slots().stream().filter(PileLayout.Slot::isCore).count());
    }

    @Test
    void aVeryBigHordeMakesAWideSlope() {
        PileLayout pile = new PileLayout(11, 700, RandomSource.create(5));
        assertTrue(pile.slots().size() > 250, pile.slots().size() + " bodies");
        double[] width = new double[11];
        for (PileLayout.Slot slot : pile.slots()) width[slot.layer()] = Math.max(width[slot.layer()], slot.feet().horizontalDistance());
        for (int layer = 1; layer < 11; layer++) assertTrue(width[layer] <= width[layer - 1] + 0.3, "layer " + layer + " hangs over");
        assertTrue(width[0] > 4.5, "only " + width[0] + " blocks wide");
    }
}
