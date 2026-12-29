package com.example.soundattract.ai;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import java.util.Map;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import com.example.soundattract.testing.GameTestHolder;
import com.example.soundattract.testing.PrefixGameTestTemplate;

@GameTestHolder("soundattract_contention")
@PrefixGameTestTemplate(false)
public final class LivingBridgeContentionGameTests {
    @GameTest(template = "empty")
    public void wallTiltOnlyExemptsLandingSupport(GameTestHelper helper) {
        BlockPos landingFeet = helper.absolutePos(new BlockPos(5, 10, 5));
        require(LivingWallCoordinator.allowsTiltLandingSupportContact(landingFeet, landingFeet.below()),
                "the block directly under the final landing must remain valid support contact");
        require(!LivingWallCoordinator.allowsTiltLandingSupportContact(landingFeet, landingFeet.west())
                        && !LivingWallCoordinator.allowsTiltLandingSupportContact(landingFeet, landingFeet.above())
                        && !LivingWallCoordinator.allowsTiltLandingSupportContact(landingFeet, landingFeet.offset(1, -2, 1))
                        && !LivingWallCoordinator.allowsTiltLandingSupportContact(null, landingFeet)
                        && !LivingWallCoordinator.allowsTiltLandingSupportContact(landingFeet, null),
                "a wall, ledge, or nearby block must still block the mob body during tilt");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public void nearbyFormationsForOneThreatAreaAreForcedIntoOneCohort(GameTestHelper helper) {
        require(LivingWallCoordinator.sameThreatAreaForContention(
                        new BlockPos(8, 8, 8), new BlockPos(1, 0, 1),
                        new BlockPos(11, 11, 11), new BlockPos(8, 0, 1)),
                "nearby bridge plans for one four-block threat area must consolidate even with a large roster");
        require(!LivingWallCoordinator.sameThreatAreaForContention(
                        new BlockPos(8, 8, 8), new BlockPos(1, 0, 1),
                        new BlockPos(20, 8, 8), new BlockPos(8, 0, 1)),
                "bridge plans for a different threat area must remain independently admissible");
        require(!LivingWallCoordinator.sameThreatAreaForContention(
                        new BlockPos(8, 8, 8), new BlockPos(1, 0, 1),
                        new BlockPos(11, 11, 11), new BlockPos(10, 0, 1)),
                "distant bridge pivots must not be forced together solely by a shared threat area");
        require(LivingWallCoordinator.withinAssemblySurveyShortcut(
                        new net.minecraft.world.phys.Vec3(5.5D, -59.0D, 11.5D), new BlockPos(7, -59, 11)),
                "nearby workers already standing on the assembly floor may skip a path survey");
        require(!LivingWallCoordinator.withinAssemblySurveyShortcut(
                        new net.minecraft.world.phys.Vec3(6.5D, -56.375D, 11.9D), new BlockPos(7, -59, 11)),
                "a zombie stacked above the floor must be path-surveyed before it is accepted as reachable");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public void wallTiltArcKeepsAdjacentLayersWithinBodyContact(GameTestHelper helper) {
        int layerCount = 7;
        double verticalDelta = 6.0D;
        double minimumBodyHeight = 1.95D;
        double sourceSpacing = 1.90D;
        double amplitude = LivingWallCoordinator.boundedWallTiltArcAmplitude(
                verticalDelta, layerCount, minimumBodyHeight);
        for (int progressStep = 0; progressStep <= 100; progressStep++) {
            double progress = progressStep / 100.0D;
            for (int lowerLayer = 0; lowerLayer < layerCount - 1; lowerLayer++) {
                double lowerLayerProgress = lowerLayer / (double) (layerCount - 1);
                double upperLayerProgress = (lowerLayer + 1) / (double) (layerCount - 1);
                double lowerStart = lowerLayer * sourceSpacing;
                double upperStart = (lowerLayer + 1) * sourceSpacing;
                double lowerEnd = lowerLayer * verticalDelta / (layerCount - 1)
                        + Math.sin(lowerLayerProgress * Math.PI) * amplitude;
                double upperEnd = (lowerLayer + 1) * verticalDelta / (layerCount - 1)
                        + Math.sin(upperLayerProgress * Math.PI) * amplitude;
                double lowerY = lowerStart + (lowerEnd - lowerStart) * progress;
                double upperY = upperStart + (upperEnd - upperStart) * progress;
                require(upperY - lowerY <= minimumBodyHeight + 0.0801D,
                        "wall tilt must preserve vertical body contact throughout the rotation");
            }
        }
        helper.succeed();
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    @GameTest(template = "empty")
    public void assembledBridgeWorkerIsPromotedToNextLayerIntake(GameTestHelper helper) throws Exception {
        LivingWallCoordinatorGameTests.Fixture fixture = null;
        try {
            fixture = LivingWallCoordinatorGameTests.newFixture(helper, "assembledBridgeWorkerIsPromotedToNextLayerIntake");
            var level = fixture.level();
            var worker = fixture.worker();
            var formation = fixture.formation();
            var ticket = fixture.assignment();
            ticket.state = LivingWallCoordinator.MobTicketState.ASSEMBLED;
            worker.setPos(Vec3.atBottomCenterOf(ticket.assemblySlot));
            getMap(formation, "assemblySlotOwners").put(ticket.assemblySlot, worker.getUUID());
            getMap(formation, "assemblySlotAssignments").put(worker.getUUID(), ticket.assemblySlot);

            var promote = LivingWallCoordinator.class.getDeclaredMethod("grantReadyAssembledIntakeTickets",
                    net.minecraft.server.level.ServerLevel.class, formation.getClass(), long.class);
            promote.setAccessible(true);
            promote.invoke(null, level, formation, level.getGameTime());

            helper.assertTrue(ticket.state == LivingWallCoordinator.MobTicketState.MOVING_TO_FEEDER,
                    "a current assembled worker with available next-layer capacity must receive an intake ticket");
            helper.assertTrue(worker.getUUID().equals(getField(formation, "activeIntakeWorkerId")),
                    "the promoted worker must own the formation's active intake slot");
            helper.assertTrue(ticket.intakeWindow != null,
                    "intake promotion must preserve the selected feeder window on its ticket");
            helper.succeed();
        } finally {
            LivingWallCoordinatorGameTests.cleanupFixture(fixture, null);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<Object, Object> getMap(Object owner, String name) throws ReflectiveOperationException {
        var field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return (Map<Object, Object>) field.get(owner);
    }

    private static Object getField(Object owner, String name) throws ReflectiveOperationException {
        var field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner);
    }

    @GameTest(template = "empty")
    public void assemblySurveyRequiresSupportAndDoesNotReuseProximityAfterTakeoff(GameTestHelper helper) throws Exception {
        var fixture = LivingWallCoordinatorGameTests.newFixture(helper, "assemblySurveySupport");
        try {
            var survey = LivingWallCoordinator.class.getDeclaredMethod("hasReachableSurvey", ServerLevel.class,
                    fixture.formation().getClass(), Mob.class, BlockPos.class, long.class);
            survey.setAccessible(true);
            var stateMethod = LivingWallCoordinator.class.getDeclaredMethod("state", ServerLevel.class);
            stateMethod.setAccessible(true);
            Object state = stateMethod.invoke(null, fixture.level());
            var budget = state.getClass().getDeclaredField("pathSurveysRemaining");
            budget.setAccessible(true);
            int previousBudget = budget.getInt(state);
            budget.setInt(state, 0);
            try {
                Mob worker = fixture.worker();
                BlockPos slot = fixture.assignment().assemblySlot;
                Vec3 center = Vec3.atBottomCenterOf(slot);
                long now = fixture.level().getGameTime();
                worker.setPos(center.add(-1.0D, 2.625D, 0.4D));
                require(worker.position().distanceToSqr(center) < 9.0D,
                        "the incident position must fit inside the old three-block radius");
                require(!(boolean) survey.invoke(null, fixture.level(), fixture.formation(), worker, slot, now),
                        "the airborne incident pose must require a real path survey");

                Vec3 standing = center.add(-1.0D, 0.0D, 0.4D);
                Vec3 jumping = standing.add(0.0D, 0.5D, 0.0D);
                worker.setPos(jumping);
                require(!(boolean) survey.invoke(null, fixture.level(), fixture.formation(), worker, slot, now),
                        "an unsupported worker inside the proximity envelope must spend real path budget");

                worker.setPos(standing);
                BlockPos standingBlock = worker.blockPosition();
                require((boolean) survey.invoke(null, fixture.level(), fixture.formation(), worker, slot, now),
                        "a supported worker near the assembly slot may proceed without spending path budget");

                worker.setPos(jumping);
                require(standingBlock.equals(worker.blockPosition()),
                        "takeoff must occur within the same cache source block");
                require(!(boolean) survey.invoke(null, fixture.level(), fixture.formation(), worker, slot, now),
                        "standing proximity must no longer count after the same worker takes off");

                worker.setPos(standing);
                require((boolean) survey.invoke(null, fixture.level(), fixture.formation(), worker, slot, now),
                        "a supported worker may use proximity again after returning to the floor");
            } finally {
                budget.setInt(state, previousBudget);
            }
            helper.succeed();
        } finally {
            LivingWallCoordinatorGameTests.cleanupFixture(fixture, null);
        }
    }

    @GameTest(template = "empty")
    public void safeExistingThreatRouteSkipsBridgeTargetScan(GameTestHelper helper) throws Exception {
        ServerLevel level = helper.getLevel();
        for (int x = 1; x <= 8; x++) {
            for (int z = 1; z <= 5; z++) helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        }
        Mob worker = helper.spawn(EntityType.ZOMBIE, 2.5F, 1.0F, 2.5F);
        worker.setNoAi(true);
        worker.setPersistenceRequired();
        BlockPos threat = helper.absolutePos(new BlockPos(6, 1, 2));

        Method findTargets = LivingWallCoordinator.class.getDeclaredMethod("findClusterTargets",
                ServerLevel.class, List.class, BlockPos.class);
        findTargets.setAccessible(true);
        List<?> firstScan = (List<?>) findTargets.invoke(null, level, List.of(worker), threat);
        helper.assertTrue(firstScan.isEmpty(), "a safe walkable route to the threat should suppress bridge scanning");

        Method stateMethod = LivingWallCoordinator.class.getDeclaredMethod("state", ServerLevel.class);
        stateMethod.setAccessible(true);
        Object state = stateMethod.invoke(null, level);
        Field routeCacheField = state.getClass().getDeclaredField("safeThreatRoutes");
        routeCacheField.setAccessible(true);
        Map<?, ?> routeCache = (Map<?, ?>) routeCacheField.get(state);
        helper.assertTrue(!routeCache.isEmpty(), "the safe threat route result should be cached");

        List<?> cachedScan = (List<?>) findTargets.invoke(null, level, List.of(worker), threat);
        helper.assertTrue(cachedScan.isEmpty(), "the cached safe route should keep bridge scanning suppressed");
        helper.succeed();
    }
}
