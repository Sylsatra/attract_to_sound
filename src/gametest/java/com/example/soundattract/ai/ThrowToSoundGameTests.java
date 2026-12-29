package com.example.soundattract.ai;

import com.example.soundattract.config.separate.IntegrationConfig;
import com.example.soundattract.tracking.SoundTracker;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.level.block.Blocks;
import com.example.soundattract.testing.GameTestHolder;
import com.example.soundattract.testing.PrefixGameTestTemplate;

/** Skeletons, because their entity tag exists without EnhancedAI. Like zombies they steer whatever they ride. */
@GameTestHolder("soundattract_throwtosound")
@PrefixGameTestTemplate(false)
public final class ThrowToSoundGameTests {
    @GameTest(template = "empty", batch = "throwToSound", timeoutTicks = 20000)
    public void carriedMobIsThrownAtTheSound(GameTestHelper helper) {
        run(helper, 300, true);
    }

    @GameTest(template = "empty", batch = "throwToShortSound", timeoutTicks = 20000)
    public void carriedMobIsPutDownWhenTheSoundEnds(GameTestHelper helper) {
        run(helper, 12, false);
    }

    private static void run(GameTestHelper helper, int soundTicks, boolean thrown) {
        var level = helper.getLevel();
        level.setDayTime(18000);
        // Only the chunks of the tiny structure are kept loaded, and a mob that flies out of them stops in mid-air.
        force(helper, true);
        for (int x = -6; x <= 20; x++) {
            for (int z = -6; z <= 8; z++) {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
                for (int y = 1; y < 12; y++) helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
            }
        }
        boolean enabled = IntegrationConfig.ENABLE_PICK_UP_AND_THROW_TO_SOUND.get();
        double chance = IntegrationConfig.PICK_UP_CHANCE.get();
        String lifters = IntegrationConfig.PICK_UP_CAN_PICK_UP_TAG.get();
        String lifted = IntegrationConfig.PICK_UP_CAN_BE_PICKED_UP_TAG.get();
        IntegrationConfig.ENABLE_PICK_UP_AND_THROW_TO_SOUND.set(false); // So that only one of them gets the goal.
        Skeleton thrower = spawn(helper, 0);
        Skeleton other = spawn(helper, 1);
        IntegrationConfig.ENABLE_PICK_UP_AND_THROW_TO_SOUND.set(true);
        IntegrationConfig.PICK_UP_CHANCE.set(1.0);
        IntegrationConfig.PICK_UP_CAN_PICK_UP_TAG.set("minecraft:skeletons");
        IntegrationConfig.PICK_UP_CAN_BE_PICKED_UP_TAG.set("minecraft:skeletons");
        BlockPos sound = helper.absolutePos(new BlockPos(14, 1, 1));
        thrower.goalSelector.addGoal(0, new PickUpAndThrowToSoundGoal(thrower));
        // Goals are added a little after a mob joins. The others would walk both mobs to the sound.
        helper.onEachTick(() -> {
            for (Skeleton mob : java.util.List.of(thrower, other)) {
                mob.goalSelector.getAvailableGoals().stream().filter(goal -> !(goal.getGoal() instanceof PickUpAndThrowToSoundGoal))
                        .toList().forEach(goal -> mob.goalSelector.removeGoal(goal.getGoal()));
            }
        });
        int[] carriedAt = new int[1];
        int[] ticks = new int[1];
        boolean[] over = new boolean[1];
        double startX = other.getX();
        helper.onEachTick(() -> {
            if (over[0] || ticks[0] == 0 && !(isLoaded(helper, -6, -6) && isLoaded(helper, 20, -6) && isLoaded(helper, -6, 8) && isLoaded(helper, 20, 8))) return;
            ticks[0]++;
            if (carriedAt[0] == 0) {
                if (ticks[0] % 15 == 0) SoundTracker.addSound(null, sound, level.dimension().location().toString(), 40, 5 + ticks[0] / 1000.0, soundTicks, "minecraft:entity.generic.explode");
                if (other.getVehicle() == thrower) carriedAt[0] = ticks[0];
                helper.assertTrue(ticks[0] < 600, "the mob was never picked up");
                return;
            }
            if (ticks[0] < carriedAt[0] + 60) {
                if (!thrown || other.getX() < startX + 5) return;
            }
            over[0] = true;
            IntegrationConfig.ENABLE_PICK_UP_AND_THROW_TO_SOUND.set(enabled);
            IntegrationConfig.PICK_UP_CHANCE.set(chance);
            IntegrationConfig.PICK_UP_CAN_PICK_UP_TAG.set(lifters);
            IntegrationConfig.PICK_UP_CAN_BE_PICKED_UP_TAG.set(lifted);
            helper.assertTrue(other.getVehicle() == null, "the mob is still being carried, " + (ticks[0] - carriedAt[0]) + " ticks after it was picked up, "
                    + Math.sqrt(thrower.blockPosition().distSqr(sound)) + " blocks from the sound, running "
                    + thrower.goalSelector.getAvailableGoals().stream().filter(goal -> goal.isRunning()).map(goal -> goal.getGoal().toString()).toList());
            helper.assertTrue(!thrown || other.getX() > startX + 5, "the mob was not thrown towards the sound");
            thrower.discard();
            other.discard();
            force(helper, false);
            helper.succeed();
        });
    }

    private static void force(GameTestHelper helper, boolean on) {
        BlockPos from = helper.absolutePos(new BlockPos(-6, 0, -6));
        BlockPos to = helper.absolutePos(new BlockPos(20, 0, 8));
        for (int x = from.getX() >> 4; x <= to.getX() >> 4; x++) {
            for (int z = from.getZ() >> 4; z <= to.getZ() >> 4; z++) helper.getLevel().setChunkForced(x, z, on);
        }
    }

    private static boolean isLoaded(GameTestHelper helper, int x, int z) {
        return helper.getLevel().isPositionEntityTicking(helper.absolutePos(new BlockPos(x, 1, z)));
    }

    private static Skeleton spawn(GameTestHelper helper, int x) {
        Skeleton mob = EntityType.SKELETON.create(helper.getLevel());
        BlockPos at = helper.absolutePos(new BlockPos(x, 1, 1));
        mob.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        mob.setPersistenceRequired();
        helper.getLevel().addFreshEntity(mob);
        return mob;
    }
}
