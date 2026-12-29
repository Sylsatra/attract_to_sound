package com.example.soundattract.raid;

import com.example.soundattract.ai.RaidManager;
import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.mixin.MobAccessor;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.Blocks;

/** Exercises per-type and per-raid total caps through the real spawning path. */
public final class RaidReinforcementGameTests {
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "soundattract:raid_reinforcements", timeoutTicks = 100)
    public void raidReinforcementHonorsEntityAndTotalCapsAndClearsOwnership(GameTestHelper helper) {
        for (int x = 0; x <= 16; x++) {
            for (int z = 0; z <= 12; z++) {
                helper.setBlock(x, 0, z, Blocks.STONE);
                helper.setBlock(x, 1, z, Blocks.AIR);
                helper.setBlock(x, 2, z, Blocks.AIR);
            }
        }
        ServerLevel level = helper.getLevel();
        Zombie zombieLeader = helper.spawn(EntityType.ZOMBIE, 5, 1, 6);
        Skeleton skeletonLeader = helper.spawn(EntityType.SKELETON, 11, 1, 6);
        BlockPos zombieTarget = helper.absolutePos(new BlockPos(8, 1, 10));
        BlockPos skeletonTarget = helper.absolutePos(new BlockPos(14, 1, 10));

        int previousTotal = SoundAttractConfig.COMMON.raidMaxTotalMobs.get();
        int previousInterval = SoundAttractConfig.COMMON.raidReinforcementInterval.get();
        double previousDifficulty = SoundAttractConfig.COMMON.raidReinforcementDifficultyMultiplier.get();
        List<? extends String> previousCaps = SoundAttractConfig.COMMON.raidReinforcementCaps.get();
        String zombieId = BuiltInRegistries.ENTITY_TYPE.getKey(EntityType.ZOMBIE).toString();
        String skeletonId = BuiltInRegistries.ENTITY_TYPE.getKey(EntityType.SKELETON).toString();
        boolean previousEnabled = SoundAttractConfig.COMMON.enableRaidReinforcements.get();
        SoundAttractConfig.COMMON.enableRaidReinforcements.set(true);
        Runnable cleanup = () -> {
            SoundAttractConfig.COMMON.enableRaidReinforcements.set(previousEnabled);
            RaidManager.clearRaid(zombieLeader);
            RaidManager.clearRaid(skeletonLeader);
            SoundAttractConfig.COMMON.raidMaxTotalMobs.set(previousTotal);
            SoundAttractConfig.COMMON.raidReinforcementInterval.set(previousInterval);
            SoundAttractConfig.COMMON.raidReinforcementDifficultyMultiplier.set(previousDifficulty);
            SoundAttractConfig.COMMON.raidReinforcementCaps.set(previousCaps);
        };

        try {
            SoundAttractConfig.COMMON.raidReinforcementInterval.set(20);
            SoundAttractConfig.COMMON.raidReinforcementDifficultyMultiplier.set(1.0);
            SoundAttractConfig.COMMON.raidReinforcementCaps.set(List.of(zombieId + ",1", skeletonId + ",2"));
            SoundAttractConfig.COMMON.raidMaxTotalMobs.set(10);
        } catch (Throwable t) {
            cleanup.run();
            throw t;
        }

        helper.runAfterDelay(21, () -> {
            try {
                com.example.soundattract.testing.Internals.reinforce(level, zombieLeader, zombieTarget, EntityType.ZOMBIE);
                List<Mob> zombies = com.example.soundattract.testing.Internals.reinforcements(zombieLeader);
                if (zombies.size() != 1 || zombies.get(0).getType() != EntityType.ZOMBIE) {
                    cleanup.run();
                    helper.fail("Expected one zombie reinforcement under its per-type cap, got " + zombies.size());
                    return;
                }
                helper.runAfterDelay(21, () -> afterZombieCap(helper, level, zombieLeader, skeletonLeader,
                        zombieTarget, skeletonTarget, zombies, cleanup));
            } catch (Throwable t) {
                cleanup.run();
                throw t;
            }
        });
    }

    private static void afterZombieCap(GameTestHelper helper, ServerLevel level, Zombie zombieLeader,
                                       Skeleton skeletonLeader, BlockPos zombieTarget, BlockPos skeletonTarget,
                                       List<Mob> zombies, Runnable cleanup) {
        try {
            com.example.soundattract.testing.Internals.reinforce(level, zombieLeader, zombieTarget, EntityType.ZOMBIE);
            int zombieCountAtTypeCap = com.example.soundattract.testing.Internals.reinforcements(zombieLeader).size();

            SoundAttractConfig.COMMON.raidMaxTotalMobs.set(1);
            com.example.soundattract.testing.Internals.reinforce(level, zombieLeader, zombieTarget, EntityType.SKELETON);
            int zombieLeaderTotalAtCap = com.example.soundattract.testing.Internals.reinforcements(zombieLeader).size();

            SoundAttractConfig.COMMON.raidMaxTotalMobs.set(10);
            com.example.soundattract.testing.Internals.reinforce(level, skeletonLeader, skeletonTarget, EntityType.SKELETON);
            List<Mob> firstSkeleton = com.example.soundattract.testing.Internals.reinforcements(skeletonLeader);
            if (zombieCountAtTypeCap != 1 || zombieLeaderTotalAtCap != 1
                    || firstSkeleton.size() != 1 || firstSkeleton.get(0).getType() != EntityType.SKELETON) {
                cleanup.run();
                helper.fail("Per-type or total cap failed: zombies=" + zombieCountAtTypeCap
                        + ", zombieLeaderTotal=" + zombieLeaderTotalAtCap
                        + ", skeletons=" + firstSkeleton.size());
                return;
            }
            helper.runAfterDelay(21, () -> afterFirstSkeleton(helper, level, zombieLeader, skeletonLeader,
                    zombieTarget, skeletonTarget, zombies, cleanup));
        } catch (Throwable t) {
            cleanup.run();
            throw t;
        }
    }

    private static void afterFirstSkeleton(GameTestHelper helper, ServerLevel level, Zombie zombieLeader,
                                          Skeleton skeletonLeader, BlockPos zombieTarget, BlockPos skeletonTarget,
                                          List<Mob> zombies, Runnable cleanup) {
        try {
            com.example.soundattract.testing.Internals.reinforce(level, skeletonLeader, skeletonTarget, EntityType.SKELETON);
            List<Mob> skeletons = com.example.soundattract.testing.Internals.reinforcements(skeletonLeader);
            if (skeletons.size() != 2 || skeletons.stream().anyMatch(mob -> mob.getType() != EntityType.SKELETON)) {
                cleanup.run();
                helper.fail("A second skeleton was not allowed under its per-type cap of two: " + skeletons.size());
                return;
            }
            helper.runAfterDelay(21, () -> finishCapsAndOwnership(helper, level, zombieLeader, skeletonLeader,
                    zombieTarget, skeletonTarget, zombies, cleanup));
        } catch (Throwable t) {
            cleanup.run();
            throw t;
        }
    }

    private static void finishCapsAndOwnership(GameTestHelper helper, ServerLevel level, Zombie zombieLeader,
                                               Skeleton skeletonLeader, BlockPos zombieTarget, BlockPos skeletonTarget,
                                               List<Mob> zombies, Runnable cleanup) {
        try {
            com.example.soundattract.testing.Internals.reinforce(level, skeletonLeader, skeletonTarget, EntityType.SKELETON);
            List<Mob> skeletons = com.example.soundattract.testing.Internals.reinforcements(skeletonLeader);
            boolean totalCapApplied = skeletons.size() == 2;

            RaidManager.scheduleRaid(zombieLeader, zombieTarget, level.getGameTime());
            RaidManager.scheduleRaid(skeletonLeader, skeletonTarget, level.getGameTime());
            zombies.forEach(mob -> RaidManager.registerPersistentRaidMob(zombieLeader, mob));
            skeletons.forEach(mob -> RaidManager.registerPersistentRaidMob(skeletonLeader, mob));
            boolean allOwnedBeforeClear = zombieLeader.isPersistenceRequired()
                    && skeletonLeader.isPersistenceRequired()
                    && zombies.stream().allMatch(mob -> mob.isPersistenceRequired())
                    && skeletons.stream().allMatch(mob -> mob.isPersistenceRequired());

            cleanup.run();
            boolean allOwnershipCleared = !zombieLeader.isPersistenceRequired()
                    && !skeletonLeader.isPersistenceRequired()
                    && zombies.stream().noneMatch(mob -> mob.isPersistenceRequired())
                    && skeletons.stream().noneMatch(mob -> mob.isPersistenceRequired());
            boolean reinforcementStateCleared = com.example.soundattract.testing.Internals.reinforcements(zombieLeader).isEmpty()
                    && com.example.soundattract.testing.Internals.reinforcements(skeletonLeader).isEmpty();
            if (!totalCapApplied || !allOwnedBeforeClear || !allOwnershipCleared || !reinforcementStateCleared) {
                helper.fail("Raid cap/ownership mismatch: skeletonCount=" + skeletons.size()
                        + ", totalCapApplied=" + totalCapApplied + ", ownedBeforeClear=" + allOwnedBeforeClear
                        + ", cleared=" + allOwnershipCleared
                        + ", reinforcementStateCleared=" + reinforcementStateCleared);
                return;
            }
            helper.succeed();
        } finally {
            cleanup.run();
        }
    }
}
