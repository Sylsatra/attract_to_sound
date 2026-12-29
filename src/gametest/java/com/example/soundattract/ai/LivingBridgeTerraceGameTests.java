package com.example.soundattract.ai;

import com.example.soundattract.config.separate.LivingWallConfig;
import com.example.soundattract.pathfinding.HazardClassifier;
import com.example.soundattract.pathfinding.PFStats;
import com.example.soundattract.pathfinding.PathTaskScheduler;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import com.example.soundattract.testing.GameTestHolder;
import com.example.soundattract.testing.PrefixGameTestTemplate;

@GameTestHolder("soundattract_bridge_terrace")
@PrefixGameTestTemplate(false)
public final class LivingBridgeTerraceGameTests {
    private static final String TERRACE = "forge-bridge-terrace";
    private static final BlockPos SOURCE_MINIMUM = new BlockPos(-99, 67, 208);
    private static final BlockPos LOGGED_THREAT = new BlockPos(-78, 74, 215);
    private static final int TEST_TERRAIN_Y = 128;

    @GameTest(template = TERRACE, batch = "bridge_terrace", timeoutTicks = 125)
    public void workerWalksUpTerraceBeforeFirstLayerLocks(GameTestHelper helper) throws Exception {
        replayTerrain(helper);
        BlockPos slot = absolute(helper, new BlockPos(-75, 70, 210));
        BlockPos anchor = absolute(helper, LOGGED_THREAT.below());
        Zombie worker = spawnAt(helper, new Vec3(-75.49159687215567D, 69.0D, 210.89864130857967D));
        worker.goalSelector.removeAllGoals(goal -> true);
        worker.targetSelector.removeAllGoals(goal -> true);
        Vec3 start = worker.position();
        helper.assertTrue(worker.onGround() && worker.getY() == slot.getY() - 1.0D
                        && LivingWallCoordinator.isWithinAssemblyAcceptanceEnvelope(start, slot),
                "fixture must start on the lower terrace inside the coarse arrival envelope");
        helper.assertTrue(helper.getLevel().noCollision(worker), "worker must start in clear space");

        LivingWallCoordinator.SitePlan plan = new LivingWallCoordinator.SitePlan(
                LivingWallCoordinator.ConstructionScenario.WALL_LEDGE, slot, anchor, anchor,
                Vec3.atBottomCenterOf(anchor).subtract(Vec3.atBottomCenterOf(slot)).normalize(),
                List.of(slot), List.of(), List.of(slot), Set.of(slot), List.of());
        Class<?> formationType = nested("Formation");
        Class<?> geometryType = nested("BodyGeometry");
        var geometryConstructor = geometryType.getDeclaredConstructor(double.class, double.class);
        geometryConstructor.setAccessible(true);
        var formationConstructor = formationType.getDeclaredConstructor(Mob.class, BlockPos.class,
                LivingWallCoordinator.SitePlan.class, nested("ConstructionRequest"), int.class,
                int.class, int.class, geometryType, long.class);
        formationConstructor.setAccessible(true);
        ServerLevel level = helper.getLevel();
        Object formation = formationConstructor.newInstance(worker, anchor, plan, null, 3, 3, 12,
                geometryConstructor.newInstance((double) worker.getBbWidth(), (double) worker.getBbHeight()),
                level.getGameTime());
        UUID formationId = (UUID) field(formation, "id");
        UUID workerId = worker.getUUID();
        var assignment = new LivingWallCoordinator.MobTicket(workerId, slot, 1L);
        assignment.state = LivingWallCoordinator.MobTicketState.MOVING_TO_ASSEMBLY;
        mutableMap(formation, "mobTickets").put(workerId, assignment);
        mutableMap(formation, "ticketGoals").put(workerId, Boolean.TRUE);
        mutableMap(formation, "assemblySlotOwners").put(slot, workerId);
        mutableMap(formation, "assemblySlotAssignments").put(workerId, slot);
        Method processReports = LivingWallCoordinator.class.getDeclaredMethod(
                "processRecruitmentReports", ServerLevel.class, formationType, long.class);
        processReports.setAccessible(true);
        Method assemble = LivingWallCoordinator.class.getDeclaredMethod(
                "assembleFormation", ServerLevel.class, formationType, long.class);
        assemble.setAccessible(true);
        driveRecruitment(helper, worker, formation, formationId, assignment, processReports, assemble,
                new BridgeWorkGoal(worker), 0);
    }

    @GameTest(template = TERRACE, batch = "bridge_terrace", timeoutTicks = 60)
    public void structuralBuilderCanWalkInFromSupportedTerraceEdge(GameTestHelper helper) throws Exception {
        replayTerrain(helper);
        ServerLevel level = helper.getLevel();
        BlockPos pivot = absolute(helper, new BlockPos(-81, 70, 210));
        BlockPos anchor = absolute(helper, new BlockPos(-77, 73, 214));
        BlockPos staging = absolute(helper, new BlockPos(-82, 70, 210));
        BlockPos firstNode = absolute(helper, new BlockPos(-82, 70, 214));
        Zombie worker = spawnAt(helper, new Vec3(-80.7690004394093D, 70.0D, 214.83686480674194D));
        Vec3 start = worker.position();
        AABB body = worker.getBoundingBox();
        helper.assertTrue(level.isEmptyBlock(worker.blockPosition().below()) && level.noCollision(worker)
                        && body.minX < firstNode.getX() + 1.0D
                        && level.getBlockState(firstNode.below()).is(Blocks.DIRT),
                "logged start must be clear and supported by the terrace beside its center column");
        Path path = worker.getNavigation().createPath(staging, 0);
        helper.assertTrue(path != null && path.canReach() && firstNode.equals(path.getNode(0).asBlockPos()),
                "vanilla must supply the logged path from the terrace edge");

        Vec3 forward = Vec3.atBottomCenterOf(anchor).subtract(Vec3.atBottomCenterOf(pivot)).multiply(1, 0, 1).normalize();
        LivingWallCoordinator.SitePlan plan = new LivingWallCoordinator.SitePlan(
                LivingWallCoordinator.ConstructionScenario.WALL_LEDGE, pivot, anchor, anchor, forward,
                List.of(pivot), List.of(), List.of(pivot), Set.of(pivot), List.of());
        var requestType = nested("ConstructionRequest");
        var requestConstructor = requestType.getDeclaredConstructor(Vec3.class, BlockPos.class, BlockPos.class,
                BlockPos.class, BlockPos.class, WallProfileScanner.TargetEvidence.class, long.class, long.class, long.class);
        var geometryType = nested("BodyGeometry");
        var geometryConstructor = geometryType.getDeclaredConstructor(double.class, double.class);
        var formationType = nested("Formation");
        var formationConstructor = formationType.getDeclaredConstructor(Mob.class, BlockPos.class,
                LivingWallCoordinator.SitePlan.class, requestType, int.class, int.class, int.class, geometryType, long.class);
        requestConstructor.setAccessible(true);
        geometryConstructor.setAccessible(true);
        formationConstructor.setAccessible(true);
        long now = level.getGameTime();
        long revision = 34L;
        BlockPos source = BlockPos.containing(start);
        Object request = requestConstructor.newInstance(start, source, anchor, anchor, anchor, null, now, now, revision);
        Object formation = formationConstructor.newInstance(worker, anchor, plan, request, 11, 11, 26,
                geometryConstructor.newInstance((double) worker.getBbWidth(), (double) worker.getBbHeight()), now);
        Object phase = java.util.Arrays.stream(nested("Phase").getEnumConstants())
                .filter(value -> value.toString().equals("ASSEMBLE")).findFirst().orElseThrow();
        setField(formation, "phase", phase);
        setField(formation, "activeStructuralSlot", 0);
        UUID workerId = worker.getUUID();
        UUID formationId = (UUID) field(formation, "id");
        ((List<?>) field(formation, "members")).clear();
        addId(formation, "members", workerId);
        addId(formation, "structuralBuilderIds", workerId);

        List<BlockPos> nodes = java.util.stream.IntStream.range(0, path.getNodeCount())
                .mapToObj(index -> path.getNode(index).asBlockPos()).toList();
        Method fingerprint = LivingWallCoordinator.class.getDeclaredMethod("routeWorldFingerprint", ServerLevel.class, List.class);
        fingerprint.setAccessible(true);
        var reservationType = nested("SafeBaseNavigationReservation");
        var reservationConstructor = reservationType.getDeclaredConstructor(UUID.class, UUID.class, int.class, int.class,
                phase.getClass(), long.class, Vec3.class, Vec3.class, Vec3.class, BlockPos.class, BlockPos.class,
                List.class, Path.class, ResourceLocation.class, Vec3.class, AABB.class,
                net.minecraft.world.entity.Pose.class, String.class);
        reservationConstructor.setAccessible(true);
        Object reservation = reservationConstructor.newInstance(formationId, workerId, 0, 0, phase, revision,
                Vec3.atBottomCenterOf(pivot), forward, start, source, staging, nodes, path,
                level.dimension().location(), start, body, worker.getPose(), fingerprint.invoke(null, level, nodes));
        Method validate = LivingWallCoordinator.class.getDeclaredMethod("safeBasePathValidation",
                ServerLevel.class, Mob.class, formationType, reservationType, Path.class);
        validate.setAccessible(true);
        var state = LivingWallCoordinator.getOrCreateStateForTest(level);
        Map<Object, Object> formations = mutableMap(state, "formations");
        formations.put(formationId, formation);
        state.mobOwners.put(workerId, formationId);
        try {
            var result = (LivingBridgeSafeBaseRoute.Result) validate.invoke(null, level, worker, formation, reservation, path);
            helper.assertTrue(result.safe(), "the recorded route must pass certification: " + result);
            mutableMap(formation, "safeBaseNavigation").put(workerId, reservation);
            helper.assertTrue(worker.getNavigation().moveTo(path, 1.25D), "vanilla must accept the certified route");
            com.example.soundattract.component.LivingBridgeEntityData.get(worker).putBoolean("livingBridgeSafeBaseRouteActive", true);
            LivingBridgeNavigationGuardProbe.reset();
            worker.getNavigation().tick();
            helper.assertTrue(LivingBridgeNavigationGuardProbe.invocationCount() == 1
                            && worker.getNavigation().isInProgress() && worker.getMoveControl().hasWanted(),
                    "the route guard must let vanilla move the grounded builder onto the terrace");

            Vec3 unsupported = start.add(0.25D, 0.0D, 0.0D);
            worker.setPos(unsupported);
            result = (LivingBridgeSafeBaseRoute.Result) validate.invoke(null, level, worker, formation, reservation, path);
            helper.assertTrue(result.rejection() == LivingBridgeSafeBaseRoute.Rejection.UNSUPPORTED,
                    "certification must reject a live start that no longer overlaps solid support: " + result);
        } finally {
            com.example.soundattract.component.LivingBridgeEntityData.get(worker).remove("livingBridgeSafeBaseRouteActive");
            state.mobOwners.remove(workerId);
            formations.remove(formationId);
            worker.discard();
        }
        helper.succeed();
    }

    @GameTest(template = TERRACE, batch = "bridge_terrace", timeoutTicks = 60)
    public void outdoorCohortKeepsPursuitAfterBridgeAdmissionFails(GameTestHelper helper) {
        replayTerrain(helper);
        helper.runAfterDelay(20, () -> verifyOutdoorCohort(helper));
    }

    private static void verifyOutdoorCohort(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos threat = absolute(helper, LOGGED_THREAT);
        Vec3 center = absolute(helper, new Vec3(-80.45404109496482D, 69.6946892600282D, 212.10635453855605D));
        BlockPos exit = absolute(helper, new BlockPos(-97, 72, 212));
        BlockPos selectedExit = LivingWallCoordinator.findBasinSurfaceExit(level, center, threat);
        BlockPos skyProbe = BlockPos.containing(center).above();
        helper.assertTrue(isExposed(level, skyProbe), "logged cohort must be outdoors: " + describeColumn(level, skyProbe));
        helper.assertTrue(exit.equals(selectedExit),
                "expected logged surface exit " + exit + " but search returned " + selectedExit
                        + " sky=" + level.canSeeSky(exit) + " below=" + level.getBlockState(exit.below()));
        List<Mob> cohort = List.of(
                spawnAt(helper, new Vec3(-80.5D, 69.0D, 212.5D)),
                spawnAt(helper, new Vec3(-81.5D, 70.0D, 211.5D)),
                spawnAt(helper, new Vec3(-80.5D, 69.0D, 213.5D)));
        var state = LivingWallCoordinator.getOrCreateStateForTest(level);
        BlockPos bucket = BlockPos.containing(center).offset(0, -40, 0);
        Player player = targetPlayer(helper, cohort, threat);
        try {
            recordRepeatedFailure(level, state, cohort, center, threat, bucket);
            helper.assertTrue(state.basinFailures.get(bucket).cooldownUntil() > level.getGameTime(),
                    "failed bridge admission must still enter cooldown");
            for (Mob mob : cohort) {
                helper.assertTrue(LivingWallCoordinator.getBridgeWorkTarget(mob) == null,
                        "outdoor zombie received an evacuation order away from the threat: " + mob.position());
                helper.assertTrue(!new BridgeWorkGoal(mob).canUse(),
                        "bridge work must leave movement authority with the outdoor mob's pursuit goals");
                helper.assertTrue(mob.getTarget() == player, "outdoor pursuit must retain the active player target");
            }
            helper.succeed();
        } finally {
            cohort.forEach(mob -> {
                state.basinEvacuations.remove(mob.getUUID());
                mob.discard();
            });
            state.basinFailures.remove(bucket);
        }
    }

    @GameTest(template = TERRACE, batch = "bridge_terrace", timeoutTicks = 60)
    public void coveredBasinEvacuatesOnlyTrappedMobAndRelaysTowardThreat(GameTestHelper helper) {
        replayTerrain(helper);
        ServerLevel level = helper.getLevel();
        Vec3 center = absolute(helper, new Vec3(-80.5D, 69.0D, 212.5D));
        BlockPos roof = BlockPos.containing(center).above(3);
        level.setBlockAndUpdate(roof, Blocks.STONE.defaultBlockState());
        helper.runAfterDelay(30, () -> verifyCoveredBasin(helper, center));
    }

    private static void verifyCoveredBasin(GameTestHelper helper, Vec3 center) {
        ServerLevel level = helper.getLevel();
        BlockPos threat = absolute(helper, LOGGED_THREAT);
        Mob trapped = spawnAt(helper, new Vec3(-80.5D, 69.0D, 212.5D));
        Mob outdoors = spawnAt(helper, new Vec3(-80.5D, 69.0D, 213.5D));
        List<Mob> cohort = List.of(trapped, outdoors);
        var state = LivingWallCoordinator.getOrCreateStateForTest(level);
        BlockPos bucket = BlockPos.containing(center).offset(0, -40, 0);
        try {
            BlockPos trappedEye = trapped.blockPosition().above();
            BlockPos outdoorsEye = outdoors.blockPosition().above();
            helper.assertTrue(!isExposed(level, trappedEye) && isExposed(level, outdoorsEye),
                    "one mob must be below the roof and the other in the open: trapped="
                            + describeColumn(level, trappedEye) + " outdoors=" + describeColumn(level, outdoorsEye));
            recordRepeatedFailure(level, state, cohort, center, threat, bucket);
            Vec3 exit = LivingWallCoordinator.getBasinEvacuationTarget(trapped);
            helper.assertTrue(exit != null && new BridgeWorkGoal(trapped).canUse(),
                    "the sheltered mob needs a real evacuation order");
            helper.assertTrue(HazardClassifier.isSafeGround(level, BlockPos.containing(exit))
                            && !HazardClassifier.isDangerous(level, trapped, exit),
                    "the sheltered mob's evacuation order must use a hazard-free surface exit");
            helper.assertTrue(LivingWallCoordinator.getBridgeWorkTarget(outdoors) == null,
                    "outside mob should retain normal movement while the trapped mob evacuates");
            trapped.setPos(exit);
            Vec3 relay = LivingWallCoordinator.getBridgeWorkTarget(trapped);
            Vec3 threatPosition = Vec3.atBottomCenterOf(threat);
            helper.assertTrue(relay != null && relay.distanceToSqr(threatPosition) < exit.distanceToSqr(threatPosition),
                    "the sheltered mob must continue toward the threat from the safe exit: exit=" + exit
                            + " relay=" + relay + " threat=" + threatPosition);
            state.basinEvacuations.put(trapped.getUUID(), new LivingWallCoordinator.BasinEvacuation(relay, threat,
                    level.getGameTime() - 1L));
            helper.assertTrue(LivingWallCoordinator.getBridgeWorkTarget(trapped) == null,
                    "the surface relay must release movement when its evacuation order expires");
            helper.succeed();
        } finally {
            for (Mob mob : cohort) {
                state.basinEvacuations.remove(mob.getUUID());
                mob.discard();
            }
            state.basinFailures.remove(bucket);
        }
    }

    @GameTest(template = TERRACE, batch = "bridge_terrace", timeoutTicks = 60)
    public void exhaustedOptionalPathBudgetDoesNotCountAsAFailedBasin(GameTestHelper helper) {
        replayTerrain(helper);
        helper.runAfterDelay(20, () -> verifyDeferredAdmission(helper));
    }

    private static void verifyDeferredAdmission(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<Mob> cohort = List.of(
                spawnAt(helper, new Vec3(-80.5D, 69.0D, 212.5D)),
                spawnAt(helper, new Vec3(-79.5D, 69.0D, 212.5D)),
                spawnAt(helper, new Vec3(-80.5D, 69.0D, 213.5D)));
        BlockPos threat = absolute(helper, LOGGED_THREAT);
        Vec3 center = cohort.stream().map(Mob::position).reduce(Vec3.ZERO, Vec3::add).scale(1.0D / cohort.size());
        BlockPos bucket = BlockPos.containing(center.x / 16.0D, center.y / 8.0D, center.z / 16.0D);
        long now = level.getGameTime();
        var previous = new LivingWallCoordinator.BasinFailureHistory(
                LivingWallConfig.BASIN_FAILURE_THRESHOLD.get() - 1, now - 60L, now);
        var state = LivingWallCoordinator.getOrCreateStateForTest(level);
        Player player = targetPlayer(helper, cohort, threat);
        state.basinFailures.put(bucket, previous);
        try {
            while (PathTaskScheduler.tryConsumePathAttempt(level, PathTaskScheduler.Priority.OPTIONAL)) {
            }
            long consumed = PFStats.pathAttemptsConsumed;
            long rejected = PFStats.pathAttemptsRejected;
            Method process = LivingWallCoordinator.class.getDeclaredMethod("processNonRaidClusters",
                    ServerLevel.class, LivingWallCoordinator.PerLevelState.class, long.class, List.class);
            process.setAccessible(true);
            process.invoke(null, level, state, now, List.of(cohort));
            helper.assertTrue(PFStats.pathAttemptsRejected > rejected && PFStats.pathAttemptsConsumed == consumed,
                    "the production scan must actually hit the existing optional path limit");
            helper.assertTrue(previous.equals(state.basinFailures.get(bucket)),
                    "a deferred route scan must leave failure history unchanged: before=" + previous
                            + " after=" + state.basinFailures.get(bucket));
            for (Mob mob : cohort) {
                helper.assertTrue(LivingWallCoordinator.getBridgeWorkTarget(mob) == null && mob.getTarget() == player,
                        "deferred planning must leave normal pursuit authority with every mob in the cohort");
            }
            helper.succeed();
        } catch (ReflectiveOperationException exception) {
            helper.fail("could not invoke non-raid bridge admission: " + exception);
        } finally {
            state.rememberedThreats.remove(player.getUUID());
            state.basinFailures.remove(bucket);
            cohort.forEach(mob -> {
                state.basinEvacuations.remove(mob.getUUID());
                mob.discard();
            });
        }
    }

    private static boolean isExposed(ServerLevel level, BlockPos position) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, position.getX(), position.getZ())
                <= position.getY();
    }

    private static String describeColumn(ServerLevel level, BlockPos position) {
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, position.getX(), position.getZ()) - 1;
        return position + " obstructionY=" + top + " block=" + level.getBlockState(position.atY(top));
    }

    private static Player targetPlayer(GameTestHelper helper, List<Mob> cohort, BlockPos threat) {
        Player player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(threat));
        for (Mob mob : cohort) {
            Vec3 delta = player.position().subtract(mob.position());
            float facing = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
            mob.setYRot(facing);
            mob.setYHeadRot(facing);
            mob.setYBodyRot(facing);
            mob.setTarget(player);
            helper.assertTrue(mob.getTarget() == player && mob.canAttack(player),
                    "fixture zombie must actively target the survival player at the logged threat");
        }
        return player;
    }

    private static void driveRecruitment(GameTestHelper helper, Mob worker, Object formation, UUID formationId,
                                         LivingWallCoordinator.MobTicket assignment, Method processReports,
                                         Method assemble, BridgeWorkGoal goal, int tick) throws ReflectiveOperationException {
        ServerLevel level = helper.getLevel();
        var state = LivingWallCoordinator.getOrCreateStateForTest(level);
        Map<Object, Object> formations = mutableMap(state, "formations");
        UUID workerId = worker.getUUID();
        formations.put(formationId, formation);
        state.mobOwners.put(workerId, formationId);
        state.navigationRemaining = 8;
        try {
            if (tick == 0) {
                helper.assertTrue(goal.canUse(), "the production bridge controller must recognize the worker ticket");
                goal.start();
            }
            goal.tick();
            processReports.invoke(null, level, formation, level.getGameTime());
            if (worker.getY() < assignment.assemblySlot.getY() - 0.08D) {
                helper.assertTrue(assignment.state == LivingWallCoordinator.MobTicketState.MOVING_TO_ASSEMBLY
                                && !worker.noPhysics && !worker.isNoGravity(),
                        "worker below the terrace was taken off native navigation before completing its climb");
            }
            if (((List<?>) field(formation, "members")).contains(workerId)) {
                assemble.invoke(null, level, formation, level.getGameTime());
                int columns = (int) field(formation, "columnCount");
                helper.assertTrue(columns == 1 && mutableMap(formation, "structuralSlotPositions").size() == columns
                                && (int) field(formation, "assembledSlots") == columns
                                && worker.position().distanceToSqr(Vec3.atBottomCenterOf(assignment.assemblySlot)) < 1.0E-6D
                                && worker.noPhysics && worker.isNoGravity(),
                        "the first structural layer must be fully committed at the supported slot");
                worker.discard();
                helper.succeed();
                return;
            }
            helper.assertTrue(mutableMap(formation, "mobTickets").get(workerId) == assignment
                            && workerId.equals(mutableMap(formation, "assemblySlotOwners").get(assignment.assemblySlot)),
                    "the same worker must keep its original ticket and slot until commitment: tick=" + tick
                            + " state=" + assignment.state + " pos=" + worker.position() + " slot="
                            + assignment.assemblySlot + " retries=" + assignment.retries
                            + " pathFailures=" + assignment.pathFailures);
            if (tick >= 100) {
                worker.discard();
                helper.fail("worker never committed the first layer: state=" + assignment.state
                        + " pos=" + worker.position() + " slot=" + assignment.assemblySlot
                        + " retries=" + assignment.retries + " pathFailures=" + assignment.pathFailures);
                return;
            }
        } finally {
            formations.remove(formationId);
            state.mobOwners.remove(workerId);
        }
        helper.runAfterDelay(1, () -> {
            try {
                driveRecruitment(helper, worker, formation, formationId, assignment, processReports, assemble,
                        goal, tick + 1);
            } catch (ReflectiveOperationException exception) {
                helper.fail("bridge observation failed: " + exception);
            }
        });
    }

    private static void recordRepeatedFailure(ServerLevel level, LivingWallCoordinator.PerLevelState state,
                                              List<Mob> cohort, Vec3 center, BlockPos threat, BlockPos bucket) {
        int threshold = LivingWallConfig.BASIN_FAILURE_THRESHOLD.get();
        long now = level.getGameTime();
        for (int attempt = threshold - 1; attempt >= 0; attempt--) {
            LivingWallCoordinator.handleBasinAdmissionFailure(level, state, cohort, center, threat, bucket,
                    now - attempt * 60L);
        }
    }

    private static Class<?> nested(String name) throws ClassNotFoundException {
        return Class.forName(LivingWallCoordinator.class.getName() + "$" + name);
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

    @SuppressWarnings("unchecked")
    private static void addId(Object owner, String name, UUID id) throws ReflectiveOperationException {
        ((java.util.Collection<UUID>) field(owner, name)).add(id);
    }

    @SuppressWarnings("unchecked")
    private static Map<Object, Object> mutableMap(Object owner, String name) throws ReflectiveOperationException {
        return (Map<Object, Object>) field(owner, name);
    }

    private static BlockPos absolute(GameTestHelper helper, BlockPos source) {
        return helper.absolutePos(source.subtract(SOURCE_MINIMUM).offset(1, 0, 1)).atY(
                source.getY() - SOURCE_MINIMUM.getY() + TEST_TERRAIN_Y);
    }

    private static Vec3 absolute(GameTestHelper helper, Vec3 source) {
        Vec3 offset = helper.absoluteVec(new Vec3(1.0D - SOURCE_MINIMUM.getX(), 0.0D, 1.0D - SOURCE_MINIMUM.getZ()));
        return new Vec3(source.x + offset.x, source.y - SOURCE_MINIMUM.getY() + TEST_TERRAIN_Y, source.z + offset.z);
    }

    private static Zombie spawnAt(GameTestHelper helper, Vec3 source) {
        Zombie zombie = EntityType.ZOMBIE.create(helper.getLevel());
        if (zombie == null) throw new IllegalStateException("could not create a zombie");
        zombie.setBaby(false);
        zombie.setPersistenceRequired();
        zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        zombie.setPos(absolute(helper, source));
        zombie.setOnGround(true);
        helper.getLevel().addFreshEntity(zombie);
        return zombie;
    }

    private static void replayTerrain(GameTestHelper helper) {
        String resource = "gametestfixtures/forge-bridge-terrace-live.fixture.json";
        try (InputStream stream = LivingBridgeTerraceGameTests.class.getClassLoader().getResourceAsStream(resource)) {
            if (stream == null) throw new IllegalStateException("missing fixture " + resource);
            JsonObject fixture = new Gson().fromJson(new InputStreamReader(stream, StandardCharsets.UTF_8),
                    JsonObject.class);
            Map<Character, BlockState> states = new java.util.HashMap<>();
            fixture.getAsJsonObject("palette").entrySet().forEach(entry -> {
                JsonObject mapping = entry.getValue().getAsJsonObject();
                ResourceLocation id = ResourceLocation.parse(mapping.get("block").getAsString());
                BlockState state = BuiltInRegistries.BLOCK.getOptional(id).orElseThrow().defaultBlockState();
                for (var property : mapping.getAsJsonObject("properties").entrySet()) {
                    state = applyProperty(state, state.getBlock().getStateDefinition().getProperty(property.getKey()),
                            property.getValue().getAsString());
                }
                states.put(entry.getKey().charAt(0), state);
            });
            var layers = fixture.getAsJsonArray("layers");
            for (int y = 0; y < layers.size(); y++) {
                var rows = layers.get(y).getAsJsonArray();
                for (int z = 0; z < rows.size(); z++) {
                    String row = rows.get(z).getAsString();
                    for (int x = 0; x < row.length(); x++) {
                        BlockState state = states.get(row.charAt(x));
                        BlockPos source = SOURCE_MINIMUM.offset(x, y, z);
                        helper.getLevel().setBlock(absolute(helper, source), state,
                                Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    }
                }
            }
        } catch (java.io.IOException exception) {
            throw new IllegalStateException("could not read " + resource, exception);
        }
    }

    private static <T extends Comparable<T>> BlockState applyProperty(BlockState state, Property<T> property,
                                                                      String value) {
        return state.setValue(property, property.getValue(value).orElseThrow());
    }
}
