package com.example.soundattract.integration.vehicle;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import com.example.soundattract.testing.GameTestHolder;
import com.example.soundattract.testing.PrefixGameTestTemplate;

@GameTestHolder("soundattract_trains")
@PrefixGameTestTemplate(false)
public final class TrainGameTests {
    private TrainGameTests() {}

    @GameTest(template = "empty", batch = "train_cling", timeoutTicks = 4000)
    public static void mobsClingToATrain(GameTestHelper helper) {
        TrainScenarios.mobsClingToATrain(helper, true);
    }

    @GameTest(template = "empty", batch = "train_off", timeoutTicks = 4000)
    public static void nobodyClingsToATrainWhenItIsOff(GameTestHelper helper) {
        TrainScenarios.mobsClingToATrain(helper, false);
    }

    @GameTest(template = "empty", batch = "train_villager", timeoutTicks = 4000)
    public static void mobsHitAVillagerInsideATrain(GameTestHelper helper) {
        TrainScenarios.mobsHitAVillagerInsideATrain(helper);
    }

    @GameTest(template = "empty", batch = "train_bend", timeoutTicks = 4000)
    public static void aSlowTrainKeepsItsMobsInABend(GameTestHelper helper) {
        TrainScenarios.aTrainInABend(helper, 0.3, true);
    }

    @GameTest(template = "empty", batch = "train_bend_fast", timeoutTicks = 4000)
    public static void aFastTrainShakesThemOffInABend(GameTestHelper helper) {
        TrainScenarios.aTrainInABend(helper, 2.4, false);
    }

    @GameTest(template = "empty", batch = "train_chase", timeoutTicks = 4000)
    public static void mobsRunToCutATrainOff(GameTestHelper helper) {
        TrainScenarios.mobsRunToCutATrainOff(helper, true);
    }

    @GameTest(template = "empty", batch = "train_chase_off", timeoutTicks = 4000)
    public static void nobodyRunsAfterATrainWhenChasingIsOff(GameTestHelper helper) {
        TrainScenarios.mobsRunToCutATrainOff(helper, false);
    }

    @GameTest(template = "empty", batch = "train_throw", timeoutTicks = 4000)
    public static void mobsAreThrownOntoATrain(GameTestHelper helper) {
        TrainScenarios.mobsAreThrownOntoATrain(helper, true);
    }

    @GameTest(template = "empty", batch = "train_throw_off", timeoutTicks = 4000)
    public static void nobodyIsThrownAtATrainWhenItIsOff(GameTestHelper helper) {
        TrainScenarios.mobsAreThrownOntoATrain(helper, false);
    }

    @GameTest(template = "empty", batch = "train_portal", timeoutTicks = 4000)
    public static void nobodyIsLostWhenATrainGoesThroughAPortal(GameTestHelper helper) {
        TrainScenarios.aTrainThroughAPortal(helper);
    }

    @GameTest(template = "empty", batch = "train_apart", timeoutTicks = 4000)
    public static void mobsDropWhenTheTrainIsTakenApart(GameTestHelper helper) {
        TrainScenarios.mobsSurvive(helper, TrainScenarios.End.TAKEN_APART);
    }

    @GameTest(template = "empty", batch = "train_vanished", timeoutTicks = 4000)
    public static void mobsDropWhenTheCarriageLeavesTheWorld(GameTestHelper helper) {
        TrainScenarios.mobsSurvive(helper, TrainScenarios.End.VANISHED);
    }

    @GameTest(template = "empty", batch = "train_saved", timeoutTicks = 4000)
    public static void mobsAreKeptWhenTheServerStops(GameTestHelper helper) {
        TrainScenarios.mobsSurvive(helper, TrainScenarios.End.SERVER_STOPS);
    }

    @GameTest(template = "empty", batch = "train_hit", timeoutTicks = 4000)
    public static void aHardHitKnocksAMobOff(GameTestHelper helper) {
        TrainScenarios.mobsSurvive(helper, TrainScenarios.End.HARD_HIT);
    }

    @GameTest(template = "empty", batch = "train_minecart", timeoutTicks = 4000)
    public static void mobsClingToAMinecartContraption(GameTestHelper helper) {
        TrainScenarios.mobsClingToAMinecartContraption(helper);
    }
}
