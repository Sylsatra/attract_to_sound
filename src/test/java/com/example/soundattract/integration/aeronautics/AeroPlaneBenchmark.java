package com.example.soundattract.integration.aeronautics;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("soundattract_aeroplanebench")
@PrefixGameTestTemplate(false)
public final class AeroPlaneBenchmark {
    private AeroPlaneBenchmark() {}

    @GameTest(template = "empty", batch = "bench", timeoutTicks = 40000)
    public static void flyingCraft(GameTestHelper helper) {
        AeroPlaneBenchmarkScenarios.flyingCraft(helper);
    }
}
