package com.example.soundattract.integration.aeronautics;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.config.separate.IntegrationConfig;
import com.example.soundattract.tracking.SoundTracker;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.neoforge.event.ForgeSablePrePhysicsTickEvent;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;

final class AeroSwarmScenarios {
    private static final double GRAVITY = 11;
    private static final double HOVER_HEIGHT = 14;
    static final BlockPos ARENA = new BlockPos(8, -60, 8);

    private record Task(int at, Runnable action) {}
    private static final int EVERY_TICK = -1;
    static final List<Task> TASKS = new ArrayList<>();
    static int tick;

    private AeroSwarmScenarios() {}

    static void later(int ticks, Runnable action) {
        TASKS.add(new Task(tick + ticks, action));
    }

    static void everyTick(Runnable action) {
        TASKS.add(new Task(EVERY_TICK, action));
    }

    static void whenReady(GameTestHelper helper, Runnable test) {
        whenReady(helper, 1, 1, test);
    }

    private static void clearArena(GameTestHelper helper) {
        AeroPlaneScenarios.clear(helper);
        ServerLevel level = helper.getLevel();
        BlockPos.betweenClosed(ARENA.offset(-40, 0, -40), ARENA.offset(40, 45, 40)).forEach(pos -> {
            if (!level.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        });
    }

    static void whenReady(GameTestHelper helper, int chunksX, int chunksZ, Runnable test) {
        ServerLevel level = helper.getLevel();
        IntegrationConfig.VEHICLE_THROW.set(false);
        IntegrationConfig.SWARM_THROW_AT_CRAFT.set(false);
        BlockPos center = ARENA;
        int[] readyTicks = new int[1];
        BlockPos.betweenClosed(-2, 0, -2, 2, 0, 2).forEach(offset -> level.setChunkForced(
                (center.getX() >> 4) + offset.getX(), (center.getZ() >> 4) + offset.getZ(), true));
        TASKS.clear();
        tick = 0;
        helper.onEachTick(() -> {
            if (readyTicks[0] < 0) {
                tick++;
                for (Task task : List.copyOf(TASKS)) {
                    if (task.at() == EVERY_TICK || task.at() == tick) task.action().run();
                }
                return;
            }
            boolean ready = BlockPos.betweenClosedStream(-chunksX, 0, -chunksZ, chunksX, 0, chunksZ).allMatch(offset ->
                    level.isPositionEntityTicking(center.offset(offset.getX() * 16, 0, offset.getZ() * 16)));
            readyTicks[0] = ready ? readyTicks[0] + 1 : 0;
            if (readyTicks[0] > 5) {
                readyTicks[0] = -1;
                clearArena(helper);
                test.run();
            }
        });
    }

    static void clingersStayWithAMovingCraft(GameTestHelper helper) {
        ServerSubLevel craft = platform(helper);
        Runnable stopLift = lift(craft, height(craft), 1.4);
        CraftSwarm swarm = SwarmManager.swarmFor(craft, below(craft));
        List<Zombie> mobs = cling(helper, swarm, 4);
        double startX = craft.logicalPose().position().x();
        later(5, () -> RigidBodyHandle.of(craft)
                .applyLinearImpulse(new Vector3d(craft.getMassTracker().getMass() * 3, 0, 0)));
        later(40, () -> {
            double moved = craft.logicalPose().position().x() - startX;
            helper.assertTrue(moved > 2, "the craft should have moved, but went " + moved + " speed " + craft.latestLinearVelocity);
            helper.assertTrue(swarm.clingers() == 4, "every mob should still hold on: " + swarm.clingers());
            for (Zombie mob : mobs) {
                double distance = Math.sqrt(mob.position().distanceToSqr(center(craft)));
                helper.assertTrue(distance < 6, "a clinger is " + distance + " blocks from its craft");
                helper.assertTrue(Sable.HELPER.getContaining(mob.level(), mob.getVehicle().position()) == craft,
                        "the grip left the craft's plot");
            }
            stopLift.run();
            finish(helper, craft, mobs);
        });
    }

    static void hover(GameTestHelper helper, int clingers) {
        ServerSubLevel craft = platform(helper);
        double start = height(craft);
        Runnable stopLift = lift(craft, start, 1.4);
        List<Zombie> mobs = new ArrayList<>();
        double[] peakSpin = new double[1];
        int begin = tick;
        later(20, () -> {
            if (clingers > 0) mobs.addAll(cling(helper, SwarmManager.swarmFor(craft, below(craft)), clingers));
        });
        everyTick(() -> {
            if (craft.isRemoved()) return;
            peakSpin[0] = Math.max(peakSpin[0], Math.abs(craft.latestAngularVelocity.y));
            double lost = start - height(craft);
            int elapsed = tick - begin;
            if (clingers == 0 && elapsed == 250) {
                helper.assertTrue(Math.abs(lost) < 2, "an untouched craft drifted " + lost + " blocks");
                stopLift.run();
                finish(helper, craft, mobs);
            } else if (clingers > 0 && lost > HOVER_HEIGHT - 5) {
                SoundAttractMod.LOGGER.info("AEROSWARM crash: {} clingers, mass {}, {} ticks after grabbing, peak spin {} rad/s, swarm code {} us/tick",
                        clingers, craft.getMassTracker().getMass(), elapsed - 20, peakSpin[0], SwarmManager.averageMicros());
                helper.assertTrue(peakSpin[0] > 0.8, "the craft fell without swirling: " + peakSpin[0] + " rad/s");
                stopLift.run();
                finish(helper, craft, mobs);
            } else if (clingers > 0 && elapsed % 20 == 0) {
                SoundAttractMod.LOGGER.info("AEROSWARM t={} lost={} spin={} tilt={}", elapsed, lost, craft.latestAngularVelocity.y,
                        Math.toDegrees(Math.acos(Math.clamp(craft.logicalPose().transformNormal(new Vector3d(0, 1, 0)).y, -1, 1))));
            }
        });
    }

    static void releasedMobsGetTheirLivesBack(GameTestHelper helper) {
        ServerSubLevel craft = platform(helper);
        Runnable stopLift = lift(craft, height(craft), 1.4);
        List<Zombie> mobs = cling(helper, SwarmManager.swarmFor(craft, below(craft)), 3);
        later(10, () -> {
            List<Vec3> before = mobs.stream().map(Zombie::position).toList();
            SwarmManager.releaseAll();
            for (int i = 0; i < mobs.size(); i++) {
                Zombie mob = mobs.get(i);
                helper.assertTrue(!mob.isPassenger(), "a released mob is still riding");
                helper.assertTrue(mob.position().distanceTo(before.get(i)) < 1.5, "a released mob jumped to " + mob.position());
                helper.assertTrue(!mob.isNoAi() && !mob.isNoGravity(), "a released mob kept swarm state");
            }
            later(10, () -> {
                helper.assertTrue(mobs.get(0).getY() < before.get(0).y - 0.5, "a released mob should fall: " + before.get(0) + " -> " + mobs.get(0).position()
                        + " speed " + mobs.get(0).getDeltaMovement() + " craft " + center(craft));
                stopLift.run();
                finish(helper, craft, mobs);
            });
        });
    }

    static void removingTheCraftDropsMobsWhereTheyWere(GameTestHelper helper) {
        ServerSubLevel craft = platform(helper);
        Runnable stopLift = lift(craft, height(craft), 1.4);
        List<Zombie> mobs = cling(helper, SwarmManager.swarmFor(craft, below(craft)), 3);
        later(10, () -> {
            Vec3 center = center(craft);
            stopLift.run();
            remove(craft);
            later(3, () -> {
                for (Zombie mob : mobs) {
                    helper.assertTrue(mob.isAlive() && !mob.isPassenger(), "a mob vanished or still rides a removed craft");
                    helper.assertTrue(mob.position().distanceTo(center) < 8, "a mob was dropped at " + mob.position());
                }
                helper.assertTrue(SwarmManager.swarms().isEmpty(), "the swarm outlived its craft");
                mobs.forEach(Zombie::discard);
                helper.succeed();
            });
        });
    }

    static void clingerLimitHolds(GameTestHelper helper) {
        ServerSubLevel craft = platform(helper);
        Runnable stopLift = lift(craft, height(craft), 1.4);
        CraftSwarm swarm = SwarmManager.swarmFor(craft, below(craft));
        int limit = IntegrationConfig.SWARM_MAX_CLINGERS.get();
        List<Zombie> mobs = new ArrayList<>();
        for (int i = 0; i < limit + 3; i++) {
            Zombie mob = zombie(helper, craft);
            mobs.add(mob);
            helper.assertTrue(swarm.attach(mob) == i < limit, "wrong result for clinger " + (i + 1));
        }
        helper.assertTrue(swarm.clingers() == limit, "expected " + limit + " clingers, got " + swarm.clingers());
        stopLift.run();
        finish(helper, craft, mobs);
    }

    static void mobsHangFromEachOther(GameTestHelper helper) {
        ServerSubLevel craft = platform(helper);
        Runnable stopLift = lift(craft, height(craft), 1.4);
        CraftSwarm swarm = SwarmManager.swarmFor(craft, below(craft));
        helper.getLevel().random.setSeed(1);
        List<Zombie> mobs = cling(helper, swarm, IntegrationConfig.SWARM_MAX_CLINGERS.get());
        int longest = IntegrationConfig.SWARM_CHAIN_LENGTH.get();
        later(8, () -> {
            List<Zombie> chained = mobs.stream().filter(mob -> swarm.chains().isLinked((CraftGripEntity) mob.getVehicle())).toList();
            helper.assertTrue(!chained.isEmpty(), "nobody hangs from another mob");
            for (Zombie mob : chained) {
                CraftGripEntity grip = (CraftGripEntity) mob.getVehicle();
                Vec3 host = swarm.chains().hostOf(grip).getFirstPassenger().position();
                double below = host.y - mob.getY();
                helper.assertTrue(below > 1 && below < 1.7 && host.distanceTo(mob.position()) < 1.8,
                        "a mob hangs at " + mob.position() + " from a mob at " + host);
                helper.assertTrue(swarm.chains().linksAbove(grip) <= longest, "a chain is too long");
            }
            Mob host = (Mob) swarm.chains().hostOf((CraftGripEntity) chained.get(0).getVehicle()).getFirstPassenger();
            host.kill();
            later(10, () -> {
                for (Zombie mob : mobs) {
                    if (!(mob.getVehicle() instanceof CraftGripEntity grip)) continue;
                    helper.assertTrue(!swarm.chains().isLinked(grip) || swarm.chains().hostOf(grip).getFirstPassenger() != null,
                            "a mob still hangs from a dead one");
                    helper.assertTrue(swarm.holds(grip), "a mob rides a grip the swarm forgot");
                }
                stopLift.run();
                finish(helper, craft, mobs);
            });
        });
    }

    static void aCrashExplodesWithTheCrashMod(GameTestHelper helper) {
        ServerSubLevel craft = platform(helper);
        Runnable stopLift = lift(craft, height(craft), 1.4);
        CraftSwarm swarm = SwarmManager.swarmFor(craft, below(craft));
        List<Zombie> mobs = cling(helper, swarm, 4);
        boolean expected = CrashBlast.hasCrashMod();
        later(10, stopLift);
        int built = blocks(craft);
        boolean[] done = new boolean[1];
        int begin = tick;
        everyTick(() -> {
            if (done[0] || !swarm.hasCrashed() && tick - begin < 200) return;
            done[0] = true;
            helper.assertTrue(swarm.hasCrashed(), "the craft never crashed");
            int left = blocks(craft);
            SoundAttractMod.LOGGER.info("AEROSWARM crash mod {}, left {} of {} blocks", expected, left, built);
            helper.assertTrue(expected ? left < built * 0.8 : left == built, "blocks left: " + left + " of " + built);
            finish(helper, craft, mobs);
        });
    }

    static void aHardHitWithoutAFallIsACrash(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerSubLevel craft = craft(helper, 0, 0, HOVER_HEIGHT, set -> BlockPos.betweenClosed(-8, 0, -1, 8, 1, 1)
                .forEach(pos -> set.block(pos, Blocks.OAK_PLANKS.defaultBlockState())));
        Runnable stopLift = lift(craft, height(craft), 1.4);
        Runnable stopLevelling = level(craft);
        CraftSwarm swarm = SwarmManager.swarmFor(craft, below(craft));
        List<Zombie> mobs = cling(helper, swarm, 1);
        List<BlockPos> wall = new ArrayList<>();
        int built = blocks(craft);
        later(10, () -> shove(craft, 4));
        later(20, () -> shove(craft, 16));
        later(23, () -> {
            helper.assertTrue(!swarm.hasCrashed(), "a push without touching anything is not a crash, but it was one at " + swarm.crashSite());
            helper.assertTrue(swarm.clingers() == 1, "the mob let go after a push, spin " + craft.latestAngularVelocity.length());
            var box = craft.boundingBox();
            BlockPos near = BlockPos.containing(box.maxX() + 5, box.minY() - 4, box.minZ() - 4);
            BlockPos.betweenClosed(near, near.offset(3, 10, 11)).forEach(pos -> wall.add(pos.immutable()));
            wall.forEach(pos -> level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState()));
        });
        later(45, () -> {
            helper.assertTrue(swarm.hasCrashed(), "a hard hit from the side should be a crash");
            double gap = wall.get(0).getX() - swarm.crashSite().x;
            helper.assertTrue(Math.abs(gap) < 2, "the crash site is " + gap + " blocks from the wall that was hit");
            int left = blocks(craft);
            helper.assertTrue(CrashBlast.hasCrashMod() ? left < built * 0.9 && left > built * 0.3 : left == built,
                    "blocks left: " + left + " of " + built);
            wall.forEach(pos -> level.removeBlock(pos, false));
            stopLift.run();
            stopLevelling.run();
            finish(helper, craft, mobs);
        });
    }

    private static void shove(ServerSubLevel craft, double speed) {
        RigidBodyHandle.of(craft).applyLinearImpulse(new Vector3d(craft.getMassTracker().getMass() * speed, 0, 0));
    }

    static void aCraftCanLoseItsLastBlocksWhileItBreaksApart(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        List<ServerSubLevel> before = List.copyOf(container.getAllSubLevels());
        int half = 7;
        int rounds = 16;
        int roundTicks = 24;
        int cutAt = 4;
        everyTick(() -> {
            List<ServerSubLevel> parts = new ArrayList<>(container.getAllSubLevels());
            parts.removeAll(before);
            int age = tick % roundTicks;
            int round = tick / roundTicks;
            if (age == 0) {
                parts.forEach(AeroSwarmScenarios::remove);
                if (round > rounds) helper.succeed();
                else craft(helper, 0, 0, HOVER_HEIGHT, planks(half));
            } else if (age == cutAt) {
                for (ServerSubLevel part : parts) {
                    List<BlockPos> solid = solid(part);
                    int middle = solid.get(0).getX() + half;
                    level.destroyBlock(solid.get(0), false);
                    for (BlockPos pos : solid) if (pos.getX() == middle) level.destroyBlock(pos, false);
                }
            } else if (age == cutAt + round) {
                for (ServerSubLevel part : parts) for (BlockPos pos : solid(part)) level.destroyBlock(pos, false);
            }
        });
    }

    private static List<BlockPos> solid(ServerSubLevel craft) {
        if (craft.isRemoved()) return List.of();
        var box = craft.getPlot().getBoundingBox();
        if (box.maxX() < box.minX()) return List.of();
        return BlockPos.betweenClosedStream(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())
                .filter(pos -> !craft.getLevel().getBlockState(pos).isAir()).map(BlockPos::immutable).toList();
    }

    private static int blocks(ServerSubLevel craft) {
        return solid(craft).size();
    }

    private static ServerSubLevel rotorCraft(GameTestHelper helper, int half, int speed) {
        ServerSubLevel craft = craft(helper, 0, 0, HOVER_HEIGHT, set -> {
            planks(half).accept(set);
            set.block(new BlockPos(0, 2, 0), block("create:creative_motor").defaultBlockState()
                    .setValue(BlockStateProperties.FACING, Direction.UP));
            set.block(new BlockPos(0, 3, 0), block("aeronautics:propeller_bearing").defaultBlockState()
                    .setValue(BlockStateProperties.FACING, Direction.UP));
            for (int x = -4; x <= 4; x++) {
                set.block(new BlockPos(x, 4, 0), (x == 0 ? Blocks.OAK_PLANKS : block("create:white_sail")).defaultBlockState());
            }
        });
        CarBuilder.motors(craft, speed);
        CarBuilder.parts(craft, part -> {
            if (!(part instanceof com.simibubi.create.content.contraptions.bearing.MechanicalBearingBlockEntity bearing)) return;
            later(20, () -> bearing.assemble());
        });
        return craft;
    }

    static void aRotorThatStrikesAWallBreaksBeforeTheCraftExplodes(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerSubLevel craft = rotorCraft(helper, 2, 32);
        Runnable stopLift = lift(craft, height(craft), 1.4);
        Runnable stopLevelling = level(craft);
        BlockPos bearing = craft.getPlot().getCenterBlock().above(3);
        CraftSwarm[] swarm = new CraftSwarm[1];
        List<Zombie> mobs = new ArrayList<>();
        later(95, () -> {
            swarm[0] = SwarmManager.swarmFor(craft, below(craft));
            mobs.addAll(cling(helper, swarm[0], 1));
        });
        List<BlockPos> wall = new ArrayList<>();
        boolean breaks = CrashBlast.isAvailable(level);
        boolean[] brokeFirst = new boolean[1];
        later(100, () -> {
            helper.assertTrue(RotorBlades.rotors(level, SubLevelContainer.getContainer(level)).size() == 1, "the rotor does not turn");
            helper.assertTrue(!RotorBlades.strike(craft, false), "the rotor touches something in the open air");
            Vec3 center = center(craft);
            BlockPos near = BlockPos.containing(center.x + 8, center.y - 8, center.z - 7);
            BlockPos.betweenClosed(near, near.offset(2, 20, 14)).forEach(pos -> wall.add(pos.immutable()));
            wall.forEach(pos -> level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState()));
            shove(craft, 14);
        });
        double[] back = new double[1];
        later(103, () -> everyTick(() -> {
            if (!craft.isRemoved() && !swarm[0].hasCrashed()) back[0] = Math.min(back[0], craft.latestLinearVelocity.x);
        }));
        everyTick(() -> brokeFirst[0] |= tick > 100 && !swarm[0].hasCrashed() && !craft.isRemoved() && level.getBlockState(bearing).isAir());
        later(125, () -> {
            stopLift.run();
            stopLevelling.run();
        });
        later(220, () -> {
            SoundAttractMod.LOGGER.info("AEROSWARM rotor strike: crash mod {}, rotor broke first {}, crash site {}", breaks, brokeFirst[0], swarm[0].crashSite());
            helper.assertTrue(!breaks || back[0] > -1, "the breaking rotor threw the craft back at " + back[0]);
            helper.assertTrue(brokeFirst[0] == breaks, "the rotor broke first: " + brokeFirst[0]);
            helper.assertTrue(!breaks || swarm[0].hasCrashed(), "the craft never crashed");
            wall.forEach(pos -> level.removeBlock(pos, false));
            finish(helper, craft, mobs);
        });
    }

    static void fastBladesHurtMobs(GameTestHelper helper) {
        ServerSubLevel craft = rotorCraft(helper, 1, 128);
        Runnable stopLift = lift(craft, height(craft), 1.4);
        Zombie[] mob = new Zombie[2];
        later(100, () -> {
            for (int i = 0; i < 2; i++) {
                mob[i] = EntityType.ZOMBIE.create(helper.getLevel());
                mob[i].setNoGravity(true);
                mob[i].setNoAi(true);
                mob[i].setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LEATHER_HELMET));
                helper.getLevel().addFreshEntity(mob[i]);
            }
        });
        int begin = tick;
        everyTick(() -> {
            if (craft.isRemoved() || mob[1] == null) return;
            var rotors = RotorBlades.rotors(helper.getLevel(), SubLevelContainer.getContainer(helper.getLevel()));
            var seat = craft.getPlot().getCenterBlock();
            Vec3 in = craft.logicalPose().transformPosition(Vec3.atBottomCenterOf(seat).add(0, 4, 3));
            if (mob[0].isAlive()) mob[0].setPos(in.x, in.y - 0.5, in.z);
            if (mob[1].isAlive()) mob[1].setPos(in.x, in.y - 4, in.z);
            helper.assertTrue(tick - begin < 300, "the blades never hurt the mob, rotors " + rotors.size()
                    + (rotors.isEmpty() ? "" : " tip " + rotors.get(0).tipSpeed()));
            if (mob[0].getHealth() >= mob[0].getMaxHealth()) return;
            SoundAttractMod.LOGGER.info("AEROSWARM blades tip speed {}, radius {}, health left {}", rotors.get(0).tipSpeed(), rotors.get(0).radius(), mob[0].getHealth());
            helper.assertTrue(mob[1].getHealth() == mob[1].getMaxHealth(), "a mob far below the blades was hurt");
            stopLift.run();
            finish(helper, craft, List.of(mob));
        });
    }

    static void poweredPropellerIsHeardAtTheCraft(GameTestHelper helper) {
        ServerSubLevel craft = craft(helper, 0, 0, HOVER_HEIGHT, set -> {
            set.block(new BlockPos(0, 0, 0), block("create:creative_motor").defaultBlockState()
                    .setValue(BlockStateProperties.FACING, Direction.UP));
            set.block(new BlockPos(0, 1, 0), block("aeronautics:wooden_propeller").defaultBlockState()
                    .setValue(BlockStateProperties.FACING, Direction.UP));
        });
        Runnable stopLift = lift(craft, height(craft), 1.4);
        everyTick(() -> {
            if (craft.isRemoved()) return;
            double thrust = CraftNoiseEmitter.totalThrust(craft);
            Vec3 center = center(craft);
            boolean heard = SoundTracker.getNearbySounds(helper.getLevel(),
                                    helper.getLevel().dimension().location().toString(), BlockPos.containing(center), null).stream().anyMatch(sound ->
                            CraftNoiseEmitter.SOUND_ID.equals(sound.soundId)
                                    && sound.pos.getCenter().distanceTo(center) < 4);
            helper.assertTrue(heard || tick < 200, "no rotor noise near the craft, thrust " + thrust);
            if (!heard) return;
            helper.assertTrue(thrust > 0, "rotor noise without thrust");
            SoundAttractMod.LOGGER.info("AEROSWARM wooden propeller thrust {}", thrust);
            stopLift.run();
            finish(helper, craft, List.of());
        });
    }

    static void hordePilesUpAndBringsTheCraftDown(GameTestHelper helper) {
        ServerSubLevel craft = helicopter(helper, 10);
        Runnable stopLift = lift(craft, height(craft), 1.4);
        List<Zombie> mobs = horde(helper, 45);
        int[] most = new int[2];
        everyTick(() -> {
            if (craft.isRemoved()) return;
            for (CraftSwarm swarm : SwarmManager.swarms()) {
                most[0] = Math.max(most[0], swarm.pile() == null ? 0 : swarm.pile().size());
                most[1] = Math.max(most[1], swarm.clingers());
            }
            if (tick % 100 == 0) SoundAttractMod.LOGGER.info("AEROSWARM horde t={} most in pile {}, most hanging {}, hull {}",
                    tick, most[0], most[1], hull(craft));
            helper.assertTrue(tick < 3000, "the craft is still flying at " + hull(craft) + ", pile " + most[0] + ", hanging " + most[1]);
            if (hull(craft) > 2) return;
            SoundAttractMod.LOGGER.info("AEROSWARM horde brought the craft down after {} ticks, pile {}, hanging {}", tick, most[0], most[1]);
            helper.assertTrue(most[0] >= 20 && most[1] >= 4, "too small an attack: pile " + most[0] + ", hanging " + most[1]);
            stopLift.run();
            SwarmManager.releaseAll();
            List<String> buried = mobs.stream().filter(mob -> mob.isAlive() && mob.getY() < ARENA.getY() - 0.1)
                    .map(mob -> String.format("%s in %s, %s", mob.position().subtract(Vec3.atLowerCornerOf(ARENA)), mob.getInBlockState(), mob.getVehicle())).toList();
            helper.assertTrue(buried.isEmpty(), "mobs were left in the ground: " + buried);
            finish(helper, craft, mobs);
        });
    }

    static void hordeIgnoresACraftItCannotReach(GameTestHelper helper) {
        ServerSubLevel craft = helicopter(helper, 20);
        Runnable stopLift = lift(craft, height(craft), 1.4);
        List<Zombie> mobs = horde(helper, 45);
        later(200, () -> {
            helper.assertTrue(CraftNoiseEmitter.totalThrust(craft) > 0, "the craft is silent, so this proves nothing");
            helper.assertTrue(SwarmManager.swarms().isEmpty(), "a pile was started that can never reach the craft");
            stopLift.run();
            finish(helper, craft, mobs);
        });
    }

    static void pileFallsApartWhenTheCraftLeaves(GameTestHelper helper) {
        ServerSubLevel craft = helicopter(helper, 10);
        double[] target = {height(craft)};
        Runnable stopLift = lift(craft, () -> target[0], 1.4);
        List<Zombie> mobs = horde(helper, 45);
        int[] left = new int[1];
        everyTick(() -> {
            if (craft.isRemoved()) return;
            List<CraftSwarm> swarms = SwarmManager.swarms();
            if (left[0] == 0) {
                helper.assertTrue(tick < 1000, "no pile formed");
                if (!swarms.isEmpty() && swarms.getFirst().pile() != null && swarms.getFirst().pile().size() >= 10) {
                    left[0] = tick;
                    target[0] += 25;
                }
            } else if (swarms.isEmpty()) {
                helper.assertTrue(mobs.stream().noneMatch(Zombie::isPassenger), "a mob is still stuck in the pile");
                helper.assertTrue(mobs.stream().allMatch(mob -> mob.getY() > ARENA.getY() - 2), "a mob fell out of the world");
                stopLift.run();
                finish(helper, craft, mobs);
            } else {
                helper.assertTrue(tick < left[0] + 600, "the pile never gave up");
            }
        });
    }

    static void mobsPushedIntoTheGroundComeOutOnTop(GameTestHelper helper) {
        ServerSubLevel craft = craft(helper, 0, 0, 0.5, set -> BlockPos.betweenClosed(-2, 0, -2, 2, 0, 2)
                .forEach(pos -> set.block(pos, Blocks.OAK_PLANKS.defaultBlockState())));
        CraftSwarm swarm = SwarmManager.swarmFor(craft, below(craft));
        List<Zombie> mobs = cling(helper, swarm, 4);
        later(3, () -> {
            helper.assertTrue(mobs.stream().anyMatch(mob -> mob.isPassenger()
                            && AeronauticsCompat.toWorld(mob.level(), mob.getVehicle().position()).y < ARENA.getY() - 0.5),
                    "no grip is in the ground, so this proves nothing: " + mobs.stream().map(Zombie::position).toList());
            helper.assertTrue(mobs.stream().noneMatch(mob -> isInGround(mob, 0.05)), "a mob hangs in the ground: "
                    + mobs.stream().map(mob -> mob.position() + " in " + mob.level().getBlockState(BlockPos.containing(mob.position())).getBlock()).toList());
            SwarmManager.releaseAll();
            helper.assertTrue(mobs.stream().noneMatch(mob -> isInGround(mob, 0.01)), "a mob was left in the ground");
            finish(helper, craft, mobs);
        });
    }

    /** Excludes craters made by crash mods. */
    private static boolean isInGround(Zombie mob, double tolerance) {
        BlockPos feet = BlockPos.containing(mob.getX(), mob.getY() + tolerance, mob.getZ());
        return mob.getY() < ARENA.getY() - tolerance && !mob.level().getBlockState(feet).getCollisionShape(mob.level(), feet).isEmpty();
    }

    static void handsStayOnAThinTiltingHull(GameTestHelper helper) {
        ServerSubLevel craft = craft(helper, 0, 0, HOVER_HEIGHT, set -> BlockPos.betweenClosed(-2, 0, -2, 2, 0, 2)
                .forEach(pos -> set.block(pos, Blocks.STONE_SLAB.defaultBlockState()
                        .setValue(BlockStateProperties.SLAB_TYPE, net.minecraft.world.level.block.state.properties.SlabType.TOP))));
        Runnable stopLift = lift(craft, height(craft), 1.4);
        CraftSwarm swarm = SwarmManager.swarmFor(craft, below(craft));
        List<Zombie> mobs = cling(helper, swarm, 4);
        double[] worst = new double[2];
        int begin = tick;
        everyTick(() -> {
            if (craft.isRemoved() || tick < begin + 3) return;
            double upright = craft.logicalPose().transformNormal(new Vec3(0, 1, 0)).y;
            if (upright > 0) {
                worst[1] = Math.max(worst[1], Math.toDegrees(Math.acos(Math.min(1, upright))));
                for (Zombie mob : mobs) {
                    if (mob.getVehicle() instanceof CraftGripEntity grip && !swarm.chains().isLinked(grip)) worst[0] = Math.max(worst[0], handGap(craft, mob));
                }
            }
            if (worst[1] < 45 && tick < begin + 400 && height(craft) > ARENA.getY() + 4) return;
            SoundAttractMod.LOGGER.info("AEROSWARM hands: at most {} blocks from the hull, tilted up to {} degrees", worst[0], worst[1]);
            helper.assertTrue(worst[1] > 20, "the craft tilted only " + worst[1] + " degrees");
            helper.assertTrue(worst[0] < 0.6, "a mob's hands were " + worst[0] + " blocks from the hull");
            stopLift.run();
            finish(helper, craft, mobs);
        });
    }

    private static double handGap(ServerSubLevel craft, Zombie mob) {
        return hullGap(craft, craft.logicalPose().transformPositionInverse(mob.position().add(0, ((CraftGripEntity) mob.getVehicle()).drop(), 0)));
    }

    static double hullGap(ServerSubLevel craft, Vec3 hands) {
        double gap = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(hands).offset(-3, -3, -3), BlockPos.containing(hands).offset(3, 3, 3))) {
            for (var box : craft.getLevel().getBlockState(pos).getCollisionShape(craft.getLevel(), pos).toAabbs()) {
                gap = Math.min(gap, Math.sqrt(box.move(pos).distanceToSqr(hands)));
            }
        }
        return gap;
    }

    static void mobsClimbOverWhenTheirHoldBreaks(GameTestHelper helper) {
        ServerSubLevel craft = craft(helper, 0, 0, HOVER_HEIGHT, set -> BlockPos.betweenClosed(-3, 0, -3, 3, 0, 3)
                .forEach(pos -> set.block(pos, Blocks.OAK_PLANKS.defaultBlockState())));
        Runnable stopLift = lift(craft, height(craft), 1.4);
        CraftSwarm swarm = SwarmManager.swarmFor(craft, below(craft));
        List<Zombie> mobs = cling(helper, swarm, 4);
        java.util.Map<Integer, Vec3> places = new java.util.HashMap<>();
        java.util.Map<Integer, Vec3> before = new java.util.HashMap<>();
        double[] widest = {0};
        int begin = tick;
        everyTick(() -> {
            if (craft.isRemoved()) return;
            for (Zombie mob : mobs) {
                if (!(mob.getVehicle() instanceof CraftGripEntity grip)) continue;
                Vec3 last = places.put(grip.getId(), grip.position());
                if (last != null) widest[0] = Math.max(widest[0], last.distanceTo(grip.position()));
            }
            if (tick == begin + 10) {
                before.putAll(places);
                BlockPos.betweenClosed(-3, 0, -3, 3, 0, 3).forEach(pos -> {
                    if (Math.floorMod(pos.getX() + pos.getZ(), 2) == 0) craft.getPlot().getEmbeddedLevelAccessor().setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                });
            }
            if (tick != begin + 60) return;
            long moved = places.entrySet().stream().filter(place -> before.containsKey(place.getKey()) && before.get(place.getKey()).distanceTo(place.getValue()) > 0.5).count();
            SoundAttractMod.LOGGER.info("AEROSWARM regrip: {} of {} moved, {} still hold on, widest step {}", moved, mobs.size(), swarm.clingers(), widest[0]);
            helper.assertTrue(moved > 0, "nobody had to look for a new hold, so this proves nothing");
            helper.assertTrue(widest[0] < 0.4, "a mob jumped " + widest[0] + " blocks along the hull");
            stopLift.run();
            finish(helper, craft, mobs);
        });
    }

    static void mobsPressedIntoAWallAreNotLiftedOverIt(GameTestHelper helper) {
        ServerSubLevel craft = platform(helper);
        Runnable stopLift = lift(craft, height(craft), 1.4);
        CraftSwarm swarm = SwarmManager.swarmFor(craft, below(craft));
        List<Zombie> mobs = cling(helper, swarm, 3);
        List<BlockPos> wall = new ArrayList<>();
        java.util.Map<Zombie, Vec3> places = new java.util.HashMap<>();
        double[] highest = {0};
        int begin = tick;
        everyTick(() -> {
            if (craft.isRemoved()) return;
            if (tick == begin + 5) {
                for (Zombie mob : mobs) {
                    places.put(mob, mob.position());
                    for (int up = 0; up < 5; up++) wall.add(mob.blockPosition().above(up));
                }
                wall.forEach(pos -> helper.getLevel().setBlock(pos, Blocks.STONE.defaultBlockState(), 2));
            }
            if (tick > begin + 5) for (Zombie mob : mobs) highest[0] = Math.max(highest[0], mob.getY() - places.get(mob).y);
            if (tick != begin + 25) return;
            SoundAttractMod.LOGGER.info("AEROSWARM wall: {} still hold on, highest lift {}", swarm.clingers(), highest[0]);
            wall.forEach(pos -> helper.getLevel().setBlock(pos, Blocks.AIR.defaultBlockState(), 2));
            helper.assertTrue(swarm.clingers() == 0, swarm.clingers() + " mobs hold on inside a wall");
            helper.assertTrue(highest[0] < 2, "a mob was lifted " + highest[0] + " blocks up the wall");
            stopLift.run();
            finish(helper, craft, mobs);
        });
    }

    static void hardHitsShakeClingersOff(GameTestHelper helper) {
        ServerSubLevel craft = platform(helper);
        Runnable stopLift = lift(craft, height(craft), 1.4);
        CraftSwarm swarm = SwarmManager.swarmFor(craft, below(craft));
        List<Zombie> mobs = cling(helper, swarm, 3);
        later(5, () -> {
            var source = helper.getLevel().damageSources().generic();
            mobs.get(0).hurt(source, 1);
            mobs.get(1).hurt(source, 8);
            helper.assertTrue(mobs.get(0).isPassenger(), "a scratch should not shake a mob off");
            helper.assertTrue(mobs.get(1).isAlive() && !mobs.get(1).isPassenger(), "a hard hit should shake a mob off");
            later(2, () -> {
                helper.assertTrue(swarm.clingers() == 2, "expected 2 clingers, got " + swarm.clingers());
                stopLift.run();
                finish(helper, craft, mobs);
            });
        });
    }

    static void aCraftThatCatchesItselfKeepsItsClingers(GameTestHelper helper) {
        ServerSubLevel craft = platform(helper);
        double start = height(craft);
        double[] target = {start};
        double[] fastest = new double[1];
        Runnable stopLift = lift(craft, () -> target[0], 3);
        Runnable stopLevelling = level(craft);
        CraftSwarm swarm = SwarmManager.swarmFor(craft, below(craft));
        List<Zombie> mobs = cling(helper, swarm, 1);
        later(10, () -> target[0] = start - 7);
        everyTick(() -> fastest[0] = Math.min(fastest[0], craft.latestLinearVelocity.y));
        later(60, () -> {
            helper.assertTrue(fastest[0] < -4 && craft.latestLinearVelocity.y > -1,
                    "the craft should have dropped and stopped: " + fastest[0] + " " + craft.latestLinearVelocity.y);
            helper.assertTrue(!swarm.hasCrashed() && swarm.clingers() == 1, "the mob let go, crashed " + swarm.hasCrashed());
            stopLift.run();
            stopLevelling.run();
            finish(helper, craft, mobs);
        });
    }

    static void hardSpinShakesClingersOff(GameTestHelper helper) {
        ServerSubLevel craft = platform(helper);
        Runnable stopLift = lift(craft, height(craft), 1.4);
        Runnable stopLevelling = level(craft);
        CraftSwarm swarm = SwarmManager.swarmFor(craft, below(craft));
        List<Zombie> mobs = cling(helper, swarm, 6);
        everyTick(() -> {
            if (craft.isRemoved()) return;
            RigidBodyHandle handle = RigidBodyHandle.of(craft);
            double missing = 7 - handle.getAngularVelocity(new Vector3d()).y;
            handle.applyAngularImpulse(craft.getMassTracker().getInertiaTensor().transform(new Vector3d(0, missing, 0)));
            helper.assertTrue(tick < 400, swarm.clingers() + " mobs still hold on to a craft spinning at 7 rad/s");
            if (swarm.clingers() > 0) return;
            helper.assertTrue(mobs.stream().noneMatch(Zombie::isPassenger), "a flung mob still rides its grip");
            stopLift.run();
            stopLevelling.run();
            finish(helper, craft, mobs);
        });
    }

    static void holdingPower(GameTestHelper helper) {
        helper.getLevel().setDayTime(18000);
        int limit = 500;
        int at = 1;
        for (boolean levelled : new boolean[]{true, false}) {
            for (int half : new int[]{2, 5}) {
                for (int clingers : new int[]{4, 8, 16}) {
                    StringBuilder results = new StringBuilder();
                    for (double lift : new double[]{1.1, 1.2, 1.4, 1.6, 1.8, 2.5}) {
                        later(at, () -> {
                            ServerSubLevel craft = craft(helper, 0, 0, 60, planks(half));
                            double start = height(craft);
                            Runnable stopLift = lift(craft, start, lift);
                            Runnable stopLevelling = levelled ? level(craft) : () -> {};
                            List<Zombie> mobs = cling(helper, SwarmManager.swarmFor(craft, below(craft)), clingers);
                            int begin = tick;
                            boolean[] done = new boolean[1];
                            everyTick(() -> {
                                if (done[0]) return;
                                double lost = start - height(craft);
                                if (lost < 30 && tick < begin + limit - 5) return;
                                done[0] = true;
                                results.append(String.format("  %.1fx: %s %.1f", lift, lost >= 30 ? "DOWN in s" : "lost",
                                        lost >= 30 ? (tick - begin) / 20.0 : lost));
                                if (lift == 2.5) {
                                    SoundAttractMod.LOGGER.info("AEROSWARM power {} mass {} clingers {}:{}",
                                            levelled ? "levelled" : "free", craft.getMassTracker().getMass(), clingers, results);
                                }
                                stopLift.run();
                                stopLevelling.run();
                                SwarmManager.releaseAll();
                                mobs.forEach(Zombie::discard);
                                remove(craft);
                            });
                        });
                        at += limit;
                    }
                }
            }
        }
        later(at, helper::succeed);
    }

    static Runnable level(ServerSubLevel craft) {
        Consumer<ForgeSablePrePhysicsTickEvent> gyro = event -> {
            if (craft.isRemoved() || event.getPhysicsSystem().getLevel() != craft.getLevel()) return;
            RigidBodyHandle handle = event.getPhysicsSystem().getPhysicsHandle(craft);
            var orientation = craft.logicalPose().orientation();
            Vector3d turn = orientation.transform(new Vector3d(0, 1, 0)).cross(new Vector3d(0, 1, 0)).mul(12);
            Vector3d spin = handle.getAngularVelocity(new Vector3d());
            turn.sub(spin.x * 5, 0, spin.z * 5).mul(event.getTimeStep());
            orientation.transformInverse(turn);
            handle.applyAngularImpulse(craft.getMassTracker().getInertiaTensor().transform(turn));
        };
        NeoForge.EVENT_BUS.addListener(ForgeSablePrePhysicsTickEvent.class, gyro);
        return () -> NeoForge.EVENT_BUS.unregister(gyro);
    }

    static void reach(GameTestHelper helper) {
        int configured = IntegrationConfig.SWARM_MAX_PILE.get();
        double mass = IntegrationConfig.SWARM_CLINGER_MASS.get();
        int limit = 1600;
        int at = 1;
        for (int[] trial : new int[][]{{40, 6}, {40, 10}, {40, 12}, {40, 13}, {40, 14}, {75, 15}, {75, 17}, {124, 18}, {124, 19}, {124, 21}}) {
            later(at, () -> {
                helper.getLevel().setDayTime(18000);
                IntegrationConfig.SWARM_MAX_PILE.set(trial[0]);
                IntegrationConfig.SWARM_CLINGER_MASS.set(0.0);
                ServerSubLevel craft = helicopter(helper, trial[1]);
                Runnable stopLift = lift(craft, height(craft), 1.4);
                List<Zombie> mobs = horde(helper, trial[0] + 5);
                int begin = tick;
                int[] first = {-1};
                boolean[] done = new boolean[1];
                everyTick(() -> {
                    if (done[0]) return;
                    int hanging = SwarmManager.swarms().stream().mapToInt(CraftSwarm::clingers).sum();
                    if (hanging > 0 && first[0] < 0) first[0] = tick - begin;
                    if (hanging < 4 && tick < begin + limit - 5) return;
                    done[0] = true;
                    SoundAttractMod.LOGGER.info("AEROSWARM reach pile {} hull {}: first grab {} ticks, {} hanging after {} ticks",
                            trial[0], Math.round(hull(craft) * 10) / 10.0, first[0], hanging, tick - begin);
                    stopLift.run();
                    SwarmManager.releaseAll();
                    mobs.forEach(Zombie::discard);
                    remove(craft);
                });
            });
            at += limit;
        }
        later(at, () -> {
            IntegrationConfig.SWARM_MAX_PILE.set(configured);
            IntegrationConfig.SWARM_CLINGER_MASS.set(mass);
            helper.succeed();
        });
    }

    static void benchmark(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        int[] scales = {2, 2, 4, 8, 16, 32};
        int piled = 40, hanging = 16, build = 700, settle = 60, measure = 200;
        double mass = IntegrationConfig.SWARM_CLINGER_MASS.get();
        int maxCraft = IntegrationConfig.SWARM_MAX_CRAFT.get();
        IntegrationConfig.SWARM_CLINGER_MASS.set(0.0);
        IntegrationConfig.SWARM_MAX_CRAFT.set(32);
        BlockPos.betweenClosed(-6, 0, -6, 6, 0, 6).forEach(at -> level.setChunkForced(at.getX(), at.getZ(), true));
        long[] started = new long[1];
        List<Double> samples = new ArrayList<>();
        Consumer<ServerTickEvent.Pre> before = event -> started[0] = System.nanoTime();
        Consumer<ServerTickEvent.Post> after = event -> samples.add((System.nanoTime() - started[0]) / 1_000_000.0);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, ServerTickEvent.Pre.class, before);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ServerTickEvent.Post.class, after);
        int at = 100;
        for (int round = 0; round < scales.length; round++) {
            int count = scales[round];
            boolean warmUp = round == 0;
            List<ServerSubLevel> fleet = new ArrayList<>();
            List<Runnable> lifts = new ArrayList<>();
            List<Zombie> mobs = new ArrayList<>();
            String[] phases = {"craft only", "attack", "idle zombies"};
            later(at, () -> {
                level.setDayTime(18000);
                for (int i = 0; i < count; i++) {
                    ServerSubLevel craft = craft(helper, (i % 6 - 3) * 15, (i / 6 - 3) * 15, 10, planks(2));
                    fleet.add(craft);
                    lifts.add(lift(craft, height(craft), 1.4));
                }
            });
            for (int phase = 0; phase < 3; phase++) {
                int kind = phase;
                later(at + 1, () -> {
                    level.setDayTime(18000);
                    for (ServerSubLevel craft : fleet) {
                        if (kind == 0) break;
                        Vec3 base = new Vec3(center(craft).x, ARENA.getY(), center(craft).z);
                        List<Zombie> group = new ArrayList<>();
                        for (int i = 0; i < piled + hanging; i++) {
                            Zombie mob = zombie(helper, craft);
                            mob.setBaby(false);
                            mob.moveTo(base.x + i % 8 * 1.2 - 4, base.y, base.z + i / 8 * 1.2 - 4);
                            group.add(mob);
                        }
                        mobs.addAll(group);
                        if (kind == 1) {
                            CraftSwarm swarm = SwarmManager.swarmFor(craft, base);
                            group.subList(0, hanging).forEach(swarm::attach);
                            swarm.startPile(new SwarmPile(level, base, 9, new ArrayList<>(group.subList(hanging, group.size()))), 0);
                        }
                    }
                });
                int ready = at + 1 + (kind == 1 ? build : settle);
                later(ready, samples::clear);
                later(ready + measure, () -> {
                    List<Double> sorted = samples.stream().sorted().toList();
                    int inPile = SwarmManager.swarms().stream().mapToInt(s -> s.pile() == null ? 0 : s.pile().size()).sum();
                    int onHull = SwarmManager.swarms().stream().mapToInt(CraftSwarm::clingers).sum();
                    SoundAttractMod.LOGGER.info("AEROSWARM bench{} {} craft, {}: median {} ms, p95 {} ms; {} mobs, {} piled, {} hanging, swarm code {} ms",
                            warmUp ? " (warm-up)" : "", count, phases[kind], round2(sorted.get(sorted.size() / 2)),
                            round2(sorted.get(sorted.size() * 95 / 100)), mobs.stream().filter(Zombie::isAlive).count(),
                            inPile, onHull, round2(SwarmManager.averageMicros() / 1000));
                    SwarmManager.releaseAll();
                    mobs.forEach(Zombie::discard);
                    mobs.clear();
                });
                at = ready + measure + 5;
            }
            later(at, () -> {
                lifts.forEach(Runnable::run);
                fleet.forEach(AeroSwarmScenarios::remove);
            });
            at += 20;
        }
        later(at, () -> {
            NeoForge.EVENT_BUS.unregister(before);
            NeoForge.EVENT_BUS.unregister(after);
            IntegrationConfig.SWARM_CLINGER_MASS.set(mass);
            IntegrationConfig.SWARM_MAX_CRAFT.set(maxCraft);
            helper.succeed();
        });
    }

    private static double round2(double value) {
        return Math.round(value * 100) / 100.0;
    }

    interface Setter {
        void block(BlockPos pos, net.minecraft.world.level.block.state.BlockState state);
    }

    static ServerSubLevel platform(GameTestHelper helper) {
        return craft(helper, 0, 0, HOVER_HEIGHT, planks(2));
    }

    static Consumer<Setter> planks(int half) {
        return set -> {
            for (BlockPos pos : BlockPos.betweenClosed(-half, 0, -half, half, 1, half)) {
                set.block(pos, Blocks.OAK_PLANKS.defaultBlockState());
            }
        };
    }

    static ServerSubLevel helicopter(GameTestHelper helper, double height) {
        return craft(helper, 0, 0, height, set -> {
            planks(2).accept(set);
            set.block(new BlockPos(0, 2, 0), block("create:creative_motor").defaultBlockState()
                    .setValue(BlockStateProperties.FACING, Direction.UP));
            set.block(new BlockPos(0, 3, 0), block("aeronautics:wooden_propeller").defaultBlockState()
                    .setValue(BlockStateProperties.FACING, Direction.UP));
        });
    }

    static List<Zombie> horde(GameTestHelper helper, int count) {
        helper.getLevel().setDayTime(18000);
        List<Zombie> mobs = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Zombie mob = EntityType.ZOMBIE.create(helper.getLevel());
            double angle = i * 2.4;
            double distance = 6 + 12.0 * i / count;
            mob.moveTo(ARENA.getX() + 0.5 + Math.cos(angle) * distance, ARENA.getY(), ARENA.getZ() + 0.5 + Math.sin(angle) * distance, 0, 0);
            mob.setBaby(false);
            mob.setPersistenceRequired();
            helper.getLevel().addFreshEntity(mob);
            dropOtherModsGoals(mob);
            mobs.add(mob);
        }
        return mobs;
    }

    static void dropOtherModsGoals(Zombie mob) {
        mob.goalSelector.removeAllGoals(goal -> goal.getClass().getName().startsWith("insane96mcp."));
        mob.targetSelector.removeAllGoals(goal -> goal.getClass().getName().startsWith("insane96mcp."));
    }

    static double hull(ServerSubLevel craft) {
        return craft.boundingBox().minY() - ARENA.getY();
    }

    static ServerSubLevel craft(GameTestHelper helper, double x, double z, double height, Consumer<Setter> build) {
        ServerLevel level = helper.getLevel();
        ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        Vec3 at = Vec3.atBottomCenterOf(ARENA).add(x, height, z);
        Pose3d pose = new Pose3d();
        pose.position().set(at.x, at.y, at.z);
        ServerSubLevel craft = (ServerSubLevel) container.allocateNewSubLevel(pose);
        craft.getPlot().newEmptyChunk(craft.getPlot().getCenterChunk());
        var blocks = craft.getPlot().getEmbeddedLevelAccessor();
        build.accept((pos, state) -> blocks.setBlock(pos, state, 3));
        craft.updateLastPose();
        return craft;
    }

    static Runnable lift(ServerSubLevel craft, double target, double maxShare) {
        return lift(craft, () -> target, maxShare);
    }

    static Runnable lift(ServerSubLevel craft, DoubleSupplier target, double maxShare) {
        Consumer<ForgeSablePrePhysicsTickEvent> pilot = event -> {
            if (craft.isRemoved() || event.getPhysicsSystem().getLevel() != craft.getLevel()) return;
            RigidBodyHandle handle = event.getPhysicsSystem().getPhysicsHandle(craft);
            double climb = handle.getLinearVelocity(new Vector3d()).y;
            double wanted = GRAVITY + (target.getAsDouble() - height(craft)) * 4 - climb * 4;
            double push = Math.clamp(wanted, 0, GRAVITY * maxShare) * craft.getMassTracker().getMass();
            handle.applyLinearImpulse(new Vector3d(0, push * event.getTimeStep(), 0));
        };
        NeoForge.EVENT_BUS.addListener(ForgeSablePrePhysicsTickEvent.class, pilot);
        return () -> NeoForge.EVENT_BUS.unregister(pilot);
    }

    static List<Zombie> cling(GameTestHelper helper, CraftSwarm swarm, int count) {
        List<Zombie> mobs = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Zombie mob = zombie(helper, swarm.craft());
            helper.assertTrue(swarm.attach(mob), "mob " + (i + 1) + " found nothing to hold");
            mobs.add(mob);
        }
        return mobs;
    }

    static Zombie zombie(GameTestHelper helper, ServerSubLevel craft) {
        Zombie mob = EntityType.ZOMBIE.create(helper.getLevel());
        Vec3 at = below(craft);
        mob.moveTo(at.x, at.y, at.z, 0, 0);
        mob.setPersistenceRequired();
        helper.getLevel().addFreshEntity(mob);
        return mob;
    }

    static Block block(String id) {
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).orElseThrow();
    }

    static double height(ServerSubLevel craft) {
        return craft.logicalPose().position().y();
    }

    static Vec3 center(ServerSubLevel craft) {
        Vector3d center = craft.boundingBox().center(new Vector3d());
        return new Vec3(center.x, center.y, center.z);
    }

    static Vec3 below(ServerSubLevel craft) {
        return center(craft).add(3, -4, 0);
    }

    static void finish(GameTestHelper helper, ServerSubLevel craft, List<Zombie> mobs) {
        SwarmManager.releaseAll();
        mobs.forEach(Zombie::discard);
        remove(craft);
        helper.succeed();
    }

    static void remove(ServerSubLevel craft) {
        if (craft.isRemoved()) return;
        SubLevelContainer container = SubLevelContainer.getContainer(craft.getLevel());
        var plot = craft.getPlot().plotPos;
        container.removeSubLevel(plot.x - container.getOrigin().x, plot.z - container.getOrigin().y,
                SubLevelRemovalReason.REMOVED);
    }
}
