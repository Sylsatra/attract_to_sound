package com.example.soundattract.ai;

import com.example.soundattract.ai.pile.WallMound;
import com.example.soundattract.config.separate.LivingWallConfig;
import com.example.soundattract.testing.GameTestHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

@GameTestHolder("soundattract_mounds")
public final class WallMoundGameTests {
    private static final String EMPTY = "empty";
    private static final BlockPos ARENA = new BlockPos(4000, 100, 4000);
    private static final int WALL_X = 34, WALL_WIDTH = 4, FAR_X = 46, WIDE = 20;

    @GameTest(template = EMPTY, timeoutTicks = 9000, batch = "mound_high")
    public void bigHordeClimbsOverAHighWall(GameTestHelper helper) {
        run(helper, 0, 14, true, 160, scene -> {
            if (scene.ticks % 20 == 0) scene.checkBodies(helper);
            WallMound mound = scene.mound();
            if (mound != null) helper.assertTrue(mound.height() == 14, "the mound is as high as the gap in the battlements, not " + mound.height());
            if (scene.over() < 40) {
                helper.assertTrue(scene.ticks < 1700, "only " + scene.over() + " got over, " + scene.describe());
                return;
            }
            helper.assertTrue(scene.fallen == 0, scene.fallen + " died");
            scene.target.setHealth(0);
            scene.leaveAt = Math.min(scene.leaveAt, scene.ticks + 260);
            if (scene.ticks < scene.leaveAt - 230) scene.target.deathTime = 0;
            if (scene.ticks < scene.leaveAt) return;
            helper.assertTrue(WallMounds.in(helper.getLevel()).isEmpty(), "the mound outlived its target");
            helper.assertTrue(scene.mobs.stream().noneMatch(mob -> WallMound.holds(mob) || mob.isAlive() && mob.noPhysics), "a mob was not let go");
            scene.finish(helper);
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 9000, batch = "mound_wide")
    public void aHugeHordeBuildsSeveralMounds(GameTestHelper helper) {
        run(helper, 1000, 8, false, 420, scene -> {
            if (scene.ticks % 20 == 0) scene.checkBodies(helper);
            if (WallMounds.in(helper.getLevel()).stream().filter(WallMound::isComplete).count() < 2) {
                helper.assertTrue(scene.ticks < 700, "no second mound, " + scene.describe());
                return;
            }
            scene.finish(helper);
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 9000, batch = "mound_low")
    public void everybodyGetsOverALowWall(GameTestHelper helper) {
        run(helper, 200, 6, false, 70, scene -> {
            if (scene.ticks % 20 == 0) scene.checkBodies(helper);
            if (scene.over() < 40) {
                helper.assertTrue(scene.ticks < 1000, "only " + scene.over() + " got over, " + scene.describe());
                return;
            }
            scene.finish(helper);
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 9000, batch = "mound_steps")
    public void stepsAtTheFootOfTheWallArePartOfTheMound(GameTestHelper helper) {
        run(helper, 1200, 12, false, 160, scene -> {
            if (scene.ticks == 1) for (int step = 0; step < 3; step++) for (int x = WALL_X - 3 + step; x < WALL_X; x++) for (int z = 1 - WIDE; z < WIDE; z++) scene.set(x, step, z, true);
            if (scene.ticks < 5) return;
            WallMound mound = scene.mound();
            if (mound != null) helper.assertTrue(mound.height() == 12, "the mound starts on the steps, " + scene.describe());
            if (scene.ticks % 20 == 0) scene.checkBodies(helper);
            if (scene.over() < 30) {
                helper.assertTrue(scene.ticks < 1200, "only " + scene.over() + " got over, " + scene.describe());
                return;
            }
            scene.finish(helper);
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 9000, batch = "mound_few")
    public void aFewMobsDoNotStartAMound(GameTestHelper helper) {
        run(helper, 400, 8, false, 20, scene -> {
            helper.assertTrue(scene.mound() == null, "20 mobs started a mound");
            if (scene.ticks > 200) scene.finish(helper);
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 9000, batch = "mound_gate")
    public void aHordeUsesTheGate(GameTestHelper helper) {
        run(helper, 600, 8, false, 60, scene -> {
            if (scene.ticks == 1) for (int x = WALL_X; x < WALL_X + WALL_WIDTH; x++) for (int z = -2; z <= 2; z++) for (int y = 0; y < 3; y++) scene.set(x, y, z, false);
            helper.assertTrue(scene.mound() == null, "a mound was built next to an open gate");
            if (scene.ticks > 260) scene.finish(helper);
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 9000, batch = "mound_hit")
    public void aClimberCanBeKnockedOff(GameTestHelper helper) {
        run(helper, 800, 10, false, 120, scene -> {
            WallMound mound = scene.mound();
            helper.assertTrue(scene.ticks < 900, "nobody climbed high enough, " + scene.describe());
            if (scene.hit == null) {
                if (mound == null || !mound.isComplete()) return;
                scene.hit = mound.climbers().stream().filter(mob -> mob.getY() > scene.y(6) && mob.getY() < scene.y(8)).findFirst().orElse(null);
                if (scene.hit != null) {
                    scene.hit.hurt(helper.getLevel().damageSources().generic(), 1);
                    scene.hit.knockback(1.5, 1, 0);
                    scene.leaveAt = scene.ticks + 40;
                }
                return;
            }
            if (scene.ticks < scene.leaveAt) return;
            helper.assertTrue(scene.hit.getY() < scene.y(4), "the mob that was hit is still at " + (scene.hit.getY() - scene.y(0)));
            scene.finish(helper);
        });
    }

    private static final class Scene {
        final ServerLevel level;
        final BlockPos at;
        final int height;
        final List<Mob> mobs = new ArrayList<>();
        final Map<Mob, Vec3> places = new HashMap<>();
        LivingEntity target;
        Mob hit;
        int ticks, fallen, completeAt, leaveAt = Integer.MAX_VALUE;

        Scene(ServerLevel level, BlockPos at, int height) {
            this.level = level;
            this.at = at;
            this.height = height;
        }

        double y(double above) {
            return at.getY() + above;
        }

        void set(int x, int y, int z, boolean solid) {
            level.setBlock(at.offset(x, y, z), (solid ? Blocks.OBSIDIAN : Blocks.AIR).defaultBlockState(), 2);
        }

        WallMound mound() {
            return WallMounds.in(level).stream().findFirst().orElse(null);
        }

        long over() {
            return mobs.stream().filter(mob -> mob.isAlive() && !WallMound.holds(mob) && mob.getX() > at.getX() + WALL_X).count();
        }

        void checkSteps(GameTestHelper helper) {
            for (Mob mob : mobs) {
                Vec3 last = mob.isAlive() && WallMound.holds(mob) && mob.noPhysics ? places.put(mob, mob.position()) : places.remove(mob);
                if (last != null && places.containsKey(mob)) {
                    helper.assertTrue(last.distanceTo(mob.position()) < 0.7, "a body jumped " + last.distanceTo(mob.position()) + " blocks from " + last.subtract(at.getX(), at.getY(), at.getZ()));
                }
            }
        }

        void checkBodies(GameTestHelper helper) {
            for (Mob mob : mobs) {
                if (!mob.isAlive() || !WallMound.holds(mob) || !mob.noPhysics) continue;
                AABB middle = mob.getBoundingBox().deflate(0.12, 0.3, 0.12);
                helper.assertTrue(com.example.soundattract.ai.pile.PillarMound.isClearOfBlocks(level, null, middle), "a body is inside the wall at " + mob.position().subtract(at.getX(), at.getY(), at.getZ()));
            }
        }

        String describe() {
            WallMound mound = mound();
            long high = mobs.stream().filter(mob -> mob.getY() > at.getY() + 1).count();
            return mound == null ? "no mound at tick " + ticks : "mound " + mound.size() + " of height " + mound.height() + " complete " + mound.isComplete()
                    + " crossed " + mound.crossed() + ", " + high + " above the ground, tick " + ticks;
        }

        void finish(GameTestHelper helper) {
            com.example.soundattract.SoundAttractMod.LOGGER.info("MOUND finished at tick {}: on top at {}, over {}, {}", ticks, completeAt, over(), describe());
            mobs.forEach(Mob::discard);
            if (target != null) target.discard();
            WallMounds.clear(level);
            LivingWallConfig.ENABLE_LIVING_WALL.set(false);
            force(this, false);
            helper.succeed();
        }
    }

    private static void force(Scene scene, boolean on) {
        ChunkPos.rangeClosed(new ChunkPos(scene.at.offset(-4, 0, -WIDE - 4)), new ChunkPos(scene.at.offset(FAR_X + 4, 0, WIDE + 4)))
                .forEach(chunk -> scene.level.setChunkForced(chunk.x, chunk.z, on));
    }

    private static void run(GameTestHelper helper, int away, int height, boolean battlements, int count, Consumer<Scene> check) {
        ServerLevel level = helper.getLevel();
        Scene scene = new Scene(level, ARENA.offset(0, 0, away), height);
        force(scene, true);
        boolean[] built = {false};
        helper.onEachTick(() -> {
            if (!built[0]) {
                if (!level.isPositionEntityTicking(scene.at) || !level.isPositionEntityTicking(scene.at.offset(FAR_X, 0, WIDE)) || !level.isPositionEntityTicking(scene.at.offset(0, 0, -WIDE))) return;
                built[0] = true;
                level.setDayTime(18000);
                for (int x = -2; x <= FAR_X; x++) for (int z = -WIDE; z <= WIDE; z++) for (int y = -1; y < height + 6; y++) {
                    boolean edge = x == -2 || x == FAR_X || Math.abs(z) == WIDE;
                    boolean wall = x >= WALL_X && x < WALL_X + WALL_WIDTH;
                    scene.set(x, y, z, y < 0 || edge && y < height + 5 || wall && y < height || battlements && x == WALL_X && y < height + 2 && Math.floorMod(z, 4) < 2);
                }
                LivingWallConfig.ENABLE_LIVING_WALL.set(true);
                scene.target = EntityType.IRON_GOLEM.create(level);
                ((Mob) scene.target).setNoAi(true);
                scene.target.setInvulnerable(true);
                scene.target.moveTo(scene.at.getX() + WALL_X + WALL_WIDTH + 4.5, scene.at.getY(), scene.at.getZ() + 0.5);
                level.addFreshEntity(scene.target);
                for (int i = 0; i < count; i++) {
                    Zombie zombie = EntityType.ZOMBIE.create(level);
                    zombie.setBaby(false);
                    zombie.setPersistenceRequired();
                    zombie.moveTo(scene.at.getX() + 4.5 + i % 20 * 1.2, scene.at.getY(), scene.at.getZ() - 8.5 + i / 20 * 1.3 % 17, 0, 0);
                    level.addFreshEntity(zombie);
                    scene.mobs.add(zombie);
                }
                return;
            }
            scene.ticks++;
            if (scene.completeAt == 0 && scene.mound() != null && scene.mound().isComplete()) scene.completeAt = scene.ticks;
            if (scene.ticks % 10 == 1) LivingWallCoordinator.recordCombatThreat(level, scene.target);
            scene.fallen = (int) scene.mobs.stream().filter(mob -> !mob.isAlive()).count();
            scene.checkSteps(helper);
            check.accept(scene);
        });
    }
}
