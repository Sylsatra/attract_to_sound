package com.example.soundattract.integration.coldsweat;

import com.example.soundattract.config.SoundAttractConfig;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("soundattract_coldsweat")
@PrefixGameTestTemplate(false)
public final class ColdSweatIntegrationGameTests {
    @GameTest(template = "empty", timeoutTicks = 20)
    public void temperatureThresholdsMapToConfiguredMultipliers(GameTestHelper helper) {
        double oldColdScent = SoundAttractConfig.COMMON.coldSweatColdScentMultiplier.get();
        double oldHotScent = SoundAttractConfig.COMMON.coldSweatHotScentMultiplier.get();
        double oldColdSound = SoundAttractConfig.COMMON.coldSweatColdSoundMultiplier.get();
        double oldHotSound = SoundAttractConfig.COMMON.coldSweatHotSoundMultiplier.get();
        try {
            SoundAttractConfig.COMMON.coldSweatColdScentMultiplier.set(0.73);
            SoundAttractConfig.COMMON.coldSweatHotScentMultiplier.set(1.47);
            SoundAttractConfig.COMMON.coldSweatColdSoundMultiplier.set(0.82);
            SoundAttractConfig.COMMON.coldSweatHotSoundMultiplier.set(1.31);

            var cold = ColdSweatIntegration.stateForTemperature(0.0, 2.0, 10.0, 100L);
            var neutral = ColdSweatIntegration.stateForTemperature(5.0, 2.0, 10.0, 101L);
            var hot = ColdSweatIntegration.stateForTemperature(12.0, 2.0, 10.0, 102L);
            var invalid = ColdSweatIntegration.stateForTemperature(Double.NaN, 2.0, 10.0, 103L);

            require(cold.scentMultiplier() == 0.73 && cold.soundMultiplier() == 0.82,
                    "below-freezing body temperature should use configured cold multipliers");
            require(neutral.scentMultiplier() == 1.0 && neutral.soundMultiplier() == 1.0,
                    "temperature between Cold Sweat thresholds should use neutral multipliers");
            require(hot.scentMultiplier() == 1.47 && hot.soundMultiplier() == 1.31,
                    "above-burning body temperature should use configured hot multipliers");
            require(invalid.scentMultiplier() == 1.0 && invalid.soundMultiplier() == 1.0,
                    "invalid temperature data should fail safe to neutral multipliers");
            helper.succeed();
        } finally {
            SoundAttractConfig.COMMON.coldSweatColdScentMultiplier.set(oldColdScent);
            SoundAttractConfig.COMMON.coldSweatHotScentMultiplier.set(oldHotScent);
            SoundAttractConfig.COMMON.coldSweatColdSoundMultiplier.set(oldColdSound);
            SoundAttractConfig.COMMON.coldSweatHotSoundMultiplier.set(oldHotSound);
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
