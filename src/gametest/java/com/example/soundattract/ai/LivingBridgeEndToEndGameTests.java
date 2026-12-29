package com.example.soundattract.ai;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.config.separate.LivingWallConfig;
import com.example.soundattract.config.DebugLoggingConfig;
import com.example.soundattract.event.StealthDetectionEvents;
import com.mojang.authlib.GameProfile;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import com.example.soundattract.testing.FakePlayer;
import net.minecraftforge.common.ForgeConfigSpec;
import com.example.soundattract.testing.GameTestHolder;
import com.example.soundattract.testing.PrefixGameTestTemplate;

@GameTestHolder("soundattract_bridge_e2e")
@PrefixGameTestTemplate(false)
public final class LivingBridgeEndToEndGameTests {
    private static final int MAX_ADMISSION_ATTEMPTS = 8;
    private static final int MAX_OBSERVATION_TICKS = 5000;
    private static final int FIXTURE_MAX_X = 23;
    private static final int FIXTURE_MAX_Y = 24;
    private static final int FIXTURE_MAX_Z = 17;
    private static boolean previousFormationDiagnostics;
    private static boolean previousConstructionDiagnostics;
    private static boolean previousRoutingDiagnostics;
    private static boolean previousAdmissionDiagnostics;
    private static long previousAdmissionBackoffUntil;
    private static ServerLevel admissionFixtureLevel;
    private static boolean previousMobSpawning;
    private static boolean previousStealth;
    private static boolean restoreStealthAfterBridge;
    private static boolean elevatedTargetRetentionChecked;

    private static final class SupplementalProbe {
        final Set<UUID> originalWorkers = new java.util.HashSet<>();
        final Set<UUID> admissionRoster = new java.util.HashSet<>();
        final Set<UUID> freshWorkers = new java.util.HashSet<>();
        final Set<UUID> initialPlacedWorkers = new java.util.HashSet<>();
        String witnessFingerprint;
        Object committedExecution;
        CompletableFuture<?> blockedAssignmentFuture;
        UUID rankingBlockedWorker;
        boolean injected;
        boolean rankingStalled;
        boolean feederAdvanced;
    }

    @GameTest(template = "livingwallcoordinatorgametests.empty", timeoutTicks = 5600)
    public void wallLedgeBridgeBuildsAndEntersTraversal(GameTestHelper helper) {
        if ("elevated_combat_target".equals(System.getProperty("livingBridgeFixture"))
                || "bridge_persistence".equals(System.getProperty("livingBridgeFixture"))
                || "supplemental_recruitment".equals(System.getProperty("livingBridgeFixture"))
                || "committed_offset_foundation".equals(System.getProperty("livingBridgeFixture"))) {
            helper.succeed();
            return;
        }
        prepareBridgeFixture(helper, false);
    }

    @GameTest(template = "livingwallcoordinatorgametests.empty", timeoutTicks = 5600, batch = "combat_target")
    public void wallLedgeBridgeBuildsWithFourBlockElevatedCombatTarget(GameTestHelper helper) {
        if (LivingBridgeParityFixture.selected() || "bridge_persistence".equals(System.getProperty("livingBridgeFixture"))
                || "supplemental_recruitment".equals(System.getProperty("livingBridgeFixture"))
                || "committed_offset_foundation".equals(System.getProperty("livingBridgeFixture"))) {
            helper.succeed();
            return;
        }
        prepareBridgeFixture(helper, true);
    }

    @GameTest(template = "livingwallcoordinatorgametests.empty", timeoutTicks = 5600, batch = "persistence")
    public void completedCrosserLeavesBridgeForNextMob(GameTestHelper helper) {
        if (!"bridge_persistence".equals(System.getProperty("livingBridgeFixture"))) {
            helper.succeed();
            return;
        }
        prepareBridgeFixture(helper, false, true);
    }

    @GameTest(template = "livingwallcoordinatorgametests.empty", timeoutTicks = 5600, batch = "supplemental")
    public void committedBridgeRecruitsFreshWorkersAfterRosterShortage(GameTestHelper helper) {
        if (!"supplemental_recruitment".equals(System.getProperty("livingBridgeFixture"))) {
            helper.succeed();
            return;
        }
        prepareBridgeFixture(helper, false, false, true);
    }

    @GameTest(template = "livingwallcoordinatorgametests.empty", timeoutTicks = 5600, batch = "offset_foundation")
    public void committedFoundationOffsetDoesNotBlockUpperLayerAdmission(GameTestHelper helper) {
        if (!"committed_offset_foundation".equals(System.getProperty("livingBridgeFixture"))) {
            helper.succeed();
            return;
        }
        prepareBridgeFixture(helper, false, false, false, true);
    }

    private static void prepareBridgeFixture(GameTestHelper helper, boolean elevatedCombatTarget) {
        prepareBridgeFixture(helper, elevatedCombatTarget, false, false, false);
    }

    private static void prepareBridgeFixture(GameTestHelper helper, boolean elevatedCombatTarget,
                                             boolean verifyBridgePersistence) {
        prepareBridgeFixture(helper, elevatedCombatTarget, verifyBridgePersistence, false, false);
    }

    private static void prepareBridgeFixture(GameTestHelper helper, boolean elevatedCombatTarget,
                                             boolean verifyBridgePersistence,
                                             boolean verifySupplementalRecruitment) {
        prepareBridgeFixture(helper, elevatedCombatTarget, verifyBridgePersistence,
                verifySupplementalRecruitment, false);
    }

    private static void prepareBridgeFixture(GameTestHelper helper, boolean elevatedCombatTarget,
                                             boolean verifyBridgePersistence,
                                             boolean verifySupplementalRecruitment,
                                             boolean verifyCommittedOffset) {
        LivingWallConfig.ENABLE_LIVING_WALL.set(true);
        previousFormationDiagnostics = setFormationDiagnostics(true);
        previousConstructionDiagnostics = setDebugFeature(DebugLoggingConfig.Feature.LIVING_WALL_CONSTRUCTION, true);
        previousRoutingDiagnostics = setDebugFeature(DebugLoggingConfig.Feature.LIVING_WALL_ROUTING, true);
        previousAdmissionDiagnostics = setDebugFeature(DebugLoggingConfig.Feature.LIVING_WALL_ADMISSION, true);
        ServerLevel level = helper.getLevel();
        BlockPos origin = new BlockPos(0, -60, 0);
        helper.assertTrue(!LivingBridgeRouteData.get(level).admissionBlocked(level.dimension().location().toString()),
                "bridge E2E requires an unquarantined admission dimension");
        forceFixtureChunks(level, origin);
        previousMobSpawning = level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).get();
        elevatedTargetRetentionChecked = false;
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, level.getServer());
        AABB fixtureArea = new AABB(origin, origin.offset(FIXTURE_MAX_X, FIXTURE_MAX_Y, FIXTURE_MAX_Z));
        level.getEntitiesOfClass(Mob.class, fixtureArea, mob -> true).forEach(Entity::discard);
        level.setDayTime(18000L);

        if (LivingBridgeParityFixture.selected()) {
            LivingBridgeParityFixture.prepareTerrain(level, origin);
        } else {
            prepareDryFixtureTerrain(level, origin);
            for (int z = 1; z <= 14; z++) {
                for (int y = 1; y <= 3; y++) {
                    level.setBlockAndUpdate(origin.offset(9, y, z), Blocks.STONE.defaultBlockState());
                }
            }
            for (int x = 10; x <= 11; x++) {
                for (int z = 1; z <= 14; z++) {
                    level.setBlockAndUpdate(origin.offset(x, 4, z), Blocks.STONE.defaultBlockState());
                }
            }
        }
        FakePlayer player = null;
        if (elevatedCombatTarget) {
            previousStealth = SoundAttractConfig.COMMON.enableStealthMechanics.get();
            SoundAttractConfig.COMMON.enableStealthMechanics.set(false);
            restoreStealthAfterBridge = true;
            for (int y = 3; y <= 6; y++) {
                level.setBlockAndUpdate(origin.offset(10, y, 11), Blocks.STONE.defaultBlockState());
            }
            level.setBlockAndUpdate(origin.offset(9, 6, 11), Blocks.STONE.defaultBlockState());
            player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "bridge-pillar"));
            player.setGameMode(GameType.SURVIVAL);
            player.setPos(Vec3.atBottomCenterOf(origin.offset(10, 7, 11)));
            level.addNewPlayer(player);
        }

        List<Mob> workers = new ArrayList<>();
        for (int i = 0; i < 32; i++) {
            Mob worker = EntityType.ZOMBIE.create(level);
            if (worker == null) {
                restoreDiagnostics();
                cleanupBridgeFixture(workers, player);
                helper.fail("could not create a bridge worker");
                return;
            }
            if (LivingBridgeParityFixture.selected()) LivingBridgeParityFixture.seedWorker(worker, i);
            worker.setPos(origin.getX() + 2.5F + (i % 4) * 1.35F, origin.getY() + 1.0F,
                    origin.getZ() + 2.5F + (i / 4) * 1.35F);
            level.addFreshEntity(worker);
            worker.setPersistenceRequired();
            worker.goalSelector.removeAllGoals(goal -> goal instanceof RandomStrollGoal);
            worker.targetSelector.removeAllGoals(goal -> goal instanceof net.minecraft.world.entity.ai.goal.target.TargetGoal);
            worker.setNoAi(true);
            worker.setOnGround(true);
            workers.add(worker);
        }
        BlockPos threat = LivingBridgeParityFixture.selected()
                ? LivingBridgeParityFixture.threat(origin) : origin.offset(10, 3, 11);
        if (player != null) {
            threat = player.blockPosition();
        }
        BlockPos fixedThreat = threat;
        FakePlayer fixedPlayer = player;
        try {
            freezeAutonomousAdmission(level);
        } catch (ReflectiveOperationException exception) {
            restoreDiagnostics();
            cleanupBridgeFixture(workers, player);
            helper.fail("could not isolate the bridge E2E admission: " + exception);
            return;
        }
        helper.runAfterDelay(60, () -> admitAndObserve(helper, level, workers, fixedThreat, fixedPlayer, 0,
                verifyBridgePersistence, verifySupplementalRecruitment, verifyCommittedOffset));
    }

    private static void freezeAutonomousAdmission(ServerLevel level) throws ReflectiveOperationException {
        Method stateMethod = LivingWallCoordinator.class.getDeclaredMethod("state", ServerLevel.class);
        stateMethod.setAccessible(true);
        Object state = stateMethod.invoke(null, level);
        Field backoff = state.getClass().getDeclaredField("admissionBackoffUntil");
        backoff.setAccessible(true);
        previousAdmissionBackoffUntil = backoff.getLong(state);
        admissionFixtureLevel = level;
        backoff.setLong(state, Long.MAX_VALUE);
    }

    private static void forceFixtureChunks(ServerLevel level, BlockPos origin) {
        int minChunkX = Math.floorDiv(origin.getX(), 16);
        int maxChunkX = Math.floorDiv(origin.getX() + FIXTURE_MAX_X, 16);
        int minChunkZ = Math.floorDiv(origin.getZ(), 16);
        int maxChunkZ = Math.floorDiv(origin.getZ() + FIXTURE_MAX_Z, 16);
        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                level.setChunkForced(chunkX, chunkZ, true);
                level.getChunkSource().getChunk(chunkX, chunkZ, ChunkStatus.FULL, true);
            }
        }
    }

    private static void prepareDryFixtureTerrain(ServerLevel level, BlockPos origin) {
        var stone = Blocks.STONE.defaultBlockState();
        var air = Blocks.AIR.defaultBlockState();
        for (int x = 0; x <= FIXTURE_MAX_X; x++) {
            for (int z = 0; z <= FIXTURE_MAX_Z; z++) {
                boolean boundary = x == 0 || x == FIXTURE_MAX_X || z == 0 || z == FIXTURE_MAX_Z;
                level.setBlockAndUpdate(origin.offset(x, 0, z), stone);
                level.setBlockAndUpdate(origin.offset(x, FIXTURE_MAX_Y, z), stone);
                if (boundary) {
                    for (int y = 1; y < FIXTURE_MAX_Y; y++) {
                        level.setBlockAndUpdate(origin.offset(x, y, z), stone);
                    }
                }
            }
        }
        for (int x = 1; x < FIXTURE_MAX_X; x++) {
            for (int z = 1; z < FIXTURE_MAX_Z; z++) {
                for (int y = 1; y < FIXTURE_MAX_Y; y++) {
                    level.setBlockAndUpdate(origin.offset(x, y, z), air);
                }
            }
        }
    }

    private static void admitAndObserve(GameTestHelper helper, ServerLevel level, List<Mob> workers,
                                        BlockPos threat, FakePlayer player, int attempt,
                                        boolean verifyBridgePersistence,
                                        boolean verifySupplementalRecruitment,
                                        boolean verifyCommittedOffset) {
        try {
            List<String> requestResults = new ArrayList<>();
            Method targetsMethod = LivingWallCoordinator.class.getDeclaredMethod("findClusterTargets",
                    ServerLevel.class, List.class, BlockPos.class);
            targetsMethod.setAccessible(true);
            List<?> targets = (List<?>) targetsMethod.invoke(null, level, workers, threat);

            Method requestMethod = LivingWallCoordinator.class.getDeclaredMethod("findConstructionRequest",
                    ServerLevel.class, List.class, BlockPos.class, BlockPos.class);
            requestMethod.setAccessible(true);
            Method prepareMethod = findPrepareFormationMethod();
            for (Object target : targets) {
                Object request = requestMethod.invoke(null, level, workers, threat, target);
                if (request == null) {
                    requestResults.add(target + ":request=null");
                    continue;
                }

                if (player != null) workers.forEach(worker -> {
                    worker.getSensing().tick();
                    worker.setTarget(player);
                });
                long targetedWorkers = player == null ? workers.size()
                        : workers.stream().filter(worker -> worker.getTarget() == player).count();
                if (targetedWorkers == 0) {
                    requestResults.add(target + ":no workers retained the real player");
                    continue;
                }
                workers.forEach(worker -> worker.setNoAi(false));
                boolean prepared = (boolean) prepareMethod.invoke(null, workers.get(0), target,
                        level.getGameTime(), workers, request);
                if (!prepared) {
                    requestResults.add(target + ":prepare=false");
                    workers.forEach(worker -> worker.setNoAi(true));
                    if (player != null) workers.forEach(worker -> worker.setTarget(null));
                    continue;
                }

                Object formation = findFormationForPlanner(level, workers.get(0));
                if (formation == null) {
                    restoreDiagnostics();
                    cleanupBridgeFixture(workers, player);
                    helper.fail("coordinator accepted the bridge request but did not retain its formation");
                    return;
                }
                workers.forEach(worker -> {
                    worker.setTarget(null);
                    worker.setAggressive(false);
                });
                SupplementalProbe supplementalProbe = verifySupplementalRecruitment
                        ? createSupplementalProbe(workers, formation) : null;
                helper.runAfterDelay(1, () -> observeBridge(helper, level, workers, formation, player, 0, 0,
                        verifyBridgePersistence, null, null, supplementalProbe, verifyCommittedOffset));
                return;
            }

            if (attempt + 1 >= MAX_ADMISSION_ATTEMPTS) {
                restoreDiagnostics();
                cleanupBridgeFixture(workers, player);
                helper.fail("no bridge formation admitted after " + MAX_ADMISSION_ATTEMPTS
                        + " attempts; threat=" + threat + " targets=" + targets
                        + " requests=" + requestResults
                        + " workersTargetingPlayer=" + workers.stream()
                        .filter(worker -> worker.getTarget() == player).count());
                return;
            }
            helper.runAfterDelay(61, () -> admitAndObserve(helper, level, workers, threat, player, attempt + 1,
                    verifyBridgePersistence, verifySupplementalRecruitment, verifyCommittedOffset));
        } catch (ReflectiveOperationException exception) {
            restoreDiagnostics();
            cleanupBridgeFixture(workers, player);
            helper.fail("bridge admission failed: " + exception);
        }
    }

    @SuppressWarnings("unchecked")
    private static boolean setFormationDiagnostics(boolean enabled) {
        return setDebugFeature(DebugLoggingConfig.Feature.LIVING_WALL_FORMATION, enabled);
    }

    @SuppressWarnings("unchecked")
    private static boolean setDebugFeature(DebugLoggingConfig.Feature feature, boolean enabled) {
        boolean previous = DebugLoggingConfig.isEnabled(feature);
        try {
            Field featuresField = DebugLoggingConfig.class.getDeclaredField("FEATURES");
            featuresField.setAccessible(true);
            Map<DebugLoggingConfig.Feature, ForgeConfigSpec.BooleanValue> features =
                    (Map<DebugLoggingConfig.Feature, ForgeConfigSpec.BooleanValue>) featuresField.get(null);
            features.get(feature).set(enabled);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("unable to configure bridge test diagnostics", exception);
        }
        return previous;
    }

    private static void restoreDiagnostics() {
        setDebugFeature(DebugLoggingConfig.Feature.LIVING_WALL_FORMATION, previousFormationDiagnostics);
        setDebugFeature(DebugLoggingConfig.Feature.LIVING_WALL_CONSTRUCTION, previousConstructionDiagnostics);
        setDebugFeature(DebugLoggingConfig.Feature.LIVING_WALL_ROUTING, previousRoutingDiagnostics);
        setDebugFeature(DebugLoggingConfig.Feature.LIVING_WALL_ADMISSION, previousAdmissionDiagnostics);
    }

    private static Method findPrepareFormationMethod() throws NoSuchMethodException {
        for (Method method : LivingWallCoordinator.class.getDeclaredMethods()) {
            if (method.getName().equals("prepareFormation") && method.getParameterCount() == 5) {
                method.setAccessible(true);
                return method;
            }
        }
        throw new NoSuchMethodException("prepareFormation(ServerLevel, Mob, long, List, ConstructionRequest)");
    }

    private static Object findFormationForPlanner(ServerLevel level, Mob planner) throws ReflectiveOperationException {
        Method stateMethod = LivingWallCoordinator.class.getDeclaredMethod("state", ServerLevel.class);
        stateMethod.setAccessible(true);
        Object state = stateMethod.invoke(null, level);
        Object formations = field(state, "formations");
        for (Object formation : ((Map<?, ?>) formations).values()) {
            if (planner.getUUID().equals(field(formation, "plannerId"))) return formation;
        }
        return null;
    }

    private static SupplementalProbe createSupplementalProbe(List<Mob> workers, Object formation)
            throws ReflectiveOperationException {
        SupplementalProbe probe = new SupplementalProbe();
        for (Mob worker : workers) probe.originalWorkers.add(worker.getUUID());
        probe.admissionRoster.addAll((Set<UUID>) field(formation, "localRoster"));
        probe.committedExecution = field(formation, "committedExecution");
        return probe;
    }

    private static void observeBridge(GameTestHelper helper, ServerLevel level, List<Mob> workers,
                                      Object formation, FakePlayer player, int tick, int peakPlacements,
                                      boolean verifyBridgePersistence, Mob firstCrosser, Mob secondCrosser,
                                      SupplementalProbe supplementalProbe, boolean verifyCommittedOffset) {
        try {
            if (LivingBridgeParityFixture.selected()) LivingBridgeParityFixture.assertWorkersStayDry(helper, workers);
            if (player != null && !elevatedTargetRetentionChecked) {
                Mob controlled = workers.stream().filter(LivingWallCoordinator::isControlled).findFirst().orElse(null);
                Mob unclaimed = workers.stream().filter(worker -> !LivingWallCoordinator.isControlled(worker))
                        .findFirst().orElse(null);
                if (controlled != null && unclaimed != null) {
                    controlled.setTarget(player);
                    unclaimed.setTarget(player);
                    boolean controlledRetained = StealthDetectionEvents.shouldRetainUnreachableTarget(controlled, player);
                    boolean unclaimedRetained = StealthDetectionEvents.shouldRetainUnreachableTarget(unclaimed, player);
                    controlled.setTarget(null);
                    unclaimed.setTarget(null);
                    helper.assertTrue(!controlledRetained && unclaimedRetained,
                            "pillar target retention must remain for unclaimed pursuers but yield for bridge-controlled builders");
                    elevatedTargetRetentionChecked = true;
                }
            }
            int placements = ((Map<?, ?>) field(formation, "successfulPlacementProvenance")).size();
            int updatedPeakPlacements = Math.max(peakPlacements, placements);
            List<?> currentMembers = (List<?>) field(formation, "members");
            int columns = ((Number) field(formation, "columnCount")).intValue();
            Vec3 forcedCommittedOffset = new Vec3(0.0D, 2.0D, 0.0D);
            int assembledSlots = ((Number) field(formation, "assembledSlots")).intValue();
            if (verifyCommittedOffset && currentMembers.size() == columns && assembledSlots == columns
                    && !forcedCommittedOffset.equals(field(formation, "sourceStagingOffset"))) {
                setField(formation, "sourceStagingOffset", forcedCommittedOffset);
                SoundAttractMod.LOGGER.info("[LivingBridgeEndToEndTest] injected nonzero staging offset after committed foundation bridge={}",
                        field(formation, "id"));
            }
            if (verifyCommittedOffset && forcedCommittedOffset.equals(field(formation, "sourceStagingOffset"))
                    && currentMembers.size() > columns
                    && ((Number) field(formation, "assembledSlots")).intValue() > columns) {
                restoreDiagnostics();
                cleanupBridgeFixture(workers, player);
                helper.succeed();
                return;
            }
            if ("ROTATE".equals(field(formation, "phase").toString())) {
                for (Object member : (List<?>) field(formation, "members")) {
                    if (!(member instanceof UUID uuid) || !(level.getEntity(uuid) instanceof Mob mob)) continue;
                    BlockPos overlap = firstSolidBlockOverlap(level, mob);
                    if (overlap != null) {
                        restoreDiagnostics();
                        cleanupBridgeFixture(workers, player);
                        helper.fail("tilting bridge member passed through solid block " + overlap + " at " + mob.position());
                        return;
                    }
                }
            }
            if (tick % 100 == 0 || tick >= MAX_OBSERVATION_TICKS) {
                SoundAttractMod.LOGGER.info("[LivingBridgeEndToEndTest] tick={} phase={} placements={} assembled={}/{} columns={} members={} builders={} pending={} reservations={} tickets={} reports={} activeWorker={} activeSlot={} collapsed={} reason={} detail={}",
                        tick, field(formation, "phase"), placements,
                        field(formation, "assembledSlots"), field(formation, "requiredBodies"),
                        field(formation, "columnCount"),
                        ((List<?>) field(formation, "members")).size(),
                        ((Set<?>) field(formation, "structuralBuilderIds")).size(),
                        ((List<?>) field(formation, "pendingBuilderIds")).size(),
                        ((Set<?>) field(formation, "builderReservations")).size(),
                        ((Map<?, ?>) field(formation, "ticketGoals")).size(),
                        ((Set<?>) field(formation, "recruitmentArrivalReports")).size(),
                        field(formation, "activeStructuralWorkerId"), field(formation, "activeStructuralSlot"),
                        field(formation, "collapsed"), field(formation, "collapseReason"),
                        field(formation, "collapseDetail"));
                logAssemblyLockPredicates(level, formation, tick);
            }
            int requiredBodies = ((Number) field(formation, "requiredBodies")).intValue();
            if (supplementalProbe != null && !supplementalProbe.injected
                    && placements >= 4 && placements < requiredBodies) {
                injectFreshSupplementalWorkers(level, workers, formation, supplementalProbe);
                SoundAttractMod.LOGGER.info("[LivingBridgeEndToEndTest] injected supplemental workers after placements={} required={} bridge={}",
                        placements, requiredBodies, field(formation, "id"));
            }
            if (supplementalProbe != null && supplementalProbe.injected && placements >= 4
                    && !supplementalProbe.rankingStalled) {
                stallRankingForAssembledTicket(level, formation, supplementalProbe);
            } else if (supplementalProbe != null && supplementalProbe.rankingStalled
                    && !supplementalProbe.feederAdvanced) {
                observeAssembledTicketFeederProgress(formation, supplementalProbe);
            }
            boolean fullyAssembled = placements >= ((Number) field(formation, "requiredBodies")).intValue()
                    && "TRAVERSE".equals(field(formation, "phase").toString())
                    && !(boolean) field(formation, "collapsed");
            Set<?> completedCrossers = (Set<?>) field(formation, "completedCrossers");
            Set<UUID> memberIds = new java.util.HashSet<>((List<UUID>) field(formation, "members"));
            boolean freshWorkerJoined = supplementalProbe != null
                    && supplementalProbe.freshWorkers.stream().anyMatch(memberIds::contains);
            if (supplementalProbe != null) {
                Set<UUID> placedWorkers = new java.util.HashSet<>(
                        ((Map<UUID, BlockPos>) field(formation, "successfulPlacementProvenance")).keySet());
                boolean originalLayersRemain = placedWorkers.containsAll(supplementalProbe.initialPlacedWorkers);
                if (supplementalProbe.injected && freshWorkerJoined
                        && memberIds.size() >= requiredBodies && originalLayersRemain
                        && supplementalProbe.feederAdvanced
                        && supplementalProbe.admissionRoster.equals(field(formation, "localRoster"))
                        && supplementalProbe.witnessFingerprint.equals(witnessFingerprint(formation))
                        && supplementalProbe.committedExecution == field(formation, "committedExecution")
                        && !(boolean) field(formation, "collapsed")) {
                    restoreDiagnostics();
                    cleanupBridgeFixture(workers, player);
                    helper.succeed();
                    return;
                }
            }
            if (fullyAssembled && !verifyBridgePersistence && !verifyCommittedOffset) {
                if (LivingBridgeParityFixture.selected()) {
                    long createdTick = ((Number) field(formation, "createdTick")).longValue();
                    SoundAttractMod.LOGGER.info("[LivingBridgeParity] buildTicks={} elapsedFixtureTicks={} bodies={} dryWorkers={}",
                            level.getGameTime() - createdTick, helper.getTick(), requiredBodies, workers.size());
                }
                restoreDiagnostics();
                cleanupBridgeFixture(workers, player);
                helper.succeed();
                return;
            }
            if (supplementalProbe != null && memberIds.size() >= requiredBodies && !freshWorkerJoined) {
                restoreDiagnostics();
                cleanupBridgeFixture(workers, player);
                helper.fail("the committed formation reached its required member count without a fresh supplemental worker");
                return;
            }
            if (supplementalProbe != null && (boolean) field(formation, "collapsed")) {
                restoreDiagnostics();
                cleanupBridgeFixture(workers, player);
                helper.fail("the bridge collapsed before a fresh supplemental worker joined; placements="
                        + placements + " peakPlacements=" + updatedPeakPlacements + " members=" + memberIds);
                return;
            }
            if (verifyBridgePersistence && fullyAssembled && firstCrosser == null) {
                isolatePersistenceFixture(level, workers, formation);
                firstCrosser = spawnCrosserAtBridgeEntry(level, formation);
                if (firstCrosser == null) {
                    restoreDiagnostics();
                    cleanupBridgeFixture(workers, player);
                    helper.fail("could not spawn the first crosser on the completed bridge");
                    return;
                }
                workers.add(firstCrosser);
                if (!completeTestCrosserAtDestination(level, formation, firstCrosser)) {
                    restoreDiagnostics();
                    cleanupBridgeFixture(workers, player);
                    helper.fail("the first test crosser did not complete production landing validation");
                    return;
                }
            }
            boolean firstCompleted = firstCrosser != null && completedCrossers.contains(firstCrosser.getUUID());
            if (verifyBridgePersistence && firstCompleted) {
                if (!bridgeMembersRemain(level, formation, placements)) {
                    restoreDiagnostics();
                    cleanupBridgeFixture(workers, player);
                    helper.fail("living bridge stopped existing after its first crosser reached the destination");
                    return;
                }
                if (secondCrosser == null) {
                    secondCrosser = spawnCrosserAtBridgeEntry(level, formation);
                    if (secondCrosser == null) {
                        restoreDiagnostics();
                        cleanupBridgeFixture(workers, player);
                        helper.fail("could not spawn a second crosser after the first completed");
                        return;
                    }
                    workers.add(secondCrosser);
                    if (!prepareCrosserForTraversal(level, formation, secondCrosser)) {
                        restoreDiagnostics();
                        cleanupBridgeFixture(workers, player);
                        helper.fail("could not place the second test crosser into the coordinator traversal state");
                        return;
                    }
                    if (!bridgeMembersRemain(level, formation, placements)) {
                        restoreDiagnostics();
                        cleanupBridgeFixture(workers, player);
                        helper.fail("the assembled bridge disappeared when the second crosser arrived");
                        return;
                    }
                    Object transit = ((Map<?, ?>) field(formation, "crosserTransit")).get(secondCrosser.getUUID());
                    Method advance = java.util.Arrays.stream(LivingWallCoordinator.class.getDeclaredMethods())
                            .filter(method -> method.getName().equals("advanceCrosser")
                                    && method.getParameterCount() == 5).findFirst().orElseThrow();
                    advance.setAccessible(true);
                    if (!(boolean) advance.invoke(null, level, formation, secondCrosser, transit, level.getGameTime())
                            || !hasCrosserAdvancedOnBridge(formation, secondCrosser.getUUID())) {
                        restoreDiagnostics();
                        cleanupBridgeFixture(workers, player);
                        helper.fail("the second crosser did not advance from the first bridge slot");
                        return;
                    }
                    if (!bridgeMembersRemain(level, formation, placements)) {
                        restoreDiagnostics();
                        cleanupBridgeFixture(workers, player);
                        helper.fail("the assembled bridge disappeared while the second crosser climbed");
                        return;
                    }
                    SoundAttractMod.LOGGER.info("[BridgePersistenceTest] verified firstCompleted={} secondState={} secondSlot={} assembled={}/{} members={}",
                            firstCrosser.getUUID(), field(transit, "state"), field(transit, "slot"),
                            field(formation, "assembledSlots"), field(formation, "requiredBodies"),
                            ((List<?>) field(formation, "members")).size());
                    restoreDiagnostics();
                    cleanupBridgeFixture(workers, player);
                    helper.succeed();
                    return;
                }
                boolean secondAdvanced = completedCrossers.contains(secondCrosser.getUUID())
                        || hasCrosserAdvancedOnBridge(formation, secondCrosser.getUUID());
                if (secondAdvanced) {
                    if (!bridgeMembersRemain(level, formation, placements)) {
                        restoreDiagnostics();
                        cleanupBridgeFixture(workers, player);
                        helper.fail("the bridge stopped existing while the second crosser advanced");
                        return;
                    }
                    restoreDiagnostics();
                    cleanupBridgeFixture(workers, player);
                    helper.succeed();
                    return;
                }
            }
            if ((boolean) field(formation, "collapsed") || tick >= MAX_OBSERVATION_TICKS) {
                Object reason = field(formation, "collapseReason");
                Object detail = field(formation, "collapseDetail");
                if (reason != null && reason.toString().startsWith("tilt_obstructed_slot_")) {
                    logTiltObstruction(level, formation, Integer.parseInt(reason.toString()
                            .substring("tilt_obstructed_slot_".length())));
                }
                if ("pillar_contact_lost".equals(reason)) logPillarContact(level, formation);
                if ("tilt_projected_contact_lost".equals(reason)) logProjectedContactFailure(level, formation);
                String failure = "bridge did not place members and complete a crossing: phase="
                        + field(formation, "phase") + " collapsed=" + field(formation, "collapsed")
                        + " reason=" + reason + " detail=" + detail + " placements=" + placements
                        + " peakPlacements=" + updatedPeakPlacements + " required="
                        + field(formation, "requiredBodies") + " first=" + crosserProgress(formation, firstCrosser)
                        + " second=" + crosserProgress(formation, secondCrosser)
                        + " completedCrossers=" + completedCrossers + " firstAdmission="
                        + crosserAdmissionProgress(level, formation, firstCrosser);
                restoreDiagnostics();
                cleanupBridgeFixture(workers, player);
                helper.fail(failure);
                return;
            }
            Mob nextFirstCrosser = firstCrosser;
            Mob nextCrosser = secondCrosser;
            helper.runAfterDelay(1, () -> observeBridge(helper, level, workers, formation, player, tick + 1,
                    updatedPeakPlacements, verifyBridgePersistence, nextFirstCrosser, nextCrosser,
                    supplementalProbe, verifyCommittedOffset));
        } catch (ReflectiveOperationException exception) {
            restoreDiagnostics();
            cleanupBridgeFixture(workers, player);
            helper.fail("bridge observation failed: " + exception);
        }
    }

    private static void injectFreshSupplementalWorkers(ServerLevel level, List<Mob> workers,
                                                       Object formation, SupplementalProbe probe)
            throws ReflectiveOperationException {
        probe.witnessFingerprint = witnessFingerprint(formation);
        probe.initialPlacedWorkers.addAll(
                ((Map<UUID, BlockPos>) field(formation, "successfulPlacementProvenance")).keySet());
        Set<UUID> protectedWorkers = new java.util.HashSet<>((List<UUID>) field(formation, "members"));
        protectedWorkers.addAll((List<UUID>) field(formation, "pendingBuilderIds"));
        protectedWorkers.add((UUID) field(formation, "plannerId"));
        for (UUID id : probe.originalWorkers) {
            if (protectedWorkers.contains(id)) continue;
            invokeFormationMethod("releaseRecruiter", level, formation, id, level.getGameTime());
            Entity entity = level.getEntity(id);
            if (entity != null) entity.discard();
        }
        BlockPos pivot = (BlockPos) field(formation, "pivot");
        Vec3 forward = (Vec3) field(field(formation, "plan"), "forward");
        Vec3 lateral = new Vec3(-forward.z, 0.0D, forward.x);
        for (int i = 0; i < 16; i++) {
            Mob worker = EntityType.ZOMBIE.create(level);
            if (worker == null) continue;
            double across = (i % 4 - 1.5D) * 1.35D;
            double back = 2.0D + (i / 4) * 1.25D;
            Vec3 spawn = Vec3.atBottomCenterOf(pivot).subtract(forward.scale(back)).add(lateral.scale(across));
            worker.setPos(spawn.x, pivot.getY(), spawn.z);
            worker.setPersistenceRequired();
            worker.setOnGround(true);
            if (!level.addFreshEntity(worker)) continue;
            workers.add(worker);
            probe.freshWorkers.add(worker.getUUID());
        }
        probe.injected = probe.freshWorkers.size() >= 8;
    }

    private static void stallRankingForAssembledTicket(ServerLevel level, Object formation, SupplementalProbe probe)
            throws ReflectiveOperationException {
        if (field(formation, "activeIntakeWorkerId") != null) return;
        Map<?, ?> tickets = (Map<?, ?>) field(formation, "mobTickets");
        Map<?, ?> goals = (Map<?, ?>) field(formation, "ticketGoals");
        for (Map.Entry<?, ?> entry : tickets.entrySet()) {
            Object ticket = entry.getValue();
            if (ticket == null || !"ASSEMBLED".equals(field(ticket, "state").toString())
                    || !goals.containsKey(entry.getKey())) continue;
            Mob worker = level.getEntity((UUID) entry.getKey()) instanceof Mob mob ? mob : null;
            Method ownerCheck = java.util.Arrays.stream(LivingWallCoordinator.class.getDeclaredMethods())
                    .filter(method -> method.getName().equals("isCurrentAssemblyOwner")
                            && method.getParameterCount() == 4).findFirst().orElseThrow();
            ownerCheck.setAccessible(true);
            if (worker == null || !(boolean) ownerCheck.invoke(null, level, formation, worker, ticket)) continue;
            probe.rankingBlockedWorker = (UUID) entry.getKey();
            probe.blockedAssignmentFuture = new CompletableFuture<>();
            Field future = formation.getClass().getDeclaredField("assignmentFuture");
            future.setAccessible(true);
            future.set(formation, probe.blockedAssignmentFuture);
            ((Map<?, ?>) field(formation, "rankedAssemblySlots")).clear();
            probe.rankingStalled = true;
            SoundAttractMod.LOGGER.info("[LivingBridgeEndToEndTest] stalled route ranking for assembled worker={} bridge={}",
                    probe.rankingBlockedWorker, field(formation, "id"));
            return;
        }
    }

    private static void observeAssembledTicketFeederProgress(Object formation, SupplementalProbe probe)
            throws ReflectiveOperationException {
        Object ticket = ((Map<?, ?>) field(formation, "mobTickets")).get(probe.rankingBlockedWorker);
        if (ticket != null && "ASSEMBLED".equals(field(ticket, "state").toString())) return;
        probe.feederAdvanced = true;
        Field future = formation.getClass().getDeclaredField("assignmentFuture");
        future.setAccessible(true);
        if (future.get(formation) == probe.blockedAssignmentFuture) future.set(formation, null);
        SoundAttractMod.LOGGER.info("[LivingBridgeEndToEndTest] assembled worker advanced while ranking was stalled worker={} state={} bridge={}",
                probe.rankingBlockedWorker, field(ticket, "state"), field(formation, "id"));
    }

    private static String witnessFingerprint(Object formation) throws ReflectiveOperationException {
        Object witness = field(formation, "traversalWitness");
        if (witness == null) return null;
        Method fingerprint = witness.getClass().getDeclaredMethod("identityFingerprint");
        fingerprint.setAccessible(true);
        return (String) fingerprint.invoke(witness);
    }

    private static boolean bridgeMembersRemain(ServerLevel level, Object formation, int placements)
            throws ReflectiveOperationException {
        if ((boolean) field(formation, "collapsed")
                || !"TRAVERSE".equals(field(formation, "phase").toString())
                || placements < ((Number) field(formation, "requiredBodies")).intValue()
                || ((Number) field(formation, "assembledSlots")).intValue()
                < ((Number) field(formation, "requiredBodies")).intValue()) return false;
        for (Object member : (List<?>) field(formation, "members")) {
            if (!(member instanceof UUID uuid) || !(level.getEntity(uuid) instanceof Mob mob)
                    || !mob.isAlive() || mob.isRemoved()) return false;
        }
        return true;
    }

    private static boolean hasCrosserAdvancedOnBridge(Object formation, UUID crosserId)
            throws ReflectiveOperationException {
        Object transit = ((Map<?, ?>) field(formation, "crosserTransit")).get(crosserId);
        if (transit == null) return false;
        String state = field(transit, "state").toString();
        int slot = ((Number) field(transit, "slot")).intValue();
        return slot > 0 && ("TRAVERSE".equals(state) || "DISMOUNT".equals(state));
    }

    private static String crosserProgress(Object formation, Mob crosser) throws ReflectiveOperationException {
        if (crosser == null) return "not_spawned";
        Object transit = ((Map<?, ?>) field(formation, "crosserTransit")).get(crosser.getUUID());
        if (transit == null) {
            return "id=" + crosser.getUUID() + ",alive=" + crosser.isAlive() + ",pos=" + crosser.position()
                    + ",not_in_transit";
        }
        return "id=" + crosser.getUUID() + ",alive=" + crosser.isAlive() + ",pos=" + crosser.position()
                + ",state=" + field(transit, "state") + ",slot=" + field(transit, "slot");
    }

    private static String crosserAdmissionProgress(ServerLevel level, Object formation, Mob crosser)
            throws ReflectiveOperationException {
        if (crosser == null) return "not_spawned";
        Method eligible = java.util.Arrays.stream(LivingWallCoordinator.class.getDeclaredMethods())
                .filter(method -> method.getName().equals("isCrosserCandidateEligible")
                        && method.getParameterCount() == 4).findFirst().orElseThrow();
        eligible.setAccessible(true);
        boolean candidateEligible = (boolean) eligible.invoke(null, level, formation, crosser, level.getGameTime());
        Method intake = java.util.Arrays.stream(LivingWallCoordinator.class.getDeclaredMethods())
                .filter(method -> method.getName().equals("selectCrosserIntakeWindow")
                        && method.getParameterCount() == 3).findFirst().orElseThrow();
        intake.setAccessible(true);
        Object window = intake.invoke(null, level, formation, crosser);
        Method corridorGate = java.util.Arrays.stream(LivingWallCoordinator.class.getDeclaredMethods())
                .filter(method -> method.getName().equals("canonicalCorridorGateReason")
                        && method.getParameterCount() == 2).findFirst().orElseThrow();
        corridorGate.setAccessible(true);
        Object gateReason = corridorGate.invoke(null, formation, field(formation, "anchor"));
        Method stateMethod = LivingWallCoordinator.class.getDeclaredMethod("state", ServerLevel.class);
        stateMethod.setAccessible(true);
        Object state = stateMethod.invoke(null, level);
        Object owner = ((Map<?, ?>) field(state, "mobOwners")).get(crosser.getUUID());
        return "inLevel=" + (level.getEntity(crosser.getUUID()) != null) + ",eligible=" + candidateEligible
                + ",intake=" + window + ",gate=" + gateReason + ",owner=" + owner
                + ",bridge=" + field(formation, "id") + ",integrity=" + field(formation, "integrity");
    }

    private static Mob spawnCrosserAtBridgeEntry(ServerLevel level, Object formation)
            throws ReflectiveOperationException {
        Method slotPosition = java.util.Arrays.stream(LivingWallCoordinator.class.getDeclaredMethods())
                .filter(method -> method.getName().equals("slotPosition") && method.getParameterCount() == 2)
                .findFirst().orElseThrow();
        slotPosition.setAccessible(true);
        Vec3 base = (Vec3) slotPosition.invoke(null, formation, 0);
        Vec3 forward = (Vec3) field(field(formation, "plan"), "forward");
        Vec3 outward = new Vec3(-forward.x, 0.0D, -forward.z).normalize();
        Vec3 lateral = new Vec3(-outward.z, 0.0D, outward.x);
        Vec3 spawn = base.add(outward.scale(1.25D)).add(lateral.scale(0.55D));
        Mob crosser = EntityType.ZOMBIE.create(level);
        if (crosser == null) return null;
        crosser.setPos(spawn.x, base.y, spawn.z);
        crosser.setPersistenceRequired();

        crosser.setOnGround(true);
        if (!level.addFreshEntity(crosser)) return null;
        return crosser;
    }

    private static void isolatePersistenceFixture(ServerLevel level, List<Mob> workers, Object formation)
            throws ReflectiveOperationException {
        Set<UUID> members = new java.util.HashSet<>();
        for (Object member : (List<?>) field(formation, "members")) {
            if (member instanceof UUID uuid) members.add(uuid);
        }
        for (Map.Entry<?, ?> entry : new ArrayList<>(((Map<?, ?>) field(formation, "crosserTransit")).entrySet())) {
            UUID uuid = (UUID) entry.getKey();
            invokeFormationMethod("releaseCrosser", level, formation, uuid);
            invokeFormationMethod("removeCrosserTransit", formation, uuid);
        }
        ((List<?>) field(formation, "crosserOrder")).clear();
        ((Set<?>) field(formation, "localRoster")).retainAll(members);
        workers.removeIf(worker -> {
            if (members.contains(worker.getUUID())) return false;
            worker.discard();
            return true;
        });
        Field cursor = formation.getClass().getDeclaredField("crosserCursor");
        cursor.setAccessible(true);
        cursor.setInt(formation, 0);
        Field active = formation.getClass().getDeclaredField("activeCrossers");
        active.setAccessible(true);
        active.setInt(formation, 0);
    }

    private static void invokeFormationMethod(String name, Object... args) throws ReflectiveOperationException {
        Method method = java.util.Arrays.stream(LivingWallCoordinator.class.getDeclaredMethods())
                .filter(candidate -> candidate.getName().equals(name)
                        && candidate.getParameterCount() == args.length).findFirst().orElseThrow();
        method.setAccessible(true);
        method.invoke(null, args);
    }

    private static boolean completeTestCrosserAtDestination(ServerLevel level, Object formation, Mob crosser)
            throws ReflectiveOperationException {
        Method intake = java.util.Arrays.stream(LivingWallCoordinator.class.getDeclaredMethods())
                .filter(method -> method.getName().equals("selectCrosserIntakeWindow")
                        && method.getParameterCount() == 3).findFirst().orElseThrow();
        intake.setAccessible(true);
        Object window = intake.invoke(null, level, formation, crosser);
        if (window == null) return false;
        Method safeLanding = java.util.Arrays.stream(LivingWallCoordinator.class.getDeclaredMethods())
                .filter(method -> method.getName().equals("isSafeLanding") && method.getParameterCount() == 2)
                .findFirst().orElseThrow();
        safeLanding.setAccessible(true);
        BlockPos anchor = (BlockPos) field(formation, "anchor");
        BlockPos destination = null;
        for (int radius = 0; radius <= 4 && destination == null; radius++) {
            for (int dy = -1; dy <= 1 && destination == null; dy++) {
                for (int dx = -radius; dx <= radius && destination == null; dx++) {
                    for (int dz = -radius; dz <= radius; dz++) {
                        BlockPos candidate = anchor.offset(dx, dy, dz);
                        if ((boolean) safeLanding.invoke(null, level, candidate)) {
                            destination = candidate;
                            break;
                        }
                    }
                }
            }
        }
        if (destination == null) return false;
        Method reserve = java.util.Arrays.stream(LivingWallCoordinator.class.getDeclaredMethods())
                .filter(method -> method.getName().equals("reserveCrosser")
                        && method.getParameterCount() == 3).findFirst().orElseThrow();
        reserve.setAccessible(true);
        if (!(boolean) reserve.invoke(null, level, crosser, formation)) return false;
        Vec3 landing = Vec3.atBottomCenterOf(destination);
        crosser.setPos(landing.x, landing.y, landing.z);
        crosser.setNoAi(false);
        crosser.setNoGravity(false);
        crosser.noPhysics = false;
        crosser.setOnGround(true);
        Class<?> transitType = java.util.Arrays.stream(LivingWallCoordinator.class.getDeclaredClasses())
                .filter(type -> type.getSimpleName().equals("CrosserTransit")).findFirst().orElseThrow();
        java.lang.reflect.Constructor<?> constructor = java.util.Arrays.stream(transitType.getDeclaredConstructors())
                .filter(candidate -> candidate.getParameterCount() == 2).findFirst().orElseThrow();
        constructor.setAccessible(true);
        Object transit = constructor.newInstance(crosser.getUUID(), window);
        java.lang.reflect.Field state = transitType.getDeclaredField("state");
        state.setAccessible(true);
        @SuppressWarnings({"rawtypes", "unchecked"})
        Object landingValidation = Enum.valueOf((Class<? extends Enum>) state.getType(), "LANDING_VALIDATION");
        state.set(transit, landingValidation);
        java.lang.reflect.Field handoffGoal = transitType.getDeclaredField("handoffGoal");
        handoffGoal.setAccessible(true);
        handoffGoal.set(transit, destination);
        ((Map<java.util.UUID, Object>) field(formation, "crosserTransit")).put(crosser.getUUID(), transit);
        ((Map<java.util.UUID, Integer>) field(formation, "crosserSlots")).put(crosser.getUUID(),
                ((List<?>) field(formation, "members")).size() - 1);
        ((List<java.util.UUID>) field(formation, "crosserOrder")).add(crosser.getUUID());
        Method drive = java.util.Arrays.stream(LivingWallCoordinator.class.getDeclaredMethods())
                .filter(method -> method.getName().equals("driveCrossers") && method.getParameterCount() == 3)
                .findFirst().orElseThrow();
        drive.setAccessible(true);
        drive.invoke(null, level, formation, level.getGameTime());
        return ((Set<?>) field(formation, "completedCrossers")).contains(crosser.getUUID());
    }

    private static boolean prepareCrosserForTraversal(ServerLevel level, Object formation, Mob crosser)
            throws ReflectiveOperationException {
        Method slotPosition = java.util.Arrays.stream(LivingWallCoordinator.class.getDeclaredMethods())
                .filter(method -> method.getName().equals("slotPosition") && method.getParameterCount() == 2)
                .findFirst().orElseThrow();
        slotPosition.setAccessible(true);
        Vec3 start = (Vec3) slotPosition.invoke(null, formation, 0);
        crosser.setPos(start.x, start.y, start.z);
        crosser.setNoAi(true);
        Method intake = java.util.Arrays.stream(LivingWallCoordinator.class.getDeclaredMethods())
                .filter(method -> method.getName().equals("selectCrosserIntakeWindow")
                        && method.getParameterCount() == 3).findFirst().orElseThrow();
        intake.setAccessible(true);
        Object window = intake.invoke(null, level, formation, crosser);
        if (window == null) return false;
        Method walkwayWaypoint = java.util.Arrays.stream(LivingWallCoordinator.class.getDeclaredMethods())
                .filter(method -> method.getName().equals("walkwayWaypoint") && method.getParameterCount() == 4)
                .findFirst().orElseThrow();
        walkwayWaypoint.setAccessible(true);
        Object waypoint = walkwayWaypoint.invoke(null, level, formation, crosser, 0);
        if (!(boolean) field(waypoint, "valid")) return false;
        Vec3 traversalStart = (Vec3) field(waypoint, "position");
        crosser.setPos(traversalStart.x, traversalStart.y, traversalStart.z);
        Method reserve = java.util.Arrays.stream(LivingWallCoordinator.class.getDeclaredMethods())
                .filter(method -> method.getName().equals("reserveCrosser")
                        && method.getParameterCount() == 3).findFirst().orElseThrow();
        reserve.setAccessible(true);
        if (!(boolean) reserve.invoke(null, level, crosser, formation)) return false;
        invokeFormationMethod("applyCoordinatorCrosserControl", crosser);
        Class<?> transitType = java.util.Arrays.stream(LivingWallCoordinator.class.getDeclaredClasses())
                .filter(type -> type.getSimpleName().equals("CrosserTransit")).findFirst().orElseThrow();
        java.lang.reflect.Constructor<?> constructor = java.util.Arrays.stream(transitType.getDeclaredConstructors())
                .filter(candidate -> candidate.getParameterCount() == 2).findFirst().orElseThrow();
        constructor.setAccessible(true);
        Object transit = constructor.newInstance(crosser.getUUID(), window);
        java.lang.reflect.Field state = transitType.getDeclaredField("state");
        state.setAccessible(true);
        @SuppressWarnings({"rawtypes", "unchecked"})
        Object traverse = Enum.valueOf((Class<? extends Enum>) state.getType(), "TRAVERSE");
        state.set(transit, traverse);
        java.lang.reflect.Field slot = transitType.getDeclaredField("slot");
        slot.setAccessible(true);
        slot.setInt(transit, 0);
        java.lang.reflect.Field stateTick = transitType.getDeclaredField("stateTick");
        stateTick.setAccessible(true);
        stateTick.setLong(transit, level.getGameTime());
        ((Map<java.util.UUID, Object>) field(formation, "crosserTransit")).put(crosser.getUUID(), transit);
        ((Map<java.util.UUID, Integer>) field(formation, "crosserSlots")).put(crosser.getUUID(), 0);
        ((List<java.util.UUID>) field(formation, "crosserOrder")).add(crosser.getUUID());
        invokeFormationMethod("ensureBridgeWorkGoal", crosser);
        return true;
    }

    private static BlockPos firstSolidBlockOverlap(ServerLevel level, Mob mob) {
        AABB body = mob.getBoundingBox();
        BlockPos min = BlockPos.containing(body.minX, body.minY, body.minZ);
        BlockPos max = BlockPos.containing(body.maxX - 1.0E-7D, body.maxY - 1.0E-7D, body.maxZ - 1.0E-7D);
        for (int x = min.getX(); x <= max.getX(); x++) {
            for (int y = min.getY(); y <= max.getY(); y++) {
                for (int z = min.getZ(); z <= max.getZ(); z++) {
                    BlockPos cell = new BlockPos(x, y, z);
                    var collision = level.getBlockState(cell).getCollisionShape(
                            level, cell, net.minecraft.world.phys.shapes.CollisionContext.of(mob));
                    for (AABB shape : collision.toAabbs()) {
                        if (shape.move(x, y, z).intersects(body)) return cell;
                    }
                }
            }
        }
        return null;
    }

    private static void cleanupBridgeFixture(List<Mob> workers, FakePlayer player) {
        ServerLevel level = workers == null || workers.isEmpty()
                ? player == null ? null : player.serverLevel() : (ServerLevel) workers.get(0).level();
        if (workers != null) {
            workers.forEach(worker -> {
                if (worker != null && !worker.isRemoved()) worker.discard();
            });
        }
        if (player != null && !player.isRemoved()) player.discard();
        if (admissionFixtureLevel != null) {
            try {
                Method stateMethod = LivingWallCoordinator.class.getDeclaredMethod("state", ServerLevel.class);
                stateMethod.setAccessible(true);
                Object state = stateMethod.invoke(null, admissionFixtureLevel);
                Field backoff = state.getClass().getDeclaredField("admissionBackoffUntil");
                backoff.setAccessible(true);
                backoff.setLong(state, previousAdmissionBackoffUntil);
            } catch (ReflectiveOperationException exception) {
                throw new IllegalStateException("could not restore bridge E2E admission state", exception);
            } finally {
                admissionFixtureLevel = null;
            }
        }
        if (level != null) level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING)
                .set(previousMobSpawning, level.getServer());
        if (restoreStealthAfterBridge) {
            SoundAttractConfig.COMMON.enableStealthMechanics.set(previousStealth);
            restoreStealthAfterBridge = false;
        }
    }

    private static void logPillarContact(ServerLevel level, Object formation)
            throws ReflectiveOperationException {
        List<?> members = (List<?>) field(formation, "members");
        int columns = ((Number) field(formation, "columnCount")).intValue();
        for (int slot = 0; slot < members.size(); slot++) {
            Object member = members.get(slot);
            if (!(member instanceof java.util.UUID uuid) || !(level.getEntity(uuid) instanceof Mob mob)) continue;
            int below = slot - columns;
            boolean touchesBelow = below < 0 || !(level.getEntity((java.util.UUID) members.get(below)) instanceof Mob support)
                    || LivingWallCoordinator.physicalBodiesConnect(mob.getBoundingBox(), support.getBoundingBox());
            SoundAttractMod.LOGGER.info("[LivingBridgeEndToEndTest] pillar slot={} mob={} alive={} position={} box={} touchesBelow={}",
                    slot, uuid, mob.isAlive() && !mob.isRemoved(), mob.position(), mob.getBoundingBox(), touchesBelow);
        }
        if (!members.isEmpty() && members.get(0) instanceof java.util.UUID rootId
                && level.getEntity(rootId) instanceof Mob root) {
            boolean supported = (boolean) invokeCoordinator("hasFoundationTerrainSupport", 3,
                    level, root, root.position());
            SoundAttractMod.LOGGER.info("[LivingBridgeEndToEndTest] pillar root={} position={} terrainSupport={}",
                    rootId, root.position(), supported);
        }
    }

    private static void logTiltObstruction(ServerLevel level, Object formation, int slot)
            throws ReflectiveOperationException {
        List<?> members = (List<?>) field(formation, "members");
        if (slot < 0 || slot >= members.size() || !(members.get(slot) instanceof java.util.UUID uuid)
                || !(level.getEntity(uuid) instanceof Mob mob)) return;
        int shiftTick = ((Number) field(formation, "shiftTick")).intValue();
        int shiftDuration = ((Number) field(formation, "shiftDuration")).intValue();
        double progress = shiftDuration <= 0 ? 0.0D : shiftTick / (double) shiftDuration;
        Vec3 from = mob.position();
        Vec3 to = (Vec3) invokeCoordinator("formationSlotPosition", 3, formation, slot, progress);
        int samples = Math.max(1, (int) Math.ceil(from.distanceTo(to) / 0.2D));
        boolean safe = true;
        for (int sample = 0; sample <= samples; sample++) {
            Vec3 position = from.lerp(to, sample / (double) samples);
            AABB box = (AABB) invokeCoordinator("translatedBoundingBox", 2, mob, position);
            Object result = invokeCoordinator("structuralSweepResult", 5, level, mob, box, formation,
                    ((Number) field(formation, "assembledSlots")).doubleValue() + 1.0D);
            Method safeMethod = result.getClass().getDeclaredMethod("safe");
            safeMethod.setAccessible(true);
            if (!(boolean) safeMethod.invoke(result)) {
                safe = false;
                SoundAttractMod.LOGGER.info("[LivingBridgeEndToEndTest] tilt sweep slot={} sample={}/{} pos={} result={}",
                        slot, sample, samples, position, result);
            }
        }
        boolean entityClear = (boolean) invokeCoordinator("isEntityClearAt", 4, level, mob, from, to);
        AABB swept = mob.getBoundingBox().minmax(mob.getBoundingBox().move(to.subtract(from)));
        Set<?> memberIds = Set.copyOf(members);
        for (Entity entity : level.getEntities(mob, swept.inflate(0.1D), candidate ->
                candidate != null && candidate.isAlive() && !candidate.isRemoved()
                        && !memberIds.contains(candidate.getUUID()))) {
            SoundAttractMod.LOGGER.info("[LivingBridgeEndToEndTest] tilt nearby nonmember slot={} entity={} type={} box={}",
                    slot, entity.getUUID(), entity.getType(), entity.getBoundingBox());
        }
        SoundAttractMod.LOGGER.info("[LivingBridgeEndToEndTest] tilt obstruction slot={} from={} to={} progress={} structuralSweepSafe={} entityClear={} members={}",
                slot, from, to, progress, safe, entityClear, members.size());
    }

    private static void logProjectedContactFailure(ServerLevel level, Object formation)
            throws ReflectiveOperationException {
        List<?> members = (List<?>) field(formation, "members");
        int columns = ((Number) field(formation, "columnCount")).intValue();
        int shiftTick = ((Number) field(formation, "shiftTick")).intValue();
        int shiftDuration = ((Number) field(formation, "shiftDuration")).intValue();
        double progress = shiftDuration <= 0 ? 0.0D : shiftTick / (double) shiftDuration;
        for (int slot = 1; slot < members.size(); slot++) {
            if (!(members.get(slot) instanceof java.util.UUID upperId)
                    || !(members.get(slot - columns) instanceof java.util.UUID lowerId)
                    || !(level.getEntity(upperId) instanceof Mob upper)
                    || !(level.getEntity(lowerId) instanceof Mob lower)) continue;
            Vec3 upperPos = (Vec3) invokeCoordinator("formationSlotPosition", 3, formation, slot, progress);
            Vec3 lowerPos = (Vec3) invokeCoordinator("formationSlotPosition", 3, formation, slot - columns, progress);
            AABB upperBox = (AABB) invokeCoordinator("translatedBoundingBox", 2, upper, upperPos);
            AABB lowerBox = (AABB) invokeCoordinator("translatedBoundingBox", 2, lower, lowerPos);
            boolean connects = LivingWallCoordinator.physicalBodiesConnect(upperBox, lowerBox);
            SoundAttractMod.LOGGER.info("[LivingBridgeEndToEndTest] projected contact slot={} upper={} at={} lower={} at={} progress={} connects={} upperBox={} lowerBox={}",
                    slot, upperId, upperPos, lowerId, lowerPos, progress, connects, upperBox, lowerBox);
        }
    }

    private static void logAssemblyLockPredicates(ServerLevel level, Object formation, int tick)
            throws ReflectiveOperationException {
        Map<?, ?> tickets = (Map<?, ?>) field(formation, "mobTickets");
        for (Object ticket : tickets.values()) {
            if (!"STAGING_AT_ASSEMBLY".equals(field(ticket, "state").toString())) continue;
            Object mobId = field(ticket, "mobId");
            Object slotValue = field(ticket, "assemblySlot");
            if (!(mobId instanceof java.util.UUID uuid) || !(slotValue instanceof BlockPos slot)) continue;
            if (!(level.getEntity(uuid) instanceof Mob mob)) continue;
            Vec3 exactTarget = Vec3.atBottomCenterOf(slot);
            boolean owner = (boolean) invokeCoordinator("isCurrentAssemblyOwner", 4,
                    level, formation, mob, ticket);
            boolean atSlot = (boolean) invokeCoordinator("isAtAssemblySlot", 2, mob.position(), slot);
            int slotIndex = (int) invokeCoordinator("assemblySlotIndex", 2, formation, slot);
            int memberSlot = ((List<?>) field(formation, "members")).indexOf(uuid);
            boolean support = memberSlot >= 0
                    ? (boolean) invokeCoordinator("hasVerifiedSupport", 5,
                            level, formation, memberSlot, mob, exactTarget)
                    : (boolean) invokeCoordinator("hasFoundationTerrainSupport", 3,
                            level, mob, exactTarget);
            boolean verifiedSupport = (boolean) invokeCoordinator("hasVerifiedSupport", 5,
                    level, formation, slotIndex, mob, exactTarget);
            boolean lockValid = (boolean) invokeCoordinator("isExactAssemblyLockValid", 5,
                    level, formation, mob, ticket, exactTarget);
            Object clearance = invokeCoordinator("resolveClearance", 6,
                    level, mob, exactTarget, 0.0D, formation,
                    ((Number) field(formation, "assembledSlots")).doubleValue() + 1.0D);
            Method clearMethod = clearance.getClass().getDeclaredMethod("clear");
            clearMethod.setAccessible(true);
            boolean clear = (boolean) clearMethod.invoke(clearance);
            boolean entityClear = (boolean) invokeCoordinator("isEntityClearAt", 4,
                    level, mob, mob.position(), exactTarget);
            Object occupant = invokeCoordinator("findAssemblyOccupant", 6,
                    level, formation, mob, exactTarget, exactTarget, slot);
            SoundAttractMod.LOGGER.info("[LivingBridgeEndToEndTest] lock tick={} mob={} state={} pos={} slot={} owner={} atSlot={} slotIndex={} memberSlot={} support={} verifiedSupport={} lockValid={} clearance={} entityClear={} occupied={}",
                    tick, uuid, field(ticket, "state"), mob.position(), slot, owner, atSlot, slotIndex,
                    memberSlot, support, verifiedSupport, lockValid, clear, entityClear, occupant != null);
        }
    }

    private static Object invokeCoordinator(String name, int parameterCount, Object... arguments)
            throws ReflectiveOperationException {
        Method method = java.util.Arrays.stream(LivingWallCoordinator.class.getDeclaredMethods())
                .filter(candidate -> candidate.getName().equals(name)
                        && candidate.getParameterCount() == parameterCount
                        && acceptsArguments(candidate.getParameterTypes(), arguments))
                .findFirst().orElseThrow(() -> new NoSuchMethodException(name + "/" + parameterCount));
        method.setAccessible(true);
        return method.invoke(null, arguments);
    }

    private static boolean acceptsArguments(Class<?>[] parameterTypes, Object[] arguments) {
        for (int index = 0; index < parameterTypes.length; index++) {
            Class<?> parameter = parameterTypes[index];
            Object argument = arguments[index];
            if (argument == null) {
                if (parameter.isPrimitive()) return false;
                continue;
            }
            if (parameter.isPrimitive()) {
                parameter = switch (parameter.getName()) {
                    case "boolean" -> Boolean.class;
                    case "byte" -> Byte.class;
                    case "short" -> Short.class;
                    case "int" -> Integer.class;
                    case "long" -> Long.class;
                    case "float" -> Float.class;
                    case "double" -> Double.class;
                    case "char" -> Character.class;
                    default -> parameter;
                };
            }
            if (!parameter.isInstance(argument)) return false;
        }
        return true;
    }

    private static Object field(Object owner, String name) throws ReflectiveOperationException {
        Field field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner);
    }

    private static void setField(Object owner, String name, Object value) throws ReflectiveOperationException {
        Field field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(owner, value);
    }
}
