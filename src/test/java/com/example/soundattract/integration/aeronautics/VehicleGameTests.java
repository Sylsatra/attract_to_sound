package com.example.soundattract.integration.aeronautics;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("soundattract_vehicles")
@PrefixGameTestTemplate(false)
public final class VehicleGameTests {
    private VehicleGameTests() {}

    @GameTest(template = "empty", batch = "vehicle_car", timeoutTicks = 4000)
    public static void mobsClingToACar(GameTestHelper helper) {
        VehicleScenarios.mobsClingToACar(helper, true);
    }

    @GameTest(template = "empty", batch = "vehicle_car_off", timeoutTicks = 4000)
    public static void nobodyClingsWhenItIsOff(GameTestHelper helper) {
        VehicleScenarios.mobsClingToACar(helper, false);
    }

    @GameTest(template = "empty", batch = "vehicle_ragdoll", timeoutTicks = 4000)
    public static void mobsLeaveRagdollsAlone(GameTestHelper helper) {
        VehicleScenarios.mobsLeaveLooseBodiesAlone(helper, Blocks.PISTON_HEAD.defaultBlockState(), 6);
    }

    @GameTest(template = "empty", batch = "vehicle_debris", timeoutTicks = 4000)
    public static void mobsLeaveDebrisAlone(GameTestHelper helper) {
        VehicleScenarios.mobsLeaveLooseBodiesAlone(helper, Blocks.OAK_PLANKS.defaultBlockState(), 3);
    }

    @GameTest(template = "empty", batch = "vehicle_vanishes", timeoutTicks = 4000)
    public static void mobsStayInTheWorldWhenTheirCarVanishes(GameTestHelper helper) {
        VehicleScenarios.mobsStayInTheWorldWhenTheirCarVanishes(helper);
    }

    @GameTest(template = "empty", batch = "vehicle_chase", timeoutTicks = 4000)
    public static void mobsRunToCutACarOff(GameTestHelper helper) {
        VehicleScenarios.mobsRunToCutACarOff(helper, true);
    }

    @GameTest(template = "empty", batch = "vehicle_chase_off", timeoutTicks = 4000)
    public static void nobodyRunsWhenChasingIsOff(GameTestHelper helper) {
        VehicleScenarios.mobsRunToCutACarOff(helper, false);
    }

    @GameTest(template = "empty", batch = "vehicle_wheels", timeoutTicks = 4000)
    public static void mobsSlowACarWithWheels(GameTestHelper helper) {
        VehicleScenarios.mobsSlowACarWithWheels(helper);
    }

    @GameTest(template = "empty", batch = "vehicle_roll", timeoutTicks = 4000)
    public static void mobsLetGoOfACarThatRollsOver(GameTestHelper helper) {
        VehicleScenarios.mobsLetGoOfACarThatRollsOver(helper);
    }

    @GameTest(template = "empty", batch = "vehicle_driver", timeoutTicks = 4000)
    public static void mobsHitPassengersOnlyThroughAnOpenWindow(GameTestHelper helper) {
        VehicleScenarios.mobsHitPassengersOnlyThroughAnOpenWindow(helper);
    }
}
