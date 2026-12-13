package com.example.soundattract.ai;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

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
}
