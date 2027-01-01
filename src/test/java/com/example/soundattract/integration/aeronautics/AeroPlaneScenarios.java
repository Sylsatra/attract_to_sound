package com.example.soundattract.integration.aeronautics;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.config.separate.IntegrationConfig;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.neoforge.event.ForgeSablePrePhysicsTickEvent;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3d;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static com.example.soundattract.integration.aeronautics.AeroSwarmScenarios.*;

final class AeroPlaneScenarios {
    static final int GROUND = ARENA.getY();

    private AeroPlaneScenarios() {}

    static void lowPassIsIntercepted(GameTestHelper helper) {
        ready(helper, () -> pass(helper, "simpleplane", 5, 5, true));
    }

    static void secondPlaneIsIntercepted(GameTestHelper helper) {
        ready(helper, () -> pass(helper, "wooden_plane_mk3", 6, 7, true));
    }

    static void fastPassEscapes(GameTestHelper helper) {
        ready(helper, () -> pass(helper, "simpleplane", 5, 16, false));
    }

    static void highPassEscapes(GameTestHelper helper) {
        ready(helper, () -> pass(helper, "simpleplane", 24, 6, false));
    }

    static void withoutPredictionTheSamePassEscapes(GameTestHelper helper) {
        ready(helper, () -> {
            IntegrationConfig.SWARM_PREDICT_PATH.set(false);
            pass(helper, "simpleplane", 5, 5, false);
        });
    }

    private static void pass(GameTestHelper helper, String name, double height, double speed, boolean caught) {
        ServerSubLevel craft = plane(helper, name, -60, height);
        List<Zombie> mobs = horde(helper, 45);
        Runnable stop = fly(craft, () -> new Vec3(speed, 0, 0), height);
        int[] most = new int[2];
        SwarmPile[] planned = new SwarmPile[1];
        everyTick(() -> {
            helper.assertTrue(!craft.isRemoved(), "the plane is gone at tick " + tick);
            for (CraftSwarm swarm : SwarmManager.swarms()) {
                if (swarm.pile() != null && planned[0] != swarm.pile()) {
                    planned[0] = swarm.pile();
                    SoundAttractMod.LOGGER.info("AEROSWARM {} pile planned at x {} while the plane is at x {}", name, swarm.pile().base().x, center(craft).x);
                }
                most[0] = Math.max(most[0], swarm.pile() == null ? 0 : swarm.pile().size());
                most[1] = Math.max(most[1], swarm.clingers());
            }
            if (tick % 100 == 0) SoundAttractMod.LOGGER.info("AEROSWARM {} t={} at x {}, hull {}, swarms {}", name, tick, center(craft).x, hull(craft),
                    SwarmManager.swarms().stream().map(swarm -> swarm.pile() == null ? "no pile" : swarm.pile().size() + " piled, " + swarm.pile().idleTicks() + " idle, " + swarm.clingers() + " hanging").toList());
            boolean gone = center(craft).x > ARENA.getX() + 60;
            if (!gone && most[1] == 0 && tick < 1500) return;
            if (!gone && tick < 1500 && caught && most[1] < 3) return;
            SoundAttractMod.LOGGER.info("AEROSWARM {} at {} blocks, {} b/s: {} piled, {} hanging, ends at x {} after {} ticks",
                    name, height, speed, most[0], most[1], center(craft).x, tick);
            helper.assertTrue(gone || caught, "the plane never got past the mobs, it is at " + center(craft));
            helper.assertTrue(!caught || most[0] >= 12, "only " + most[0] + " of 45 mobs found a place in the pile");
            helper.assertTrue(caught == most[1] > 0, (caught ? "nobody caught the plane, pile " : "the plane should have escaped, pile ") + most[0]);
            stop.run();
            done(helper, craft, mobs);
        });
    }

    static void nobodyFloatsWithoutAPileBelow(GameTestHelper helper) {
        ready(helper, () -> {
            ServerSubLevel craft = plane(helper, "simpleplane", -60, 6);
            List<Zombie> mobs = horde(helper, 70);
            Runnable stop = fly(craft, () -> new Vec3(5, 0, 0), 6);
            java.util.Map<Zombie, Integer> floating = new java.util.HashMap<>();
            int[] state = new int[3];
            everyTick(() -> {
                if (state[0] == 0) {
                    List<Zombie> high = mobs.stream().filter(mob -> isInPile(mob) && mob.getY() > GROUND + 2.5).toList();
                    helper.assertTrue(tick < 600, "nobody got up high in the pile");
                    if (high.size() < 2) return;
                    mobs.stream().filter(mob -> !high.contains(mob)).forEach(Zombie::discard);
                    state[0] = tick;
                    state[1] = high.size();
                    return;
                }
                for (Zombie mob : mobs) {
                    boolean held = !mob.isRemoved() && isInPile(mob) && mob.getY() > GROUND + 1.5;
                    if (!held || mobs.stream().anyMatch(other -> !other.isRemoved() && isBelow(other, mob))) floating.remove(mob);
                    else state[2] = Math.max(state[2], floating.merge(mob, 1, Integer::sum));
                }
                if (tick < state[0] + 60) return;
                SoundAttractMod.LOGGER.info("AEROSWARM float: {} left up high, longest time in the air {} ticks", state[1], state[2]);
                helper.assertTrue(state[2] <= 20, "a mob of the pile hung in the air for " + state[2] + " ticks");
                stop.run();
                done(helper, craft, mobs);
            });
        });
    }

    private static boolean isInPile(Zombie mob) {
        return mob.getVehicle() instanceof CraftGripEntity grip && grip.isInPile();
    }

    private static boolean isBelow(Zombie other, Zombie mob) {
        double below = mob.getY() - other.getY();
        return below > 0.3 && below < 2.2 && other.position().subtract(mob.position()).horizontalDistance() < 1.8;
    }

    static void aTakeOffIsPredicted(GameTestHelper helper) {
        ready(helper, () -> {
            ServerSubLevel craft = plane(helper, "simpleplane", -60, 0.6);
            List<Zombie> mobs = horde(helper, 45);
            Runnable stop = fly(craft, () -> new Vec3(5, 0, 0), () -> Math.clamp(0.6 + (center(craft).x - ARENA.getX() + 60) * 0.08, 0.6, 5));
            everyTick(() -> {
                boolean planned = SwarmManager.swarms().stream().anyMatch(swarm -> swarm.pile() != null);
                if (!planned) {
                    helper.assertTrue(hull(craft) < 1.6, "no pile was planned while the plane took off");
                    return;
                }
                SoundAttractMod.LOGGER.info("AEROSWARM take-off: pile planned with the hull at {}, plane at {}", hull(craft), center(craft));
                stop.run();
                done(helper, craft, mobs);
            });
        });
    }

    static void aSharpTurnFreesTheMobs(GameTestHelper helper) {
        ready(helper, () -> {
            ServerSubLevel craft = plane(helper, "simpleplane", -60, 5);
            List<Zombie> mobs = horde(helper, 45);
            boolean[] turned = new boolean[1];
            int[] ticks = new int[1];
            Runnable stop = fly(craft, () -> turned[0] ? new Vec3(0, 0, -8) : new Vec3(6, 0, 0), 5);
            everyTick(() -> {
                boolean pile = SwarmManager.swarms().stream().anyMatch(swarm -> swarm.pile() != null && swarm.pile().size() > 0);
                if (!turned[0]) {
                    helper.assertTrue(tick < 1500, "no pile was started ahead of the plane");
                    turned[0] = pile && center(craft).x < ARENA.getX() - 12;
                    return;
                }
                ticks[0]++;
                if (pile) {
                    helper.assertTrue(ticks[0] < 400, "mobs are still piled up 20 seconds after the turn");
                    return;
                }
                if (ticks[0] < 60) return;
                SoundAttractMod.LOGGER.info("AEROSWARM turn: mobs free {} ticks later, plane at {}", ticks[0], center(craft));
                stop.run();
                done(helper, craft, mobs);
            });
        });
    }

    static void landingAtAKnownSpotIsMetThere(GameTestHelper helper) {
        ready(helper, () -> {
            ServerLevel level = helper.getLevel();
            Vec3 spot = new Vec3(ARENA.getX() + 4, GROUND, ARENA.getZ() + 0.5);
            for (int i = 0; i < 3; i++) LandingSpots.of(level).visit(spot, level.getGameTime());
            ServerSubLevel craft = plane(helper, "simpleplane", -50, 16);
            List<Zombie> mobs = horde(helper, 45);
            Runnable stop = fly(craft, () -> new Vec3(Math.clamp((spot.x - center(craft).x) / 3, -5, 5), 0, 0),
                    () -> Math.clamp((spot.x - center(craft).x) / 4 + 1, 1, 16));
            boolean[] atSpot = new boolean[1];
            int[] most = new int[1];
            everyTick(() -> {
                for (CraftSwarm swarm : SwarmManager.swarms()) {
                    atSpot[0] |= swarm.pile() != null && swarm.pile().base().subtract(spot).horizontalDistance() < 1 && spot.x - center(craft).x > 8;
                    most[0] = Math.max(most[0], swarm.clingers());
                }
                if (tick < 900 && most[0] < 3) return;
                SoundAttractMod.LOGGER.info("AEROSWARM approach: pile at the spot {}, {} hanging, plane at x {} hull {} after {} ticks",
                        atSpot[0], most[0], center(craft).x, hull(craft), tick);
                helper.assertTrue(atSpot[0], "no pile was built at the landing spot before the plane came");
                helper.assertTrue(most[0] > 0, "nobody caught the landing plane");
                stop.run();
                done(helper, craft, mobs);
            });
        });
    }

    static void slowTakeoffIsCaught(GameTestHelper helper) {
        ready(helper, () -> {
            ServerSubLevel craft = plane(helper, "simpleplane", 0, 1);
            List<Zombie> mobs = horde(helper, 45);
            Runnable stop = fly(craft, () -> new Vec3(tick < 100 ? 0 : 2, 0, 0), () -> tick < 100 ? 1 : Math.min(30, 1 + (tick - 100) / 40.0));
            int[] most = new int[1];
            everyTick(() -> {
                for (CraftSwarm swarm : SwarmManager.swarms()) most[0] = Math.max(most[0], swarm.clingers());
                if (tick < 900 && most[0] < 3) return;
                SoundAttractMod.LOGGER.info("AEROSWARM takeoff: {} hanging, plane at x {} hull {} after {} ticks", most[0], center(craft).x, hull(craft), tick);
                helper.assertTrue(most[0] > 0, "nobody caught the plane while it climbed");
                stop.run();
                done(helper, craft, mobs);
            });
        });
    }

    static void mobsWaitWhereCraftKeepLanding(GameTestHelper helper) {
        ready(helper, () -> {
            ServerSubLevel craft = plane(helper, "simpleplane", 0, 1);
            double[] height = {1};
            Runnable stop = fly(craft, () -> Vec3.ZERO, () -> height[0]);
            for (int i = 0; i < 3; i++) {
                for (int step = 0; step < 100; step++) {
                    later(100 + i * 300 + step, () -> height[0] += 0.2);
                    later(230 + i * 300 + step, () -> height[0] -= 0.2);
                }
            }
            List<Zombie> mobs = new ArrayList<>();
            everyTick(() -> {
                if (tick % 60 == 0 && tick < 1100) SoundAttractMod.LOGGER.info("AEROSWARM landing t={} at {} hull {} speed {} thrust {} spots {}", tick, center(craft), hull(craft), craft.latestLinearVelocity.length(),
                        CraftNoiseEmitter.totalThrust(craft), LandingSpots.of(helper.getLevel()).known(1, helper.getLevel().getGameTime()).stream().map(spot -> spot.at + " x" + spot.visits).toList());
            });
            later(1100, () -> {
                var spots = LandingSpots.of(helper.getLevel()).known(1, helper.getLevel().getGameTime());
                helper.assertTrue(spots.size() == 1 && spots.getFirst().visits >= 3, "spots " + spots.size()
                        + ", visits " + (spots.isEmpty() ? 0 : spots.getFirst().visits) + ", hull " + hull(craft));
                stop.run();
                remove(craft);
                helper.getLevel().setDayTime(18000);
                for (int i = 0; i < 12; i++) {
                    Zombie mob = EntityType.ZOMBIE.create(helper.getLevel());
                    mob.moveTo(ARENA.getX() + 30 + i % 4, GROUND, ARENA.getZ() + i, 0, 0);
                    mob.setBaby(false);
                    mob.setPersistenceRequired();
                    helper.getLevel().addFreshEntity(mob);
                    mobs.add(mob);
                }
            });
            later(2000, () -> {
                long waiting = mobs.stream().filter(mob -> mob.position().subtract(Vec3.atCenterOf(ARENA)).horizontalDistance() < 20).count();
                SoundAttractMod.LOGGER.info("AEROSWARM {} of {} mobs wait at the landing spot", waiting, mobs.size());
                helper.assertTrue(waiting >= 8, "only " + waiting + " mobs wait at the landing spot");
                done(helper, craft, mobs);
            });
        });
    }

    static void ready(GameTestHelper helper, Runnable test) {
        BlockPos.betweenClosed(-6, 0, -3, 6, 0, 3).forEach(at -> helper.getLevel().setChunkForced(at.getX(), at.getZ(), true));
        IntegrationConfig.SWARM_PREDICT_PATH.set(true);
        IntegrationConfig.SWARM_BREAK_CRAFT.set(false);
        IntegrationConfig.SWARM_CLINGER_MASS.set(3.0);
        helper.getLevel().getGameRules().getRule(GameRules.RULE_MOBGRIEFING).set(true, helper.getLevel().getServer());
        LandingSpots.of(helper.getLevel()).forgetAll();
        com.example.soundattract.config.SoundAttractConfig.COMMON.enableStealthMechanics.set(true);
        clear(helper);
        whenReady(helper, 5, 2, () -> later(140, () -> {
            clear(helper);
            SoundAttractMod.LOGGER.info("AEROSWARM far chunk ticking: {}", helper.getLevel().isPositionEntityTicking(new BlockPos(70, GROUND, 8)));
            LandingSpots.of(helper.getLevel()).forgetAll();
            tick = 0;
            TASKS.clear();
            test.run();
        }));
    }

    static void clear(GameTestHelper helper) {
        SwarmManager.releaseAll();
        for (var left : List.copyOf(SubLevelContainer.getContainer(helper.getLevel()).getAllSubLevels())) remove((ServerSubLevel) left);
        List<net.minecraft.world.entity.Entity> leftovers = new ArrayList<>();
        helper.getLevel().getAllEntities().forEach(entity -> {
            if (entity instanceof Mob || entity instanceof net.minecraft.world.entity.item.ItemEntity) leftovers.add(entity);
        });
        leftovers.forEach(net.minecraft.world.entity.Entity::discard);
    }

    static void done(GameTestHelper helper, ServerSubLevel craft, List<Zombie> mobs) {
        IntegrationConfig.SWARM_PREDICT_PATH.set(true);
        IntegrationConfig.SWARM_BREAK_CRAFT.set(false);
        IntegrationConfig.SWARM_CLINGER_MASS.set(3.0);
        helper.getLevel().getGameRules().getRule(GameRules.RULE_MOBGRIEFING).set(true, helper.getLevel().getServer());
        finish(helper, craft, mobs);
    }

    static int blocks(ServerSubLevel craft) {
        var box = craft.getPlot().getBoundingBox();
        if (box == null) return 0;
        return (int) BlockPos.betweenClosedStream(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())
                .filter(pos -> !craft.getLevel().getBlockState(pos).isAir()).count();
    }

    static void everyHoldTouchesThePlane(GameTestHelper helper) {
        ready(helper, () -> {
            ServerSubLevel craft = plane(helper, "simpleplane", 0, 5);
            HullGripScanner scanner = new HullGripScanner(craft);
            while (!scanner.isDone()) scanner.step(HullGripScanner.BLOCKS_PER_TICK);
            double worst = 0;
            java.util.Map<String, Double> gaps = new java.util.TreeMap<>();
            for (GripSelector.Grip grip : scanner.grips()) {
                double gap = hullGap(craft, grip.feet().add(0, grip.drop(), 0));
                worst = Math.max(worst, gap);
                gaps.merge(helper.getLevel().getBlockState(grip.hold()).getBlock().toString(), gap, Math::max);
            }
            SoundAttractMod.LOGGER.info("AEROSWARM holds: {} on the plane, hands at most {} blocks away, by block {}", scanner.grips().size(), worst, gaps);
            helper.assertTrue(!scanner.grips().isEmpty(), "nothing to hold on to");
            helper.assertTrue(worst < 0.4, "a mob's hands would be " + worst + " blocks from the plane: " + gaps);
            done(helper, craft, List.of());
        });
    }

    static ServerSubLevel plane(GameTestHelper helper, String name, double x, double height) {
        ServerLevel level = helper.getLevel();
        Path file = Path.of("../../../run/test_planes", name + ".nbt");
        ServerSubLevel craft;
        if (Files.exists(file)) {
            StructureTemplate template = new StructureTemplate();
            try {
                template.load(level.holderLookup(Registries.BLOCK), NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()));
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            var size = template.getSize();
            BlockPos corner = ARENA.offset((int) x - size.getX() / 2, (int) height, -size.getZ() / 2);
            template.placeInWorld(level, corner, corner, new StructurePlaceSettings().setIgnoreEntities(true), RandomSource.create(1), 2);
            List<BlockPos> parts = new ArrayList<>();
            BlockPos top = null;
            for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(size.getX() - 1, size.getY() - 1, size.getZ() - 1))) {
                if (level.getBlockState(pos).isAir()) continue;
                parts.add(pos.immutable());
                if (Math.abs(pos.getX() - corner.getX() - size.getX() / 2) <= 1 && Math.abs(pos.getZ() - corner.getZ() - size.getZ() / 2) <= 1
                        && (top == null || pos.getY() > top.getY())) top = pos.immutable();
            }
            level.setBlock(top.above(), block("create:creative_motor").defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP), 3);
            level.setBlock(top.above(2), block("aeronautics:wooden_propeller").defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP), 3);
            parts.add(top.above());
            parts.add(top.above(2));
            craft = SubLevelAssemblyHelper.assembleBlocks(level, top, parts, new BoundingBox3i(corner.getX(), corner.getY(), corner.getZ(),
                    corner.getX() + size.getX(), corner.getY() + size.getY() + 2, corner.getZ() + size.getZ()));
            SoundAttractMod.LOGGER.info("AEROSWARM {}: {} blocks, size {}, mass {}", name, parts.size(), size, craft.getMassTracker().getMass());
        } else {
            SoundAttractMod.LOGGER.warn("AEROSWARM {} is missing, using a plane of planks", file.toAbsolutePath());
            craft = craft(helper, x, 0, height, set -> {
                for (BlockPos pos : BlockPos.betweenClosed(-5, 0, 0, 5, 1, 0)) set.block(pos, Blocks.OAK_PLANKS.defaultBlockState());
                for (BlockPos pos : BlockPos.betweenClosed(0, 1, -5, 2, 1, 5)) set.block(pos, Blocks.OAK_PLANKS.defaultBlockState());
                set.block(new BlockPos(0, 2, 0), block("create:creative_motor").defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP));
                set.block(new BlockPos(0, 3, 0), block("aeronautics:wooden_propeller").defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP));
            });
        }
        return craft;
    }

    static Runnable fly(ServerSubLevel craft, Supplier<Vec3> speed, double height) {
        return fly(craft, speed, () -> height);
    }

    static Runnable fly(ServerSubLevel craft, Supplier<Vec3> speed, java.util.function.DoubleSupplier hullHeight) {
        Runnable stopLift = lift(craft, () -> GROUND + hullHeight.getAsDouble() + height(craft) - craft.boundingBox().minY(), 2);
        Runnable stopLevel = AeroSwarmScenarios.level(craft);
        Consumer<ForgeSablePrePhysicsTickEvent> engine = event -> {
            if (craft.isRemoved() || event.getPhysicsSystem().getLevel() != craft.getLevel()) return;
            RigidBodyHandle handle = event.getPhysicsSystem().getPhysicsHandle(craft);
            Vector3d now = handle.getLinearVelocity(new Vector3d());
            Vec3 want = speed.get();
            Vector3d push = new Vector3d(Math.clamp((want.x - now.x) * 10, -20, 20), 0, Math.clamp((want.z - now.z) * 10, -20, 20));
            craft.logicalPose().orientation().transformInverse(push); // Impulses use craft-local axes.
            handle.applyLinearImpulse(push.mul(craft.getMassTracker().getMass() * event.getTimeStep()));
        };
        NeoForge.EVENT_BUS.addListener(ForgeSablePrePhysicsTickEvent.class, engine);
        return () -> {
            stopLift.run();
            stopLevel.run();
            NeoForge.EVENT_BUS.unregister(engine);
        };
    }
}
