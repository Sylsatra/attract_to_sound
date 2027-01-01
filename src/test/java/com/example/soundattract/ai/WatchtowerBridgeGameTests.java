package com.example.soundattract.ai;

import com.example.soundattract.config.separate.LivingWallConfig;
import com.mojang.authlib.GameProfile;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("soundattract_watchtower")
@PrefixGameTestTemplate(false)
public final class WatchtowerBridgeGameTests {
    private static final String EMPTY = "empty";
    private static final BlockPos ARENA = new BlockPos(0, -61, 0);

    @GameTest(template = EMPTY, timeoutTicks = 3700, batch = "watchtower")
    public void hordeReachesThePlayerOnAWatchtower(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        prepareArena(level, 4);
        fill(level, 0, 1, 0, 28, 1, 28, Blocks.STONE);
        for (int x : new int[]{12, 16}) for (int z : new int[]{12, 16}) fill(level, x, 2, z, x, 7, z, Blocks.SPRUCE_LOG);
        fill(level, 13, 7, 12, 15, 7, 16, Blocks.STRIPPED_OAK_WOOD);
        fill(level, 12, 7, 13, 16, 7, 15, Blocks.STRIPPED_OAK_WOOD);
        fill(level, 13, 7, 13, 15, 7, 15, Blocks.OAK_PLANKS);
        fill(level, 12, 8, 12, 16, 8, 16, Blocks.OAK_FENCE);
        fill(level, 13, 8, 13, 15, 8, 15, Blocks.AIR);
        fill(level, 14, 8, 14, 14, 11, 14, Blocks.SPRUCE_LOG);
        fill(level, 11, 12, 11, 17, 12, 17, Blocks.STRIPPED_OAK_WOOD);
        fill(level, 12, 12, 12, 16, 12, 16, Blocks.AIR);
        fill(level, 12, 13, 12, 16, 13, 16, Blocks.SPRUCE_LOG);
        fill(level, 14, 14, 14, 14, 14, 14, Blocks.STRIPPED_OAK_WOOD);
        for (BlockPos pos : BlockPos.betweenClosed(ARENA.offset(12, 8, 12), ARENA.offset(16, 8, 16))) {
            level.setBlock(pos, net.minecraft.world.level.block.Block.updateFromNeighbourShapes(level.getBlockState(pos), level, pos), 2);
        }
        boolean enabled = LivingWallConfig.ENABLE_LIVING_WALL.get();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(isReady(level), "arena is not loaded yet"))
                .thenExecute(() -> {
                    LivingWallConfig.ENABLE_LIVING_WALL.set(true);
                    FakePlayer bait = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "tower-bait"));
                    bait.setGameMode(GameType.SURVIVAL);
                    bait.setPos(ARENA.getX() + 13.0, ARENA.getY() + 8, ARENA.getZ() + 14.0);
                    level.addNewPlayer(bait);
                    List<Mob> mobs = spawnHorde(level, Vec3.atBottomCenterOf(ARENA.offset(13, 2, 21)), 40);
                    long start = helper.getTick();
                    int[] best = {0, 0};
                    long[] progress = {0, 0};
                    Set<Object> bridges = new HashSet<>();
                    Set<UUID> reached = new HashSet<>();
                    helper.onEachTick(() -> {
                        if (mobs.isEmpty()) return;
                        bait.setHealth(20);
                        bait.invulnerableTime = 20;
                        long tick = helper.getTick() - start;
                        for (Mob mob : mobs) {
                            if (tick % 20 == 0 && mob.isAlive() && mob.getTarget() == null && !LivingWallCoordinator.isControlled(mob)) mob.setTarget(bait);
                            if (mob.isAlive() && !LivingWallCoordinator.isControlled(mob) && mob.getY() >= ARENA.getY() + 7.9 && mob.getY() < ARENA.getY() + 9
                                    && Math.abs(mob.getX() - ARENA.getX() - 14.5) < 1.6 && Math.abs(mob.getZ() - ARENA.getZ() - 14.5) < 1.6) reached.add(mob.getUUID());
                        }
                        for (Object formation : formations(level)) {
                            bridges.add(field(formation, "id"));
                            best[0] = Math.max(best[0], (Integer) field(formation, "assembledSlots"));
                            best[1] = Math.max(best[1], ((Collection<?>) field(formation, "completedCrossers")).size());
                        }
                        boolean done = reached.size() >= 3;
                        long score = reached.size() * 1000L + best[1] * 100L + bridges.size() * 50L + best[0];
                        if (score > progress[0]) { progress[0] = score; progress[1] = tick; }
                        if (done || tick > 3400 || tick - progress[1] > 900) {
                            LivingWallConfig.ENABLE_LIVING_WALL.set(enabled);
                            mobs.forEach(Entity::discard);
                            mobs.clear();
                            bait.discard();
                            helper.assertTrue(done, "only " + reached.size() + " mobs reached the player; " + bridges.size() + " bridges, at most "
                                    + best[0] + " bodies, " + best[1] + " crossed");
                            helper.succeed();
                        }
                    });
                });
    }

    @GameTest(template = EMPTY, timeoutTicks = 5700, batch = "lookout")
    public void towerIsNotLostAtTheEdgeOfALookout(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        prepareArena(level, 10);
        fill(level, 0, 1, 0, 28, 1, 28, Blocks.STONE);
        fill(level, 14, 2, 12, 18, 13, 16, Blocks.OAK_PLANKS);
        fill(level, 12, 13, 10, 20, 14, 18, Blocks.OAK_PLANKS);
        for (int side = 10; side <= 18; side++) {
            if (side == 14) continue;
            for (BlockPos rail : List.of(new BlockPos(12, 15, side), new BlockPos(20, 15, side), new BlockPos(side + 2, 15, 10), new BlockPos(side + 2, 15, 18))) {
                level.setBlock(ARENA.offset(rail), Blocks.OAK_PLANKS.defaultBlockState(), 2);
            }
        }
        boolean enabled = LivingWallConfig.ENABLE_LIVING_WALL.get();
        int height = LivingWallConfig.MAX_HEIGHT.get();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(isReady(level), "arena is not loaded yet"))
                .thenExecute(() -> {
                    LivingWallConfig.ENABLE_LIVING_WALL.set(true);
                    LivingWallConfig.MAX_HEIGHT.set(16);
                    FakePlayer bait = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "tower-bait"));
                    bait.setGameMode(GameType.SURVIVAL);
                    bait.setPos(ARENA.getX() + 12.25, ARENA.getY() + 15, ARENA.getZ() + 14.5);
                    level.addNewPlayer(bait);
                    List<Mob> mobs = spawnHorde(level, Vec3.atBottomCenterOf(ARENA.offset(5, 2, 14)), 60);
                    long start = helper.getTick();
                    Map<Object, Object> known = new java.util.HashMap<>();
                    Set<UUID> reached = new HashSet<>();
                    helper.onEachTick(() -> {
                        if (mobs.isEmpty()) return;
                        bait.setHealth(20);
                        bait.invulnerableTime = 20;
                        long tick = helper.getTick() - start;
                        for (Mob mob : mobs) {
                            if (tick % 20 == 0 && mob.isAlive() && mob.getTarget() == null && !LivingWallCoordinator.isControlled(mob)) mob.setTarget(bait);
                            if (mob.isAlive() && !LivingWallCoordinator.isControlled(mob) && mob.getY() >= ARENA.getY() + 14.9 && mob.getX() > ARENA.getX() + 12) reached.add(mob.getUUID());
                        }
                        for (Object formation : formations(level)) known.put(field(formation, "id"), formation);
                        for (Object formation : formations(level)) {
                            if (!Set.of("SCAN", "ASSEMBLE").contains(field(formation, "phase").toString())) continue;
                            if (known.size() > 1) continue;
                            BlockPos end = landing(field(formation, "plan"));
                            if (end.getY() < ARENA.getY() + 14) continue;
                            for (BlockPos rim : BlockPos.betweenClosed(end.offset(-1, -2, 0), end.offset(1, -1, 0))) {
                                if (level.getBlockState(rim).isAir() && level.getEntitiesOfClass(Mob.class, new AABB(rim)).isEmpty()) level.setBlock(rim, Blocks.BEDROCK.defaultBlockState(), 2);
                            }
                            bait.setPos(end.getX() + 0.5, end.getY(), end.getZ() + 0.5);
                        }
                        String lost = null;
                        for (Object formation : known.values()) {
                            Object why = field(formation, "collapseReason");
                            if (why != null && (why.toString().startsWith("tilt_") || why.toString().startsWith("anchor"))) lost = why.toString();
                            if (why != null || !Set.of("ROTATE", "ANCHOR", "TRAVERSE").contains(field(formation, "phase").toString())) continue;
                            for (Object id : (Collection<?>) field(formation, "members")) {
                                if (level.getEntity((UUID) id) instanceof Mob body && level.getBlockCollisions(body, body.getBoundingBox().deflate(0.01)).iterator().hasNext()) {
                                    lost = "a body is inside a block at " + body.position().subtract(Vec3.atLowerCornerOf(ARENA)) + ", " + field(formation, "phase")
                                            + ", place " + ((List<?>) field(formation, "members")).indexOf(id) + " of " + ((Collection<?>) field(formation, "members")).size()
                                            + ", moved " + body.position().subtract(body.xo, body.yo, body.zo) + ", age " + body.tickCount
                                            + ", landing " + landing(field(formation, "plan")).subtract(ARENA) + ", bridges " + known.size() + ", blocks "
                                            + BlockPos.betweenClosedStream(body.getBoundingBox().deflate(0.01)).filter(at -> !level.getBlockState(at).isAir())
                                            .map(at -> at.subtract(ARENA) + "=" + level.getBlockState(at).getBlock()).toList();
                                }
                            }
                        }
                        boolean done = reached.size() >= 6;
                        if (done || lost != null || tick > 5400) {
                            LivingWallConfig.ENABLE_LIVING_WALL.set(enabled);
                            LivingWallConfig.MAX_HEIGHT.set(height);
                            mobs.forEach(Entity::discard);
                            mobs.clear();
                            bait.discard();
                            helper.assertTrue(lost == null, "the tower was lost: " + lost + ", " + reached.size() + " mobs got up");
                            helper.assertTrue(done, "only " + reached.size() + " mobs reached the lookout; " + known.size() + " bridges");
                            helper.succeed();
                        }
                    });
                });
    }

    private static BlockPos landing(Object plan) {
        try {
            Method method = LivingWallCoordinator.class.getDeclaredMethod("tiltStructuralEnd", plan.getClass());
            method.setAccessible(true);
            return (BlockPos) method.invoke(null, plan);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void fill(ServerLevel level, int x0, int y0, int z0, int x1, int y1, int z1, net.minecraft.world.level.block.Block block) {
        for (BlockPos pos : BlockPos.betweenClosed(ARENA.offset(x0, y0, z0), ARENA.offset(x1, y1, z1))) level.setBlock(pos, block.defaultBlockState(), 2);
    }

    private static void prepareArena(ServerLevel level, int depth) {
        level.setDayTime(18000);
        ChunkPos.rangeClosed(new ChunkPos(ARENA), new ChunkPos(ARENA.offset(28, 0, 28)))
                .forEach(chunk -> level.setChunkForced(chunk.x, chunk.z, true));
        level.getEntitiesOfClass(Mob.class, new AABB(ARENA).inflate(40), mob -> true).forEach(Entity::discard);
        for (BlockPos pos : BlockPos.betweenClosed(ARENA, ARENA.offset(28, depth + 12, 28))) {
            level.setBlock(pos, (pos.getY() == ARENA.getY() ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 2);
        }
    }

    private static boolean isReady(ServerLevel level) {
        return level.isPositionEntityTicking(ARENA) && level.isPositionEntityTicking(ARENA.offset(28, 0, 28));
    }

    private static List<Mob> spawnHorde(ServerLevel level, Vec3 centre, int count) {
        List<Mob> mobs = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Zombie zombie = EntityType.ZOMBIE.create(level);
            double angle = i * 2.4;
            double radius = 2 + i * 0.1;
            zombie.moveTo(centre.x + Math.cos(angle) * radius, centre.y, centre.z + Math.sin(angle) * radius, 0, 0);
            zombie.setBaby(false);
            zombie.setPersistenceRequired();
            level.addFreshEntity(zombie);
            mobs.add(zombie);
        }
        return mobs;
    }

    private static Collection<?> formations(ServerLevel level) {
        try {
            Method state = LivingWallCoordinator.class.getDeclaredMethod("state", ServerLevel.class);
            state.setAccessible(true);
            return List.copyOf(((Map<?, ?>) field(state.invoke(null, level), "formations")).values());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Object field(Object owner, String name) {
        try {
            Field field = owner.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(owner);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
