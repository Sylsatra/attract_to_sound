
package com.example.soundattract.ai;

import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.config.separate.LivingWallConfig;
import com.example.soundattract.pathfinding.PFStats;
import com.example.soundattract.pathfinding.PathTaskScheduler;
import com.google.gson.Gson;
import com.mojang.authlib.GameProfile;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.GZIPInputStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;

@GameTestHolder("soundattract_neo_incident")
public final class NeoDesertPursuitGameTests {
    @GameTest(template = "empty", batch = "desert_assembly")
    public void workerKeepsJumpNavigationOneBlockBelowAssembly(GameTestHelper helper) throws Exception {
        var fixture = LivingWallCoordinatorGameTests.newFixture(helper, "desertAssemblyStep");
        try {
            Mob worker = fixture.worker();
            var ticket = fixture.assignment();
            ticket.state = LivingWallCoordinator.MobTicketState.MOVING_TO_ASSEMBLY;
            BlockPos slot = ticket.assemblySlot;
            ServerLevel level = fixture.level();
            BlockPos lowerFeet = slot.south().below();
            level.setBlock(lowerFeet, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(lowerFeet.below(), Blocks.SANDSTONE.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(slot.below(), Blocks.SANDSTONE.defaultBlockState(), Block.UPDATE_ALL);
            worker.setPos(Vec3.atBottomCenterOf(lowerFeet));
            worker.setNoAi(false);
            worker.setOnGround(true);

            var path = worker.getNavigation().createPath(slot, 0);
            check(helper, path != null && path.canReach() && worker.getNavigation().moveTo(path, 1.0D),
                    "the sandstone step must have a reachable native path");
            LivingWallCoordinator.ensureBridgeWorkGoal(worker);
            BridgeWorkGoal goal = (BridgeWorkGoal) worker.goalSelector.getAvailableGoals().stream()
                    .map(wrapped -> wrapped.getGoal()).filter(BridgeWorkGoal.class::isInstance)
                    .findFirst().orElseThrow();
            check(helper, goal.canUse(), "the assembly assignment must start its registered work goal");
            goal.start();
            goal.tick();

            check(helper, worker.getNavigation().getPath() == path && !worker.getNavigation().isDone(),
                    "bridge work stopped jump navigation one full block below the assembly slot");
            check(helper, !LivingWallCoordinator.isAtRecruitmentIntake(worker),
                    "the lower foot position must not report arrival");
            for (int ticks = 0; ticks < 40 && !LivingWallCoordinator.isAtRecruitmentIntake(worker); ticks++) {
                worker.tick();
            }
            check(helper, LivingWallCoordinator.isAtRecruitmentIntake(worker),
                    "native movement did not bring the same worker to the supported assembly elevation "
                            + worker.position() + " for " + slot);
            var claim = LivingWallCoordinator.class.getDeclaredMethod("claimAssemblySlot",
                    fixture.formation().getClass(), UUID.class, BlockPos.class);
            claim.setAccessible(true);
            claim.invoke(null, fixture.formation(), worker.getUUID(), slot);
            LivingWallCoordinator.tickBridgeWork(worker, Vec3.atBottomCenterOf(slot));
            var processReports = LivingWallCoordinator.class.getDeclaredMethod("processRecruitmentReports",
                    ServerLevel.class, fixture.formation().getClass(), long.class);
            processReports.setAccessible(true);
            for (int ticks = 0; ticks < 30 && ticket.state != LivingWallCoordinator.MobTicketState.ASSEMBLED; ticks++) {
                processReports.invoke(null, level, fixture.formation(), level.getGameTime() + ticks);
                LivingWallCoordinator.tickBridgeWork(worker, Vec3.atBottomCenterOf(slot));
            }
            check(helper, ticket.state == LivingWallCoordinator.MobTicketState.ASSEMBLED
                            && worker.getUUID().equals(ticket.mobId) && slot.equals(ticket.assemblySlot),
                    "the original worker and ticket did not assemble at the assigned slot");
            goal.stop();
            helper.succeed();
        } finally {
            LivingWallCoordinatorGameTests.cleanupFixture(fixture, null);
        }
    }

    @GameTest(template = "empty", batch = "desert_aggro")
    public void openAirTowerCohortKeepsPursuitWhenBridgeAdmissionFails(GameTestHelper helper) throws Exception {
        Incident fixture = loadIncident();
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(0, 80, 0));
        prepareTerrain(level, origin, fixture);
        List<Mob> workers = new ArrayList<>();
        FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "desert-tower"));
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(position(origin, fixture.player()));
        level.addNewPlayer(player);
        var state = LivingWallCoordinator.getOrCreateStateForTest(level);
        try {
            for (int index = 0; index < fixture.entities().size(); index++) {
                Actor actor = fixture.entities().get(index);
                if (actor.pos()[0] < 23 || actor.pos()[2] > 16) continue;
                var type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(actor.id()));
                if (!(type.create(level) instanceof Mob worker)) throw new AssertionError(actor.id());
                Vec3 start = position(origin, actor.pos());
                worker.moveTo(start.x, start.y, start.z, 90.0F, 0.0F);
                worker.setPersistenceRequired();
                worker.setOnGround(true);
                level.addFreshEntity(worker);
                workers.add(worker);
            }
            check(helper, workers.size() >= 6, "the saved east bank must supply a cohort");
            var stealth = SoundAttractConfig.COMMON.enableStealthMechanics;
            boolean previousStealth = stealth.get();
            try {
                stealth.set(false);
                workers.forEach(worker -> worker.setTarget(player));
            } finally {
                stealth.set(previousStealth);
            }
            List<Mob> pursuing = workers.stream().filter(worker -> worker.getTarget() == player).toList();
            check(helper, pursuing.size() == workers.size(), "every cohort member must begin with the elevated target");
            Vec3 center = workers.stream().map(Mob::position).reduce(Vec3.ZERO, Vec3::add)
                    .scale(1.0D / workers.size());
            BlockPos middle = BlockPos.containing(center);
            check(helper, !covered(level, middle.above()), "the east bank cohort must be outside the tower");
            BlockPos threat = player.blockPosition();
            BlockPos exit = middle.offset(16, 4, 0);
            forceChunk(level, exit);
            prepareOpenLanding(level, exit);
            check(helper, exit.equals(LivingWallCoordinator.findBasinSurfaceExit(level, center, threat)),
                    "a higher safe surface must be visible to fallback away from the player");
            check(helper, exit.distSqr(threat) > middle.distSqr(threat),
                    "the sampled basin exit must point away from the elevated target");
            BlockPos bucket = new BlockPos(Math.floorDiv(middle.getX(), 16), Math.floorDiv(middle.getY(), 8),
                    Math.floorDiv(middle.getZ(), 16));
            recordAdmissionFailures(level, state, workers, center, threat, bucket);
            check(helper, workers.stream().noneMatch(worker -> state.basinEvacuations.containsKey(worker.getUUID())),
                    "bridge failure assigned an evacuation away from the target to surface mobs");
            check(helper, workers.stream().noneMatch(worker -> LivingWallCoordinator.getBridgeWorkTarget(worker) != null),
                    "an evacuation goal overrode ordinary pursuit on the lava bank");
            check(helper, pursuing.stream().allMatch(worker -> worker.getTarget() == player),
                    "the same pursuers must keep their target throughout failed bridge admission");

            Mob sheltered = workers.getFirst();
            sheltered.setTarget(null);
            BlockPos roof = sheltered.blockPosition().above(3);
            level.setBlock(roof, Blocks.SANDSTONE.defaultBlockState(), Block.UPDATE_ALL);
            check(helper, covered(level, sheltered.blockPosition().above()), "the control worker must be sheltered");
            state.basinFailures.remove(bucket);
            Vec3 basinCenter = sheltered.position();
            BlockPos basinFeet = sheltered.blockPosition();
            BlockPos basinExit = basinFeet.offset(16, 4, 0);
            prepareOpenLanding(level, basinExit);
            check(helper, basinExit.equals(LivingWallCoordinator.findBasinSurfaceExit(level, basinCenter, threat)),
                    "the sheltered control must have a verified safe exit");
            recordAdmissionFailures(level, state, workers, basinCenter, threat, bucket);
            check(helper, Vec3.atBottomCenterOf(basinExit).equals(LivingWallCoordinator.getBridgeWorkTarget(sheltered)),
                    "a sheltered worker with a verified exit must still receive evacuation");
            check(helper, workers.stream().filter(worker -> !covered(level, BlockPos.containing(worker.getX(), worker.getEyeY(), worker.getZ())))
                            .noneMatch(worker -> state.basinEvacuations.containsKey(worker.getUUID())),
                    "sheltered fallback must not commandeer the outdoor part of the cohort");
            Vec3 atExit = Vec3.atBottomCenterOf(basinExit);
            BlockPos relay = BlockPos.containing(atExit.add(
                    Vec3.atBottomCenterOf(threat).subtract(atExit).normalize().scale(10.0D)));
            prepareOpenLanding(level, relay);
            check(helper, relay.distSqr(threat) < basinExit.distSqr(threat),
                    "the surface relay must progress toward the player's last known position");
            sheltered.setPos(atExit);
            check(helper, level.canSeeSky(sheltered.blockPosition().above()),
                    "the sheltered worker must reach the open surface at the selected exit");
            check(helper, Vec3.atBottomCenterOf(relay).equals(LivingWallCoordinator.getBridgeWorkTarget(sheltered)),
                    "the surfaced evacuee must receive the verified relay toward the player");
            check(helper, workers.stream().filter(worker -> worker != sheltered)
                            .noneMatch(worker -> LivingWallCoordinator.getBridgeWorkTarget(worker) != null),
                    "the relay must stay with the original sheltered evacuee");
            state.basinEvacuations.put(sheltered.getUUID(), new LivingWallCoordinator.BasinEvacuation(
                    Vec3.atBottomCenterOf(relay), threat, level.getGameTime()));
            check(helper, LivingWallCoordinator.getBridgeWorkTarget(sheltered) == null,
                    "ordinary movement must resume when the relay expires");
            level.setBlock(roof, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            state.basinFailures.remove(bucket);
        } finally {
            workers.forEach(worker -> {
                state.basinEvacuations.remove(worker.getUUID());
                worker.discard();
            });
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "desert_deferred")
    public void deferredPathProbeDoesNotCountAsBasinFailure(GameTestHelper helper) throws Exception {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(0, 80, 0));
        for (int x = 0; x <= 24; x += 8) {
            for (int z = 0; z <= 16; z += 8) forceChunk(level, origin.offset(x, 0, z));
        }
        for (int x = 1; x <= 22; x++) {
            for (int z = 1; z <= 16; z++) {
                level.setBlock(origin.offset(x, 0, z), Blocks.SANDSTONE.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        for (int z = 1; z <= 14; z++) {
            level.setBlock(origin.offset(9, 1, z), Blocks.SANDSTONE.defaultBlockState(), Block.UPDATE_ALL);
            for (int x = 10; x <= 11; x++) {
                level.setBlock(origin.offset(x, 2, z), Blocks.SANDSTONE.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        List<Mob> workers = new ArrayList<>();
        FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "deferred-bridge"));
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(origin.offset(10, 3, 11)));
        level.addNewPlayer(player);
        var state = LivingWallCoordinator.getOrCreateStateForTest(level);
        try {
            for (int index = 0; index < 32; index++) {
                Mob worker = EntityType.ZOMBIE.create(level);
                if (worker == null) throw new AssertionError("could not create route probe worker");
                worker.moveTo(origin.getX() + 2.5D + (index % 4) * 1.35D, origin.getY() + 1.0D,
                        origin.getZ() + 2.5D + (index / 4) * 1.35D, -90.0F, 0.0F);
                worker.setNoAi(true);
                worker.setOnGround(true);
                level.addFreshEntity(worker);
                workers.add(worker);
            }
            Vec3 center = workers.stream().map(Mob::position).reduce(Vec3.ZERO, Vec3::add)
                    .scale(1.0D / workers.size());
            BlockPos bucket = new BlockPos(Math.floorDiv((int) Math.floor(center.x), 16),
                    Math.floorDiv((int) Math.floor(center.y), 8), Math.floorDiv((int) Math.floor(center.z), 16));
            while (PathTaskScheduler.tryConsumePathAttempt(level, PathTaskScheduler.Priority.OPTIONAL)) {}
            long consumed = PFStats.pathAttemptsConsumed;
            long rejected = PFStats.pathAttemptsRejected;
            var process = LivingWallCoordinator.class.getDeclaredMethod("processNonRaidClusters", ServerLevel.class,
                    LivingWallCoordinator.PerLevelState.class, long.class, List.class);
            process.setAccessible(true);
            process.invoke(null, level, state, level.getGameTime(), List.of(workers));

            check(helper, PFStats.pathAttemptsRejected > rejected,
                    "the live route probe must reach and defer at the optional path budget");
            check(helper, PFStats.pathAttemptsConsumed == consumed,
                    "a deferred bridge scan must not create another path or use reserved attempts");
            check(helper, !state.basinFailures.containsKey(bucket),
                    "a deferred scan must not increment the cohort's basin failure history");
            check(helper, workers.stream().noneMatch(worker -> state.basinEvacuations.containsKey(worker.getUUID())),
                    "a deferred scan must leave the cohort outside the evacuation controller");
        } finally {
            workers.forEach(Mob::discard);
            player.discard();
        }
        helper.succeed();
    }

    private static void recordAdmissionFailures(ServerLevel level, LivingWallCoordinator.PerLevelState state,
                                                List<Mob> workers, Vec3 center, BlockPos threat, BlockPos bucket) {
        long now = level.getGameTime();
        int threshold = LivingWallConfig.BASIN_FAILURE_THRESHOLD.get();
        for (int failure = 0; failure < threshold; failure++) {
            LivingWallCoordinator.handleBasinAdmissionFailure(level, state, workers, center, threat, bucket,
                    now + failure * 61L);
        }
    }

    private static Incident loadIncident() throws Exception {
        try (var input = NeoDesertPursuitGameTests.class.getResourceAsStream(
                "/gametestfixtures/neo-desert-lava-tower.fixture.json.gz");
             var reader = new InputStreamReader(new GZIPInputStream(input), StandardCharsets.UTF_8)) {
            return new Gson().fromJson(reader, Incident.class);
        }
    }

    private static void prepareTerrain(ServerLevel level, BlockPos origin, Incident fixture) {
        for (int x = 0; x < 32; x += 8) {
            for (int z = 0; z < 32; z += 8) forceChunk(level, origin.offset(x, 0, z));
        }
        for (Terrain terrain : fixture.blocks()) {
            int[] p = terrain.pos();
            Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(terrain.state()));
            BlockState state = block.defaultBlockState();
            for (var property : terrain.properties().entrySet()) {
                state = withProperty(state, block.getStateDefinition().getProperty(property.getKey()),
                        property.getValue());
            }
            level.setBlock(origin.offset(p[0], p[1], p[2]), state, Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_CLIENTS);
        }
    }

    private static <T extends Comparable<T>> BlockState withProperty(BlockState state, Property<T> property,
                                                                     String value) {
        return state.setValue(property, property.getValue(value).orElseThrow());
    }

    private static void prepareOpenLanding(ServerLevel level, BlockPos feet) {
        for (BlockPos support : BlockPos.betweenClosed(feet.offset(-1, -1, -1), feet.offset(1, -1, 1))) {
            forceChunk(level, support);
            level.setBlock(support, Blocks.SANDSTONE.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(support.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(support.above(2), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    private static void forceChunk(ServerLevel level, BlockPos at) {
        int chunkX = Math.floorDiv(at.getX(), 16);
        int chunkZ = Math.floorDiv(at.getZ(), 16);
        level.setChunkForced(chunkX, chunkZ, true);
        level.getChunkSource().getChunk(chunkX, chunkZ, ChunkStatus.FULL, true);
    }

    private static Vec3 position(BlockPos origin, double[] offset) {
        return new Vec3(origin.getX() + offset[0], origin.getY() + offset[1], origin.getZ() + offset[2]);
    }

    private static boolean covered(ServerLevel level, BlockPos at) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ()) > at.getY();
    }

    private static void check(GameTestHelper helper, boolean condition, String message) {
        if (!condition) helper.fail(message);
    }

    private record Incident(double[] player, List<Terrain> blocks, List<Actor> entities) {}
    private record Terrain(int[] pos, String state, Map<String, String> properties) {}
    private record Actor(String id, double[] pos) {}
}

