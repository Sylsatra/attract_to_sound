package com.example.soundattract.ai;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.scents.ScentManager;
import com.example.soundattract.scents.ScentNode;
import com.example.soundattract.scents.ScentSourceType;
import com.example.soundattract.worker.WorkerScheduler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestRegistry;
import net.minecraftforge.gametest.GameTestHolder;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

@GameTestHolder("soundattract_aerialscout")
public final class AerialScoutGameTests {
    @GameTest(template = "empty", timeoutTicks = 800)
    public void completedSwoopSamplesScentOnceAndDoesNotRetryDeniedBudget(GameTestHelper helper) {
        recordSelection("com.example.soundattract.ai.AerialScoutGameTests#completedSwoopSamplesScentOnceAndDoesNotRetryDeniedBudget",
                "aerialscoutgametests.completedswoopsamplesscentonceanddoesnotretrydeniedbudget");
        var level = helper.getLevel();
        boolean previousBrain = SoundAttractConfig.COMMON.enableSecondBrain.get();
        boolean previousSmartEdge = SoundAttractConfig.COMMON.edgeMobSmartBehavior.get();
        boolean previousScent = SoundAttractConfig.COMMON.enableScentSystem.get();
        int previousCueBudget = SoundAttractConfig.COMMON.cueScansPerTick.get();
        int previousScentBudget = SoundAttractConfig.COMMON.scentScanBudgetPerTick.get();
        List<? extends String> previousEligible = SoundAttractConfig.COMMON.scentEligibleMobs.get();
        List<String> eligible = new ArrayList<>(previousEligible);
        if (!eligible.contains("minecraft:parrot")) eligible.add("minecraft:parrot");
        SoundAttractConfig.COMMON.enableSecondBrain.set(true);
        SoundAttractConfig.COMMON.edgeMobSmartBehavior.set(false);
        SoundAttractConfig.COMMON.enableScentSystem.set(false);
        SoundAttractConfig.COMMON.cueScansPerTick.set(128);
        SoundAttractConfig.COMMON.scentScanBudgetPerTick.set(128);
        SoundAttractConfig.COMMON.scentEligibleMobs.set(eligible);

        Mob leader = helper.spawn(EntityType.ZOMBIE, 10, 138, 9);
        Mob parrot = helper.spawn(EntityType.PARROT, 8, 139, 8);
        parrot.setNoGravity(true);
        removeGoals(leader);
        removeGoals(parrot);
        SoundAttractConfig.COMMON.edgeMobSmartBehavior.set(true);
        SoundAttractConfig.COMMON.enableScentSystem.set(true);
        ScentManager manager = level.getCapability(ScentManager.INSTANCE).orElse(null);
        AerialEdgeScoutGoal goal = new AerialEdgeScoutGoal(parrot);
        BlockPos landingPad = helper.absolutePos(new BlockPos(8, 125, 8));
        long[] baselineAccepted = new long[1];
        long[] phaseDeadline = new long[1];
        int[] phase = new int[1];
        long[] firstTick = {level.getGameTime()};
        boolean[] started = new boolean[1];
        boolean[] finished = new boolean[1];
        Path[] ownedPath = new Path[1];
        int[] startedCount = new int[1];

        for (int x = 3; x <= 20; x++) {
            for (int z = 3; z <= 18; z++) {
                for (int y = 125; y <= 143; y++) {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
                }
                helper.setBlock(new BlockPos(x, 124, z), Blocks.STONE.defaultBlockState());
            }
        }
        BlockPos landingFloor = landingPad.below();
        require(!level.getBlockState(landingFloor).isAir(), "the aerial fixture must place a floor below its landing pad");
        int heightmapLandingY = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                landingPad.getX(), landingPad.getZ());
        require(heightmapLandingY == landingPad.getY(), "scout heightmap landing must match its scent pad: heightmapY="
                + heightmapLandingY + " scentPad=" + landingPad);

        Runnable cleanup = () -> {
            SoundAttractConfig.COMMON.enableSecondBrain.set(previousBrain);
            SoundAttractConfig.COMMON.edgeMobSmartBehavior.set(previousSmartEdge);
            SoundAttractConfig.COMMON.enableScentSystem.set(previousScent);
            SoundAttractConfig.COMMON.cueScansPerTick.set(previousCueBudget);
            SoundAttractConfig.COMMON.scentScanBudgetPerTick.set(previousScentBudget);
            SoundAttractConfig.COMMON.scentEligibleMobs.set(previousEligible);
            leader.discard();
            parrot.discard();
        };

        try {
            require(manager != null, "GameTest level must expose the scent capability");
            setGroup(leader, List.of(parrot));
            require(MobGroupManager.getLeader(parrot) == leader && MobGroupManager.isEdgeMob(parrot),
                    "parrot must be installed as an edge member of the test leader");
            manager.addScentNode(new ScentNode(Vec3.atCenterOf(landingPad), level.getGameTime(), 1.0F,
                    UUID.randomUUID(), ScentSourceType.PLAYER_WALK));
            baselineAccepted[0] = ClueDirector.stats(level.getServer()).accepted();
            require(baselineAccepted[0] > 0L, "real player scent must enter the director as baseline raw evidence");
        } catch (Throwable failure) {
            cleanup.run();
            throw new AssertionError(failure);
        }

        Runnable[] advance = new Runnable[1];
        advance[0] = () -> {
            if (finished[0]) return;
            try {
                long now = level.getGameTime();
                setGroup(leader, List.of(parrot));
                if (phase[0] == 0 && !started[0]) {
                    parrot.getNavigation().stop();
                    parrot.setDeltaMovement(Vec3.ZERO);
                    parrot.setPos(landingPad.getX() + 0.5, landingPad.getY() + 2.0, landingPad.getZ() + 0.5);
                }
                if (phase[0] == 0 && now - firstTick[0] > 100L && !field(goal, "initialized")) {
                    throw new AssertionError("aerial scout did not become eligible: alive=" + parrot.isAlive()
                            + " removed=" + parrot.isRemoved() + " vehicle=" + parrot.isVehicle()
                            + " sleeping=" + parrot.isSleeping() + " target=" + parrot.getTarget()
                            + " nav=" + parrot.getNavigation().getClass().getSimpleName() + "/"
                            + parrot.getNavigation().isInProgress() + " leader=" + MobGroupManager.getLeader(parrot)
                            + " edge=" + MobGroupManager.isEdgeMob(parrot) + " controlled="
                            + LivingWallCoordinator.isControlled(parrot) + " smart="
                            + SoundAttractConfig.COMMON.edgeMobSmartBehavior.get() + " scent="
                            + SoundAttractConfig.COMMON.enableScentSystem.get() + " eligible="
                            + SoundAttractConfig.COMMON.scentEligibleMobs.get().contains("minecraft:parrot"));
                }
                if (phase[0] == 0 || phase[0] == 1 || phase[0] == 3) {
                    // As its goals would do; an interest that is not renewed runs out when the server lags.
                    if (phase[0] == 1) ClueDirector.registerInterest(leader);
                    if (phase[0] == 1 && ClueDirector.getActiveHint(leader) != null) {
                        ClueDirector.Hint hint = ClueDirector.getActiveHint(leader);
                        require(hint != null && hint.position().equals(landingPad),
                                "the leader must receive the selected scout scent as its group clue");
                        ClueDirector.invalidatePolicy();
                        ClueDirector.stats(level.getServer());
                        manager.clear();
                        parrot.getNavigation().stop();
                        parrot.setDeltaMovement(Vec3.ZERO);
                        parrot.setPos(landingPad.getX() + 0.5, landingPad.getY() + 2.0, landingPad.getZ() + 0.5);
                        phase[0] = 2;
                        setSwoopSchedule(goal, now);
                        return;
                    }
                    if (phase[0] != 1 && !started[0] && goal.canUse() && field(goal, "swooping")) {
                        if (phase[0] == 2) {
                            manager.addScentNode(new ScentNode(Vec3.atCenterOf(landingPad), level.getGameTime(), 1.0F,
                                    UUID.randomUUID(), ScentSourceType.PLAYER_WALK));
                            baselineAccepted[0] = ClueDirector.stats(level.getServer()).accepted();
                        }
                        goal.start();
                        started[0] = true;
                        startedCount[0]++;
                        ownedPath[0] = (Path) fieldValue(goal, "ownedNavigationPath");
                        require(ownedPath[0] != null && parrot.getNavigation().getPath() == ownedPath[0],
                                "the production aerial goal must own a real flying path before descent");
                        require(ownedPath[0].canReach() && parrot.position().distanceToSqr(landingPad.getX() + 0.5,
                                        landingPad.getY(), landingPad.getZ() + 0.5) > 2.25,
                                "the scout must begin outside landing range with a path that reaches its pad");
                    }
                    if (started[0]) {
                        goal.tick();
                        boolean continuing = goal.canContinueToUse();
                        if (!continuing) {
                            boolean arrived = field(goal, "arrived");
                            if (phase[0] == 3) {
                                require(!arrived, "foreign path preemption must not count as a completed swoop");
                                require(parrot.getNavigation().getPath() == ownedPath[0],
                                        "foreign path must remain installed after the scout goal yields");
                                goal.stop();
                                require(parrot.getNavigation().getPath() == ownedPath[0],
                                        "stopping the scout goal must preserve the exact foreign path object");
                                require(ClueDirector.stats(level.getServer()).accepted() == baselineAccepted[0],
                                        "an aborted foreign-path swoop must not publish scent evidence");
                                finished[0] = true;
                                helper.succeed();
                                cleanup.run();
                                return;
                            }
                            require(arrived, "scent sampling must follow an accepted path that reached its landing radius: pos="
                                    + parrot.position() + " destination=" + fieldValue(goal, "destination")
                                    + " edge=" + MobGroupManager.isEdgeMob(parrot) + " leader="
                                    + MobGroupManager.getLeader(parrot) + " navInProgress="
                                    + parrot.getNavigation().isInProgress() + " path="
                                    + parrot.getNavigation().getPath() + " owned=" + ownedPath[0]);
                            require(parrot.getNavigation().getPath() == ownedPath[0],
                                    "the completed landing must be reached on the exact path owned by the scout");
                            if (phase[0] == 0) {
                                goal.stop();
                                require(ClueDirector.stats(level.getServer()).accepted() == baselineAccepted[0] + 1L,
                                        "one completed landing must publish exactly one scoped scout scent report");
                                ClueDirector.registerInterest(leader);
                                phase[0] = 1;
                            } else {
                                SoundAttractConfig.COMMON.cueScansPerTick.set(1);
                                SoundAttractConfig.COMMON.scentScanBudgetPerTick.set(1);
                                while (CueScanBudget.tryAcquire(leader)) {}
                                require(!CueScanBudget.tryAcquire(leader),
                                        "the test must exhaust the shared per-server cue slot before the denied landing sample");
                                goal.stop();
                                require(ClueDirector.stats(level.getServer()).accepted() == baselineAccepted[0],
                                        "a budget-denied landing must not publish a scoped scent report");
                                phase[0] = 4;
                                phaseDeadline[0] = now + 35L;
                            }
                            started[0] = false;
                        }
                    }
                } else if (phase[0] == 2) {
                    if (!started[0] && goal.canUse() && field(goal, "swooping")) {
                        manager.addScentNode(new ScentNode(Vec3.atCenterOf(landingPad), level.getGameTime(), 1.0F,
                                UUID.randomUUID(), ScentSourceType.PLAYER_WALK));
                        baselineAccepted[0] = ClueDirector.stats(level.getServer()).accepted();
                        goal.start();
                        started[0] = true;
                        startedCount[0]++;
                        ownedPath[0] = (Path) fieldValue(goal, "ownedNavigationPath");
                        require(ownedPath[0] != null && parrot.getNavigation().getPath() == ownedPath[0],
                                "second production swoop must own its path before the denied sample phase");
                        require(ownedPath[0].canReach(), "the denied-budget swoop must use a complete route to the landing pad");
                    }
                    if (!started[0]) {
                        parrot.setDeltaMovement(Vec3.ZERO);
                        parrot.setPos(landingPad.getX() + 0.5, landingPad.getY() + 2.0, landingPad.getZ() + 0.5);
                    }
                    if (started[0]) {
                        goal.tick();
                        boolean continuing = goal.canContinueToUse();
                        if (!continuing) {
                            require(field(goal, "arrived"), "budget denial must be measured at a real landing");
                            SoundAttractConfig.COMMON.cueScansPerTick.set(1);
                            SoundAttractConfig.COMMON.scentScanBudgetPerTick.set(1);
                            while (CueScanBudget.tryAcquire(leader)) {}
                            require(!CueScanBudget.tryAcquire(leader),
                                    "the test must exhaust the shared per-server cue slot before the denied landing sample");
                            goal.stop();
                            require(ClueDirector.stats(level.getServer()).accepted() == baselineAccepted[0],
                                    "a budget-denied landing must not publish a scoped scent report");
                            phase[0] = 4;
                            phaseDeadline[0] = now + 35L;
                            started[0] = false;
                        }
                    }
                } else if (phase[0] == 4) {
                    require(now <= phaseDeadline[0], "the aerial goal exceeded its post-sample yield window");
                    if (goal.canUse()) {
                        require(!field(goal, "swooping"), "a budget-denied sample must not retry during the yield interval");
                    }
                    require(field(goal, "sampleAttempted"),
                            "a denied scent search must remain latched for the current swoop until its next scheduled cycle");
                    if (now >= phaseDeadline[0]) {
                        parrot.getNavigation().stop();
                        parrot.setDeltaMovement(Vec3.ZERO);
                        parrot.setPos(landingPad.getX() + 0.5, landingPad.getY() + 2.0, landingPad.getZ() + 0.5);
                        phase[0] = 5;
                        setSwoopSchedule(goal, now);
                        started[0] = false;
                    }
                } else if (phase[0] == 5) {
                    if (!started[0] && goal.canUse() && field(goal, "swooping")) {
                        goal.start();
                        started[0] = true;
                        startedCount[0]++;
                        ownedPath[0] = (Path) fieldValue(goal, "ownedNavigationPath");
                        require(ownedPath[0] != null, "foreign-path phase must begin with a scout-owned path");
                        parrot.getNavigation().stop();
                        BlockPos foreignTarget = helper.absolutePos(new BlockPos(16, 90, 14));
                        Path foreignPath = parrot.getNavigation().createPath(foreignTarget, 0);
                        require(foreignPath != null && foreignPath != ownedPath[0]
                                        && parrot.getNavigation().moveTo(foreignPath, 1.0D),
                                "the fixture must install a distinct foreign path to preempt the scout");
                        ownedPath[0] = foreignPath;
                        phase[0] = 3;
                    }
                    if (!started[0]) {
                        parrot.setDeltaMovement(Vec3.ZERO);
                        parrot.setPos(landingPad.getX() + 0.5, landingPad.getY() + 2.0, landingPad.getZ() + 0.5);
                    }
                }
            } catch (Throwable failure) {
                cleanup.run();
                helper.fail("aerial scout fixture failed in phase " + phase[0] + " after " + startedCount[0]
                        + " starts: " + failure.getMessage());
            }
        };
        helper.onEachTick(advance[0]);
        helper.runAfterDelay(790, () -> {
            if (finished[0]) return;
            try {
                helper.fail("aerial scout phase stalled: phase=" + phase[0] + " started=" + started[0]
                        + " starts=" + startedCount[0] + " pos=" + parrot.position()
                        + " nextScout=" + fieldValue(goal, "nextScoutTick")
                        + " nextSwoop=" + fieldValue(goal, "nextSwoopTick")
                        + " now=" + level.getGameTime() + " navigationInProgress=" + parrot.getNavigation().isInProgress()
                        + " controlled=" + LivingWallCoordinator.isControlled(parrot)
                        + " edge=" + MobGroupManager.isEdgeMob(parrot)
                        + " smart=" + SoundAttractConfig.COMMON.edgeMobSmartBehavior.get()
                        + " flyingNavigation=" + (parrot.getNavigation() instanceof net.minecraft.world.entity.ai.navigation.FlyingPathNavigation)
                        + " path=" + parrot.getNavigation().getTargetPos());
            } catch (Throwable failure) {
                helper.fail("aerial scout phase stalled in phase " + phase[0] + ": " + failure.getMessage());
            }
            cleanup.run();
        });
    }

    @GameTest(template = "empty", batch = "scout_patrol")
    public void patrolClimbsAndSweepsTheEdgeOfTheGroup(GameTestHelper helper) {
        inScene(helper, scene -> {
            Vec3 center = scene.leader.position();
            Set<Boolean> sides = new java.util.HashSet<>();
            for (int i = 0; i < 6; i++) {
                Vec3 next = scene.nextDestination(false, Long.MAX_VALUE);
                double height = next.y - scene.floorY;
                require(height >= 6 && height <= 10, "a scout should patrol above the ground, but its height is " + height);
                Path path = scene.scout.getNavigation().createPath(BlockPos.containing(next), 0);
                require(path != null && path.canReach(), "the scout should be able to fly to " + next + " from " + scene.scout.position());
                scene.scout.setPos(next);
                if (i >= 2) sides.add((next.x - center.x) * scene.startZ > (next.z - center.z) * scene.startX);
            }
            double radius = Math.sqrt(scene.scout.position().subtract(center).multiply(1, 0, 1).lengthSqr());
            require(radius > 8.5, "the scout should reach the edge of a group of radius 10, but got to " + radius);
            require(sides.size() == 2, "the scout should sweep both sides of its sector");
        });
    }

    @GameTest(template = "empty", batch = "scout_lava")
    public void doesNotLandInLavaOrWater(GameTestHelper helper) {
        inScene(helper, scene -> {
            scene.scout.setPos(scene.scout.position().add(0, 6, 0));
            for (var liquid : List.of(Blocks.LAVA, Blocks.WATER)) {
                scene.level.setBlockAndUpdate(new BlockPos(scene.scout.getBlockX(), scene.floorY, scene.scout.getBlockZ()), liquid.defaultBlockState());
                Vec3 next = scene.nextDestination(false);
                require(next.y > scene.floorY + 2, "the scout should fly on instead of landing in " + liquid);
            }
            scene.level.setBlockAndUpdate(new BlockPos(scene.scout.getBlockX(), scene.floorY, scene.scout.getBlockZ()), Blocks.AIR.defaultBlockState());
            require(scene.nextDestination(true).y == scene.floorY, "the scout should land on dry ground");
        });
    }

    @GameTest(template = "empty", batch = "scout_roof")
    public void landsUnderARoof(GameTestHelper helper) {
        inScene(helper, scene -> {
            for (BlockPos pos : BlockPos.betweenClosed(-14, 9, -14, 14, 9, 14)) {
                scene.level.setBlockAndUpdate(pos.offset(scene.leader.getBlockX(), scene.floorY, scene.leader.getBlockZ()), Blocks.STONE.defaultBlockState());
            }
            scene.scout.setPos(scene.scout.position().add(0, 4, 0));
            require(scene.nextDestination(true).y == scene.floorY, "the scout should land on the ground, not on the roof");
            Vec3 patrol = scene.nextDestination(false, Long.MAX_VALUE);
            require(patrol.y > scene.floorY + 4 && patrol.y < scene.floorY + 9, "the scout should patrol below the roof, not at " + patrol);
        });
    }

    @GameTest(template = "empty", batch = "scout_scent")
    public void smellsAcrossAChunkBorder(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos origin = helper.absolutePos(BlockPos.ZERO);
        BlockPos landing = new BlockPos((origin.getX() | 15), origin.getY() + 2, origin.getZ());
        ScentManager manager = level.getCapability(ScentManager.INSTANCE).orElseThrow(IllegalStateException::new);
        long now = level.getGameTime();
        ScentNode near = new ScentNode(Vec3.atCenterOf(landing.east(3)), now, 1.0F, UUID.randomUUID(), ScentSourceType.PLAYER_WALK);
        level.getChunk(landing.east(3));
        manager.addScentNode(near);
        ScentNode found = manager.findFreshPlayerScentAt(landing, now, 1200, 8.0);
        ScentNode tooFar = manager.findFreshPlayerScentAt(landing, now, 1200, 2.0);
        helper.assertTrue(found != null && found.getOwnerUUID().equals(near.getOwnerUUID()), "a scent 3 blocks away in the next chunk should be found");
        helper.assertTrue(tooFar == null, "a scent outside the radius should not be found");
        helper.succeed();
    }

    private interface SceneTest {
        void run(Scene scene) throws Exception;
    }

    /** A leader on flat ground, with a scout standing 4 blocks away in a group of radius 10. */
    private static final class Scene {
        final net.minecraft.server.level.ServerLevel level;
        final Mob leader;
        final Mob scout;
        final AerialEdgeScoutGoal goal;
        final int floorY;
        final double startX;
        final double startZ;

        Scene(GameTestHelper helper) {
            level = helper.getLevel();
            BlockPos center = helper.absolutePos(new BlockPos(16, 100, 16));
            floorY = center.getY();
            for (BlockPos pos : BlockPos.betweenClosed(-14, -1, -14, 14, 14, 14)) {
                level.setBlock(center.offset(pos), (pos.getY() < 0 ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 2);
            }
            leader = helper.spawn(EntityType.ZOMBIE, 16, 100, 16);
            scout = helper.spawn(EntityType.PARROT, 19, 100, 18);
            scout.setNoGravity(true);
            removeGoals(leader);
            removeGoals(scout);
            startX = scout.getX() - leader.getX();
            startZ = scout.getZ() - leader.getZ();
            goal = new AerialEdgeScoutGoal(scout);
        }

        Vec3 nextDestination(boolean swoop) throws Exception {
            return nextDestination(swoop, 0L);
        }

        /** Lets the scout choose where to go next; {@code swoop} is what it should choose. */
        Vec3 nextDestination(boolean swoop, long nextSwoopTick) throws Exception {
            setGroup(leader, List.of(scout));
            Field field = AerialEdgeScoutGoal.class.getDeclaredField("initialized");
            field.setAccessible(true);
            field.setBoolean(goal, true);
            setSwoopSchedule(goal, 0L);
            field = AerialEdgeScoutGoal.class.getDeclaredField("nextSwoopTick");
            field.setAccessible(true);
            field.setLong(goal, nextSwoopTick);
            require(goal.canUse(), "the scout should have somewhere to go from " + scout.position());
            require(field(goal, "swooping") == swoop, swoop ? "the scout should land" : "the scout should not land here");
            return (Vec3) fieldValue(goal, "destination");
        }
    }

    private static void inScene(GameTestHelper helper, SceneTest test) {
        var config = SoundAttractConfig.COMMON;
        boolean brain = config.enableSecondBrain.get();
        boolean smartEdge = config.edgeMobSmartBehavior.get();
        boolean scent = config.enableScentSystem.get();
        double radius = config.leaderGroupRadius.get();
        List<? extends String> eligible = config.scentEligibleMobs.get();
        Scene scene = new Scene(helper);
        try {
            config.enableSecondBrain.set(true);
            config.edgeMobSmartBehavior.set(true);
            config.enableScentSystem.set(true);
            config.leaderGroupRadius.set(10.0);
            config.scentEligibleMobs.set(List.of("minecraft:parrot"));
            test.run(scene);
        } catch (Throwable failure) {
            throw new net.minecraft.gametest.framework.GameTestAssertException(String.valueOf(failure.getMessage()));
        } finally {
            config.enableSecondBrain.set(brain);
            config.edgeMobSmartBehavior.set(smartEdge);
            config.enableScentSystem.set(scent);
            config.leaderGroupRadius.set(radius);
            config.scentEligibleMobs.set(eligible);
            scene.leader.discard();
            scene.scout.discard();
        }
        helper.succeed();
    }

    private static void setGroup(Mob leader, List<Mob> followers) throws Exception {
        Map<UUID, UUID> assignments = new HashMap<>();
        assignments.put(leader.getUUID(), leader.getUUID());
        for (Mob follower : followers) assignments.put(follower.getUUID(), leader.getUUID());
        Field generationField = MobGroupManager.class.getDeclaredField("serverGeneration");
        generationField.setAccessible(true);
        long generation = ((AtomicLong) generationField.get(null)).get();
        Map<UUID, Set<UUID>> edges = Map.of(leader.getUUID(), Set.copyOf(
                followers.stream().map(Mob::getUUID).toList()));
        WorkerScheduler.GroupComputeResult edgedResult = new WorkerScheduler.GroupComputeResult(
                leader.level().dimension().location(), assignments, edges, Set.of(), generation);
        MobGroupManager.applyGroupResult((net.minecraft.server.level.ServerLevel) leader.level(), edgedResult);
    }

    private static void removeGoals(Mob mob) {
        List<net.minecraft.world.entity.ai.goal.Goal> goals = new ArrayList<>();
        for (WrappedGoal wrapped : mob.goalSelector.getAvailableGoals()) goals.add(wrapped.getGoal());
        for (var goal : goals) mob.goalSelector.removeGoal(goal);
        mob.getNavigation().stop();
    }

    private static boolean field(AerialEdgeScoutGoal goal, String name) throws Exception {
        return (boolean) fieldValue(goal, name);
    }

    private static Object fieldValue(AerialEdgeScoutGoal goal, String name) throws Exception {
        Field field = AerialEdgeScoutGoal.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(goal);
    }

    private static void setSwoopSchedule(AerialEdgeScoutGoal goal, long tick) throws Exception {
        for (String name : List.of("nextScoutTick", "nextSwoopTick")) {
            Field field = AerialEdgeScoutGoal.class.getDeclaredField(name);
            field.setAccessible(true);
            field.setLong(goal, tick);
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void recordSelection(String selector, String registryName) {
        long registered = GameTestRegistry.getAllTestFunctions().stream()
                .filter(function -> function.getTestName().equalsIgnoreCase(registryName)).count();
        require(registered == 1L, "expected one registered GameTest for " + selector + " but found " + registered);
        SoundAttractMod.LOGGER.info("GAMETEST_SELECTION selector={} registered={}", selector, registered);
    }
}
