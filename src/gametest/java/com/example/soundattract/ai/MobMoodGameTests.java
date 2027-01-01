package com.example.soundattract.ai;

import com.example.soundattract.ai.pile.MobRoles;
import com.example.soundattract.network.MobMoodMessage.Mood;
import com.example.soundattract.network.PilePoseMessage.Role;
import com.example.soundattract.spatial.SpatialLifecycleEvents;
import com.example.soundattract.testing.GameTestHolder;
import com.example.soundattract.tracking.SoundTracker;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;

@GameTestHolder("soundattract_moods")
public final class MobMoodGameTests {
    @GameTest(template = "empty", timeoutTicks = 400)
    public void clientsLearnWhatAMobIsBusyWith(GameTestHelper helper) {
        force(helper, true);
        for (int x = 1; x <= 20; x++) for (int z = 1; z <= 7; z++) {
            helper.setBlock(new BlockPos(x, 80, z), Blocks.STONE);
            for (int y = 81; y <= 84; y++) helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
        }
        Mob zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(3, 81, 4));
        Mob prey = helper.spawnWithNoFreeWill(EntityType.COW, new BlockPos(18, 81, 4));
        zombie.setPersistenceRequired();
        BlockPos sound = helper.absolutePos(new BlockPos(17, 81, 4));
        String dimension = helper.getLevel().dimension().location().toString();
        helper.assertTrue(MobMoods.shown(zombie) == Mood.NONE, "an undisturbed mob has no mood");
        zombie.goalSelector.removeAllGoals(goal -> goal.getClass().getName().startsWith("insane96mcp."));
        int[] step = {0}, wait = {0};
        helper.onEachTick(() -> {
            if (!helper.getLevel().isPositionEntityTicking(zombie.blockPosition()) || !helper.getLevel().isPositionEntityTicking(sound)) return;
            wait[0]++;
            Mood mood = MobMoods.shown(zombie);
            switch (step[0]) {
                case 0 -> {
                    if (wait[0] % 15 == 0) SoundTracker.addSound(null, sound, dimension, 40, 5, 60, "minecraft:entity.generic.explode");
                    if (mood == Mood.INVESTIGATE) {
                        zombie.setTarget(prey);
                        next(step, wait);
                    }
                }
                case 1 -> {
                    if (mood == Mood.CHASE) {
                        MobMoods.breaksBlocks(zombie, true);
                        next(step, wait);
                    }
                }
                case 2 -> {
                    if (mood == Mood.BREAK) {
                        MobMoods.breaksBlocks(zombie, false);
                        next(step, wait);
                    }
                }
                case 3 -> {
                    if (mood == Mood.CHASE) {
                        zombie.goalSelector.removeAllGoals(goal -> true);
                        zombie.targetSelector.removeAllGoals(goal -> true);
                        MobMoods.stopsInvestigating(zombie);
                        zombie.setTarget(null);
                        next(step, wait);
                    }
                }
                default -> {
                    if (mood == Mood.NONE) {
                        zombie.discard();
                        prey.discard();
                        force(helper, false);
                        helper.succeed();
                    }
                }
            }
            helper.assertTrue(wait[0] < 150, "stuck at step " + step[0] + " with mood " + mood + " at " + helper.relativePos(zombie.blockPosition())
                    + " doing " + zombie.goalSelector.getAvailableGoals().stream().filter(goal -> goal.isRunning()).map(goal -> goal.getGoal().getClass().getSimpleName()).toList());
        });
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public void nothingIsKeptOfAMobThatLeaves(GameTestHelper helper) {
        BlockPos place = new BlockPos(1, 90, 1);
        Mob zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, place);
        ResourceLocation dimension = helper.getLevel().dimension().location();
        SpatialLifecycleEvents.index().upsert(zombie.getUUID(), 1, dimension, zombie.position(), true, true, 20, null, null, 0);
        MobRoles.set(zombie, Role.THROWER);
        helper.assertTrue(MobRoles.has(zombie.getUUID()), "the role was not remembered");
        zombie.discard();
        helper.assertTrue(!MobRoles.has(zombie.getUUID()), "the role of a mob that left was kept");
        helper.assertTrue(SpatialLifecycleEvents.index().get(dimension, zombie.getUUID()) == null, "the place of a mob that left was kept");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400, batch = "mood_rush")
    public void mobRunsToASoundThatMakesItDropItsTarget(GameTestHelper helper) {
        force(helper, true);
        for (int x = 1; x <= 30; x++) for (int z = 1; z <= 7; z++) {
            helper.setBlock(new BlockPos(x, 80, z), Blocks.STONE);
            for (int y = 81; y <= 84; y++) helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
        }
        Mob zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(3, 81, 4));
        Mob prey = helper.spawnWithNoFreeWill(EntityType.COW, new BlockPos(8, 81, 4));
        zombie.setPersistenceRequired();
        prey.setInvulnerable(true);
        BlockPos sound = helper.absolutePos(new BlockPos(19, 81, 4));
        String dimension = helper.getLevel().dimension().location().toString();
        int[] rushed = {0}, wait = {0};
        zombie.goalSelector.removeAllGoals(goal -> goal.getClass().getName().startsWith("insane96mcp."));
        helper.onEachTick(() -> {
            if (!helper.getLevel().isPositionEntityTicking(zombie.blockPosition()) || !helper.getLevel().isPositionEntityTicking(sound)) return;
            if (wait[0]++ == 0) zombie.setTarget(prey);
            if (wait[0] % 15 == 0) SoundTracker.addSound(null, sound, dimension, 40, 60, 60, "minecraft:entity.generic.explode");
            boolean runsToSound = zombie.getTarget() == null
                    && zombie.goalSelector.getAvailableGoals().stream().anyMatch(goal -> goal.isRunning() && goal.getGoal() instanceof AttractionGoal);
            Mood mood = MobMoods.shown(zombie);
            helper.assertTrue(!runsToSound || mood == Mood.CHASE, "a mob that drops its target for a sound must run, its mood is " + mood + " after " + wait[0] + " and " + rushed[0] + " ticks, "
                    + zombie.goalSelector.getAvailableGoals().stream().filter(goal -> goal.isRunning()).map(goal -> goal.getGoal() instanceof AttractionGoal sounds
                            ? "sound weight " + sounds.getCurrentTargetWeight() + " override " + sounds.isHighWeightOverrideActive() : goal.getGoal().getClass().getSimpleName()).toList());
            helper.assertTrue(wait[0] < 300, "the mob never ran to the sound, target " + zombie.getTarget() + ", mood " + mood + ", at " + helper.relativePos(zombie.blockPosition())
                    + ", doing " + zombie.goalSelector.getAvailableGoals().stream().filter(goal -> goal.isRunning()).map(goal -> goal.getGoal().getClass().getSimpleName()).toList());
            if (runsToSound && ++rushed[0] == 30) {
                zombie.discard();
                prey.discard();
                force(helper, false);
                helper.succeed();
            }
        });
    }

    private static void force(GameTestHelper helper, boolean on) {
        BlockPos from = helper.absolutePos(new BlockPos(0, 81, 0));
        BlockPos to = helper.absolutePos(new BlockPos(21, 81, 8));
        for (int x = from.getX() >> 4; x <= to.getX() >> 4; x++) {
            for (int z = from.getZ() >> 4; z <= to.getZ() >> 4; z++) helper.getLevel().setChunkForced(x, z, on);
        }
    }

    private static void next(int[] step, int[] wait) {
        step[0]++;
        wait[0] = 0;
    }
}
