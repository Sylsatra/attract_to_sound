package com.example.soundattract.ai;

import com.example.soundattract.config.separate.LivingWallConfig;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import com.example.soundattract.testing.GameTestHolder;
import com.example.soundattract.testing.PrefixGameTestTemplate;

@GameTestHolder("soundattract_bridgefix")
@PrefixGameTestTemplate(false)
public class DiagonalBridgeGameTests {
    /** Test structures are placed millions of blocks out, where positions get too coarse for mobs to walk properly. */
    private static final BlockPos ORIGIN = new BlockPos(0, -60, 0);

    @GameTest(template = "empty", timeoutTicks = 4000)
    public void diagonalWallBridgeFormsAndTraverses(GameTestHelper helper) {
        LivingWallConfig.ENABLE_LIVING_WALL.set(true);
        helper.getLevel().setDayTime(18000L);
        for (int x = 1; x <= 40; x++) {
            for (int z = 1; z <= 40; z++) {
                for (int y = 1; y <= 30; y++) setBlock(helper, new BlockPos(x, y, z), Blocks.AIR);
                setBlock(helper, new BlockPos(x, 0, z), Blocks.STONE);
                setBlock(helper, new BlockPos(x, 31, z), Blocks.STONE);
                if (x < 23 || x > 26) setBlock(helper, new BlockPos(x, 1, z), Blocks.STONE);
                if (x >= 30 && z >= 20) {
                    for (int y = 2; y <= 7; y++) setBlock(helper, new BlockPos(x, y, z), Blocks.STONE);
                }
            }
        }
        for (int edge = 0; edge <= 41; edge += 41) {
            for (int along = 0; along <= 41; along++) {
                for (int y = 0; y <= 31; y++) {
                    setBlock(helper, new BlockPos(edge, y, along), Blocks.STONE);
                    setBlock(helper, new BlockPos(along, y, edge), Blocks.STONE);
                }
            }
        }
        ServerLevel level = helper.getLevel();
        ChunkPos.rangeClosed(new ChunkPos(ORIGIN), new ChunkPos(ORIGIN.offset(41, 0, 41)))
                .forEach(chunk -> level.setChunkForced(chunk.x, chunk.z, true));
        List<Mob> workers = new ArrayList<>();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(level.isPositionEntityTicking(ORIGIN)
                        && level.isPositionEntityTicking(ORIGIN.offset(41, 0, 41)), "arena is not loaded yet"))
                .thenExecute(() -> {
                    level.getEntitiesOfClass(Mob.class, new AABB(ORIGIN).inflate(64), mob -> true).forEach(Mob::discard);
                    for (int i = 0; i < 32; i++) {
                        Zombie worker = EntityType.ZOMBIE.create(level);
                        worker.moveTo(ORIGIN.getX() + 18.5D + i % 4, ORIGIN.getY() + 2, ORIGIN.getZ() + 12.5D + i / 4, 0, 0);
                        worker.setPersistenceRequired();
                        worker.setBaby(false);
                        worker.setNoAi(true);
                        worker.setOnGround(true);
                        level.addFreshEntity(worker);
                        workers.add(worker);
                    }
                    BlockPos threat = ORIGIN.offset(34, 8, 28);
                    helper.runAfterDelay(60, () -> admit(helper, workers, threat, 0));
                });
    }

    private static void setBlock(GameTestHelper helper, BlockPos pos, net.minecraft.world.level.block.Block block) {
        helper.getLevel().setBlock(ORIGIN.offset(pos), block.defaultBlockState(), 2);
    }

    private static void admit(GameTestHelper helper, List<Mob> workers, BlockPos threat, int attempts) {
        try {
            ServerLevel level = helper.getLevel();
            Method targetsMethod = LivingWallCoordinator.class.getDeclaredMethod("findClusterTargets",
                    ServerLevel.class, List.class, BlockPos.class);
            targetsMethod.setAccessible(true);
            List<?> targets = (List<?>) targetsMethod.invoke(null, level, workers, threat);
            Method requestMethod = LivingWallCoordinator.class.getDeclaredMethod("findConstructionRequest",
                    ServerLevel.class, List.class, BlockPos.class, BlockPos.class);
            requestMethod.setAccessible(true);
            Method prepare = java.util.Arrays.stream(LivingWallCoordinator.class.getDeclaredMethods())
                    .filter(method -> method.getName().equals("prepareFormation") && method.getParameterCount() == 5)
                    .findFirst().orElseThrow();
            prepare.setAccessible(true);
            for (Object target : targets) {
                Object request = requestMethod.invoke(null, level, workers, threat, target);
                if (request == null) {
                    continue;
                }
                workers.forEach(worker -> worker.setNoAi(false));
                boolean prepared = (boolean) prepare.invoke(null, workers.get(0), target, level.getGameTime(), workers, request);
                if (!prepared) continue;
                Method stateMethod = LivingWallCoordinator.class.getDeclaredMethod("state", ServerLevel.class);
                stateMethod.setAccessible(true);
                Object state = stateMethod.invoke(null, level);
                for (Object formation : ((Map<?, ?>) field(state, "formations")).values()) {
                    if (!workers.get(0).getUUID().equals(field(formation, "plannerId"))) continue;
                    LivingWallCoordinator.SitePlan plan = (LivingWallCoordinator.SitePlan) field(formation, "plan");
                    var execution = (LivingWallCoordinator.CommittedBridgeExecution) field(formation, "committedExecution");
                    // The planner is kept apart from the roster it plans for.
                    helper.assertTrue(execution.admission().roster().equals(workers.stream().skip(1)
                                    .map(Mob::getUUID).collect(java.util.stream.Collectors.toSet())),
                            "admission must commit the discovered roster before assigning workers");
                    helper.assertTrue(Math.abs(plan.forward().x) > 0.05D && Math.abs(plan.forward().z) > 0.05D,
                            "formation must use a diagonal corridor");
                    helper.assertTrue(plan.forward().distanceToSqr(plan.corridor().traversalForward()) < 1.0E-9D,
                            "formation must preserve resolved traversal bearing");
                    observe(helper, formation, 0);
                    return;
                }
            }
            if (attempts >= 8) {
                helper.fail("no executable diagonal formation; candidates=" + targets.size());
                return;
            }
            helper.runAfterDelay(45, () -> admit(helper, workers, threat, attempts + 1));
        } catch (ReflectiveOperationException exception) {
            helper.fail("admission failed: " + exception.getCause());
        }
    }

    private static void observe(GameTestHelper helper, Object formation, int tick) {
        try {
            int placed = ((Map<?, ?>) field(formation, "successfulPlacementProvenance")).size();
            int crossed = ((Set<?>) field(formation, "completedCrossers")).size();
            if (placed > 0 && crossed > 0) {
                helper.succeed();
                return;
            }
            if ((boolean) field(formation, "collapsed") || tick >= 3200) {
                Object witness = field(formation, "traversalWitness");
                for (String cells : List.of("observedCenterline", "observedEnvelope")) {
                    for (Object cell : ((Map<?, ?>) field(witness, cells)).values()) {
                        BlockPos position = (BlockPos) field(cell, "pos");
                        String actual = WallProfileScanner.stateFingerprint(helper.getLevel(), position);
                        if (!actual.equals(field(cell, "fingerprint"))) {
                            helper.fail("traversal witness changed at " + position + ": before="
                                    + field(cell, "fingerprint") + " after=" + actual);
                            return;
                        }
                    }
                }
                helper.fail("bridge traversal failed: phase=" + field(formation, "phase")
                        + " collapse=" + field(formation, "collapseReason")
                        + " detail=" + field(formation, "collapseDetail")
                        + " assembled=" + field(formation, "assembledSlots")
                        + " members=" + ((List<?>) field(formation, "members")).size()
                        + " placed=" + placed + " crossed=" + crossed);
                return;
            }
            helper.runAfterDelay(1, () -> observe(helper, formation, tick + 1));
        } catch (ReflectiveOperationException exception) {
            helper.fail("formation observation failed: " + exception);
        }
    }

    private static Object field(Object owner, String name) throws ReflectiveOperationException {
        Field field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner);
    }
}
