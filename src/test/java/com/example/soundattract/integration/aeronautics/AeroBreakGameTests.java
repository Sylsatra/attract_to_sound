package com.example.soundattract.integration.aeronautics;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("soundattract_aerobreak")
@PrefixGameTestTemplate(false)
public final class AeroBreakGameTests {
    private AeroBreakGameTests() {}

    @GameTest(template = "empty", batch = "break_hanging", timeoutTicks = 4000)
    public static void hangingMobsTearTheHullApart(GameTestHelper helper) {
        AeroBreakScenarios.hangingMobsTearTheHullApart(helper);
    }

    @GameTest(template = "empty", batch = "break_parked", timeoutTicks = 4000)
    public static void parkedPlaneIsBrokenForThePilotAboard(GameTestHelper helper) {
        AeroBreakScenarios.parkedPlaneIsBrokenForThePilotAboard(helper);
    }

    @GameTest(template = "empty", batch = "break_griefing", timeoutTicks = 4000)
    public static void mobGriefingOffProtectsCraft(GameTestHelper helper) {
        AeroBreakScenarios.mobGriefingOffProtectsCraft(helper);
    }

    @GameTest(template = "empty", batch = "break_off", timeoutTicks = 4000)
    public static void breakingIsOffByDefault(GameTestHelper helper) {
        AeroBreakScenarios.breakingIsOffByDefault(helper);
    }

    @GameTest(template = "empty", batch = "break_quiet", timeoutTicks = 4000)
    public static void quietParkedPlaneIsLeftAlone(GameTestHelper helper) {
        AeroBreakScenarios.quietParkedPlaneIsLeftAlone(helper);
    }

    @GameTest(template = "empty", batch = "break_sound", timeoutTicks = 4000)
    public static void aSoundAtAParkedPlaneGetsItHit(GameTestHelper helper) {
        AeroBreakScenarios.aSoundAtAParkedPlaneGetsItHit(helper);
    }

    @GameTest(template = "empty", batch = "break_split", timeoutTicks = 4000)
    public static void mobsSurviveACraftComingApart(GameTestHelper helper) {
        AeroBreakScenarios.mobsSurviveACraftComingApart(helper);
    }
}
