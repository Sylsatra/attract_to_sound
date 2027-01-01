package com.example.soundattract.integration.aeronautics;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("soundattract_aerothrow")
@PrefixGameTestTemplate(false)
public final class AeroThrowGameTests {
    private AeroThrowGameTests() {}

    @GameTest(template = "empty", batch = "throw_hover", timeoutTicks = 4000)
    public static void thrownMobsHoldOnToAHoveringCraft(GameTestHelper helper) {
        AeroThrowScenarios.thrownMobsHoldOnToAHoveringCraft(helper);
    }

    @GameTest(template = "empty", batch = "throw_plane", timeoutTicks = 4000)
    public static void thrownMobsHoldOnToAPlane(GameTestHelper helper) {
        AeroThrowScenarios.thrownMobsHoldOnToAPlane(helper);
    }

    @GameTest(template = "empty", batch = "throw_fast", timeoutTicks = 4000)
    public static void fastPlaneIsLeftAlone(GameTestHelper helper) {
        AeroThrowScenarios.fastPlaneIsLeftAlone(helper);
    }

    @GameTest(template = "empty", batch = "throw_high", timeoutTicks = 4000)
    public static void craftOutOfReachIsLeftAlone(GameTestHelper helper) {
        AeroThrowScenarios.craftOutOfReachIsLeftAlone(helper);
    }

    @GameTest(template = "empty", batch = "throw_off", timeoutTicks = 4000)
    public static void nobodyThrowsWhenItIsOff(GameTestHelper helper) {
        AeroThrowScenarios.nobodyThrowsWhenItIsOff(helper);
    }

    @GameTest(template = "empty", batch = "throw_gone", timeoutTicks = 4000)
    public static void carriedMobIsPutDownWhenTheCraftIsGone(GameTestHelper helper) {
        AeroThrowScenarios.carriedMobIsPutDownWhenTheCraftIsGone(helper);
    }
}
