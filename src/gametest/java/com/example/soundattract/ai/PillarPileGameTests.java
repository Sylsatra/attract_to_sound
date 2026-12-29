package com.example.soundattract.ai;

import com.example.soundattract.ai.pile.PillarMound;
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

/** The pile around the pillar of a tilting bridge, and mobs crossing that bridge without any help from the test. */
@GameTestHolder("soundattract_pile")
@PrefixGameTestTemplate(false)
public final class PillarPileGameTests {
    private static final String EMPTY = "empty";
    private static final BlockPos ARENA = new BlockPos(0, -61, 0);
    private static final int WALL_HEIGHT = 5;

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "mound")
    public void moundGrowsLeansAndLetsEverybodyGoUnharmed(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        prepareArena(level);
        Vec3 foot = Vec3.atBottomCenterOf(ARENA.offset(12, 1, 12));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(isReady(level), "arena is not loaded yet"))
                .thenExecute(() -> {
                    List<Mob> mobs = spawnHorde(level, foot, 30);
                    PillarMound mound = new PillarMound();
                    helper.onEachTick(() -> {
                        if (!mobs.isEmpty()) drive(helper, level, mound, mobs, foot);
                    });
                });
    }

    private static void drive(GameTestHelper helper, ServerLevel level, PillarMound mound, List<Mob> mobs, Vec3 foot) {
        int stage = com.example.soundattract.component.LivingBridgeEntityData.get(mobs.getFirst()).getInt("pileTestTicks");
        com.example.soundattract.component.LivingBridgeEntityData.get(mobs.getFirst()).putInt("pileTestTicks", stage + 1);
        for (Mob mob : mobs) {
            helper.assertTrue(mob.isAlive() && mob.getHealth() == mob.getMaxHealth(), "after " + stage + " ticks a mob was hurt: " + describe(mob));
        }
        if (stage < 400) {
            List<Mob> spare = mobs.stream().filter(mob -> !PillarMound.holds(mob)).toList();
            mound.grow(level, foot, spare, 30, 9.5, 9.5);
        } else if (stage < 440) {
            if (stage == 400) {
                helper.assertTrue(mound.size() >= 27, "only " + mound.size() + " of 30 mobs joined the mound");
                double top = mobs.stream().mapToDouble(Entity::getY).max().orElseThrow() - foot.y;
                helper.assertTrue(top > 5, "the mound is only " + top + " high");
            }
            double lean = (stage - 400) / 40.0;
            mound.lean(level, height -> foot.add(height * lean, height * (1 - lean), 0));
        } else if (mound.size() > 0) {
            mound.crumble(level, level.getGameTime(), height -> foot.add(height, 0, 0));
        } else {
            helper.assertTrue(mobs.stream().noneMatch(mob -> mob.noPhysics || mob.isNoGravity() || PillarMound.holds(mob)
                    || PillarMound.isPiledUp(mob)), "a mob did not get its normal state back");
            mobs.forEach(Entity::discard);
            mobs.clear();
            helper.succeed();
        }
    }

    @GameTest(template = EMPTY, timeoutTicks = 4000, batch = "crossing")
    public void hordePilesUpTiltsAndCrossesOnItsOwn(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        prepareArena(level);
        for (BlockPos pos : BlockPos.betweenClosed(ARENA.offset(16, 1, 0), ARENA.offset(28, WALL_HEIGHT, 28))) {
            level.setBlock(pos, Blocks.OBSIDIAN.defaultBlockState(), 2);
        }
        boolean enabled = LivingWallConfig.ENABLE_LIVING_WALL.get();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(isReady(level), "arena is not loaded yet"))
                .thenExecute(() -> {
                    LivingWallConfig.ENABLE_LIVING_WALL.set(true);
                    FakePlayer bait = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "pile-bait"));
                    bait.setGameMode(GameType.SURVIVAL);
                    bait.setPos(Vec3.atBottomCenterOf(ARENA.offset(22, WALL_HEIGHT + 1, 14)));
                    level.addNewPlayer(bait);
                    List<Mob> mobs = spawnHorde(level, Vec3.atBottomCenterOf(ARENA.offset(7, 1, 14)), 40);
                    int[] seen = new int[2];
                    Runnable cleanUp = () -> {
                        LivingWallConfig.ENABLE_LIVING_WALL.set(enabled);
                        mobs.forEach(Entity::discard);
                        mobs.clear();
                        bait.discard();
                    };
                    helper.onEachTick(() -> {
                        if (mobs.isEmpty()) return;
                        bait.setHealth(20);
                        bait.invulnerableTime = 20;
                        for (Mob mob : mobs) {
                            if (helper.getTick() % 20 == 0 && mob.isAlive() && mob.getTarget() == null && !LivingWallCoordinator.isControlled(mob)) mob.setTarget(bait);
                        }
                        List<Mob> dead = mobs.stream().filter(mob -> !mob.isAlive()).toList();
                        for (Object formation : formations(level)) {
                            seen[0] = Math.max(seen[0], ((PillarMound) field(formation, "mound")).size());
                            seen[1] = Math.max(seen[1], ((Collection<?>) field(formation, "completedCrossers")).size());
                        }
                        if (!dead.isEmpty()) {
                            String first = describe(dead.getFirst());
                            cleanUp.run();
                            helper.fail(first + " died; mound " + seen[0] + ", crossed " + seen[1]);
                        } else if (seen[1] >= 5) {
                            cleanUp.run();
                            helper.assertTrue(seen[0] >= 12, "crossed, but only " + seen[0] + " mobs piled up");
                            helper.succeed();
                        } else if (helper.getTick() > 3900) {
                            cleanUp.run();
                            helper.fail("only " + seen[1] + " mobs crossed; mound " + seen[0]);
                        }
                    });
                });
    }

    private static String describe(Mob mob) {
        return mob.getLastDamageSource() + " by " + (mob.getLastDamageSource() == null ? null : mob.getLastDamageSource().getEntity()) + " removed=" + mob.getRemovalReason() + " at " + mob.position().subtract(Vec3.atLowerCornerOf(ARENA))
                + " fire=" + mob.isOnFire() + " held=" + PillarMound.holds(mob);
    }

    private static void prepareArena(ServerLevel level) {
        level.setDayTime(18000);
        ChunkPos.rangeClosed(new ChunkPos(ARENA), new ChunkPos(ARENA.offset(28, 0, 28)))
                .forEach(chunk -> level.setChunkForced(chunk.x, chunk.z, true));
        level.getEntitiesOfClass(Mob.class, new AABB(ARENA).inflate(40), mob -> true).forEach(Entity::discard);
        for (BlockPos pos : BlockPos.betweenClosed(ARENA, ARENA.offset(28, 20, 28))) {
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
