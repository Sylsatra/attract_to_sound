package com.example.soundattract.event;

import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.ai.MobGroupManager;
import com.example.soundattract.worker.WorkerScheduler;
import com.example.soundattract.network.AwarenessSnapshotMessage;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import com.example.soundattract.testing.GameTestHolder;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.lang.reflect.Field;

@GameTestHolder("soundattract_awareness")
public final class AwarenessServerNeoForgeGameTests {
    @GameTest(template = "empty")
    public void groupedFollowerRetainsDistantElevatedTarget(GameTestHelper helper) throws Exception {
        var level = helper.getLevel();
        Mob leader = helper.spawn(EntityType.ZOMBIE, 4, 2, 4);
        Mob follower = helper.spawn(EntityType.ZOMBIE, 20, 2, 4);
        Mob solo = helper.spawn(EntityType.ZOMBIE, 20, 2, 12);
        Mob groupedTarget = helper.spawnWithNoFreeWill(EntityType.COW, 0, 5, 4);
        Mob soloTarget = helper.spawnWithNoFreeWill(EntityType.COW, 0, 5, 12);
        leader.setNoAi(true);
        follower.setNoAi(true);
        solo.setNoAi(true);
        groupedTarget.setNoGravity(true);
        soloTarget.setNoGravity(true);
        follower.setTarget(groupedTarget);
        solo.setTarget(soloTarget);
        setGroup(leader, follower);
        double previousGroupDistance = SoundAttractConfig.COMMON.groupDistance.get();
        try {
            SoundAttractConfig.COMMON.groupDistance.set(24.0D);
            helper.assertTrue(follower.getX() - groupedTarget.getX() == 20.0D
                            && solo.getX() - soloTarget.getX() == 20.0D,
                    "grouped and solo fixtures must both exceed the solo retention radius");
            helper.assertTrue(StealthDetectionEvents.shouldRetainUnreachableTarget(follower, groupedTarget),
                    "a grouped follower within configured group distance must retain the elevated target");
            helper.assertTrue(!StealthDetectionEvents.shouldRetainUnreachableTarget(solo, soloTarget),
                    "a solo mob outside the base radius must still release an unreachable target");
            helper.succeed();
        } finally {
            SoundAttractConfig.COMMON.groupDistance.set(previousGroupDistance);
            leader.discard();
            follower.discard();
            solo.discard();
            groupedTarget.discard();
            soloTarget.discard();
        }
    }

    private static void setGroup(Mob leader, Mob follower) throws Exception {
        Map<UUID, UUID> assignments = new HashMap<>();
        assignments.put(leader.getUUID(), leader.getUUID());
        assignments.put(follower.getUUID(), leader.getUUID());
        Field generationField = MobGroupManager.class.getDeclaredField("serverGeneration");
        generationField.setAccessible(true);
        long generation = ((AtomicLong) generationField.get(null)).get();
        WorkerScheduler.GroupComputeResult result = new WorkerScheduler.GroupComputeResult(
                leader.level().dimension().location(), assignments, Map.of(), Set.of(), generation);
        MobGroupManager.applyGroupResult((net.minecraft.server.level.ServerLevel) leader.level(), result);
    }

    @GameTest(template = "empty")
    public void retainsOnlyNearbyUnreachableElevatedCombatTargets(GameTestHelper helper) {
        Mob zombie = helper.spawn(EntityType.ZOMBIE, 6, 2, 6);
        Mob target = helper.spawnWithNoFreeWill(EntityType.COW, 8, 5, 6);
        zombie.setNoAi(true);
        zombie.getNavigation().stop();
        target.setNoGravity(true);
        target.setPos(zombie.getX() + 2.0D, zombie.getY() + 3.0D, zombie.getZ());
        zombie.setTarget(target);

        helper.assertTrue(StealthDetectionEvents.shouldRetainUnreachableTarget(zombie, target),
                "a stationary zombie should retain its nearby elevated target when navigation has stopped: target="
                        + zombie.getTarget() + " yGap=" + (target.getY() - zombie.getY())
                        + " horizontal=" + zombie.distanceToSqr(target)
                        + " navDone=" + zombie.getNavigation().isDone()
                        + " stuck=" + zombie.getNavigation().isStuck());

        target.setPos(zombie.getX() + 2.0D, zombie.getY(), zombie.getZ());
        helper.assertTrue(!StealthDetectionEvents.shouldRetainUnreachableTarget(zombie, target),
                "same-height targets must still follow normal stealth target loss");

        target.setPos(zombie.getX() + 17.0D, zombie.getY() + 3.0D, zombie.getZ());
        helper.assertTrue(!StealthDetectionEvents.shouldRetainUnreachableTarget(zombie, target),
                "a target outside the short combat retention radius must still be forgotten normally");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "stealthBaseline")
    public void reusesPlayerStealthBaselineUntilNextTick(GameTestHelper helper) {
        var level = helper.getLevel();
        Vec3 origin = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 81, 3)));
        ServerPlayer player = new ServerPlayer(level.getServer(), level,
                new GameProfile(UUID.randomUUID(), "stealth-baseline"),
                net.minecraft.server.level.ClientInformation.createDefault());
        player.setPos(origin.x, origin.y, origin.z);

        var initial = StealthDetectionEvents.getOrComputePlayerStealthBaseline(player, level);
        player.setPos(origin.x + 1.0, origin.y, origin.z);
        var sameTick = StealthDetectionEvents.getOrComputePlayerStealthBaseline(player, level);
        helper.assertTrue(initial == sameTick, "repeated observer queries must reuse the same baseline during a tick");

        helper.runAfterDelay(1, () -> {
            var nextTick = StealthDetectionEvents.getOrComputePlayerStealthBaseline(player, level);
            helper.assertTrue(nextTick != initial && nextTick.gameTime() > initial.gameTime(),
                    "the next tick must recompute the player baseline");
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public void preservesAlertOrderCapAndLivePositions(GameTestHelper helper) {
        var level = helper.getLevel();
        Vec3 origin = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 81, 3)));
        ServerPlayer player = new ServerPlayer(level.getServer(), level,
                new GameProfile(UUID.randomUUID(), "awareness"),
                net.minecraft.server.level.ClientInformation.createDefault());
        player.setPos(origin.x, origin.y, origin.z);
        var config = SoundAttractConfig.COMMON;
        boolean previousStealth = config.enableStealthMechanics.get();
        double previousRange = config.maxStealthDetectionRange.get();
        List<Mob> mobs = new ArrayList<>();

        try {
            config.enableStealthMechanics.set(false);
            config.maxStealthDetectionRange.set(8.0);
            for (int i = 0; i < 130; i++) {
                var mob = EntityType.ZOMBIE.create(level);
                helper.assertTrue(mob != null, "test zombie must be created");
                mob.setPos(origin.x, origin.y, origin.z + 1.0);
                mob.setNoAi(true);
                mob.setNoGravity(true);
                helper.assertTrue(level.addFreshEntity(mob), "test zombie must join the world");
                mobs.add(mob);
            }

            level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(48.0), Mob::isAlive)
                    .stream().filter(mob -> !mobs.contains(mob)).toList().forEach(Mob::discard);
            List<Mob> ordered = level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(48.0), Mob::isAlive);
            helper.assertTrue(ordered.size() == 130 && ordered.containsAll(mobs),
                    "the player must query exactly the 130 test mobs");
            Mob nearMiss = ordered.get(0);
            AwarenessServerEvents.recordNearMiss(nearMiss);
            var initial = AwarenessServerEvents.scanAwareness(level, player);
            helper.assertTrue(initial.maximumDetectionRange() == 8.0,
                    "the visibility maximum must include live mobs inside detection range");
            assertAlerts(helper, initial.alerts(), ordered.subList(0, 128));
            helper.assertTrue(initial.alerts().get(0).type() == 3 && initial.alerts().get(1).type() == 2,
                    "a near miss must take precedence over current detection");

            nearMiss.setPos(origin.x, origin.y + 50.0, origin.z);
            var updated = AwarenessServerEvents.scanAwareness(level, player);
            assertAlerts(helper, updated.alerts(), ordered.subList(1, 129));
        } finally {
            config.enableStealthMechanics.set(previousStealth);
            config.maxStealthDetectionRange.set(previousRange);
            mobs.forEach(Mob::discard);
        }
        helper.succeed();
    }

    private static void assertAlerts(GameTestHelper helper, List<AwarenessSnapshotMessage.Alert> alerts,
                                     List<Mob> expected) {
        helper.assertTrue(alerts.size() == expected.size(), "the snapshot must contain the first 128 alerts");
        for (int i = 0; i < expected.size(); i++) {
            Mob mob = expected.get(i);
            AwarenessSnapshotMessage.Alert alert = alerts.get(i);
            helper.assertTrue(alert.mobId().equals(mob.getUUID()) && alert.entityId() == mob.getId(),
                    "the alert must preserve entity query order and identity at index " + i);
        }
    }
}
