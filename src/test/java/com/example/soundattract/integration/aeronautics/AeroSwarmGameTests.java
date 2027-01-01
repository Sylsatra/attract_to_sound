package com.example.soundattract.integration.aeronautics;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("soundattract_aeroswarm")
@PrefixGameTestTemplate(false)
public final class AeroSwarmGameTests {
    private AeroSwarmGameTests() {}

    @GameTest(template = "empty", batch = "ride", timeoutTicks = 20000)
    public static void clingersStayWithAMovingCraft(GameTestHelper helper) {
        AeroSwarmScenarios.whenReady(helper, () -> AeroSwarmScenarios.clingersStayWithAMovingCraft(helper));
    }

    @GameTest(template = "empty", batch = "control", timeoutTicks = 20000)
    public static void hoveringCraftStaysUpWithoutClingers(GameTestHelper helper) {
        AeroSwarmScenarios.whenReady(helper, () -> AeroSwarmScenarios.hover(helper, 0));
    }

    @GameTest(template = "empty", batch = "crash", timeoutTicks = 20000)
    public static void clingersSpinAndCrashAHoveringCraft(GameTestHelper helper) {
        AeroSwarmScenarios.whenReady(helper, () -> AeroSwarmScenarios.hover(helper, 12));
    }

    @GameTest(template = "empty", batch = "release", timeoutTicks = 20000)
    public static void releasedMobsGetTheirLivesBack(GameTestHelper helper) {
        AeroSwarmScenarios.whenReady(helper, () -> AeroSwarmScenarios.releasedMobsGetTheirLivesBack(helper));
    }

    @GameTest(template = "empty", batch = "removal", timeoutTicks = 20000)
    public static void removingTheCraftDropsMobsWhereTheyWere(GameTestHelper helper) {
        AeroSwarmScenarios.whenReady(helper, () -> AeroSwarmScenarios.removingTheCraftDropsMobsWhereTheyWere(helper));
    }

    @GameTest(template = "empty", batch = "limit", timeoutTicks = 20000)
    public static void clingerLimitHolds(GameTestHelper helper) {
        AeroSwarmScenarios.whenReady(helper, () -> AeroSwarmScenarios.clingerLimitHolds(helper));
    }

    @GameTest(template = "empty", batch = "chain", timeoutTicks = 20000)
    public static void mobsHangFromEachOther(GameTestHelper helper) {
        AeroSwarmScenarios.whenReady(helper, () -> AeroSwarmScenarios.mobsHangFromEachOther(helper));
    }

    @GameTest(template = "empty", batch = "blast", timeoutTicks = 20000)
    public static void aCrashExplodesWithTheCrashMod(GameTestHelper helper) {
        AeroSwarmScenarios.whenReady(helper, () -> AeroSwarmScenarios.aCrashExplodesWithTheCrashMod(helper));
    }

    @GameTest(template = "empty", batch = "rotorstrike", timeoutTicks = 20000)
    public static void aRotorThatStrikesAWallBreaksBeforeTheCraftExplodes(GameTestHelper helper) {
        AeroSwarmScenarios.whenReady(helper, () -> AeroSwarmScenarios.aRotorThatStrikesAWallBreaksBeforeTheCraftExplodes(helper));
    }

    @GameTest(template = "empty", batch = "wallhit", timeoutTicks = 20000)
    public static void aHardHitWithoutAFallIsACrash(GameTestHelper helper) {
        AeroSwarmScenarios.whenReady(helper, () -> AeroSwarmScenarios.aHardHitWithoutAFallIsACrash(helper));
    }

    @GameTest(template = "empty", batch = "shred", timeoutTicks = 20000)
    public static void aCraftCanLoseItsLastBlocksWhileItBreaksApart(GameTestHelper helper) {
        AeroSwarmScenarios.whenReady(helper, () -> AeroSwarmScenarios.aCraftCanLoseItsLastBlocksWhileItBreaksApart(helper));
    }

    @GameTest(template = "empty", batch = "horde", timeoutTicks = 20000)
    public static void hordePilesUpAndBringsTheCraftDown(GameTestHelper helper) {
        AeroSwarmScenarios.whenReady(helper, () -> AeroSwarmScenarios.hordePilesUpAndBringsTheCraftDown(helper));
    }

    @GameTest(template = "empty", batch = "high", timeoutTicks = 20000)
    public static void hordeIgnoresACraftItCannotReach(GameTestHelper helper) {
        AeroSwarmScenarios.whenReady(helper, () -> AeroSwarmScenarios.hordeIgnoresACraftItCannotReach(helper));
    }

    @GameTest(template = "empty", batch = "escape", timeoutTicks = 20000)
    public static void pileFallsApartWhenTheCraftLeaves(GameTestHelper helper) {
        AeroSwarmScenarios.whenReady(helper, () -> AeroSwarmScenarios.pileFallsApartWhenTheCraftLeaves(helper));
    }

    @GameTest(template = "empty", batch = "hands", timeoutTicks = 20000)
    public static void handsStayOnAThinTiltingHull(GameTestHelper helper) {
        AeroSwarmScenarios.whenReady(helper, () -> AeroSwarmScenarios.handsStayOnAThinTiltingHull(helper));
    }

    @GameTest(template = "empty", batch = "regrip", timeoutTicks = 20000)
    public static void mobsClimbOverWhenTheirHoldBreaks(GameTestHelper helper) {
        AeroSwarmScenarios.whenReady(helper, () -> AeroSwarmScenarios.mobsClimbOverWhenTheirHoldBreaks(helper));
    }

    @GameTest(template = "empty", batch = "wall", timeoutTicks = 20000)
    public static void mobsPressedIntoAWallAreNotLiftedOverIt(GameTestHelper helper) {
        AeroSwarmScenarios.whenReady(helper, () -> AeroSwarmScenarios.mobsPressedIntoAWallAreNotLiftedOverIt(helper));
    }

    @GameTest(template = "empty", batch = "hit", timeoutTicks = 20000)
    public static void hardHitsShakeClingersOff(GameTestHelper helper) {
        AeroSwarmScenarios.whenReady(helper, () -> AeroSwarmScenarios.hardHitsShakeClingersOff(helper));
    }

    @GameTest(template = "empty", batch = "ground", timeoutTicks = 20000)
    public static void mobsPushedIntoTheGroundComeOutOnTop(GameTestHelper helper) {
        AeroSwarmScenarios.whenReady(helper, () -> AeroSwarmScenarios.mobsPushedIntoTheGroundComeOutOnTop(helper));
    }

    @GameTest(template = "empty", batch = "fling", timeoutTicks = 20000)
    public static void hardSpinShakesClingersOff(GameTestHelper helper) {
        AeroSwarmScenarios.whenReady(helper, () -> AeroSwarmScenarios.hardSpinShakesClingersOff(helper));
    }

    @GameTest(template = "empty", batch = "catch", timeoutTicks = 20000)
    public static void aCraftThatCatchesItselfKeepsItsClingers(GameTestHelper helper) {
        AeroSwarmScenarios.whenReady(helper, () -> AeroSwarmScenarios.aCraftThatCatchesItselfKeepsItsClingers(helper));
    }

    @GameTest(template = "empty", batch = "blades", timeoutTicks = 20000)
    public static void fastBladesHurtMobs(GameTestHelper helper) {
        AeroSwarmScenarios.whenReady(helper, () -> AeroSwarmScenarios.fastBladesHurtMobs(helper));
    }

    @GameTest(template = "empty", batch = "noise", timeoutTicks = 20000)
    public static void poweredPropellerIsHeardAtTheCraft(GameTestHelper helper) {
        AeroSwarmScenarios.whenReady(helper, () -> AeroSwarmScenarios.poweredPropellerIsHeardAtTheCraft(helper));
    }
}
