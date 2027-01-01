package com.example.soundattract.integration.aeronautics;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("soundattract_aerolimits")
@PrefixGameTestTemplate(false)
public final class AeroSwarmLimits {
    private AeroSwarmLimits() {}

    @GameTest(template = "empty", batch = "power", timeoutTicks = 60000)
    public static void holdingPower(GameTestHelper helper) {
        AeroSwarmScenarios.whenReady(helper, () -> AeroSwarmScenarios.holdingPower(helper));
    }

    @GameTest(template = "empty", batch = "reach", timeoutTicks = 60000)
    public static void reach(GameTestHelper helper) {
        AeroSwarmScenarios.whenReady(helper, () -> AeroSwarmScenarios.reach(helper));
    }
}
