package com.example.soundattract.integration.aeronautics;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("soundattract_aerobench")
@PrefixGameTestTemplate(false)
public final class AeroSwarmBenchmark {
    private AeroSwarmBenchmark() {}

    @GameTest(template = "empty", timeoutTicks = 60000)
    public static void attacksAgainstIdleZombies(GameTestHelper helper) {
        AeroSwarmScenarios.whenReady(helper, () -> AeroSwarmScenarios.benchmark(helper));
    }
}
