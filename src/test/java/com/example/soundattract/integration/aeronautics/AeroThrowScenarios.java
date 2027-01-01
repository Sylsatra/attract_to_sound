package com.example.soundattract.integration.aeronautics;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.config.separate.IntegrationConfig;
import com.example.soundattract.integration.vehicle.FlightWatch;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;

import java.util.List;

import static com.example.soundattract.integration.aeronautics.AeroPlaneScenarios.*;
import static com.example.soundattract.integration.aeronautics.AeroSwarmScenarios.*;

final class AeroThrowScenarios {
    private AeroThrowScenarios() {}

    private static void readyToThrow(GameTestHelper helper, Runnable test) {
        ready(helper, () -> {
            IntegrationConfig.SWARM_THROW_AT_CRAFT.set(true);
            test.run();
        });
    }

    private static int hanging() {
        return SwarmManager.swarms().stream().mapToInt(CraftSwarm::clingers).sum();
    }

    private static boolean isCarried(Zombie mob) {
        return mob.getVehicle() instanceof Zombie;
    }

    static void thrownMobsHoldOnToAHoveringCraft(GameTestHelper helper) {
        readyToThrow(helper, () -> {
            String tag = IntegrationConfig.PICK_UP_CAN_PICK_UP_TAG.get();
            IntegrationConfig.PICK_UP_CAN_PICK_UP_TAG.set("soundattract:nothing");
            ServerSubLevel craft = helicopter(helper, 11);
            Runnable stop = lift(craft, height(craft), 1.4);
            List<Zombie> mobs = horde(helper, 7);
            FlightWatch flights = new FlightWatch();
            int[] enough = new int[1];
            everyTick(() -> {
                flights.look(mobs);
                helper.assertTrue(SwarmManager.swarms().stream().allMatch(swarm -> swarm.pile() == null), "seven mobs built a pile");
                if (hanging() == 0 && tick < 900 || hanging() > 0 && ++enough[0] < 10) return;
                SoundAttractMod.LOGGER.info("AEROSWARM throw hover: {} hanging after {} ticks, hull {}, fastest {} jolt {}", hanging(), tick, hull(craft), flights.fastest, flights.hardestJolt);
                helper.assertTrue(flights.hardestJolt < 0.6, "a thrown mob jumped by " + flights.hardestJolt + " blocks");
                helper.assertTrue(hanging() > 0, "nobody is hanging from the craft");
                IntegrationConfig.PICK_UP_CAN_PICK_UP_TAG.set(tag);
                stop.run();
                done(helper, craft, mobs);
            });
        });
    }

    static void thrownMobsHoldOnToAPlane(GameTestHelper helper) {
        fly(helper, 9, 10, true);
    }

    static void fastPlaneIsLeftAlone(GameTestHelper helper) {
        fly(helper, 9, 20, false);
    }

    static void craftOutOfReachIsLeftAlone(GameTestHelper helper) {
        fly(helper, 18, 8, false);
    }

    private static void fly(GameTestHelper helper, double height, double speed, boolean caught) {
        readyToThrow(helper, () -> {
            ServerSubLevel craft = plane(helper, "simpleplane", -60, height);
            Runnable stop = AeroPlaneScenarios.fly(craft, () -> new Vec3(speed, 0, 0), height);
            List<Zombie> mobs = horde(helper, 45);
            int[] seen = new int[2];
            FlightWatch flights = new FlightWatch();
            everyTick(() -> {
                flights.look(mobs);
                seen[0] = Math.max(seen[0], hanging());
                seen[1] = Math.max(seen[1], (int) mobs.stream().filter(AeroThrowScenarios::isCarried).count());
                boolean gone = center(craft).x > ARENA.getX() + 60;
                if (!gone && tick < 1500 && !(caught && seen[0] >= 2)) return;
                SoundAttractMod.LOGGER.info("AEROSWARM throw at {} blocks, {} b/s: {} hanging, {} carried at once, ends at x {}, {} thrown, fastest {} jolt {}", height, speed, seen[0], seen[1], center(craft).x, flights.throwsSeen, flights.fastest, flights.hardestJolt);
                helper.assertTrue(flights.hardestJolt < 0.6, "a thrown mob jumped by " + flights.hardestJolt + " blocks");
                helper.assertTrue(caught ? seen[0] > 0 : seen[0] == 0, seen[0] + " hanging, " + seen[1] + " carried");
                helper.assertTrue(seen[1] <= IntegrationConfig.SWARM_MAX_THROWERS.get(), seen[1] + " mobs were carried at once");
                helper.assertTrue(caught || mobs.stream().noneMatch(AeroThrowScenarios::isCarried), "a mob is still being carried");
                stop.run();
                done(helper, craft, mobs);
            });
        });
    }

    static void nobodyThrowsWhenItIsOff(GameTestHelper helper) {
        ready(helper, () -> {
            ServerSubLevel craft = helicopter(helper, 11);
            Runnable stop = lift(craft, height(craft), 1.4);
            List<Zombie> mobs = horde(helper, 7);
            everyTick(() -> helper.assertTrue(mobs.stream().noneMatch(AeroThrowScenarios::isCarried), "a mob was picked up"));
            later(300, () -> {
                stop.run();
                done(helper, craft, mobs);
            });
        });
    }

    static void carriedMobIsPutDownWhenTheCraftIsGone(GameTestHelper helper) {
        readyToThrow(helper, () -> {
            ServerSubLevel craft = helicopter(helper, 11);
            lift(craft, height(craft), 1.4);
            List<Zombie> mobs = horde(helper, 7);
            int[] removedAt = new int[1];
            everyTick(() -> {
                if (removedAt[0] == 0) {
                    helper.assertTrue(tick < 900, "nobody was picked up");
                    if (mobs.stream().noneMatch(AeroThrowScenarios::isCarried)) return;
                    remove(craft);
                    removedAt[0] = tick;
                } else if (tick > removedAt[0] + 40) {
                    helper.assertTrue(mobs.stream().noneMatch(AeroThrowScenarios::isCarried), "a mob is still being carried");
                    mobs.forEach(Zombie::discard);
                    clear(helper);
                    helper.succeed();
                }
            });
        });
    }
}
