package com.example.soundattract.integration.aeronautics;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.config.separate.IntegrationConfig;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

import static com.example.soundattract.integration.aeronautics.AeroPlaneScenarios.*;
import static com.example.soundattract.integration.aeronautics.AeroSwarmScenarios.*;

final class AeroPlaneBenchmarkScenarios {
    private static final int PHASE = 300;
    private static final int[] COUNTS = {1, 8, 32};

    private AeroPlaneBenchmarkScenarios() {}

    static void flyingCraft(GameTestHelper helper) {
        ready(helper, () -> {
            IntegrationConfig.SWARM_BREAK_CRAFT.set(true);
            run(helper, horde(helper, 120), 0);
        });
    }

    private static void run(GameTestHelper helper, List<Zombie> mobs, int round) {
        if (round == COUNTS.length && mobs.size() < 300) {
            mobs.addAll(horde(helper, 300 - mobs.size()));
            run(helper, mobs, 0);
            return;
        }
        if (round == COUNTS.length) {
            set(true);
            IntegrationConfig.SWARM_BREAK_CRAFT.set(false);
            SwarmManager.releaseAll();
            clear(helper);
            helper.succeed();
            return;
        }
        List<ServerSubLevel> craft = new ArrayList<>();
        List<Runnable> stops = new ArrayList<>();
        for (int i = 0; i < COUNTS[round]; i++) {
            ServerSubLevel made = craft(helper, -20 + i / 8 * 12, -42 + i % 8 * 12, 24, set -> {
                for (BlockPos pos : BlockPos.betweenClosed(-3, 0, -1, 3, 1, 1)) set.block(pos, Blocks.OAK_PLANKS.defaultBlockState());
                set.block(new BlockPos(0, 2, 0), block("create:creative_motor").defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP));
                set.block(new BlockPos(0, 3, 0), block("aeronautics:wooden_propeller").defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP));
            });
            craft.add(made);
            stops.add(fly(made, () -> new Vec3(tick / 120 % 2 == 0 ? 5 : -5, 0, 0), 24));
        }
        int start = tick + 200;
        long[][] took = new long[4][PHASE];
        double[] swarm = new double[4];
        boolean[] over = {false};
        everyTick(() -> {
            int phase = (tick - start) / PHASE;
            if (over[0] || tick < start) return;
            if ((tick - start) % PHASE == 0) {
                if (phase > 0) swarm[phase - 1] = SwarmManager.averageMicros();
                if (phase > 0) SoundAttractMod.LOGGER.info("AEROSWARM planebench phase {} on {}: median {} ms, swarm code {} us, mobs with target {}", phase - 1, phase % 2 == 0,
                        java.util.Arrays.stream(took[phase - 1]).sorted().toArray()[PHASE / 2] / 1e6, swarm[phase - 1], mobs.stream().filter(mob -> mob.getTarget() != null).count());
                if (phase == 4) {
                    over[0] = true;
                    for (int on = 0; on < 2; on++) {
                        long[] all = java.util.stream.LongStream.concat(java.util.Arrays.stream(took[on]), java.util.Arrays.stream(took[on + 2])).sorted().toArray();
                        SoundAttractMod.LOGGER.info("AEROSWARM planebench {} craft, {} mobs, chase {}: median {} ms, p95 {} ms, swarm code {} us", COUNTS[round],
                                mobs.size(), on == 1, all[all.length / 2] / 1e6, all[all.length * 95 / 100] / 1e6, (swarm[on] + swarm[on + 2]) / 2);
                    }
                    stops.forEach(Runnable::run);
                    craft.forEach(AeroSwarmScenarios::remove);
                    set(false);
                    run(helper, mobs, round + 1);
                    return;
                }
                set(phase % 2 == 1);
            }
            took[phase][(tick - start) % PHASE] = helper.getLevel().getServer().getTickTimesNanos()[(helper.getLevel().getServer().getTickCount() + 99) % 100];
        });
    }

    private static void set(boolean on) {
        IntegrationConfig.SWARM_CHASE_CRAFT.set(on);
    }
}
