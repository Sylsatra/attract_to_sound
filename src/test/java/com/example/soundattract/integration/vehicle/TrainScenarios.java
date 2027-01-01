package com.example.soundattract.integration.vehicle;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.config.separate.IntegrationConfig;
import com.example.soundattract.integration.aeronautics.CraftGripEntity;
import com.simibubi.create.Create;
import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.contraptions.OrientedContraptionEntity;
import com.simibubi.create.content.contraptions.glue.SuperGlueEntity;
import com.simibubi.create.content.contraptions.mounted.CartAssemblerBlockEntity;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.Train;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class TrainScenarios {
    enum End { TAKEN_APART, VANISHED, SERVER_STOPS, HARD_HIT }

    private static final int GROUND = -60;
    private static final BlockPos ARENA = new BlockPos(8, GROUND, 8);
    private static final int EVERY_TICK = -1;
    private static final int SETTLED_TICKS = 12;

    private record Task(int at, Runnable action) {}

    private static final List<Task> TASKS = new ArrayList<>();
    private static int tick;

    private TrainScenarios() {}

    private static void later(int ticks, Runnable action) {
        TASKS.add(new Task(tick + ticks, action));
    }

    private static void everyTick(Runnable action) {
        TASKS.add(new Task(EVERY_TICK, action));
    }

    private static void ready(GameTestHelper helper, Runnable test) {
        ServerLevel level = helper.getLevel();
        for (int x = -6; x <= 7; x++) {
            for (int z = -3; z <= 7; z++) level.setChunkForced(x, z, true);
        }
        TASKS.clear();
        tick = 0;
        int[] loaded = {0};
        helper.onEachTick(() -> {
            if (loaded[0] < 0) {
                tick++;
                for (Task task : List.copyOf(TASKS)) {
                    if (task.at() == EVERY_TICK || task.at() == tick) task.action().run();
                }
                return;
            }
            boolean all = true;
            for (int x = -5; x <= 6; x++) {
                for (int z = -2; z <= 6; z++) all &= level.isPositionEntityTicking(new BlockPos(x * 16, GROUND, z * 16));
            }
            loaded[0] = all ? loaded[0] + 1 : 0;
            if (loaded[0] > 40) {
                loaded[0] = -1;
                clear(level);
                test.run();
            }
        });
    }

    private static void clear(ServerLevel level) {
        IntegrationConfig.VEHICLE_THROW.set(false);
        VehicleSwarms.clear();
        List<Train> trains = new ArrayList<>(Create.RAILWAYS.trains.values());
        AABB all = new AABB(ARENA).inflate(150);
        level.getEntitiesOfClass(AbstractContraptionEntity.class, all).forEach(Entity::discard);
        trains.forEach(train -> Create.RAILWAYS.removeTrain(train.id));
        level.getEntitiesOfClass(Zombie.class, all).forEach(Entity::discard);
        level.getEntitiesOfClass(Minecart.class, all).forEach(Entity::discard);
        level.getEntitiesOfClass(SuperGlueEntity.class, all).forEach(Entity::discard);
        BlockPos.betweenClosed(ARENA.offset(-60, 0, -3), ARENA.offset(60, 6, 90)).forEach(pos -> {
            if (!level.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        });
    }

    private static void done(GameTestHelper helper) {
        clear(helper.getLevel());
        helper.succeed();
    }

    private static List<Zombie> alongTheWay(ServerLevel level, int count, double from, double to, double side) {
        return alongTheWay(level, count, from, to, side, 0);
    }

    private static List<Zombie> alongTheWay(ServerLevel level, int count, double from, double to, double side, int lane) {
        level.setDayTime(18000);
        List<Zombie> mobs = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Zombie mob = EntityType.ZOMBIE.create(level);
            mob.moveTo(ARENA.getX() + from + (to - from) * i / count, GROUND,
                    ARENA.getZ() + lane + 0.5 + (i % 2 == 0 ? side : -side), 0, 0);
            mob.setBaby(false);
            mob.setPersistenceRequired();
            level.addFreshEntity(mob);
            mobs.add(mob);
        }
        return mobs;
    }

    private static TrainBuilder tracks(ServerLevel level) {
        return new TrainBuilder(level, new BlockPos(ARENA.getX() - 36, GROUND, ARENA.getZ()));
    }

    private static CarriageContraptionEntity carriage(Train train) {
        return train == null ? null : train.carriages.get(0).anyAvailableEntity();
    }

    private static boolean isHolding(Zombie mob) {
        return mob.getVehicle() instanceof CraftGripEntity grip && VehicleSwarms.holds(grip);
    }

    private static final class Watch {
        private final Map<Zombie, Vec3> places = new HashMap<>();
        double slip;
        String wrong;

        void look(AbstractContraptionEntity carrier, List<Zombie> mobs) {
            for (Zombie mob : mobs) {
                boolean settled = isHolding(mob) && mob.getVehicle().tickCount > SETTLED_TICKS
                        && !((CraftGripEntity) mob.getVehicle()).isClimbing();
                Vec3 local = settled ? carrier.toLocalVector(mob.position(), 1) : null;
                Vec3 last = places.put(mob, local);
                if (local == null) continue;
                if (last != null) slip = Math.max(slip, local.distanceTo(last));
                String now = misplaced(carrier, mob, local);
                if (wrong == null && now != null) wrong = now;
            }
        }

        private static String misplaced(AbstractContraptionEntity carrier, Zombie mob, Vec3 feet) {
            AABB core = new AABB(feet, feet.add(0, mob.getBbHeight(), 0)).inflate(0.05, -0.2, 0.05);
            BlockPos at = BlockPos.containing(feet);
            for (BlockPos pos : BlockPos.betweenClosed(at.offset(-2, -1, -2), at.offset(2, 2, 2))) {
                BlockState state = blockOf(carrier, pos);
                if (!state.isAir() && new AABB(pos).intersects(core)) return "in " + state + ", feet " + feet.subtract(Vec3.atLowerCornerOf(pos));
            }
            for (Direction way : Direction.Plane.HORIZONTAL) {
                boolean open = true;
                for (int i = 1; i <= 12; i++) open &= blockOf(carrier, BlockPos.containing(feet.x, feet.y + 1.3, feet.z).relative(way, i)).isAir();
                if (open) return null;
            }
            return "shut in at " + feet;
        }

        private static BlockState blockOf(AbstractContraptionEntity carrier, BlockPos pos) {
            var info = carrier.getContraption().getBlocks().get(pos);
            return info == null ? Blocks.AIR.defaultBlockState() : info.state();
        }
    }

    static void mobsClingToATrain(GameTestHelper helper, boolean on) {
        ready(helper, () -> {
            ServerLevel level = helper.getLevel();
            IntegrationConfig.ENABLE_VEHICLE_CLING.set(on);
            TrainBuilder builder = tracks(level);
            builder.layTracks(-20, 90);
            Train[] train = {null};
            List<Zombie> mobs = new ArrayList<>();
            Watch watch = new Watch();
            int[] most = {0};
            double[] speed = {0, 9};
            later(40, () -> {
                helper.assertTrue(builder.isStationReady(), "the station found no track");
                builder.buildCarriage();
            });
            later(45, () -> train[0] = builder.assemble());
            later(60, () -> mobs.addAll(alongTheWay(level, 40, -25, 30, 3)));
            everyTick(() -> {
                CarriageContraptionEntity carriage = carriage(train[0]);
                if (carriage == null) return;
                TrainBuilder.drive(train[0], 0.22);
                int now = VehicleSwarms.clingers(carriage);
                most[0] = Math.max(most[0], now);
                watch.look(carriage, mobs);
                speed[0] = Math.max(speed[0], Math.abs(train[0].speed));
                if (now >= 10) speed[1] = Math.min(speed[1], Math.abs(train[0].speed));
                if (tick % 40 == 0) SoundAttractMod.LOGGER.info("VEHICLE train t={} at {} v={} clingers={}", tick, carriage.position(), train[0].speed, now);
            });
            later(420, () -> {
                SoundAttractMod.LOGGER.info("VEHICLE train result on={} most={} fastest={} slowest with 10+ = {} slip={}", on, most[0], speed[0], speed[1], watch.slip);
                IntegrationConfig.ENABLE_VEHICLE_CLING.set(true);
                helper.assertTrue(speed[0] > 0.2, "the train does not drive: " + speed[0]);
                if (on) {
                    helper.assertTrue(most[0] >= 10, "only " + most[0] + " mobs got on the train");
                    helper.assertTrue(watch.wrong == null, "a mob was " + watch.wrong);
                    helper.assertTrue(speed[1] < speed[0], "the train was not slowed down: " + speed[0] + " to " + speed[1]);
                    helper.assertTrue(watch.slip < 0.05, "a mob slid along the hull by " + watch.slip);
                } else {
                    helper.assertTrue(most[0] == 0, most[0] + " mobs got on although it is off");
                }
                done(helper);
            });
        });
    }

    static void mobsHitAVillagerInsideATrain(GameTestHelper helper) {
        ready(helper, () -> {
            ServerLevel level = helper.getLevel();
            TrainBuilder builder = tracks(level);
            builder.layTracks(-20, 90);
            Train[] train = {null};
            Villager villager = EntityType.VILLAGER.create(level);
            villager.setPersistenceRequired();
            boolean[] wasHit = {false};
            boolean[] isSeated = {false};
            int[] most = {0};
            later(40, builder::buildCarriage);
            later(45, () -> train[0] = builder.assemble());
            later(60, () -> alongTheWay(level, 40, -25, 30, 3));
            everyTick(() -> {
                CarriageContraptionEntity carriage = carriage(train[0]);
                if (carriage == null) return;
                TrainBuilder.drive(train[0], 0.22);
                most[0] = Math.max(most[0], VehicleSwarms.clingers(carriage));
                if (level.getEntity(villager.getId()) == null && !wasHit[0]) {
                    villager.moveTo(carriage.position());
                    level.addFreshEntity(villager);
                    carriage.addSittingPassenger(villager, 0);
                }
                wasHit[0] |= villager.getLastHurtByMob() instanceof Zombie attacker
                        && attacker.getVehicle() instanceof CraftGripEntity grip && grip.victim() == villager.getId();
                isSeated[0] |= villager.getVehicle() == carriage;
            });
            later(420, () -> {
                SoundAttractMod.LOGGER.info("VEHICLE villager result: {} mobs on the train, hit {}", most[0], wasHit[0]);
                villager.discard();
                helper.assertTrue(most[0] >= 5, "only " + most[0] + " mobs got on the train");
                helper.assertTrue(isSeated[0], "the villager never sat on the train");
                helper.assertTrue(wasHit[0], "nobody hit the villager inside the train");
                done(helper);
            });
        });
    }

    static void aTrainInABend(GameTestHelper helper, double speed, boolean staysOn) {
        ready(helper, () -> {
            ServerLevel level = helper.getLevel();
            TrainBuilder builder = tracks(level);
            builder.layBend(-20, 30, 14, 70);
            Train[] train = {null};
            List<Zombie> mobs = new ArrayList<>();
            Watch watch = new Watch();
            int[] clingers = {0, 0};
            later(40, builder::buildCarriage);
            later(45, () -> train[0] = builder.assemble());
            later(50, () -> mobs.addAll(alongTheWay(level, 24, -44, -34, 2)));
            everyTick(() -> {
                CarriageContraptionEntity carriage = carriage(train[0]);
                if (carriage == null) return;
                TrainBuilder.drive(train[0], tick < 160 ? 0.08 : speed);
                clingers[1] = VehicleSwarms.clingers(carriage);
                if (tick == 200) clingers[0] = clingers[1];
                watch.look(carriage, mobs);
                if (tick % 20 == 0) SoundAttractMod.LOGGER.info("VEHICLE bend t={} at {} yaw={} v={} clingers={}", tick, carriage.position(), carriage.yaw, train[0].speed, clingers[1]);
            });
            later(staysOn ? 460 : 290, () -> {
                SoundAttractMod.LOGGER.info("VEHICLE bend result speed={} before={} after={} slip={}", speed, clingers[0], clingers[1], watch.slip);
                helper.assertTrue(clingers[0] >= 8, "only " + clingers[0] + " mobs got on");
                helper.assertTrue(watch.slip < 0.3, "a mob slid along the hull by " + watch.slip);
                helper.assertTrue(staysOn ? clingers[1] >= clingers[0] : clingers[1] <= clingers[0] / 2,
                        clingers[0] + " mobs before the bend, " + clingers[1] + " after");
                done(helper);
            });
        });
    }

    static void mobsAreThrownOntoATrain(GameTestHelper helper, boolean on) {
        ready(helper, () -> {
            ServerLevel level = helper.getLevel();
            IntegrationConfig.VEHICLE_CHASE.set(false);
            IntegrationConfig.VEHICLE_THROW.set(on);
            TrainBuilder builder = tracks(level);
            builder.layTracks(-20, 90);
            Train[] train = {null};
            List<Zombie> mobs = new ArrayList<>();
            Set<Zombie> onTop = new HashSet<>();
            Set<Zombie> onABlock = new HashSet<>();
            Set<Zombie> lifted = new HashSet<>();
            Watch watch = new Watch();
            int[] carried = {0};
            FlightWatch flights = new FlightWatch();
            later(40, builder::buildCarriage);
            later(45, () -> train[0] = builder.assemble());
            later(50, () -> mobs.addAll(alongTheWay(level, 60, -30, 30, 7)));
            everyTick(() -> {
                CarriageContraptionEntity carriage = carriage(train[0]);
                if (carriage == null) return;
                TrainBuilder.drive(train[0], 0.12);
                List<Zombie> up = mobs.stream().filter(mob -> mob.getVehicle() instanceof Zombie).toList();
                lifted.addAll(up);
                carried[0] = Math.max(carried[0], up.size());
                for (Zombie mob : mobs) {
                    if (!lifted.contains(mob) || !isHolding(mob) || !((CraftGripEntity) mob.getVehicle()).isOnRoof()) continue;
                    onTop.add(mob);
                    if (!((CraftGripEntity) mob.getVehicle()).hitBlock().isAir()) onABlock.add(mob);
                }
                flights.look(mobs);
                watch.look(carriage, mobs);
            });
            later(500, () -> {
                SoundAttractMod.LOGGER.info("VEHICLE throw result on={} carried={} on top={} thrown={} fastest={} jolt={}", on, carried[0], onTop.size(), flights.throwsSeen, flights.fastest, flights.hardestJolt);
                IntegrationConfig.VEHICLE_CHASE.set(true);
                IntegrationConfig.VEHICLE_THROW.set(false);
                if (on) {
                    helper.assertTrue(onABlock.equals(onTop), onABlock.size() + " of " + onTop.size() + " mobs know the block under their fists");
                    helper.assertTrue(onTop.size() >= 2, "only " + onTop.size() + " mobs landed on the roof, " + carried[0] + " were picked up");
                    helper.assertTrue(watch.wrong == null, "a mob was " + watch.wrong);
                    helper.assertTrue(flights.fastest < 1.3, "thrown at " + flights.fastest + " blocks per tick");
                    helper.assertTrue(flights.hardestJolt < 0.6, "a thrown mob jumped by " + flights.hardestJolt + " blocks");
                    helper.assertTrue(carried[0] <= IntegrationConfig.SWARM_MAX_THROWERS.get(), carried[0] + " mobs were carried at once");
                } else {
                    helper.assertTrue(carried[0] == 0 && onTop.isEmpty(), "mobs were thrown although it is off");
                }
                done(helper);
            });
        });
    }

    static void mobsRunToCutATrainOff(GameTestHelper helper, boolean on) {
        ready(helper, () -> {
            ServerLevel level = helper.getLevel();
            IntegrationConfig.VEHICLE_CHASE.set(on);
            TrainBuilder builder = tracks(level);
            builder.layTracks(-20, 90);
            Train[] train = {null};
            int[] most = {0, 0};
            later(40, builder::buildCarriage);
            later(45, () -> train[0] = builder.assemble());
            later(50, () -> alongTheWay(level, 40, -25, 20, 17));
            everyTick(() -> {
                CarriageContraptionEntity carriage = carriage(train[0]);
                if (carriage == null) return;
                TrainBuilder.drive(train[0], 0.15);
                most[0] = Math.max(most[0], VehicleSwarms.clingers(carriage));
                most[1] = Math.max(most[1], VehicleSwarms.chasers(carriage));
            });
            later(450, () -> {
                SoundAttractMod.LOGGER.info("VEHICLE train chase result on={} chasers={} most={}", on, most[1], most[0]);
                IntegrationConfig.VEHICLE_CHASE.set(true);
                if (on) {
                    helper.assertTrue(most[1] >= 20, "only " + most[1] + " mobs ran after the train");
                    helper.assertTrue(most[0] >= 8, "only " + most[0] + " mobs caught the train");
                } else {
                    helper.assertTrue(most[1] == 0, most[1] + " mobs ran after the train although it is off");
                }
                done(helper);
            });
        });
    }

    static void mobsSurvive(GameTestHelper helper, End end) {
        ready(helper, () -> {
            ServerLevel level = helper.getLevel();
            TrainBuilder builder = tracks(level);
            builder.layTracks(-20, 90);
            Train[] train = {null};
            List<Zombie> mobs = new ArrayList<>();
            List<Zombie> holding = new ArrayList<>();
            later(40, builder::buildCarriage);
            later(45, () -> train[0] = builder.assemble());
            later(50, () -> mobs.addAll(alongTheWay(level, 24, -44, -34, 2)));
            everyTick(() -> {
                if (carriage(train[0]) != null && tick < 160) TrainBuilder.drive(train[0], 0.08);
            });
            later(160, () -> {
                for (Zombie mob : mobs) if (isHolding(mob)) holding.add(mob);
                helper.assertTrue(holding.size() >= 8, "only " + holding.size() + " mobs got on");
                if (end == End.HARD_HIT) {
                    IntegrationConfig.VEHICLE_CHASE.set(false);
                    holding.get(0).hurt(level.damageSources().generic(), 6);
                    holding.get(1).hurt(level.damageSources().generic(), 1);
                    helper.assertTrue(!holding.get(0).isPassenger(), "a hard hit did not knock the mob off");
                    helper.assertTrue(holding.get(1).isPassenger(), "a scratch knocked the mob off");
                    IntegrationConfig.VEHICLE_CHASE.set(true);
                    done(helper);
                    return;
                }
                level.save(null, true, false);
                switch (end) {
                    case TAKEN_APART -> {
                        carriage(train[0]).disassemble();
                        Create.RAILWAYS.removeTrain(train[0].id);
                    }
                    case VANISHED -> {
                        carriage(train[0]).discard();
                        Create.RAILWAYS.removeTrain(train[0].id);
                    }
                    default -> VehicleSwarms.clear();
                }
                if (end == End.SERVER_STOPS) {
                    for (Zombie mob : holding) helper.assertTrue(!mob.isPassenger() && mob.shouldBeSaved(), "a mob would be lost: " + mob);
                    done(helper);
                }
            });
            later(220, () -> {
                for (Zombie mob : holding) {
                    helper.assertTrue(mob.isAlive() && !mob.isPassenger(), "a mob was lost or still hangs: " + mob);
                    helper.assertTrue(mob.getY() > GROUND - 0.1 && !mob.isInWall(), "a mob is stuck in the ground or a block: " + mob);
                }
                done(helper);
            });
        });
    }

    static void aTrainThroughAPortal(GameTestHelper helper) {
        ready(helper, () -> {
            ServerLevel level = helper.getLevel();
            TrainBuilder builder = tracks(level);
            BlockPos last = builder.layTracksIntoPortal(-20, 60);
            Train[] train = {null};
            List<Zombie> mobs = new ArrayList<>();
            Set<Zombie> held = new HashSet<>();
            int[] arrived = {0};
            later(20, () -> builder.continueBehindPortal(last, 48));
            later(40, builder::buildCarriage);
            later(45, () -> train[0] = builder.assemble());
            later(50, () -> mobs.addAll(alongTheWay(level, 24, -44, -34, 2)));
            everyTick(() -> {
                if (train[0] == null) return;
                TrainBuilder.drive(train[0], tick < 160 ? 0.08 : 0.3);
                for (Zombie mob : mobs) if (isHolding(mob)) held.add(mob);
                var worlds = train[0].carriages.get(0).getPresentDimensions();
                if (arrived[0] == 0 && !worlds.isEmpty() && worlds.stream().allMatch(world -> world != level.dimension())) arrived[0] = tick;
                if (tick % 40 == 0) SoundAttractMod.LOGGER.info("VEHICLE portal t={} track {} worlds {} v={} holding={}", tick, level.getBlockState(last),
                        worlds, train[0].speed, mobs.stream().filter(TrainScenarios::isHolding).count());
                if (arrived[0] == 0 || tick < arrived[0] + 60) {
                    helper.assertTrue(tick < 2000, "the train did not go through the portal");
                    return;
                }
                helper.assertTrue(held.size() >= 8, "only " + held.size() + " mobs got on");
                int gone = 0;
                for (Zombie mob : held) {
                    Entity now = find(level, mob);
                    helper.assertTrue(now instanceof Zombie && now.isAlive(), "a mob was lost: " + mob + " " + mob.getRemovalReason());
                    if (now.level() != level) gone++;
                    helper.assertTrue(isHolding((Zombie) now) || !now.isPassenger() && !now.isInWall(), "a mob is stuck: " + now + " on " + now.getVehicle());
                }
                SoundAttractMod.LOGGER.info("VEHICLE portal end t={} worlds {} held={} in the other world={} still holding={}", tick, worlds, held.size(), gone,
                        mobs.stream().filter(TrainScenarios::isHolding).count());
                done(helper);
            });
        });
    }

    private static Entity find(ServerLevel level, Entity mob) {
        for (ServerLevel world : level.getServer().getAllLevels()) {
            Entity found = world.getEntity(mob.getUUID());
            if (found != null) return found;
        }
        return null;
    }

    static void benchmark(GameTestHelper helper) {
        ready(helper, () -> {
            benchmarkPhase(helper, 1, true, "warmup");
            benchmarkPhase(helper, 361, false, "baseline");
            benchmarkPhase(helper, 721, true, "enabled");
            later(1067, () -> helper.succeed());
        });
    }

    private static void benchmarkPhase(GameTestHelper helper, int start, boolean enabled, String phase) {
        ServerLevel level = helper.getLevel();
        var server = level.getServer();
        boolean previous = IntegrationConfig.ENABLE_VEHICLE_CLING.get();
        List<TrainBuilder> builders = new ArrayList<>();
        List<Train> trains = new ArrayList<>();
        List<Zombie> mobs = new ArrayList<>();
        int[] peak = new int[3];
        long[] samples = new long[200];
        later(start, () -> {
            IntegrationConfig.ENABLE_VEHICLE_CLING.set(enabled);
            for (int lane = 0; lane < peak.length; lane++) {
                TrainBuilder builder = new TrainBuilder(level, ARENA.offset(-36, 0, lane * 24));
                builder.layTracks(-20, 90);
                builders.add(builder);
            }
        });
        later(start + 40, () -> builders.forEach(builder -> {
            helper.assertTrue(builder.isStationReady(), "a benchmark station found no track");
            builder.buildCarriage();
        }));
        later(start + 45, () -> builders.forEach(builder -> trains.add(builder.assemble())));
        later(start + 60, () -> {
            for (int lane = 0; lane < builders.size(); lane++) {
                mobs.addAll(alongTheWay(level, lane == 0 ? 34 : 33, -25, 30, 3, lane * 24));
            }
        });
        everyTick(() -> {
            int elapsed = tick - start;
            if (elapsed < 45 || elapsed >= 345) return;
            boolean sampling = elapsed >= 145;
            if (sampling) {
                helper.assertTrue(trains.size() == peak.length && trains.stream().allMatch(train -> carriage(train) != null),
                        "all three trains must be loaded during sampling");
                samples[elapsed - 145] = server.getTickTimesNanos()[(server.getTickCount() + 99) % 100];
            }
            for (int i = 0; i < trains.size(); i++) {
                Train train = trains.get(i);
                CarriageContraptionEntity carriage = carriage(train);
                if (carriage == null) continue;
                TrainBuilder.drive(train, 0.22);
                if (sampling) {
                    helper.assertTrue(Math.abs(train.speed) > 0.01, "a benchmark train stopped during sampling");
                    peak[i] = Math.max(peak[i], VehicleSwarms.clingers(carriage));
                }
            }
        });
        later(start + 345, () -> {
            long living = mobs.stream().filter(Zombie::isAlive).count();
            IntegrationConfig.ENABLE_VEHICLE_CLING.set(previous);
            helper.assertTrue(living == 100, "benchmark had " + living + " living zombies");
            helper.assertTrue(Arrays.stream(samples).allMatch(sample -> sample > 0), "benchmark samples missing");
            helper.assertTrue(Arrays.stream(peak).allMatch(count -> enabled ? count > 0 : count == 0),
                    "unexpected benchmark clinger peaks: " + Arrays.toString(peak));
            Arrays.sort(samples);
            SoundAttractMod.LOGGER.info("VEHICLE BENCH phase={} mobs={} trains={} ticks={} median={} ms p95={} ms peakClingers={}",
                    phase, living, trains.size(), samples.length, (samples[99] + samples[100]) / 2e6,
                    samples[189] / 1e6, Arrays.toString(peak));
            clear(level);
        });
    }

    static void mobsClingToAMinecartContraption(GameTestHelper helper) {
        ready(helper, () -> {
            ServerLevel level = helper.getLevel();
            BlockPos start = ARENA.offset(-40, 0, 0);
            BlockState rail = Blocks.POWERED_RAIL.defaultBlockState().setValue(PoweredRailBlock.SHAPE, RailShape.EAST_WEST);
            for (int x = -3; x <= 85; x++) {
                level.setBlock(start.offset(x, -1, 0), Blocks.REDSTONE_BLOCK.defaultBlockState(), 2);
                level.setBlock(start.offset(x, 0, 0), rail.setValue(PoweredRailBlock.POWERED, true), 3);
            }
            Minecart cart = EntityType.MINECART.create(level);
            List<Zombie> mobs = new ArrayList<>();
            Watch watch = new Watch();
            int[] most = {0};
            double[] speed = {0, 9};
            later(5, () -> {
                level.setBlock(start, TrainBuilder.block("create:cart_assembler").defaultBlockState(), 3);
                BlockPos.betweenClosed(start.offset(-2, 1, -1), start.offset(2, 2, 1)).forEach(pos -> level.setBlock(pos, Blocks.OAK_PLANKS.defaultBlockState(), 3));
                level.addFreshEntity(new SuperGlueEntity(level, new AABB(start).inflate(2, 0, 1).move(0, 1, 0).expandTowards(0, 1, 0)));
                cart.moveTo(start.getX() + 0.5, start.getY() + 0.1, start.getZ() + 0.5, 0, 0);
                level.addFreshEntity(cart);
            });
            later(8, () -> ((CartAssemblerBlockEntity) level.getBlockEntity(start)).tryAssemble(cart));
            later(12, () -> {
                helper.assertTrue(cart.getFirstPassenger() instanceof OrientedContraptionEntity, "the cart picked nothing up: " + cart.getPassengers());
                level.setBlock(start, rail.setValue(PoweredRailBlock.POWERED, true), 3);
                mobs.addAll(alongTheWay(level, 40, -34, 25, 3));
                cart.setDeltaMovement(0.2, 0, 0);
            });
            everyTick(() -> {
                if (!(cart.getFirstPassenger() instanceof OrientedContraptionEntity contraption)) return;
                int now = VehicleSwarms.clingers(contraption);
                most[0] = Math.max(most[0], now);
                watch.look(contraption, mobs);
                double v = cart.getDeltaMovement().horizontalDistance();
                speed[0] = Math.max(speed[0], v);
                if (now >= 8) speed[1] = Math.min(speed[1], v);
                if (tick % 20 == 0) SoundAttractMod.LOGGER.info("VEHICLE cart t={} at {} v={} clingers={}", tick, cart.position(), v, now);
            });
            later(200, () -> {
                SoundAttractMod.LOGGER.info("VEHICLE cart result most={} fastest={} slowest with 8+ = {} slip={}", most[0], speed[0], speed[1], watch.slip);
                for (int x = -3; x <= 85; x++) level.setBlock(start.offset(x, -1, 0), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
                helper.assertTrue(most[0] >= 8, "only " + most[0] + " mobs got on the cart");
                helper.assertTrue(watch.wrong == null, "a mob was " + watch.wrong);
                helper.assertTrue(speed[1] < speed[0] * 0.9, "the cart was not slowed down: " + speed[0] + " to " + speed[1]);
                done(helper);
            });
        });
    }
}
