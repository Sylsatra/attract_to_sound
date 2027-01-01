package com.example.soundattract.ai;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class CorridorOrderTest {
    private static final BlockPos TAKEOFF = new BlockPos(0, 64, 0);
    private static final BlockPos LANDING = new BlockPos(4, 64, 0);
    private static final BlockPos EGRESS = new BlockPos(3, 64, 1);

    @Test
    void routeToTheLandingGoesAroundTheEgress() {
        BlockPos egress = new BlockPos(2, 64, 0);
        List<BlockPos> direct = LivingBridgeRouteSearch.findRoute(new Air(), TAKEOFF, LANDING, 0.6D, 1.95D, 512);
        List<BlockPos> around = LivingBridgeRouteSearch.findRoute(new Air(), TAKEOFF, LANDING, 0.6D, 1.95D, 512, egress);
        assertEquals(5, direct.size());
        assertEquals(7, around.size());
        assertFalse(around.contains(egress));
        assertEquals(LANDING, around.get(around.size() - 1));
    }

    @Test
    void routeThroughTheEgressIsRejected() {
        CanonicalFeetCorridor corridor = corridor();
        assertNull(corridor.withCenterline(List.of(TAKEOFF, new BlockPos(1, 64, 0), new BlockPos(2, 64, 0),
                EGRESS, LANDING, EGRESS)));
        assertNull(corridor.withCenterline(List.of(TAKEOFF, new BlockPos(1, 64, 0), LANDING, EGRESS)));
        assertNotNull(corridor.withCenterline(List.of(TAKEOFF, new BlockPos(1, 64, 0), new BlockPos(2, 64, 0),
                new BlockPos(3, 64, 0), LANDING, EGRESS)));
    }

    @Test
    void egressOnTheLineToTheLandingMakesNoCorridor() {
        assertNull(CanonicalFeetCorridor.fromEvidence(dimension(), TAKEOFF,
                LivingWallCoordinator.ConstructionScenario.WALL_LEDGE, evidence(), new BlockPos(2, 64, 0)));
        assertNotNull(CanonicalFeetCorridor.fromEvidence(dimension(), TAKEOFF,
                LivingWallCoordinator.ConstructionScenario.WALL_LEDGE, evidence(), new BlockPos(6, 64, 0)));
    }

    private static CanonicalFeetCorridor corridor() {
        return new CanonicalFeetCorridor(dimension(), LivingWallCoordinator.ConstructionScenario.WALL_LEDGE.name(),
                TAKEOFF, TAKEOFF, LANDING, LANDING, EGRESS, null, List.of(), List.of(), List.of());
    }

    private static ResourceLocation dimension() {
        return ResourceLocation.tryParse("minecraft:overworld");
    }

    private static WallProfileScanner.TargetEvidence evidence() {
        return new WallProfileScanner.TargetEvidence(LANDING, List.of(1L), List.of(), LANDING, LANDING, TAKEOFF, LANDING,
                LivingWallCoordinator.ConstructionScenario.WALL_LEDGE.name(), 1.0D, null);
    }

    private static final class Air implements LivingBridgeRouteSearch.WorldAccess {
        @Override
        public boolean isLoaded(BlockPos position) {
            return true;
        }

        @Override
        public boolean isLava(BlockPos position) {
            return false;
        }

        @Override
        public boolean isBodyClear(BlockPos feet, double bodyWidth, double bodyHeight) {
            return true;
        }

        @Override
        public boolean isTransitionClear(BlockPos from, BlockPos to, double bodyWidth, double bodyHeight) {
            return true;
        }
    }
}
