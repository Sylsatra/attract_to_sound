package com.example.soundattract.integration.aeronautics;

import com.example.soundattract.ai.pile.ClingerPose;
import com.example.soundattract.ai.pile.HangingPlace;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3d;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SwarmMathTest {
    private static final Vector3d GRAVITY = new Vector3d(0, -11, 0);

    @Test
    void levelCraftIsPulledStraightDownTowardsTheClingersSide() {
        Vector3d point = new Vector3d();
        Vector3d impulse = new Vector3d();
        SwarmForces.weight(4, new Vector3d(8, 4, 0), new Vector3d(), new Quaterniond(), GRAVITY, 12, 0.05, point, impulse);
        assertTrue(point.equals(new Vector3d(2, 1, 0).mul(SwarmForces.TILT), 1e-9));
        assertTrue(impulse.equals(new Vector3d(0, -6.6, 0), 1e-9));
    }

    @Test
    void pullBuildsUpAndIsLimitedByTheCraftsOwnMass() {
        assertEquals(0, SwarmForces.pullMass(4, 3, 1_000, 0));
        assertEquals(6, SwarmForces.pullMass(4, 3, 1_000, SwarmForces.PULL_RAMP_TICKS / 2), 1e-9);
        assertEquals(12, SwarmForces.pullMass(4, 3, 1_000, 10_000), 1e-9);
        assertEquals(15, SwarmForces.pullMass(12, 3, 25, 10_000), 1e-9);
    }

    @Test
    void rolledCraftIsStillPulledTowardsTheGround() {
        Quaterniond rolled = new Quaterniond().rotateZ(Math.toRadians(90));
        Vector3d impulse = new Vector3d();
        SwarmForces.weight(1, new Vector3d(), new Vector3d(), rolled, GRAVITY, 3, 0.05, new Vector3d(), impulse);
        assertTrue(rolled.transform(new Vector3d(impulse)).equals(new Vector3d(0, -1.65, 0), 1e-9));
    }

    @Test
    void spinBuildsUpWithTimeAndLoadThenStops() {
        double full = SwarmForces.spinAcceleration(1, SwarmForces.SPIN_RAMP_TICKS, 0, 4);
        assertTrue(full > 0);
        assertEquals(full / 2, SwarmForces.spinAcceleration(1, SwarmForces.SPIN_RAMP_TICKS / 2, 0, 4), 1e-9);
        assertTrue(SwarmForces.spinAcceleration(0.05, SwarmForces.SPIN_RAMP_TICKS, 0, 4) < full);
        assertEquals(0, SwarmForces.spinAcceleration(1, SwarmForces.SPIN_RAMP_TICKS, 4, 4));
        assertEquals(0, SwarmForces.spinAcceleration(0, SwarmForces.SPIN_RAMP_TICKS, 0, 4));
    }

    @Test
    void spinFollowsTheWayTheCraftAlreadyTurns() {
        assertTrue(SwarmForces.spinAcceleration(1, 100, -1, 4) < 0);
        assertTrue(SwarmForces.spinAcceleration(1, 100, 1, 4) > 0);
    }

    @Test
    void spinImpulseTurnsTheCraftAroundTheWorldVertical() {
        Quaterniond rolled = new Quaterniond().rotateX(Math.toRadians(90));
        Vector3d impulse = SwarmForces.spinImpulse(2, 0.05, rolled, new Matrix3d().scaling(10), new Vector3d());
        assertTrue(rolled.transform(new Vector3d(impulse)).equals(new Vector3d(0, 1, 0), 1e-9));
    }

    @Test
    void gripsFillNearestFirstAndKeepTheirDistance() {
        List<GripSelector.Grip> grips = new ArrayList<>();
        for (int i = 0; i < 6; i++) grips.add(new GripSelector.Grip(new Vec3(i * 0.5, 0, 0), 0, BlockPos.ZERO, 2));
        List<Vec3> taken = new ArrayList<>();
        for (double expected : new double[]{0, 1, 2}) {
            GripSelector.Grip next = nearest(grips, new Vec3(-5, 0, 0), taken);
            assertEquals(expected, next.feet().x, 1e-9);
            taken.add(next.feet());
        }
        assertNull(nearest(grips, new Vec3(-5, 0, 0), taken));
    }

    private static GripSelector.Grip nearest(List<GripSelector.Grip> grips, Vec3 from, List<Vec3> taken) {
        return GripSelector.next(grips, from, taken, 0.8, 0, RandomSource.create(), grip -> true);
    }

    @Test
    void neighboursHangAtDifferentHeights() {
        Set<Long> heights = new HashSet<>();
        for (int x = 0; x < 20; x++) {
            HangingPlace place = HangingPlace.on(new BlockPos(x, 5, 3), Direction.NORTH, 1);
            assertEquals(place, HangingPlace.on(new BlockPos(x, 5, 3), Direction.NORTH, 1));
            assertTrue(place.drop() >= HangingPlace.HIGHEST && place.drop() <= HangingPlace.LOWEST);
            heights.add(Math.round(place.drop() * 20));
        }
        assertTrue(heights.size() > 5, heights.toString());
    }

    @Test
    void whoeverIsPulledUpBendsTheArms() {
        assertTrue(ClingerPose.armBend(1.35) > ClingerPose.armBend(2) + 1);
        assertTrue(ClingerPose.isOneHanded(9, 1.95), "every third mob hangs by one hand");
        assertTrue(!ClingerPose.isOneHanded(9, 1.4) && !ClingerPose.isOneHanded(7, 1.95));
    }

    @Test
    void nobodyHangsInsideTheMobAbove() {
        List<GripSelector.Grip> grips = List.of(
                new GripSelector.Grip(new Vec3(0, 1, 0), 0, BlockPos.ZERO, 2), new GripSelector.Grip(new Vec3(0, 2, 0), 0, BlockPos.ZERO, 2));
        List<Vec3> taken = List.of(new Vec3(0, 0, 0));
        assertEquals(2, nearest(grips, Vec3.ZERO, taken).feet().y, 1e-9);
    }

    @Test
    void clingersHangByTheirArmsAndTrailBehindASpin() {
        assertEquals(0, ClingerPose.armBend(2), 1e-6);
        assertEquals(0, ClingerPose.legTrail(0), 1e-6);
        assertTrue(ClingerPose.legTrail(20) > 1 && ClingerPose.legTrail(10_000) < Math.PI / 2);
    }

    private static FlightPath path(Vec3... points) {
        FlightPath path = new FlightPath();
        for (int i = 0; i < points.length; i++) path.add(points[i], i * 10);
        return path;
    }

    @Test
    void straightFlightIsGuessedAndTurnsAreNot() {
        Vec3 straight = path(new Vec3(0, 10, 0), new Vec3(4, 9.5, 0), new Vec3(8, 9, 0), new Vec3(12, 8.5, 0), new Vec3(16, 8, 0)).steadyVelocity();
        assertEquals(0.4, straight.x, 1e-9);
        assertEquals(-0.05, straight.y, 1e-9);
        assertNull(path(new Vec3(0, 10, 0), new Vec3(4, 10, 0), new Vec3(8, 10, 0), new Vec3(8, 10, 4), new Vec3(8, 10, 8)).steadyVelocity());
        assertNull(path(new Vec3(0, 10, 0), new Vec3(0.1, 10, 0), new Vec3(0, 10, 0), new Vec3(0.1, 10, 0)).steadyVelocity());
        assertNull(path(new Vec3(0, 10, 0), new Vec3(4, 10, 0)).steadyVelocity());
    }

    @Test
    void landingSpotsMergeAreSavedAndAreForgotten() {
        LandingSpots spots = new LandingSpots();
        for (int i = 0; i < 3; i++) spots.visit(new Vec3(100 + i * 4, 64, 0), i);
        spots.visit(new Vec3(300, 64, 0), 5);
        LandingSpots loaded = LandingSpots.load(spots.save(new net.minecraft.nbt.CompoundTag(), null), null);
        assertEquals(1, loaded.known(3, 10).size());
        assertEquals(2, loaded.known(1, 10).size());
        assertEquals(3, loaded.known(3, 10).getFirst().visits);
        assertEquals(0, loaded.known(1, 10 + LandingSpots.FORGET_AFTER_TICKS).size());
        for (int i = 0; i < 40; i++) spots.visit(new Vec3(i * 100, 64, 500), 10 + i);
        assertEquals(LandingSpots.MAX_SPOTS, spots.known(1, 60).size());
    }
}
