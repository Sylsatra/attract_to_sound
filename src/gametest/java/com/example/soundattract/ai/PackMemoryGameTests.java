package com.example.soundattract.ai;

import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.worker.WorkerScheduler;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import com.example.soundattract.testing.FakePlayer;
import com.example.soundattract.testing.GameTestHolder;
import com.example.soundattract.testing.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/**
 * A pack stands behind a wall and only chases the player because two spotters beside the wall see them. Nobody can walk,
 * so the pack never gets to see the player itself.
 */
@GameTestHolder("soundattract_targetsharing")
@PrefixGameTestTemplate(false)
public final class PackMemoryGameTests {
    private static final int SHARED_BY = 50;
    /** Longer than a report lasts, so that it has to be renewed. */
    private static final int WATCHED_TICKS = 70;

    @GameTest(template = "empty", timeoutTicks = 200, batch = "pack_member_dies")
    public void packRemembersTheTargetWhenAMemberDies(GameTestHelper helper) {
        new Scene(helper).run(true, scene -> {
            Mob victim = scene.hidden.remove(0);
            victim.discard();
            scene.regroup(scene.leader);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "pack_spotter_dies")
    public void packRemembersTheTargetWhileAnotherSpotterSeesIt(GameTestHelper helper) {
        new Scene(helper).run(true, scene -> scene.spotters.remove(0).discard());
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "pack_new_leader")
    public void packRemembersTheTargetUnderANewLeader(GameTestHelper helper) {
        new Scene(helper).run(true, scene -> scene.regroup(scene.hidden.get(1)));
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "pack_leader_dies")
    public void packKeepsChasingWhenItsLeaderDies(GameTestHelper helper) {
        new Scene(helper).run(true, scene -> {
            scene.leader.kill();
            scene.requireNewLeader();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "pack_leader_despawns")
    public void packKeepsChasingWhenItsLeaderDespawns(GameTestHelper helper) {
        new Scene(helper).run(true, scene -> {
            scene.leader.discard();
            scene.requireNewLeader();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "pack_late_update")
    public void lateGroupUpdateDoesNotBringBackADeadLeader(GameTestHelper helper) {
        new Scene(helper).run(true, scene -> {
            scene.leader.kill();
            scene.regroup(scene.leader);
            scene.requireNewLeader();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "pack_nobody_sees")
    public void packGivesUpWhenNobodySeesTheTarget(GameTestHelper helper) {
        new Scene(helper).run(false, scene -> {
            scene.spotters.forEach(Entity::discard);
            scene.spotters.clear();
        });
    }

    private interface Event {
        void happen(Scene scene) throws Exception;
    }

    private static final class Scene {
        final GameTestHelper helper;
        final ServerLevel level;
        final Mob leader;
        final List<Mob> spotters = new ArrayList<>();
        final List<Mob> hidden = new ArrayList<>();
        final FakePlayer player;
        final int updateInterval = SoundAttractConfig.COMMON.groupUpdateInterval.get();

        Scene(GameTestHelper helper) {
            this.helper = helper;
            level = helper.getLevel();
            for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 20, 7, 12)) {
                boolean solid = pos.getY() == 0 || pos.getZ() == 5 && pos.getX() >= 4 && pos.getX() <= 16 && pos.getY() <= 4;
                helper.setBlock(pos, (solid ? Blocks.STONE : Blocks.AIR).defaultBlockState());
            }
            level.setDayTime(18000L);
            player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "pack-memory"));
            player.setGameMode(GameType.SURVIVAL);
            player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(10, 1, 9))));
            level.addNewPlayer(player);
            leader = zombie(10, 2);
            spotters.add(zombie(2, 5));
            spotters.add(zombie(18, 5));
            for (int x = 7; x <= 13; x += 2) hidden.add(zombie(x, 3));
        }

        private Mob zombie(int x, int z) {
            Mob mob = helper.spawn(EntityType.ZOMBIE, x, 1, z);
            mob.setBaby(false);
            mob.setPersistenceRequired();
            mob.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.0D);
            mob.goalSelector.removeAllGoals(goal -> !(goal instanceof MeleeAttackGoal));
            // Enhanced AI has some zombies pick up and throw others.
            mob.targetSelector.removeAllGoals(goal -> !goal.getClass().getName().startsWith("net.minecraft."));
            return mob;
        }

        void run(boolean remembers, Event event) {
            // The mod's own group updates would replace the groups made here.
            SoundAttractConfig.COMMON.groupUpdateInterval.set(20000);
            int[] tick = {0};
            helper.onEachTick(() -> {
                if (tick[0] < 0) return;
                try {
                    step(tick[0]++, remembers, event);
                } catch (Throwable failure) {
                    tick[0] = -1;
                    cleanUp();
                    helper.fail(String.valueOf(failure.getMessage()));
                }
                if (tick[0] > SHARED_BY + WATCHED_TICKS) {
                    tick[0] = -1;
                    cleanUp();
                    helper.succeed();
                }
            });
        }

        private void step(int tick, boolean remembers, Event event) throws Exception {
            player.setHealth(player.getMaxHealth());
            for (Mob spotter : spotters) {
                float yaw = (float) Math.toDegrees(Math.atan2(spotter.getX() - player.getX(), player.getZ() - spotter.getZ()));
                spotter.setYRot(yaw);
                spotter.setYHeadRot(yaw);
            }
            // By now, a group update that had already started is finished.
            if (tick == 10) regroup(leader);
            if (tick == 15) spotters.get(0).setTarget(player);
            if (tick == 18) spotters.get(1).setTarget(player);
            if (tick == SHARED_BY) {
                require(chasing() == hidden.size(), "the spotters should have told the pack, but only " + chasing() + " know");
                event.happen(this);
            }
            if (tick > SHARED_BY && remembers) {
                require(chasing() == hidden.size(), (hidden.size() - chasing()) + " of the pack forgot the player "
                        + (tick - SHARED_BY) + " ticks later");
            }
            if (tick == SHARED_BY + WATCHED_TICKS && !remembers) {
                require(chasing() == 0, chasing() + " of the pack still chase a player nobody sees");
            }
        }

        private long chasing() {
            return hidden.stream().filter(mob -> mob.getTarget() == player).count();
        }

        void requireNewLeader() {
            Mob newLeader = MobGroupManager.getLeader(hidden.get(0));
            require(newLeader != leader && newLeader.isAlive(), "the pack should have a living leader");
            for (List<Mob> mobs : List.of(spotters, hidden)) {
                for (Mob mob : mobs) require(MobGroupManager.getLeader(mob) == newLeader, "the pack should share one leader");
            }
            require(MobGroupManager.getFollowerCount(newLeader) == spotters.size() + hidden.size() - 1,
                    "the new leader should have everyone else as followers");
            require(!MobGroupManager.isEdgeMob(newLeader), "a leader is not an edge mob");
        }

        void regroup(Mob newLeader) throws Exception {
            Map<UUID, UUID> assignments = new HashMap<>();
            for (List<Mob> mobs : List.of(List.of(leader), spotters, hidden)) {
                for (Mob mob : mobs) assignments.put(mob.getUUID(), newLeader.getUUID());
            }
            var generation = MobGroupManager.class.getDeclaredField("serverGeneration");
            generation.setAccessible(true);
            MobGroupManager.applyGroupResult(level, new WorkerScheduler.GroupComputeResult(level.dimension().location(),
                    assignments, Map.of(), Set.of(), ((AtomicLong) generation.get(null)).get()));
        }

        private void cleanUp() {
            SoundAttractConfig.COMMON.groupUpdateInterval.set(updateInterval);
            player.discard();
            leader.discard();
            spotters.forEach(Entity::discard);
            hidden.forEach(Entity::discard);
        }

        private static void require(boolean condition, String message) {
            if (!condition) throw new AssertionError(message);
        }
    }
}
