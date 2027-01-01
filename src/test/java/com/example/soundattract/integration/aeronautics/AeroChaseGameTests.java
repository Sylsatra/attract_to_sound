package com.example.soundattract.integration.aeronautics;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("soundattract_aerochase")
@PrefixGameTestTemplate(false)
public final class AeroChaseGameTests {
    private AeroChaseGameTests() {}

    @GameTest(template = "empty", batch = "chase_circle", timeoutTicks = 4000)
    public static void circlingPlaneIsCutOff(GameTestHelper helper) {
        AeroChaseScenarios.circlingPlaneIsCutOff(helper);
    }

    @GameTest(template = "empty", batch = "chase_escape", timeoutTicks = 4000)
    public static void escapedPlaneIsForgotten(GameTestHelper helper) {
        AeroChaseScenarios.escapedPlaneIsForgotten(helper);
    }

    @GameTest(template = "empty", batch = "chase_hover", timeoutTicks = 4000)
    public static void hordeGathersBelowAHoveringCraft(GameTestHelper helper) {
        AeroChaseScenarios.hordeGathersBelowAHoveringCraft(helper);
    }

    @GameTest(template = "empty", batch = "chase_targets", timeoutTicks = 4000)
    public static void targetsDecideWhoChases(GameTestHelper helper) {
        AeroChaseScenarios.targetsDecideWhoChases(helper);
    }

    @GameTest(template = "empty", batch = "chase_sound", timeoutTicks = 4000)
    public static void louderSoundDrawsMobsOff(GameTestHelper helper) {
        AeroChaseScenarios.louderSoundDrawsMobsOff(helper);
    }

    @GameTest(template = "empty", batch = "chase_off", timeoutTicks = 4000)
    public static void nobodyChasesWhenItIsOff(GameTestHelper helper) {
        AeroChaseScenarios.nobodyChasesWhenItIsOff(helper);
    }

    @GameTest(template = "empty", batch = "chase_pile", timeoutTicks = 4000)
    public static void aMissedPileRunsOn(GameTestHelper helper) {
        AeroChaseScenarios.aMissedPileRunsOn(helper);
    }

    @GameTest(template = "empty", batch = "chase_terrain", timeoutTicks = 4000)
    public static void hillsAndWaterAreCrossed(GameTestHelper helper) {
        AeroChaseScenarios.hillsAndWaterAreCrossed(helper);
    }
}
