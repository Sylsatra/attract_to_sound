package com.example.soundattract.integration.aeronautics;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.config.separate.IntegrationConfig;
import com.example.soundattract.integration.vehicle.VehicleSwarms;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static com.example.soundattract.integration.aeronautics.AeroPlaneScenarios.*;
import static com.example.soundattract.integration.aeronautics.AeroSwarmScenarios.*;

final class VehicleScenarios {
    private VehicleScenarios() {}

    private static List<Zombie> alongTheWay(GameTestHelper helper, int count, double from, double to, double side) {
        helper.getLevel().setDayTime(18000);
        List<Zombie> mobs = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Zombie mob = EntityType.ZOMBIE.create(helper.getLevel());
            mob.moveTo(ARENA.getX() + from + (to - from) * i / count, GROUND, ARENA.getZ() + 0.5 + (i % 2 == 0 ? side : -side), 0, 0);
            mob.setBaby(false);
            mob.setPersistenceRequired();
            helper.getLevel().addFreshEntity(mob);
            dropOtherModsGoals(mob);
            mobs.add(mob);
        }
        return mobs;
    }

    private static void clearTracks(GameTestHelper helper) {
        var level = helper.getLevel();
        level.getEntitiesOfClass(CarriageContraptionEntity.class, new AABB(ARENA).inflate(150)).forEach(carriage -> carriage.discard());
        BlockPos.betweenClosed(ARENA.offset(-60, 0, -3), ARENA.offset(60, 6, 90)).forEach(pos -> {
            if (!level.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        });
    }

    private static String misplaced(Zombie mob, Vec3 step, Function<Vec3, Vec3> toLocal, Function<BlockPos, BlockState> hull) {
        if (!(mob.getVehicle() instanceof CraftGripEntity grip) || !VehicleSwarms.holds(grip)) return null;
        Vec3 feet = toLocal.apply(grip.tickCount < 12 ? grip.position().add(step) : mob.position());
        AABB core = new AABB(feet, feet.add(0, mob.getBbHeight(), 0)).inflate(0.05, -0.2, 0.05);
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(feet).offset(-2, -1, -2), BlockPos.containing(feet).offset(2, 2, 2))) {
            BlockState state = hull.apply(pos);
            if (state.isAir()) continue;
            boolean wheel = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().equals("wheel_mount");
            if (new AABB(pos).inflate(wheel ? 0.7 : 0).intersects(core)) return "in " + state + ", feet " + feet.subtract(Vec3.atLowerCornerOf(pos)) + " after " + grip.tickCount;
        }
        if (grip.tickCount < 12) return null;
        for (Direction way : Direction.Plane.HORIZONTAL) {
            boolean open = true;
            for (int i = 1; i <= 12; i++) open &= hull.apply(BlockPos.containing(feet.x, feet.y + 1.3, feet.z).relative(way, i)).isAir();
            if (open) return null;
        }
        return "shut in at " + feet;
    }

    private static void watch(List<Zombie> mobs, String[] wrong, Vec3 step, Function<Vec3, Vec3> toLocal, Function<BlockPos, BlockState> hull) {
        for (Zombie mob : mobs) {
            String now = misplaced(mob, step, toLocal, hull);
            if (now == null) continue;
            if (wrong[0] == null) wrong[0] = now;
            SoundAttractMod.LOGGER.info("VEHICLE misplaced t={} {}", tick, now);
        }
    }


    static void mobsClingToACar(GameTestHelper helper, boolean on) {
        ready(helper, () -> {
            clearTracks(helper);
            IntegrationConfig.ENABLE_VEHICLE_CLING.set(on);
            ServerSubLevel car = craft(helper, -40, 0, 1, set -> {
                for (BlockPos pos : BlockPos.betweenClosed(-3, 0, -1, 3, 1, 1)) set.block(pos, Blocks.OAK_PLANKS.defaultBlockState());
            });
            Runnable stop = fly(car, () -> new Vec3(4, 0, 0), 0.6);
            List<Zombie> mobs = alongTheWay(helper, 40, -25, 30, 3);
            int[] most = {0};
            double[] speed = {0, 9};
            everyTick(() -> {
                if (car.isRemoved()) return;
                int now = VehicleSwarms.clingers(car);
                most[0] = Math.max(most[0], now);
                double v = car.latestLinearVelocity.x;
                speed[0] = Math.max(speed[0], v);
                if (now >= 10) speed[1] = Math.min(speed[1], v);
                if (tick % 40 == 0) SoundAttractMod.LOGGER.info("VEHICLE car t={} x={} v={} clingers={} hull={}", tick, center(car).x, v, now, hull(car));
            });
            later(300, () -> {
                SoundAttractMod.LOGGER.info("VEHICLE car result on={} most={} fastest={} slowest with 10+ = {}", on, most[0], speed[0], speed[1]);
                IntegrationConfig.ENABLE_VEHICLE_CLING.set(true);
                stop.run();
                if (on) {
                    helper.assertTrue(most[0] >= 10, "only " + most[0] + " mobs got on the car");
                    helper.assertTrue(speed[1] < speed[0] * 0.92, "the car was not slowed down: " + speed[0] + " to " + speed[1]);
                } else {
                    helper.assertTrue(most[0] == 0, most[0] + " mobs got on although it is off");
                }
                done(helper, car, mobs);
            });
        });
    }

    static void mobsLeaveLooseBodiesAlone(GameTestHelper helper, BlockState state, int length) {
        ready(helper, () -> {
            clearTracks(helper);
            ServerSubLevel body = craft(helper, -30, 0, 1, set -> {
                for (int x = 0; x < length; x++) set.block(new BlockPos(x, 0, 0), state);
            });
            Runnable stop = fly(body, () -> new Vec3(4, 0, 0), 0.6);
            List<Zombie> mobs = alongTheWay(helper, 40, -20, 20, 1.5);
            int[] most = {0, 0};
            everyTick(() -> {
                if (body.isRemoved()) return;
                most[0] = Math.max(most[0], (int) mobs.stream().filter(CraftGripEntity::isClinging).count());
                most[1] = Math.max(most[1], VehicleSwarms.chasers(body));
            });
            later(200, () -> {
                SoundAttractMod.LOGGER.info("VEHICLE loose body {} x{} went to {}, clingers {} chasers {}", state, length, center(body).x - ARENA.getX(), most[0], most[1]);
                stop.run();
                helper.assertTrue(center(body).x > ARENA.getX() - 10, "the body never moved");
                helper.assertTrue(most[0] == 0 && most[1] == 0, most[0] + " mobs held on to a loose body and " + most[1] + " ran after it");
                done(helper, body, mobs);
            });
        });
    }

    static void mobsStayInTheWorldWhenTheirCarVanishes(GameTestHelper helper) {
        ready(helper, () -> {
            clearTracks(helper);
            ServerSubLevel car = craft(helper, -40, 0, 1, set -> {
                for (BlockPos pos : BlockPos.betweenClosed(-3, 0, -1, 3, 1, 1)) set.block(pos, Blocks.OAK_PLANKS.defaultBlockState());
            });
            Runnable stop = fly(car, () -> new Vec3(4, 0, 0), 0.6);
            List<Zombie> mobs = alongTheWay(helper, 40, -25, 30, 3);
            List<Zombie> holding = new ArrayList<>();
            Vec3[] last = {null};
            everyTick(() -> {
                if (!holding.isEmpty() || VehicleSwarms.clingers(car) < 8) return;
                mobs.stream().filter(CraftGripEntity::isClinging).forEach(holding::add);
                last[0] = center(car);
                stop.run();
                remove(car);
            });
            later(300, () -> {
                helper.assertTrue(holding.size() >= 8, "only " + holding.size() + " mobs held on");
                for (Zombie mob : holding) {
                    double far = mob.position().distanceTo(last[0]);
                    helper.assertTrue(mob.isAlive() && helper.getLevel().getEntity(mob.getUUID()) == mob && far < 40,
                            "a mob vanished with the car: " + mob.getRemovalReason() + ", " + far + " blocks away");
                }
                done(helper, car, mobs);
            });
        });
    }

    static void mobsRunToCutACarOff(GameTestHelper helper, boolean on) {
        ready(helper, () -> {
            clearTracks(helper);
            IntegrationConfig.VEHICLE_CHASE.set(on);
            ServerSubLevel car = craft(helper, -45, 0, 1, set -> {
                for (BlockPos pos : BlockPos.betweenClosed(-3, 0, -1, 3, 1, 1)) set.block(pos, Blocks.OAK_PLANKS.defaultBlockState());
            });
            Runnable stop = fly(car, () -> new Vec3(3, 0, 0), 0.6);
            List<Zombie> mobs = alongTheWay(helper, 40, -25, 20, 17);
            Map<Zombie, Vec3> last = new HashMap<>();
            int[] most = {0, 0};
            double[] fastest = {0};
            everyTick(() -> {
                if (car.isRemoved()) return;
                most[0] = Math.max(most[0], VehicleSwarms.clingers(car));
                most[1] = Math.max(most[1], VehicleSwarms.chasers(car));
                if (tick % 20 == 0) {
                    double sum = 0;
                    int moving = 0;
                    for (Zombie mob : mobs) {
                        Vec3 before = last.put(mob, mob.position());
                        double way = before == null || mob.isPassenger() ? 0 : mob.position().subtract(before).horizontalDistance();
                        if (way > 0.5) {
                            sum += way;
                            moving++;
                        }
                    }
                    if (moving >= 5) fastest[0] = Math.max(fastest[0], sum / moving);
                    SoundAttractMod.LOGGER.info("VEHICLE chase on={} t={} x={} chasers={} clingers={} moving={} speed={}", on, tick, center(car).x,
                            VehicleSwarms.chasers(car), VehicleSwarms.clingers(car), moving, moving == 0 ? 0 : sum / moving);
                }
            });
            later(400, () -> {
                SoundAttractMod.LOGGER.info("VEHICLE chase result on={} chasers={} most={} speed={}", on, most[1], most[0], fastest[0]);
                IntegrationConfig.VEHICLE_CHASE.set(true);
                stop.run();
                if (on) {
                    helper.assertTrue(most[1] >= 20, "only " + most[1] + " mobs ran after the car");
                    helper.assertTrue(most[0] >= 8, "only " + most[0] + " mobs caught the car");
                } else {
                    helper.assertTrue(most[1] == 0, most[1] + " mobs ran after the car although it is off");
                }
                done(helper, car, mobs);
            });
        });
    }

    static void mobsSlowACarWithWheels(GameTestHelper helper) {
        ready(helper, () -> {
            clearTracks(helper);
            ServerSubLevel car = craft(helper, -40, 0, 1.5, CarBuilder::build);
            CarBuilder.fitTires(car);
            later(10, () -> CarBuilder.motors(car, 64));
            List<Zombie> mobs = new ArrayList<>();
            double[] alone = {0};
            int[] most = {0};
            String[] wrong = {null};
            later(100, () -> {
                alone[0] = car.latestLinearVelocity.x;
                double at = center(car).x - ARENA.getX();
                mobs.addAll(alongTheWay(helper, 40, at + 6, at + 45, 4));
            });
            everyTick(() -> {
                if (car.isRemoved()) return;
                most[0] = Math.max(most[0], VehicleSwarms.clingers(car));
                watch(mobs, wrong, new Vec3(car.latestLinearVelocity.x, car.latestLinearVelocity.y, car.latestLinearVelocity.z).scale(0.05), at -> car.logicalPose().transformPositionInverse(at), helper.getLevel()::getBlockState);
                if (tick % 20 == 0) SoundAttractMod.LOGGER.info("VEHICLE wheels t={} at {} v={} spin={} clingers={} hull={}", tick, center(car), car.latestLinearVelocity.x,
                        car.latestAngularVelocity.y, VehicleSwarms.clingers(car), hull(car));
            });
            later(330, () -> {
                double loaded = car.latestLinearVelocity.x;
                SoundAttractMod.LOGGER.info("VEHICLE wheels result most={} alone={} loaded={}", most[0], alone[0], loaded);
                helper.assertTrue(alone[0] > 2, "the car does not drive: " + alone[0]);
                helper.assertTrue(most[0] >= 8, "only " + most[0] + " mobs got on");
                helper.assertTrue(wrong[0] == null, "a mob was " + wrong[0]);
                helper.assertTrue(loaded < alone[0] * 0.9, "the car was not slowed down: " + alone[0] + " to " + loaded);
                helper.assertTrue(loaded > alone[0] * 0.38, "the car lost more than the most allowed: " + alone[0] + " to " + loaded);
                done(helper, car, mobs);
            });
        });
    }

    static void mobsHitPassengersOnlyThroughAnOpenWindow(GameTestHelper helper) {
        ready(helper, () -> {
            clearTracks(helper);
            ServerSubLevel car = craft(helper, -40, 0, 1, set -> {
                for (BlockPos pos : BlockPos.betweenClosed(-3, 0, -1, 3, 3, 1)) {
                    boolean isCabin = pos.getZ() == 0 && Math.abs(pos.getX()) < 3 && (pos.getY() == 1 || pos.getY() == 2);
                    if (!isCabin) set.block(pos, (pos.getY() == 2 ? Blocks.GLASS : Blocks.OAK_PLANKS).defaultBlockState());
                }
            });
            Runnable stop = fly(car, () -> new Vec3(4, 0, 0), 0.6);
            List<Zombie> mobs = alongTheWay(helper, 40, -25, 30, 3);
            List<Villager> aboard = new ArrayList<>();
            for (int seat = -2; seat <= 2; seat++) {
                Villager villager = EntityType.VILLAGER.create(helper.getLevel());
                villager.setNoAi(true);
                villager.setNoGravity(true);
                villager.setPersistenceRequired();
                villager.noPhysics = true;
                helper.getLevel().addFreshEntity(villager);
                aboard.add(villager);
            }
            int[] most = {0};
            int[] hits = {0, 0};
            int[] unseen = {0};
            Vec3[] cabin = {null};
            everyTick(() -> {
                if (car.isRemoved()) return;
                if (cabin[0] == null) cabin[0] = car.logicalPose().transformPositionInverse(center(car));
                most[0] = Math.max(most[0], VehicleSwarms.clingers(car));
                if (tick == 220) {
                    for (BlockPos pos : BlockPos.betweenClosed(-3, 2, -1, 3, 2, 1)) {
                        car.getPlot().getEmbeddedLevelAccessor().setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                    }
                }
                Vec3 middle = car.logicalPose().transformPosition(cabin[0]);
                for (int seat = 0; seat < aboard.size(); seat++) {
                    Villager villager = aboard.get(seat);
                    villager.moveTo(middle.x + seat - 2, middle.y - 1, middle.z);
                    if (!(villager.getLastHurtByMob() instanceof Zombie attacker)) continue;
                    if (attacker.getVehicle() instanceof CraftGripEntity grip && grip.victim() != villager.getId()) unseen[0]++;
                    hits[tick < 220 ? 0 : 1]++;
                    villager.setLastHurtByMob(null);
                    villager.setHealth(villager.getMaxHealth());
                }
            });
            later(480, () -> {
                SoundAttractMod.LOGGER.info("VEHICLE driver result: {} mobs on the car, {} hits through the windows, {} after they broke", most[0], hits[0], hits[1]);
                stop.run();
                aboard.forEach(Villager::discard);
                helper.assertTrue(most[0] >= 5, "only " + most[0] + " mobs got on the car");
                helper.assertTrue(hits[0] == 0, "somebody aboard was hit " + hits[0] + " times through a closed window");
                helper.assertTrue(hits[1] > 0, "nobody hit anyone through the open windows");
                helper.assertTrue(unseen[0] == 0, unseen[0] + " hits landed without a visible strike");
                done(helper, car, mobs);
            });
        });
    }

    static void mobsLetGoOfACarThatRollsOver(GameTestHelper helper) {
        ready(helper, () -> {
            clearTracks(helper);
            ServerSubLevel car = craft(helper, -40, 0, 1, set -> {
                for (BlockPos pos : BlockPos.betweenClosed(-3, 0, -1, 3, 1, 1)) set.block(pos, Blocks.OAK_PLANKS.defaultBlockState());
            });
            Runnable stop = fly(car, () -> new Vec3(4, 0, 0), 0.6);
            List<Zombie> mobs = alongTheWay(helper, 40, -25, 30, 3);
            Map<Zombie, Vec3> places = new HashMap<>();
            int[] held = {0, 0};
            double[] widest = {0};
            double[] lowest = {1};
            later(200, () -> {
                held[0] = VehicleSwarms.clingers(car);
                stop.run();
            });
            everyTick(() -> {
                if (car.isRemoved() || tick < 200) return;
                double up = car.logicalPose().transformNormal(new Vec3(0, 1, 0)).y;
                lowest[0] = Math.min(lowest[0], up);
                if (lowest[0] > -0.5) {
                    RigidBodyHandle handle = RigidBodyHandle.of(car);
                    double missing = 4 - handle.getAngularVelocity(new Vector3d()).x;
                    Vector3d push = car.logicalPose().orientation().transformInverse(new Vector3d(missing, 0, 0));
                    handle.applyAngularImpulse(car.getMassTracker().getInertiaTensor().transform(push));
                    if (tick < 215) handle.applyLinearImpulse(car.logicalPose().orientation().transformInverse(new Vector3d(0, 0.8, 0)).mul(car.getMassTracker().getMass()));
                }
                if (lowest[0] < 0) held[1] = VehicleSwarms.clingers(car);
                for (Zombie mob : mobs) {
                    Vec3 last = places.put(mob, mob.position());
                    if (last == null || !mob.isAlive() || last.distanceTo(mob.position()) <= widest[0]) continue;
                    widest[0] = last.distanceTo(mob.position());
                    SoundAttractMod.LOGGER.info("VEHICLE roll t={} up={} step {} from {} to {} held {} speed {}", tick, up, widest[0], last, mob.position(), mob.isPassenger(), mob.getDeltaMovement());
                }
            });
            later(300, () -> {
                SoundAttractMod.LOGGER.info("VEHICLE roll result: {} held on before, {} after, up {}, widest step {}", held[0], held[1], lowest[0], widest[0]);
                helper.assertTrue(held[0] >= 6, "only " + held[0] + " mobs held on before the car rolled over");
                helper.assertTrue(lowest[0] < 0, "the car did not roll over: " + lowest[0]);
                helper.assertTrue(held[1] == 0, held[1] + " mobs still hold on to a car on its roof");
                helper.assertTrue(widest[0] < 3, "a mob jumped " + widest[0] + " blocks when the car rolled over");
                done(helper, car, mobs);
            });
        });
    }
}
