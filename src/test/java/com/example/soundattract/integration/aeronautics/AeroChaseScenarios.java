package com.example.soundattract.integration.aeronautics;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.config.separate.IntegrationConfig;
import com.example.soundattract.tracking.SoundTracker;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.example.soundattract.integration.aeronautics.AeroPlaneScenarios.*;
import static com.example.soundattract.integration.aeronautics.AeroSwarmScenarios.*;

final class AeroChaseScenarios {
    private static final double HIGH = 20;

    private AeroChaseScenarios() {}

    private static double flat(Zombie mob, Vec3 at) {
        return mob.position().subtract(at).horizontalDistance();
    }

    private static Runnable circle(ServerSubLevel craft, double radius, double speed) {
        return fly(craft, () -> {
            Vec3 out = center(craft).subtract(ARENA.getX(), 0, ARENA.getZ()).multiply(1, 0, 1);
            double distance = out.length();
            return new Vec3(-out.z, 0, out.x).scale(speed / distance).add(out.scale((radius - distance) / distance));
        }, HIGH);
    }

    static void circlingPlaneIsCutOff(GameTestHelper helper) {
        ready(helper, () -> {
            ServerSubLevel craft = plane(helper, "simpleplane", -30, HIGH);
            List<Zombie> mobs = horde(helper, 45);
            Runnable stop = circle(craft, 30, 8);
            Set<Zombie> reached = new HashSet<>();
            everyTick(() -> {
                for (Zombie mob : mobs) if (flat(mob, center(craft)) < 8) reached.add(mob);
                if (tick < 700) return;
                SoundAttractMod.LOGGER.info("AEROSWARM circle: {} of {} got below the plane, {} chasing", reached.size(), mobs.size(), CraftChase.chasers(craft).size());
                helper.assertTrue(reached.size() >= mobs.size() * 0.8, "only " + reached.size() + " mobs got below the circling plane");
                stop.run();
                done(helper, craft, mobs);
            });
        });
    }

    static void escapedPlaneIsForgotten(GameTestHelper helper) {
        ready(helper, () -> {
            ServerSubLevel craft = plane(helper, "simpleplane", -60, HIGH);
            List<Zombie> mobs = horde(helper, 45);
            Runnable stop = fly(craft, () -> new Vec3(12, 0, 0), HIGH);
            int[] state = new int[3];
            Map<Zombie, Vec3> then = new HashMap<>();
            everyTick(() -> {
                if (state[1] == 0) {
                    state[0] = Math.max(state[0], CraftChase.chasers(craft).size());
                    helper.assertTrue(tick < 600, "the plane never got away, it is at " + center(craft));
                    if (center(craft).x < ARENA.getX() + 45) return;
                    helper.assertTrue(state[0] >= 36, "only " + state[0] + " mobs ran after the plane");
                    stop.run();
                    remove(craft);
                    state[1] = tick;
                    mobs.forEach(mob -> then.put(mob, mob.position()));
                } else if (tick == state[1] + 60) {
                    state[2] = (int) mobs.stream().filter(mob -> mob.getX() > then.get(mob).x + 5).count();
                    helper.assertTrue(state[2] >= 30, "only " + state[2] + " mobs ran on after the plane was gone");
                } else if (tick > state[1] + 220) {
                    long still = mobs.stream().filter(CraftChase::isChasing).count();
                    SoundAttractMod.LOGGER.info("AEROSWARM escape: {} chased, {} ran on, {} never gave up", state[0], state[2], still);
                    helper.assertTrue(still == 0, still + " mobs still chase a plane that is gone");
                    done(helper, craft, mobs);
                }
            });
        });
    }

    static void hordeGathersBelowAHoveringCraft(GameTestHelper helper) {
        ready(helper, () -> {
            ServerSubLevel craft = helicopter(helper, HIGH);
            Runnable stop = lift(craft, height(craft), 1.4);
            List<Zombie> mobs = horde(helper, 45);
            mobs.forEach(mob -> mob.setPos(mob.getX() + 30, mob.getY(), mob.getZ()));
            later(500, () -> {
                long below = mobs.stream().filter(mob -> flat(mob, center(craft)) < 12).count();
                SoundAttractMod.LOGGER.info("AEROSWARM hover: {} of {} below the craft", below, mobs.size());
                helper.assertTrue(below >= 36, "only " + below + " mobs came to the hovering craft");
                stop.run();
                done(helper, craft, mobs);
            });
        });
    }

    static void targetsDecideWhoChases(GameTestHelper helper) {
        ready(helper, () -> {
            ServerSubLevel craft = helicopter(helper, HIGH);
            Runnable stop = lift(craft, height(craft), 1.4);
            List<Zombie> mobs = horde(helper, 12);
            mobs.forEach(mob -> mob.setPos(mob.getX() + 40, mob.getY(), mob.getZ()));
            mobs.forEach(mob -> mob.targetSelector.removeAllGoals(goal -> true));
            IronGolem pilot = golem(helper, center(craft).add(0, 2, 0));
            IronGolem other = golem(helper, new Vec3(ARENA.getX() + 40, GROUND, ARENA.getZ() + 20));
            everyTick(() -> {
                pilot.setPos(center(craft).add(0, 2, 0));
                pilot.setDeltaMovement(Vec3.ZERO);
                other.setPos(ARENA.getX() + 40, GROUND, ARENA.getZ() + 20);
                for (int i = 0; i < mobs.size(); i++) mobs.get(i).setTarget(i < 6 ? pilot : other);
                if (tick < 340) return;
                long after = mobs.subList(0, 6).stream().filter(mob -> flat(mob, center(craft)) < 14
                        || mob.isPassenger() || mob.isVehicle()).count();
                long chasing = mobs.subList(6, 12).stream().filter(mob -> mob.getTarget() == other && CraftChase.wantsToChase(mob)).count();
                SoundAttractMod.LOGGER.info("AEROSWARM targets: {} of 6 below the pilot, {} of 6 left their own target", after, chasing);
                helper.assertTrue(after >= 5, "only " + after + " mobs ran after the pilot they were hunting");
                helper.assertTrue(chasing == 0, chasing + " mobs left someone on the ground for the craft");
                pilot.discard();
                other.discard();
                stop.run();
                done(helper, craft, mobs);
            });
        });
    }

    private static IronGolem golem(GameTestHelper helper, Vec3 at) {
        IronGolem golem = EntityType.IRON_GOLEM.create(helper.getLevel());
        golem.moveTo(at.x, at.y, at.z, 0, 0);
        golem.setNoAi(true);
        golem.setInvulnerable(true);
        helper.getLevel().addFreshEntity(golem);
        return golem;
    }

    static void louderSoundDrawsMobsOff(GameTestHelper helper) {
        ready(helper, () -> {
            ServerSubLevel craft = helicopter(helper, HIGH);
            Runnable stop = lift(craft, height(craft), 1.4);
            List<Zombie> mobs = horde(helper, 20);
            int[] before = new int[1];
            later(100, () -> before[0] = CraftChase.chasers(craft).size());
            everyTick(() -> {
                if (tick >= 100 && tick % 20 == 0) SoundTracker.addSound(null, ARENA.offset(30, 0, 0),
                        helper.getLevel().dimension().location().toString(), 60, 20, 40, "minecraft:entity.generic.explode");
                if (tick < 260) return;
                int left = CraftChase.chasers(craft).size();
                SoundAttractMod.LOGGER.info("AEROSWARM louder: {} chased, {} still do", before[0], left);
                helper.assertTrue(before[0] >= 16, "only " + before[0] + " mobs chased the craft to begin with");
                helper.assertTrue(left <= 4, left + " mobs ignored a much louder sound");
                stop.run();
                done(helper, craft, mobs);
            });
        });
    }

    static void nobodyChasesWhenItIsOff(GameTestHelper helper) {
        ready(helper, () -> {
            IntegrationConfig.SWARM_CHASE_CRAFT.set(false);
            ServerSubLevel craft = helicopter(helper, HIGH);
            Runnable stop = lift(craft, height(craft), 1.4);
            List<Zombie> mobs = horde(helper, 20);
            later(100, () -> {
                IntegrationConfig.SWARM_CHASE_CRAFT.set(true);
                int chasing = CraftChase.chasers(craft).size();
                helper.assertTrue(chasing == 0, chasing + " mobs chase although it is off");
                stop.run();
                done(helper, craft, mobs);
            });
        });
    }

    static void aMissedPileRunsOn(GameTestHelper helper) {
        ready(helper, () -> {
            ServerSubLevel craft = plane(helper, "simpleplane", -60, 5);
            List<Zombie> mobs = horde(helper, 70);
            double[] height = {5};
            Runnable stop = fly(craft, () -> new Vec3(5, 0, 0), () -> height[0]);
            int[] state = new int[2];
            everyTick(() -> {
                int piled = SwarmManager.swarms().stream().mapToInt(swarm -> swarm.pile() == null ? 0 : swarm.pile().size()).sum();
                state[1] = Math.max(state[1], piled);
                if (tick % 40 == 0) SoundAttractMod.LOGGER.info("AEROSWARM missed t={} at {} hull {} swarms {}", tick, center(craft).x, hull(craft), SwarmManager.swarms().stream().map(swarm ->
                        (swarm.pile() == null ? "no pile" : swarm.pile().size() + "/" + swarm.pile().strength() + " at " + swarm.pile().base().x) + ", " + swarm.clingers() + " hanging").toList());
                if (piled > 10) height[0] = 22;
                if (state[0] == 0) {
                    helper.assertTrue(tick < 1000, "the plane never passed the pile");
                    if (state[1] > 10 && SwarmManager.swarms().stream().allMatch(swarm -> swarm.pile() == null || center(craft).x > swarm.pile().base().x + 12)) state[0] = tick;
                    return;
                }
                if (tick < state[0] + 60) return;
                long running = mobs.stream().filter(mob -> mob.isAlive() && !mob.isPassenger() && CraftChase.isChasing(mob)).count();
                double hurt = mobs.stream().mapToDouble(mob -> mob.getMaxHealth() - mob.getHealth()).sum();
                SoundAttractMod.LOGGER.info("AEROSWARM missed: {} piled, {} running 3 seconds later, {} damage taken in all", state[1], running, hurt);
                helper.assertTrue(running >= 50, "only " + running + " of 70 mobs run after the plane, " + piled + " still piled");
                helper.assertTrue(hurt < 70, "falling off the pile cost the horde " + hurt + " health");
                stop.run();
                done(helper, craft, mobs);
            });
        });
    }

    static void hillsAndWaterAreCrossed(GameTestHelper helper) {
        ready(helper, () -> {
            var level = helper.getLevel();
            List<BlockPos> changed = new java.util.ArrayList<>();
            for (int z = -30; z <= 30; z++) {
                for (int x = 10; x <= 14; x++) set(level, changed, ARENA.offset(x, 0, z), Blocks.STONE.defaultBlockState());
                for (int x = 11; x <= 13; x++) set(level, changed, ARENA.offset(x, 1, z), Blocks.STONE.defaultBlockState());
                for (int x = 18; x <= 21; x++) set(level, changed, ARENA.offset(x, -1, z), Blocks.WATER.defaultBlockState());
            }
            ServerSubLevel craft = helicopter(helper, HIGH);
            Runnable stop = lift(craft, height(craft), 1.4);
            List<Zombie> mobs = horde(helper, 30);
            mobs.forEach(mob -> mob.setPos(mob.getX() / 2 + 38, mob.getY(), mob.getZ()));
            later(700, () -> {
                long over = mobs.stream().filter(mob -> mob.getX() < ARENA.getX() + 10).count();
                SoundAttractMod.LOGGER.info("AEROSWARM terrain: {} of {} crossed", over, mobs.size());
                for (BlockPos pos : changed) level.setBlock(pos, pos.getY() < GROUND ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
                helper.assertTrue(over >= 24, "only " + over + " of 30 mobs got over the hill and the river");
                stop.run();
                done(helper, craft, mobs);
            });
        });
    }

    private static void set(net.minecraft.server.level.ServerLevel level, List<BlockPos> changed, BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        level.setBlock(pos, state, 2);
        changed.add(pos);
    }
}
