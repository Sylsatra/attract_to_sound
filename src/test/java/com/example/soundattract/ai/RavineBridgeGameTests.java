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
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("soundattract_ravine")
@PrefixGameTestTemplate(false)
public final class RavineBridgeGameTests {
    private static final String EMPTY = "empty";
    private static final BlockPos ARENA = new BlockPos(0, -61, 0);
    private static final int WIDTH = 5;

    @GameTest(template = EMPTY, timeoutTicks = 2600, batch = "ravine")
    public void hordeBridgesARavineItCouldJumpInto(GameTestHelper helper) {
        bridgeRavine(helper, 8);
    }

    @GameTest(template = EMPTY, timeoutTicks = 2600, batch = "deep_ravine")
    public void hordeBridgesADeepRavine(GameTestHelper helper) {
        bridgeRavine(helper, 14);
    }

    @GameTest(template = EMPTY, timeoutTicks = 1200, batch = "crowd_ravine")
    public void largeHordePlansFromItsFront(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        int depth = 11;
        BlockPos arena = ARENA.offset(0, 0, 160);
        BlockPos west = arena.offset(-46, 0, -8);
        BlockPos east = arena.offset(32, 0, 36);
        ChunkPos.rangeClosed(new ChunkPos(west), new ChunkPos(east)).forEach(chunk -> level.setChunkForced(chunk.x, chunk.z, true));
        level.setDayTime(18000);
        for (BlockPos pos : BlockPos.betweenClosed(west, east.offset(0, depth + 4, 0))) {
            int x = pos.getX() - arena.getX();
            int y = pos.getY() - arena.getY();
            boolean ground = y <= depth && (x < 12 || x >= 12 + WIDTH);
            level.setBlock(pos, (y == 0 ? Blocks.STONE : ground ? Blocks.OBSIDIAN : Blocks.AIR).defaultBlockState(), 2);
        }
        boolean enabled = LivingWallConfig.ENABLE_LIVING_WALL.get();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(level.isPositionEntityTicking(west) && level.isPositionEntityTicking(east), "arena is not loaded yet"))
                .thenExecute(() -> {
                    level.getEntitiesOfClass(Mob.class, new AABB(arena).inflate(80), mob -> true).forEach(Entity::discard);
                    LivingWallConfig.ENABLE_LIVING_WALL.set(true);
                    FakePlayer bait = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "crowd-bait"));
                    bait.setGameMode(GameType.SURVIVAL);
                    bait.setPos(Vec3.atBottomCenterOf(arena.offset(24, depth + 1, 14)));
                    level.addNewPlayer(bait);
                    List<Mob> mobs = spawnHorde(level, Vec3.atBottomCenterOf(arena.offset(-20, depth + 1, 14)), 200);
                    long start = helper.getTick();
                    helper.onEachTick(() -> {
                        if (mobs.isEmpty()) return;
                        bait.setHealth(20);
                        bait.invulnerableTime = 20;
                        long tick = helper.getTick() - start;
                        for (Mob mob : mobs) {
                            if (tick % 20 == 0 && mob.isAlive() && mob.getTarget() == null && !LivingWallCoordinator.isControlled(mob)) mob.setTarget(bait);
                        }
                        int placed = 0;
                        for (Object formation : formations(level)) placed = Math.max(placed, (Integer) field(formation, "assembledSlots"));
                        if (placed < 4 && tick < 700) return;
                        LivingWallConfig.ENABLE_LIVING_WALL.set(enabled);
                        mobs.forEach(Entity::discard);
                        mobs.clear();
                        bait.discard();
                        helper.assertTrue(placed >= 4, "200 mobs placed only " + placed + " bodies at the ravine in 700 ticks");
                        helper.succeed();
                    });
                });
    }

    @GameTest(template = EMPTY, timeoutTicks = 2600, batch = "cut_ravine")
    public void wideBridgeBreaksOnlyWhereItIsCutThrough(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        prepareArena(level, 8);
        for (BlockPos pos : BlockPos.betweenClosed(ARENA.offset(0, 1, 0), ARENA.offset(28, 8, 28))) {
            int x = pos.getX() - ARENA.getX();
            if (x < 12 || x >= 12 + 4) level.setBlock(pos, Blocks.OBSIDIAN.defaultBlockState(), 2);
        }
        boolean enabled = LivingWallConfig.ENABLE_LIVING_WALL.get();
        boolean pileUp = LivingWallConfig.PILE_UP_AROUND_PILLAR.get();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(isReady(level), "arena is not loaded yet"))
                .thenExecute(() -> {
                    LivingWallConfig.ENABLE_LIVING_WALL.set(true);
                    LivingWallConfig.PILE_UP_AROUND_PILLAR.set(false);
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
                                String floating = floatsWhileWaiting(level, formation);
                                if (floating != null) result[0] = "a mob waiting for its turn has no gravity and would float away: " + floating;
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
                            LivingWallConfig.PILE_UP_AROUND_PILLAR.set(pileUp);
                            mobs.forEach(Entity::discard);
                            mobs.clear();
                            bait.discard();
                            helper.assertTrue(result[0].isEmpty(), result[0]);
                            helper.succeed();
                        }
                    });
                });
    }

    @GameTest(template = EMPTY, timeoutTicks = 2600, batch = "knock_ravine")
    public void knockbackThrowsMobsOffTheBridge(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        int depth = 14;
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
                    String[] ways = {"a hit", "an arrow", "a push"};
                    int[] way = {0};
                    Mob[] victim = {null};
                    double[] height = {0};
                    long[] hit = {0};
                    boolean[] bodyHit = {false};
                    String[] result = {null};
                    helper.onEachTick(() -> {
                        if (mobs.isEmpty()) return;
                        bait.setHealth(20);
                        bait.invulnerableTime = 20;
                        long tick = helper.getTick() - start;
                        for (Mob mob : mobs) {
                            if (tick % 20 == 0 && mob.isAlive() && mob.getTarget() == null && !LivingWallCoordinator.isControlled(mob)) mob.setTarget(bait);
                        }
                        if (victim[0] == null) {
                            for (Object formation : formations(level)) {
                                if (!"TRAVERSE".equals(field(formation, "phase").toString())) continue;
                                if (!bodyHit[0]) {
                                    Mob body = (Mob) level.getEntity((UUID) ((List<?>) field(formation, "members")).get(3));
                                    body.hurt(level.damageSources().playerAttack(bait), 1);
                                    bodyHit[0] = true;
                                    if (body.getDeltaMovement().length() > 0.01) result[0] = "a body of the bridge was knocked away";
                                }
                                for (Object id : ((Map<?, ?>) field(formation, "crosserTransit")).keySet()) {
                                    if (!(level.getEntity((UUID) id) instanceof Mob mob) || !mob.isAlive()) continue;
                                    double x = mob.getX() - ARENA.getX();
                                    if (x < 13.5 || x > 12 + WIDTH - 3) continue;
                                    victim[0] = mob;
                                    height[0] = mob.getY();
                                    hit[0] = tick;
                                    if (way[0] == 0) mob.hurt(level.damageSources().playerAttack(bait), 1);
                                    else if (way[0] == 1) {
                                        var arrow = EntityType.ARROW.create(level);
                                        arrow.setPos(mob.getX(), mob.getY() + 1, mob.getZ() - 3);
                                        mob.hurt(level.damageSources().arrow(arrow, bait), 1);
                                    } else mob.setDeltaMovement(0, 0.2, 0.7);
                                    break;
                                }
                                if (victim[0] != null) break;
                            }
                            if (tick > 2400) result[0] = "nobody was on the bridge for " + ways[way[0]];
                        } else if (victim[0].getY() < height[0] - 4
                                || way[0] <= 1 && victim[0].onGround() && victim[0].getX() < ARENA.getX() + 12) {
                            victim[0] = null;
                            if (++way[0] == ways.length) result[0] = "";
                        } else if (tick > hit[0] + 40) {
                            result[0] = ways[way[0]] + " did not throw the mob off: it is at " + victim[0].position().subtract(Vec3.atLowerCornerOf(ARENA))
                                    + ", was at height " + (height[0] - ARENA.getY()) + ", held=" + LivingWallCoordinator.isControlled(victim[0]);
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

    @GameTest(template = EMPTY, timeoutTicks = 400, batch = "grounded_ravine")
    public void aBridgeWithGroundUnderAllOfItStaysStraight(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        prepareArena(level, 4);
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(isReady(level), "arena is not loaded")).thenExecute(() -> {
            BlockPos pivot = ARENA.offset(6, 1, 14);
            BlockPos anchor = ARENA.offset(12, 1, 14);
            List<Mob> mobs = spawnHorde(level, Vec3.atBottomCenterOf(pivot), 12);
            LivingWallCoordinator.SitePlan plan = new LivingWallCoordinator.SitePlan(
                    LivingWallCoordinator.ConstructionScenario.JUMP_BRIDGE, pivot, anchor, anchor, new Vec3(1, 0, 0),
                    List.of(pivot), List.of(), List.of(pivot), java.util.Set.of(pivot), List.of());
            try {
                Class<?> shape = Class.forName(LivingWallCoordinator.class.getName() + "$BodyGeometry");
                var newShape = shape.getDeclaredConstructor(double.class, double.class);
                newShape.setAccessible(true);
                Object body = newShape.newInstance(0.6D, 1.95D);
                var newFormation = java.util.Arrays.stream(Class.forName(LivingWallCoordinator.class.getName() + "$Formation")
                        .getDeclaredConstructors()).filter(c -> c.getParameterCount() == 9).findFirst().orElseThrow();
                newFormation.setAccessible(true);
                Object formation = newFormation.newInstance(mobs.get(0), anchor, plan, null, 1, 6, 12, body, level.getGameTime());
                Method bind = LivingWallCoordinator.class.getDeclaredMethod("bindDiscoveredRoster", formation.getClass(), List.class);
                bind.setAccessible(true);
                bind.invoke(null, formation, mobs);
                helper.assertTrue(field(formation, "traversalWitness") != null, "the bridge was not planned");
                Method sag = LivingWallCoordinator.class.getDeclaredMethod("sagRavineBridge", ServerLevel.class, formation.getClass(), shape);
                sag.setAccessible(true);
                sag.invoke(null, level, formation, body);
                Method position = LivingWallCoordinator.class.getDeclaredMethod("formationSlotPosition", formation.getClass(), int.class, double.class);
                position.setAccessible(true);
                for (int slot = 0; slot < (Integer) field(formation, "requiredBodies"); slot++) {
                    Vec3 at = (Vec3) position.invoke(null, formation, slot, 1.0D);
                    helper.assertTrue(Math.abs(at.y - pivot.getY()) < 0.01D, "slot " + slot + " is at " + at);
                }
                helper.assertTrue((Double) field(formation, "sag") == 0.0D, "the bridge sags into the ground");
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e.getCause() == null ? e : e.getCause());
            } finally {
                mobs.forEach(Entity::discard);
            }
        }).thenSucceed();
    }

    private static void killBody(ServerLevel level, Object formation, int slot) {
        if (level.getEntity((UUID) ((List<?>) field(formation, "members")).get(slot)) instanceof Mob body) body.kill();
    }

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
                    boolean[] leaned = {false};
                    double[] sag = {0};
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
                            if ("ROTATE".equals(field(formation, "phase").toString())) leaned[0] = true;
                            sag[0] = Math.max(sag[0], (Double) field(formation, "sag"));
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
                            helper.assertTrue(leaned[0], "the bridge did not lean over from the edge");
                            helper.assertTrue(sag[0] > 0, "the bridge does not hang through");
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

    private static String floatsWhileWaiting(ServerLevel level, Object formation) {
        List<?> members = (List<?>) field(formation, "members");
        int next = (Integer) field(formation, "assembledSlots");
        if (next < members.size() && level.getEntity((UUID) members.get(next)) instanceof Mob pulled && pulled.isAlive() && pulled.isNoGravity()
                && ((java.util.Map<?, ?>) field(formation, "assemblyHoldPositions")).get(members.get(next)) instanceof net.minecraft.world.phys.Vec3 held
                && pulled.position().distanceTo(held) > 1.0) return "next, " + pulled.position().distanceTo(held) + " from its hold, pulled=" + field(formation, "activeMemberSuctionEngaged");
        for (int slot = (Integer) field(formation, "assembledSlots") + 1; slot < members.size(); slot++) {
            if (((java.util.Map<?, ?>) field(formation, "climbers")).containsKey(members.get(slot))
                    || ((java.util.Map<?, ?>) field(formation, "assemblyHoldPositions")).containsKey(members.get(slot))) continue;
            if (level.getEntity((UUID) members.get(slot)) instanceof Mob mob && mob.isAlive() && mob.isNoGravity()) return "slot " + slot + " of " + members.size() + ", next " + next;
        }
        return null;
    }
}
