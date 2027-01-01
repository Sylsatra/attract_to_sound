package com.example.soundattract.integration.vehicle;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("soundattract_vehiclebench")
@PrefixGameTestTemplate(false)
public final class TrainBenchmark {
    private TrainBenchmark() {}

    @GameTest(template = "empty", batch = "vehiclebench", timeoutTicks = 4000)
    public static void threeTrainsAndOneHundredZombies(GameTestHelper helper) {
        TrainScenarios.benchmark(helper);
    }
}
