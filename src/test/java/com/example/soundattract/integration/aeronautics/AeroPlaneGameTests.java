package com.example.soundattract.integration.aeronautics;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("soundattract_aeroplane")
@PrefixGameTestTemplate(false)
public final class AeroPlaneGameTests {
    private AeroPlaneGameTests() {}

    @GameTest(template = "empty", batch = "plane_low", timeoutTicks = 4000)
    public static void lowPassIsIntercepted(GameTestHelper helper) {
        AeroPlaneScenarios.lowPassIsIntercepted(helper);
    }

    @GameTest(template = "empty", batch = "plane_low2", timeoutTicks = 4000)
    public static void secondPlaneIsIntercepted(GameTestHelper helper) {
        AeroPlaneScenarios.secondPlaneIsIntercepted(helper);
    }

    @GameTest(template = "empty", batch = "plane_fast", timeoutTicks = 4000)
    public static void fastPassEscapes(GameTestHelper helper) {
        AeroPlaneScenarios.fastPassEscapes(helper);
    }

    @GameTest(template = "empty", batch = "plane_high", timeoutTicks = 4000)
    public static void highPassEscapes(GameTestHelper helper) {
        AeroPlaneScenarios.highPassEscapes(helper);
    }

    @GameTest(template = "empty", batch = "plane_unpredicted", timeoutTicks = 4000)
    public static void withoutPredictionTheSamePassEscapes(GameTestHelper helper) {
        AeroPlaneScenarios.withoutPredictionTheSamePassEscapes(helper);
    }

    @GameTest(template = "empty", batch = "plane_takeoff_path", timeoutTicks = 4000)
    public static void aTakeOffIsPredicted(GameTestHelper helper) {
        AeroPlaneScenarios.aTakeOffIsPredicted(helper);
    }

    @GameTest(template = "empty", batch = "plane_turn", timeoutTicks = 4000)
    public static void aSharpTurnFreesTheMobs(GameTestHelper helper) {
        AeroPlaneScenarios.aSharpTurnFreesTheMobs(helper);
    }

    @GameTest(template = "empty", batch = "plane_approach", timeoutTicks = 4000)
    public static void landingAtAKnownSpotIsMetThere(GameTestHelper helper) {
        AeroPlaneScenarios.landingAtAKnownSpotIsMetThere(helper);
    }

    @GameTest(template = "empty", batch = "plane_takeoff", timeoutTicks = 4000)
    public static void slowTakeoffIsCaught(GameTestHelper helper) {
        AeroPlaneScenarios.slowTakeoffIsCaught(helper);
    }

    @GameTest(template = "empty", batch = "plane_landing", timeoutTicks = 6000)
    public static void mobsWaitWhereCraftKeepLanding(GameTestHelper helper) {
        AeroPlaneScenarios.mobsWaitWhereCraftKeepLanding(helper);
    }

    @GameTest(template = "empty", batch = "plane_holds", timeoutTicks = 4000)
    public static void everyHoldTouchesThePlane(GameTestHelper helper) {
        AeroPlaneScenarios.everyHoldTouchesThePlane(helper);
    }

    @GameTest(template = "empty", batch = "plane_float", timeoutTicks = 8000)
    public static void nobodyFloatsWithoutAPileBelow(GameTestHelper helper) {
        AeroPlaneScenarios.nobodyFloatsWithoutAPileBelow(helper);
    }
}
