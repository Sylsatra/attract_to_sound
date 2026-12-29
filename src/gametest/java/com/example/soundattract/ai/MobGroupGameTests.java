package com.example.soundattract.ai;

import com.example.soundattract.worker.WorkerScheduler.GroupComputeResult;
import com.example.soundattract.ai.RaidManager;
import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.mixin.MobAccessor;
import com.example.soundattract.worker.WorkerComputations;
import com.example.soundattract.worker.WorkerScheduler;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.Blocks;

/** Exercises group application and relay consumption with real level entities. */
public final class MobGroupGameTests {
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "soundattract:group_relay", timeoutTicks = 100)
    public void groupAssignmentRelaysSoundOnce(GameTestHelper helper) {
        for (int x = 0; x <= 5; x++) {
            for (int z = 0; z <= 3; z++) {
                helper.setBlock(x, 0, z, Blocks.STONE);
                helper.setBlock(x, 1, z, Blocks.AIR);
                helper.setBlock(x, 2, z, Blocks.AIR);
            }
        }
        Zombie leader = helper.spawn(EntityType.ZOMBIE, 1, 1, 1);
        Zombie follower = helper.spawn(EntityType.ZOMBIE, 3, 1, 1);
        Zombie edgeFollower = helper.spawn(EntityType.ZOMBIE, 4, 1, 1);
        Zombie deserter = helper.spawn(EntityType.ZOMBIE, 5, 1, 1);
        GroupComputeResult group = new GroupComputeResult(
                helper.getLevel().dimension().location(),
                Map.of(leader.getUUID(), leader.getUUID(), follower.getUUID(), leader.getUUID(),
                        edgeFollower.getUUID(), leader.getUUID(), deserter.getUUID(), deserter.getUUID()),
                Map.of(leader.getUUID(), Set.of(edgeFollower.getUUID())), Set.of(deserter.getUUID()));

        MobGroupManager.applyGroupResult(helper.getLevel(), group);
        if (MobGroupManager.getLeader(follower) != leader || MobGroupManager.getFollowerCount(leader) != 2
                || !MobGroupManager.getFollowers(leader).contains(follower)
                || !MobGroupManager.isEdgeMob(edgeFollower) || !MobGroupManager.isDeserter(deserter)) {
            MobGroupManager.onLevelUnload(com.example.soundattract.testing.Internals.unload(helper.getLevel()));
            helper.fail("Group application lost leader/follower, edge-mob, or deserter state");
            return;
        }

        long now = helper.getLevel().getGameTime();
        MobGroupManager.relaySoundToLeader(follower, "soundattract:gametest", 2.0, 1.0, 1.0, 16.0, 1.0, now);
        List<MobGroupManager.SoundRelay> delivered = MobGroupManager.consumeRelayedSounds(leader);
        List<MobGroupManager.SoundRelay> redelivered = MobGroupManager.consumeRelayedSounds(leader);
        MobGroupManager.relaySoundToLeader(follower, "soundattract:rate_limited", 3.0, 1.0, 1.0, 16.0, 1.0, now + 5);
        List<MobGroupManager.SoundRelay> rateLimited = MobGroupManager.consumeRelayedSounds(leader);
        MobGroupManager.relaySoundToLeader(leader, "soundattract:leader-self", 2.0, 1.0, 1.0, 16.0, 1.0, now);
        List<MobGroupManager.SoundRelay> selfRelay = MobGroupManager.consumeRelayedSounds(leader);
        MobGroupManager.relaySoundToLeader(edgeFollower, "soundattract:stale-relay",
                4.0, 1.0, 1.0, 16.0, 1.0, now - 41L);
        List<MobGroupManager.SoundRelay> staleRelay = MobGroupManager.consumeRelayedSounds(leader);
        MobGroupManager.onLevelUnload(com.example.soundattract.testing.Internals.unload(helper.getLevel()));
        boolean levelStateCleared = MobGroupManager.getLeader(follower) == follower
                && MobGroupManager.getFollowerCount(leader) == 0
                && MobGroupManager.consumeRelayedSounds(leader).isEmpty();

        if (delivered.size() != 1 || !"soundattract:gametest".equals(delivered.get(0).soundId)) {
            helper.fail("Follower sound did not reach the assigned leader exactly once");
            return;
        }
        if (!redelivered.isEmpty() || !rateLimited.isEmpty() || !selfRelay.isEmpty()
                || !staleRelay.isEmpty() || !levelStateCleared) {
            helper.fail("Consumed relay repeated, rate limit/TTL failed, leader self-relay occurred, or level state survived unload: stale="
                    + staleRelay + ", cleared=" + levelStateCleared);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "soundattract:group_caps_reassign", timeoutTicks = 100)
    public void groupComputeHonorsCapsAndReassignsAfterLeaderRemoval(GameTestHelper helper) {
        for (int x = 0; x <= 5; x++) {
            for (int z = 0; z <= 15; z++) {
                helper.setBlock(x, 0, z, Blocks.STONE);
                helper.setBlock(x, 1, z, Blocks.AIR);
                helper.setBlock(x, 2, z, Blocks.AIR);
            }
        }

        List<WorkerScheduler.MobSnapshot> snapshots = new ArrayList<>();
        for (int z : new int[] {1, 13}) {
            for (int x = 1; x <= 4; x++) {
                Zombie mob = helper.spawn(EntityType.ZOMBIE, x, 1, z);
                snapshots.add(new WorkerScheduler.MobSnapshot(
                        mob.getUUID(), mob.getX(), mob.getY(), mob.getZ(), mob.getHealth(), mob.isAlive()));
            }
        }

        var dimension = helper.getLevel().dimension().location();
        WorkerScheduler.ConfigSnapshot config = new WorkerScheduler.ConfigSnapshot(
                5.0, 2, 3, 1.0, 4, 1, 17L);
        WorkerScheduler.GroupComputeResult initial = WorkerComputations.computeGroups(
                snapshots, config, System.currentTimeMillis() + 5_000L, dimension);
        if (initial == null) {
            helper.fail("Group worker returned no result for valid mob snapshots");
            return;
        }

        Map<java.util.UUID, Long> groupSizes = initial.mobUuidToLeaderUuid().values().stream()
                .collect(java.util.stream.Collectors.groupingBy(id -> id, java.util.stream.Collectors.counting()));
        long leaderCount = initial.mobUuidToLeaderUuid().entrySet().stream()
                .filter(entry -> entry.getKey().equals(entry.getValue())).count();
        if (leaderCount != 4 || groupSizes.values().stream().anyMatch(size -> size > 3)
                || groupSizes.values().stream().filter(size -> size == 1).count() != 2 || !initial.deserterUuids().isEmpty()) {
            helper.fail("Group compute exceeded configured caps or did not let the two overflow mobs lead themselves: leaders="
                    + leaderCount + ", sizes=" + groupSizes + ", deserters=" + initial.deserterUuids().size());
            return;
        }

        java.util.UUID removedLeaderId = initial.mobUuidToLeaderUuid().entrySet().stream()
                .filter(entry -> entry.getKey().equals(entry.getValue()))
                .map(Map.Entry::getKey).findFirst().orElseThrow();
        List<WorkerScheduler.MobSnapshot> survivingSnapshots = snapshots.stream()
                .filter(snapshot -> !snapshot.uuid().equals(removedLeaderId))
                .map(snapshot -> new WorkerScheduler.MobSnapshot(
                        snapshot.uuid(), snapshot.x(), snapshot.y(), snapshot.z(), snapshot.health(), snapshot.alive()))
                .toList();
        WorkerScheduler.GroupComputeResult afterRemoval = WorkerComputations.computeGroups(
                survivingSnapshots, config, System.currentTimeMillis() + 5_000L, dimension);
        if (afterRemoval == null || afterRemoval.mobUuidToLeaderUuid().containsKey(removedLeaderId)
                || afterRemoval.mobUuidToLeaderUuid().values().contains(removedLeaderId)) {
            helper.fail("Recomputed groups retained a removed leader UUID");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "soundattract:group_server_stop", timeoutTicks = 100)
    public void serverStopClearsMobGroupStateAndAdvancesGeneration(GameTestHelper helper) {
        Zombie leader = helper.spawn(EntityType.ZOMBIE, 1, 1, 1);
        Zombie follower = helper.spawn(EntityType.ZOMBIE, 3, 1, 1);
        long generationBefore = com.example.soundattract.testing.Internals.groupGeneration();
        GroupComputeResult result = new GroupComputeResult(
                helper.getLevel().dimension().location(),
                Map.of(leader.getUUID(), leader.getUUID(), follower.getUUID(), leader.getUUID()),
                Map.of(), Set.of(), generationBefore);
        MobGroupManager.applyGroupResult(helper.getLevel(), result);
        boolean groupWasActive = MobGroupManager.getLeader(follower) == leader
                && MobGroupManager.getFollowers(leader).contains(follower);

        MobGroupManager.relaySoundToLeader(follower, "soundattract:server-stop", 2.0, 1.0, 1.0,
                16.0, 1.0, helper.getLevel().getGameTime());
        MobGroupManager.onServerStopped(com.example.soundattract.testing.Internals.stopped(helper.getLevel()));

        boolean stateCleared = MobGroupManager.getLeader(follower) == follower
                && MobGroupManager.getFollowers(leader).isEmpty()
                && MobGroupManager.consumeRelayedSounds(leader).isEmpty();
        boolean generationAdvanced = com.example.soundattract.testing.Internals.groupGeneration() > generationBefore;
        if (!groupWasActive || !stateCleared || !generationAdvanced) {
            helper.fail("Server-stop mob-group cleanup failed: activeBefore=" + groupWasActive
                    + ", stateCleared=" + stateCleared + ", generation=" + generationBefore
                    + "->" + com.example.soundattract.testing.Internals.groupGeneration());
            return;
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "soundattract:raid_lifecycle", timeoutTicks = 100)
    public void raidCountdownTracksTargetAndRestoresPersistenceOnClear(GameTestHelper helper) {
        Zombie leader = helper.spawn(EntityType.ZOMBIE, 1, 1, 1);
        int previousCountdown = SoundAttractConfig.COMMON.raidCountdownTicks.get();
        boolean previousReinforcements = SoundAttractConfig.COMMON.enableRaidReinforcements.get();
        BlockPos initialTarget = helper.absolutePos(new BlockPos(6, 1, 1));
        BlockPos updatedTarget = helper.absolutePos(new BlockPos(7, 1, 1));
        Zombie disappearingLeader = helper.spawn(EntityType.ZOMBIE, 2, 1, 2);
        boolean leaderRemovalCancelled = false;
        try {
            SoundAttractConfig.COMMON.raidCountdownTicks.set(20);
            SoundAttractConfig.COMMON.enableRaidReinforcements.set(false);
            RaidManager.scheduleRaid(leader, initialTarget, helper.getLevel().getGameTime());
            boolean scheduled = RaidManager.isRaidTicking(leader)
                    && initialTarget.equals(RaidManager.getRaidTarget(leader))
                    && leader.isPersistenceRequired();
            for (int tick = 0; tick < 5; tick++) RaidManager.tick(helper.getLevel());
            int countdownBeforeDuplicate = RaidManager.getTicksRemaining(leader);
            RaidManager.scheduleRaid(leader, updatedTarget, helper.getLevel().getGameTime());
            boolean duplicateSuppressed = RaidManager.getTicksRemaining(leader) == countdownBeforeDuplicate
                    && initialTarget.equals(RaidManager.getRaidTarget(leader));
            for (int tick = 5; tick < 20; tick++) RaidManager.tick(helper.getLevel());
            boolean advanced = RaidManager.isRaidAdvancing(leader)
                    && RaidManager.getTicksRemaining(leader) == 0;
            RaidManager.updateRaidTarget(leader, updatedTarget);
            boolean targetUpdated = updatedTarget.equals(RaidManager.getRaidTarget(leader));
            RaidManager.clearRaid(leader);
            boolean cleared = !RaidManager.isRaidTicking(leader) && !RaidManager.isRaidAdvancing(leader)
                    && RaidManager.getRaidTarget(leader) == null
                    && !leader.isPersistenceRequired();
            RaidManager.scheduleRaid(disappearingLeader, initialTarget, helper.getLevel().getGameTime());
            disappearingLeader.discard();
            RaidManager.tick(helper.getLevel());
            leaderRemovalCancelled = !RaidManager.isRaidTicking(disappearingLeader)
                    && !RaidManager.isRaidAdvancing(disappearingLeader)
                    && RaidManager.getRaidTarget(disappearingLeader) == null;
            if (!scheduled || !duplicateSuppressed || !advanced || !targetUpdated || !cleared
                    || !leaderRemovalCancelled) {
                helper.fail("Raid state transition/cleanup failed: scheduled=" + scheduled
                        + ", duplicateSuppressed=" + duplicateSuppressed + ", advanced=" + advanced
                        + ", targetUpdated=" + targetUpdated + ", cleared=" + cleared
                        + ", leaderRemovalCancelled=" + leaderRemovalCancelled);
                return;
            }
            helper.succeed();
        } finally {
            RaidManager.clearRaid(leader);
            RaidManager.clearRaid(disappearingLeader);
            SoundAttractConfig.COMMON.raidCountdownTicks.set(previousCountdown);
            SoundAttractConfig.COMMON.enableRaidReinforcements.set(previousReinforcements);
        }
    }

}
