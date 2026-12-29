package com.example.soundattract.ai;

import com.example.soundattract.config.separate.LivingWallConfig;
import com.mojang.authlib.GameProfile;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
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
import com.example.soundattract.testing.FakePlayer;
import com.example.soundattract.testing.GameTestHolder;
import com.example.soundattract.testing.PrefixGameTestTemplate;

/** Mobs bridging a ravine without any help from the test. */
@GameTestHolder("soundattract_ravine")
@PrefixGameTestTemplate(false)
public final class RavineBridgeGameTests {
    private static final String EMPTY = "empty";
    private static final BlockPos ARENA = new BlockPos(0, -61, 0);
    private static final int WIDTH = 5;

    /** Zombies dare to jump into this one, but would never get out again. */
    @GameTest(template = EMPTY, timeoutTicks = 2600, batch = "ravine")
    public void hordeBridgesARavineItCouldJumpInto(GameTestHelper helper) {
        bridgeRavine(helper, 8);
    }

    @GameTest(template = EMPTY, timeoutTicks = 2600, batch = "deep_ravine")
    public void hordeBridgesADeepRavine(GameTestHelper helper) {
        bridgeRavine(helper, 14);
    }

    /** Two abreast, a dead body leaves only a hole. The bridge breaks when the whole row is gone. */
    @GameTest(template = EMPTY, timeoutTicks = 2600, batch = "cut_ravine")
    public void wideBridgeBreaksOnlyWhereItIsCutThrough(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        prepareArena(level, 8);
        for (BlockPos pos : BlockPos.betweenClosed(ARENA.offset(0, 1, 0), ARENA.offset(28, 8, 28))) {
            int x = pos.getX() - ARENA.getX();
            if (x < 12 || x >= 12 + 4) level.setBlock(pos, Blocks.OBSIDIAN.defaultBlockState(), 2);
        }
        boolean enabled = LivingWallConfig.ENABLE_LIVING_WALL.get();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(isReady(level), "arena is not loaded yet"))
                .thenExecute(() -> {
                    LivingWallConfig.ENABLE_LIVING_WALL.set(true);
                    FakePlayer bait = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "ravine-bait"));
                    bait.setGameMode(GameType.SURVIVAL);
                    bait.setPos(Vec3.atBottomCenterOf(ARENA.offset(25, 9, 14)));
                    level.addNewPlayer(bait);
                    List<Mob> mobs = spawnHorde(level, Vec3.atBottomCenterOf(ARENA.offset(5, 9, 14)), 60);
                    long start = helper.getTick();
                    Object[] bridge = {null};
                    long[] hit = {-1, -1};
                    String[] result = {null};
                    String[] seen = {"none"};
                    helper.onEachTick(() -> {
                        if (mobs.isEmpty()) return;
                        bait.setHealth(20);
                        bait.invulnerableTime = 20;
                        long tick = helper.getTick() - start;
                        for (Mob mob : mobs) {
                            if (tick % 20 == 0 && mob.isAlive() && mob.getTarget() == null && !LivingWallCoordinator.isControlled(mob)) mob.setTarget(bait);
                        }
                        if (bridge[0] == null) {
                            for (Object formation : formations(level)) {
                                if (floatsWhileWaiting(level, formation)) result[0] = "a mob waiting for its turn has no gravity and would float away";
                                seen[0] = field(formation, "columnCount") + " abreast, " + field(formation, "assembledSlots") + " of " + field(formation, "requiredBodies")
                                        + " in place, " + field(formation, "availableBodies") + " mobs, " + field(formation, "phase");
                                if ((Integer) field(formation, "columnCount") == 2 && "TRAVERSE".equals(field(formation, "phase").toString())) bridge[0] = formation;
                            }
                            if (bridge[0] != null) {
                                hit[0] = tick;
                                killBody(level, bridge[0], 4);
                            } else if (tick > 2000) {
                                result[0] = "no bridge of two abreast was finished, last: " + seen[0];
                            }
                        } else if (hit[1] < 0 && tick == hit[0] + 40) {
                            if ((Boolean) field(bridge[0], "collapsed")) result[0] = "the bridge broke although one of the row was still holding";
                            hit[1] = tick;
                            killBody(level, bridge[0], 5);
                        } else if (hit[1] >= 0 && tick == hit[1] + 40) {
                            result[0] = (Boolean) field(bridge[0], "collapsed") ? "" : "the bridge held although a whole row was gone";
                        }
                        if (result[0] != null) {
                            LivingWallConfig.ENABLE_LIVING_WALL.set(enabled);
                            mobs.forEach(Entity::discard);
                            mobs.clear();
                            bait.discard();
                            helper.assertTrue(result[0].isEmpty(), result[0]);
                            helper.succeed();
                        }
                    });
                });
    }

    private static void killBody(ServerLevel level, Object formation, int slot) {
        if (level.getEntity((UUID) ((List<?>) field(formation, "members")).get(slot)) instanceof Mob body) body.kill();
    }

    /** Zombies on one side of a ravine, a player on the other: enough of them have to walk over the bodies of the rest. */
    private static void bridgeRavine(GameTestHelper helper, int depth) {
        ServerLevel level = helper.getLevel();
        prepareArena(level, depth);
        for (BlockPos pos : BlockPos.betweenClosed(ARENA.offset(0, 1, 0), ARENA.offset(28, depth, 28))) {
            int x = pos.getX() - ARENA.getX();
            if (x < 12 || x >= 12 + WIDTH) level.setBlock(pos, Blocks.OBSIDIAN.defaultBlockState(), 2);
        }
        boolean enabled = LivingWallConfig.ENABLE_LIVING_WALL.get();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(isReady(level), "arena is not loaded yet"))
                .thenExecute(() -> {
                    LivingWallConfig.ENABLE_LIVING_WALL.set(true);
                    FakePlayer bait = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "ravine-bait"));
                    bait.setGameMode(GameType.SURVIVAL);
                    bait.setPos(Vec3.atBottomCenterOf(ARENA.offset(25, depth + 1, 14)));
                    level.addNewPlayer(bait);
                    List<Mob> mobs = spawnHorde(level, Vec3.atBottomCenterOf(ARENA.offset(5, depth + 1, 14)), 40);
                    long start = helper.getTick();
                    int[] best = {0, 0};
                    long[] progress = {0, 0, 0};
                    helper.onEachTick(() -> {
                        if (mobs.isEmpty()) return;
                        bait.setHealth(20);
                        bait.invulnerableTime = 20;
                        long tick = helper.getTick() - start;
                        for (Mob mob : mobs) {
                            if (tick % 20 == 0 && mob.isAlive() && mob.getTarget() == null && !LivingWallCoordinator.isControlled(mob)) mob.setTarget(bait);
                        }
                        for (Object formation : formations(level)) {
                            best[0] = Math.max(best[0], (Integer) field(formation, "assembledSlots"));
                            best[1] = Math.max(best[1], ((Collection<?>) field(formation, "completedCrossers")).size());
                        }
                        long far = mobs.stream().filter(m -> m.isAlive() && m.getX() >= ARENA.getX() + 12 + WIDTH
                                && m.getY() > ARENA.getY() + depth).count();
                        boolean done = far >= 10 && best[1] >= 5;
                        long score = far * 100 + best[1] * 10 + best[0];
                        if (score > progress[0]) { progress[0] = score; progress[1] = tick; }
                        if (done || tick > 2400 || tick - progress[1] > 800) {
                            LivingWallConfig.ENABLE_LIVING_WALL.set(enabled);
                            mobs.forEach(Entity::discard);
                            mobs.clear();
                            bait.discard();
                            helper.assertTrue(done, "only " + far + " mobs got across the ravine; " + best[0] + " joined the bridge, " + best[1] + " crossed it");
                            helper.succeed();
                        }
                    });
                });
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

    /** Only bodies in the bridge and those climbing along it are held in the air. */
    private static boolean floatsWhileWaiting(ServerLevel level, Object formation) {
        List<?> members = (List<?>) field(formation, "members");
        int next = (Integer) field(formation, "assembledSlots");
        if (next < members.size() && level.getEntity((UUID) members.get(next)) instanceof Mob pulled && pulled.isAlive() && pulled.isNoGravity()
                && ((java.util.Map<?, ?>) field(formation, "assemblyHoldPositions")).get(members.get(next)) instanceof net.minecraft.world.phys.Vec3 held
                && pulled.position().distanceTo(held) > 1.0) return true;
        for (int slot = (Integer) field(formation, "assembledSlots") + 1; slot < members.size(); slot++) {
            if (((java.util.Map<?, ?>) field(formation, "climbers")).containsKey(members.get(slot))
                    || ((java.util.Map<?, ?>) field(formation, "assemblyHoldPositions")).containsKey(members.get(slot))) continue;
            if (level.getEntity((UUID) members.get(slot)) instanceof Mob mob && mob.isAlive() && mob.isNoGravity()) return true;
        }
        return false;
    }
}
