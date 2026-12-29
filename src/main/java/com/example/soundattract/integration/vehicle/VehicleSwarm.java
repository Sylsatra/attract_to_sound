package com.example.soundattract.integration.vehicle;

import com.example.soundattract.config.separate.IntegrationConfig;
import com.example.soundattract.registration.ModEntities;
import com.example.soundattract.tracking.SoundTracker;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The mobs on one vehicle: how they get on, what they do there, and what throws them off. */
final class VehicleSwarm {
    static final String SOUND_ID = "soundattract:vehicle";
    private static final int NOISE_INTERVAL_TICKS = 20;
    static final double NOISE_WEIGHT = 8;
    /** Mobs are drawn to where the vehicle will be, or they would always arrive behind it. */
    private static final int LEAD_TICKS = 50;
    /** Blocks per tick below which a vehicle counts as parked. */
    private static final double MOVING = 0.05;

    private static final int CHASE_INTERVAL_TICKS = 10;
    /** A vehicle that stands this long is not worth running after. */
    private static final int PARKED_TICKS = 60;

    private static final double FORGET_SPEED = 0.98;

    private static final int BOARD_INTERVAL_TICKS = 5;
    private static final int BOARD_PER_ROUND = 2;
    private static final double JUMP_SIDEWAYS = 3;
    private static final double JUMP_UP = 3;
    private static final double JUMP_DOWN = -1.5;
    private static final int LEAP_TICKS = 7;
    private static final double LEAP_ARC = 0.6;

    /** Blocks per tick, squared: how hard a bend has to be before mobs begin to slip. */
    private static final double HARD_TURN = 0.035;
    private static final int TURN_ODDS = 12;
    private static final double CRASH = 0.25;
    private static final float CRASH_ODDS = 0.6F;
    private static final int SCRAPE_CHECK_TICKS = 3;
    /** The lowest part of the legs may brush the ground. */
    private static final double DRAGGING_LEGS = 0.6;
    private static final int HOLD_CHECK_TICKS = 10;

    private static final int HIT_INTERVAL_TICKS = 20;
    private static final double HIT_REACH = 2.6;

    private static final class Leap {
        final CraftGripEntity grip;
        final Vec3 from;
        final HullGrips.Grip to;
        int ticks;

        Leap(CraftGripEntity grip, HullGrips.Grip to) {
            this.grip = grip;
            this.from = grip.position();
            this.to = to;
        }
    }

    final VehicleHull hull;
    final VehicleChase chase;
    private int lastMoved;
    private final Map<CraftGripEntity, HullGrips.Grip> clingers = new LinkedHashMap<>();
    private final List<Leap> leaps = new ArrayList<>();
    private HullGrips places;
    private Vec3 middle;
    private Vec3 lastCenter;
    private float lastYaw;
    private Vec3 velocity = Vec3.ZERO;
    private double turn;
    /** The speed it makes without mobs, which says how slow they may make it. */
    private double freeSpeed;
    private int age;
    int lastSeen;

    VehicleSwarm(VehicleHull hull) {
        this.hull = hull;
        chase = new VehicleChase(hull);
    }

    int clingers() {
        return clingers.size();
    }

    boolean isMoving() {
        return velocity.length() > MOVING;
    }

    Vec3 velocity() {
        return velocity;
    }

    boolean holds(CraftGripEntity grip) {
        return clingers.containsKey(grip) || leaps.stream().anyMatch(leap -> leap.grip == grip);
    }

    void tick() {
        age++;
        double lostSpeed = follow();
        clingers.keySet().removeIf(grip -> grip.isRemoved() || riderOf(grip) == null);
        boolean wanted = isMoving() || hasPlayerAboard();
        if (wanted && places == null) places = new HullGrips(hull);
        if (places != null && !places.isDone()) places.step();
        for (Leap leap : List.copyOf(leaps)) {
            if (advance(leap)) leaps.remove(leap);
        }
        if (!clingers.isEmpty()) {
            if (hull.handOver(new ArrayList<>(clingers.keySet()), new ArrayList<>(clingers.values()))) {
                clingers.clear();
                return;
            }
            throwOff(lostSpeed);
            hit();
            int full = Math.max(1, IntegrationConfig.VEHICLE_MAX_CLINGERS.get());
            hull.slow(IntegrationConfig.VEHICLE_MAX_SLOWDOWN.get() * Math.min(1, clingers.size() / (double) full), freeSpeed);
        }
        if (isMoving()) lastMoved = age;
        if (age % CHASE_INTERVAL_TICKS == 0) {
            if (age - lastMoved > PARKED_TICKS || hull.isHeardAlready() || !IntegrationConfig.VEHICLE_CHASE.get()) chase.end();
            else if (lastMoved > 0) chase.hear(age);
        }
        if (!wanted) return;
        if (isMoving() && age % NOISE_INTERVAL_TICKS == 0 && !hull.isHeardAlready()) makeNoise();
        if (age % BOARD_INTERVAL_TICKS == 0 && places.isDone()) board();
    }

    /** Works out how the vehicle moved since the last tick. Returns how much speed it lost at once. */
    private double follow() {
        if (middle == null) middle = hull.toLocal(hull.bounds().getCenter());
        Vec3 center = hull.toWorld(middle);
        float yaw = hull.toWorldYaw(0);
        double before = velocity.length();
        if (lastCenter != null) {
            velocity = center.subtract(lastCenter);
            turn = Math.toRadians(Mth.wrapDegrees(yaw - lastYaw));
        }
        lastCenter = center;
        lastYaw = yaw;
        freeSpeed = Math.max(velocity.horizontalDistance(), clingers.isEmpty() ? freeSpeed * FORGET_SPEED : freeSpeed);
        return before - velocity.length();
    }

    private boolean hasPlayerAboard() {
        for (Player player : hull.level().players()) {
            if (!player.isSpectator() && hull.carries(player)) return true;
        }
        return false;
    }

    private void makeNoise() {
        double range = IntegrationConfig.VEHICLE_NOISE_RANGE.get();
        if (range <= 0) return;
        ServerLevel level = hull.level();
        SoundTracker.addSound(null, BlockPos.containing(whereItWillBe()), level.dimension().location().toString(),
                range, NOISE_WEIGHT, NOISE_INTERVAL_TICKS - 1, SOUND_ID);
    }

    /** Assumes that it goes on turning the way it does now, as a train in a bend does. */
    private Vec3 whereItWillBe() {
        Vec3 at = lastCenter, step = velocity;
        for (int i = 0; i < LEAD_TICKS; i++) {
            at = at.add(step);
            step = step.yRot((float) -turn);
        }
        return at;
    }

    private void board() {
        int room = IntegrationConfig.VEHICLE_MAX_CLINGERS.get() - clingers.size() - leaps.size();
        if (room <= 0 || velocity.length() * 20 > IntegrationConfig.VEHICLE_GRAB_MAX_SPEED.get()) return;
        List<Mob> near = hull.level().getEntitiesOfClass(Mob.class, hull.bounds().inflate(JUMP_SIDEWAYS, JUMP_UP, JUMP_SIDEWAYS), this::wantsOn);
        near.sort(Comparator.comparingDouble(mob -> mob.distanceToSqr(lastCenter)));
        int left = Math.min(room, BOARD_PER_ROUND);
        for (Mob mob : near) {
            if (left == 0) return;
            if (jump(mob)) left--;
        }
    }

    private boolean wantsOn(Mob mob) {
        if (!SwarmMobs.isFree(mob) || VehicleSwarms.justFellOff(mob)) return false;
        LivingEntity target = mob.getTarget();
        return target == null ? isMoving() : hull.carries(target);
    }

    private boolean jump(Mob mob) {
        List<HullGrips.Grip> taken = new ArrayList<>(clingers.values());
        for (Leap leap : leaps) taken.add(leap.to);
        Vec3 ahead = velocity.scale(LEAP_TICKS);
        HullGrips.Grip place = places.nearest(hull.toLocal(mob.position()), taken, grip -> {
            Vec3 feet = hull.toWorld(grip.feet());
            Vec3 way = feet.subtract(mob.position());
            return way.y <= JUMP_UP && way.y >= JUMP_DOWN && way.horizontalDistance() <= JUMP_SIDEWAYS
                    && !isInBlocks(mob, feet, DRAGGING_LEGS) && !isInBlocks(mob, feet.add(ahead), DRAGGING_LEGS)
                    && isWayClear(mob, feet, grip.roof());
        });
        if (place == null) return false;
        CraftGripEntity grip = new CraftGripEntity(ModEntities.CRAFT_GRIP.get(), hull.level());
        grip.moveTo(mob.getX(), mob.getY(), mob.getZ(), mob.getYRot(), 0);
        if (!hull.level().addFreshEntity(grip)) return false;
        if (!mob.startRiding(grip, true)) {
            grip.discard();
            return false;
        }
        leaps.add(new Leap(grip, place));
        return true;
    }

    /** Whether the jump passes by the hull and its wheels instead of through them. */
    private boolean isWayClear(Mob mob, Vec3 feet, boolean roof) {
        Vec3 end = feet.add(velocity.scale(LEAP_TICKS));
        for (int tick = 1; tick <= LEAP_TICKS; tick++) {
            Vec3 moved = velocity.scale(tick);
            Vec3 at = onTheWay(mob.position(), end, tick / (double) LEAP_TICKS, roof);
            if (!places.hasRoom(hull.toLocal(at.subtract(moved)), mob.getBbWidth(), mob.getBbHeight())) return false;
        }
        return true;
    }

    /** To the roof it goes up first, then over the edge. */
    private static Vec3 onTheWay(Vec3 from, Vec3 to, double progress, boolean roof) {
        double across = roof ? progress * progress : progress;
        double up = roof ? Math.sin(Math.min(1, progress * 1.5) * Math.PI / 2) : progress;
        return new Vec3(Mth.lerp(across, from.x, to.x), Mth.lerp(up, from.y, to.y) + Math.sin(progress * Math.PI) * LEAP_ARC,
                Mth.lerp(across, from.z, to.z));
    }

    /** Returns true once it is over, whether the mob got there or not. */
    private boolean advance(Leap leap) {
        if (leap.grip.isRemoved() || riderOf(leap.grip) == null) return true;
        double progress = ++leap.ticks / (double) LEAP_TICKS;
        Vec3 to = hull.toWorld(leap.to.feet());
        if (progress < 1) {
            Vec3 at = onTheWay(leap.from, to.add(velocity.scale(LEAP_TICKS - leap.ticks)), progress, leap.to.roof());
            leap.grip.setPos(at.x, at.y, at.z);
            leap.grip.setYRot(Mth.rotLerp((float) progress, leap.grip.getYRot(), hull.toWorldYaw(leap.to.yaw())));
            return false;
        }
        leap.grip.setOnRoof(leap.to.roof());
        hull.place(leap.grip, leap.to);
        clingers.put(leap.grip, leap.to);
        return true;
    }

    private void throwOff(double lostSpeed) {
        var random = hull.level().random;
        boolean crash = lostSpeed > CRASH;
        boolean hardTurn = velocity.length() * Math.abs(turn) > HARD_TURN;
        boolean checkBlocks = age % SCRAPE_CHECK_TICKS == 0 && isMoving();
        boolean checkHolds = age % HOLD_CHECK_TICKS == 0;
        if (!crash && !hardTurn && !checkBlocks && !checkHolds) return;
        for (CraftGripEntity grip : List.copyOf(clingers.keySet())) {
            Mob mob = riderOf(grip);
            HullGrips.Grip place = clingers.get(grip);
            if (crash && random.nextFloat() < CRASH_ODDS || hardTurn && random.nextInt(TURN_ODDS) == 0
                    || checkBlocks && isInBlocks(mob, hull.toWorld(place.feet()), DRAGGING_LEGS)
                    || checkHolds && hull.shape(place.hold()).isEmpty()) letGo(grip);
        }
    }

    private void hit() {
        for (CraftGripEntity grip : clingers.keySet()) {
            if ((age + grip.getId()) % HIT_INTERVAL_TICKS != 0) continue;
            Mob mob = riderOf(grip);
            for (Player player : hull.level().players()) {
                if (!hull.carries(player) || !mob.canAttack(player) || mob.getEyePosition().distanceTo(player.getEyePosition()) > HIT_REACH) continue;
                mob.swing(InteractionHand.MAIN_HAND);
                mob.doHurtTarget(player);
                break;
            }
        }
    }

    /** Drops a mob with the speed it had while hanging on. */
    void letGo(CraftGripEntity grip) {
        Mob mob = riderOf(grip);
        clingers.remove(grip);
        leaps.removeIf(leap -> leap.grip == grip);
        grip.discard();
        if (mob == null) return;
        VehicleSwarms.fellOff(mob);
        mob.setDeltaMovement(velocity);
        mob.hasImpulse = true;
    }

    void release() {
        chase.end();
        for (CraftGripEntity grip : List.copyOf(clingers.keySet())) letGo(grip);
        for (Leap leap : List.copyOf(leaps)) letGo(leap.grip);
    }

    private static Mob riderOf(CraftGripEntity grip) {
        return grip.getFirstPassenger() instanceof Mob mob && mob.isAlive() ? mob : null;
    }

    /** Only blocks of the world count, not those of the vehicle itself. */
    private boolean isInBlocks(Mob mob, Vec3 feet, double legs) {
        AABB whole = mob.getDimensions(mob.getPose()).makeBoundingBox(feet).deflate(0.1, 0, 0.1);
        AABB body = whole.setMinY(whole.minY + legs);
        ServerLevel level = hull.level();
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(body.minX, body.minY, body.minZ), BlockPos.containing(body.maxX, body.maxY, body.maxZ))) {
            var shape = level.getBlockState(pos).getCollisionShape(level, pos);
            if (shape.isEmpty()) continue;
            for (AABB box : shape.toAabbs()) {
                if (box.move(pos).intersects(body)) return true;
            }
        }
        return false;
    }
}
