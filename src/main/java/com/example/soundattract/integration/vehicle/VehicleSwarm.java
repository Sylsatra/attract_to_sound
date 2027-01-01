package com.example.soundattract.integration.vehicle;

import com.example.soundattract.config.separate.IntegrationConfig;
import com.example.soundattract.integration.aeronautics.CraftGripEntity;
import com.example.soundattract.registration.ModEntities;
import com.example.soundattract.tracking.SoundTracker;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

final class VehicleSwarm {
    static final String SOUND_ID = "soundattract:vehicle";
    private static final int NOISE_INTERVAL_TICKS = 20;
    static final double NOISE_WEIGHT = 8;
    private static final int LEAD_TICKS = 50;
    private static final double MOVING = 0.05;

    private static final int CHASE_INTERVAL_TICKS = 10;
    private static final int PARKED_TICKS = 160;

    private static final double FORGET_SPEED = 0.98;

    private static final int BOARD_INTERVAL_TICKS = 5;
    private static final int BOARD_PER_ROUND = 2;
    private static final double JUMP_SIDEWAYS = 3;
    private static final double JUMP_UP = 3;
    private static final double JUMP_DOWN = -1.5;
    private static final int LEAP_TICKS = 7;
    private static final double LEAP_ARC = 0.6;

    private static final double HARD_TURN = 0.035;
    private static final int TURN_ODDS = 12;
    private static final double CRASH = 0.25;
    private static final float CRASH_ODDS = 0.6F;
    private static final int SCRAPE_CHECK_TICKS = 3;
    private static final double DRAGGING_LEGS = 0.6;
    private static final int HOLD_CHECK_TICKS = 10;

    private static final int CLIMB_INTERVAL_TICKS = 10;
    private static final int CLIMB_ODDS = 5;
    private static final int CLIMB_TICKS = 32;
    private static final double CLIMB_REACH = 2.4;
    private static final double CLIMB_LEAST = 0.4;
    private static final int HUNT_ODDS = 2;
    private static final double CREEP_DOWN = -1.5;
    private static final double OFF_ROOF_DOWN = -3.2;
    private static final double HUNT_REACH = 3.6;
    private static final double PREY_RANGE = 8;

    private static final int HIT_INTERVAL_TICKS = 20;
    private static final double HIT_REACH = 2.6;
    private static final double STRIKE_REACH = 3;
    private static final int SETTLE_TICKS = 20;
    private static final double SIGHT_STEP = 0.08;
    private static final double ARMS_UP = 0.6;

    private static final class Leap {
        final CraftGripEntity grip;
        final Vec3 from;
        final HullGrips.Grip to;
        final int length;
        final double arc;
        int ticks;

        Leap(CraftGripEntity grip, HullGrips.Grip to, int length, double arc) {
            this.grip = grip;
            this.from = grip.position();
            this.to = to;
            this.length = length;
            this.arc = arc;
        }
    }

    private static final class Climb {
        final CraftGripEntity grip;
        final HullGrips.Grip from, to;
        int ticks;

        Climb(CraftGripEntity grip, HullGrips.Grip from, HullGrips.Grip to) {
            this.grip = grip;
            this.from = from;
            this.to = to;
        }
    }

    private static final class Strike {
        final LivingEntity victim;
        int ticks;

        Strike(LivingEntity victim) {
            this.victim = victim;
        }
    }

    final VehicleHull hull;
    final VehicleChase chase;
    private int lastMoved;
    private final Map<CraftGripEntity, HullGrips.Grip> clingers = new LinkedHashMap<>();
    private final Map<CraftGripEntity, Climb> climbs = new LinkedHashMap<>();
    private final Map<CraftGripEntity, Strike> strikes = new LinkedHashMap<>();
    private final List<Leap> leaps = new ArrayList<>();
    private final Map<Flight, HullGrips.Grip> flights = new LinkedHashMap<>();
    private boolean over;
    private HullGrips places;
    private Vec3 middle;
    private Vec3 lastCenter;
    private float lastYaw;
    private Vec3 velocity = Vec3.ZERO;
    private double turn;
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

    boolean isVehicle() {
        return places != null && places.isVehicle();
    }

    Vec3 velocity() {
        return velocity;
    }

    boolean holds(CraftGripEntity grip) {
        return clingers.containsKey(grip) || leaps.stream().anyMatch(leap -> leap.grip == grip)
                || flights.keySet().stream().anyMatch(flight -> flight.grip() == grip);
    }

    void tick() {
        age++;
        double lostSpeed = follow();
        clingers.keySet().removeIf(grip -> grip.isRemoved() || riderOf(grip) == null);
        boolean wanted = isMoving() || hasPlayerAboard();
        if (wanted && places == null) places = new HullGrips(hull);
        if (places != null && !places.isDone()) places.step();
        if (!flights.isEmpty()) followThrown();
        for (Leap leap : List.copyOf(leaps)) {
            if (advance(leap)) leaps.remove(leap);
        }
        if (!clingers.isEmpty()) {
            if (climbs.isEmpty() && hull.handOver(new ArrayList<>(clingers.keySet()), new ArrayList<>(clingers.values()))) {
                clingers.clear();
                return;
            }
            throwOff(lostSpeed);
            climbHigher();
            hit();
            int full = Math.max(1, IntegrationConfig.VEHICLE_MAX_CLINGERS.get());
            hull.slow(IntegrationConfig.VEHICLE_MAX_SLOWDOWN.get() * Math.min(1, clingers.size() / (double) full), freeSpeed);
        }
        if (!isVehicle()) return;
        if (isMoving()) lastMoved = age;
        if (age % CHASE_INTERVAL_TICKS == 0) {
            if (age - lastMoved > PARKED_TICKS || hull.isHeardAlready() || !IntegrationConfig.VEHICLE_CHASE.get()) chase.end();
            else if (lastMoved > 0) chase.hear(age);
        }
        if (!wanted) return;
        if (isMoving() && age % NOISE_INTERVAL_TICKS == 0 && !hull.isHeardAlready()) makeNoise();
        if (age % BOARD_INTERVAL_TICKS == 0 && hull.isUpright()) board();
    }

    private double follow() {
        if (middle == null || !hull.bounds().contains(hull.toWorld(middle))) {
            middle = hull.toLocal(hull.bounds().getCenter());
            lastCenter = null;
        }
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

    private Vec3 whereItWillBe() {
        Vec3 at = lastCenter, step = velocity;
        for (int i = 0; i < LEAD_TICKS; i++) {
            at = at.add(step);
            step = step.yRot((float) -turn);
        }
        return at;
    }

    private void board() {
        int room = IntegrationConfig.VEHICLE_MAX_CLINGERS.get() - clingers.size() - leaps.size() - flights.size();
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
        List<HullGrips.Grip> taken = taken();
        Vec3 ahead = velocity.scale(LEAP_TICKS);
        Predicate<HullGrips.Grip> isInJumpRange = grip -> {
            Vec3 feet = hull.riderFeet(grip.feet(), mob.getEyeHeight());
            Vec3 way = feet.subtract(mob.position());
            return way.y <= JUMP_UP && way.y >= JUMP_DOWN && way.horizontalDistance() <= JUMP_SIDEWAYS
                    && !isInBlocks(mob, feet, DRAGGING_LEGS) && !isInBlocks(mob, feet.add(ahead), DRAGGING_LEGS)
                    && isWayClear(mob, feet, grip.roof());
        };
        Vec3 from = hull.toLocal(mob.position());
        LivingEntity prey = nearestPrey(mob);
        HullGrips.Grip place = prey == null ? null
                : places.nearest(from, taken, HullGrips.ROOF_LAST, hull.level().random, grip -> canReachFrom(grip, mob, prey) && isInJumpRange.test(grip));
        if (place == null) place = places.nearest(from, taken, HullGrips.ROOF_LAST, hull.level().random, isInJumpRange);
        return place != null && leap(mob, place, LEAP_TICKS, LEAP_ARC);
    }

    private boolean leap(Mob mob, HullGrips.Grip place, int length, double arc) {
        CraftGripEntity grip = new CraftGripEntity(ModEntities.CRAFT_GRIP.get(), hull.level());
        grip.moveTo(mob.getX(), mob.getY(), mob.getZ(), mob.getYRot(), 0);
        if (!hull.level().addFreshEntity(grip)) return false;
        if (!mob.startRiding(grip, true)) {
            grip.discard();
            return false;
        }
        leaps.add(new Leap(grip, place, length, arc));
        return true;
    }

    boolean canBeThrownAt() {
        return isVehicle() && hull.isUpright() && (isMoving() || hasPlayerAboard())
                && clingers.size() + leaps.size() + flights.size() < IntegrationConfig.VEHICLE_MAX_CLINGERS.get()
                && velocity.length() * 20 <= IntegrationConfig.VEHICLE_GRAB_MAX_SPEED.get();
    }

    HullGrips.Grip roofNear(Vec3 from) {
        return places.nearest(hull.toLocal(from), taken(), 0, hull.level().random, HullGrips.Grip::roof);
    }

    Vec3 center() {
        return lastCenter;
    }

    boolean isOver() {
        return over;
    }

    boolean launch(Mob mob, Vec3 from, ThrowArc arc, HullGrips.Grip place) {
        if (!HullGrips.isFree(place, taken())) return false;
        Flight flight = Flight.start(hull.level(), mob, from, arc);
        if (flight == null) return false;
        flights.put(flight, place);
        return true;
    }

    private void followThrown() {
        flights.entrySet().removeIf(entry -> {
            CraftGripEntity grip = entry.getKey().grip();
            HullGrips.Grip place = entry.getValue();
            Flight.State state = entry.getKey().tick(hull.riderFeet(place.feet(), entry.getKey().mob().getEyeHeight()), velocity, hull.toWorldYaw(place.yaw()));
            if (state == Flight.State.ARRIVED) settle(grip, place);
            return state != Flight.State.FLYING;
        });
    }

    private void settle(CraftGripEntity grip, HullGrips.Grip place) {
        grip.setOnRoof(place.roof(), place.atWall(), hull.state(place.hold()));
        grip.setDrop(place.drop());
        hull.place(grip, place);
        clingers.put(grip, place);
    }

    private List<HullGrips.Grip> taken() {
        List<HullGrips.Grip> taken = new ArrayList<>(clingers.values());
        for (Leap leap : leaps) taken.add(leap.to);
        taken.addAll(flights.values());
        return taken;
    }

    private boolean isWayClear(Mob mob, Vec3 feet, boolean roof) {
        Vec3 end = feet.add(velocity.scale(LEAP_TICKS));
        for (int tick = 1; tick <= LEAP_TICKS; tick++) {
            Vec3 moved = velocity.scale(tick);
            Vec3 at = onTheWay(mob.position(), end, tick / (double) LEAP_TICKS, roof, LEAP_ARC);
            if (!places.hasRoom(hull.toLocal(at.subtract(moved)), mob.getBbWidth(), mob.getBbHeight())) return false;
        }
        return true;
    }

    private static Vec3 onTheWay(Vec3 from, Vec3 to, double progress, boolean roof, double arc) {
        double across = roof ? progress * progress : progress;
        double up = roof ? Math.sin(Math.min(1, progress * 1.5) * Math.PI / 2) : progress;
        return new Vec3(Mth.lerp(across, from.x, to.x), Mth.lerp(up, from.y, to.y) + Math.sin(progress * Math.PI) * arc,
                Mth.lerp(across, from.z, to.z));
    }

    private boolean advance(Leap leap) {
        Mob mob = riderOf(leap.grip);
        if (leap.grip.isRemoved() || mob == null) return true;
        double progress = ++leap.ticks / (double) leap.length;
        Vec3 to = hull.riderFeet(leap.to.feet(), mob.getEyeHeight());
        if (progress < 1) {
            Vec3 at = onTheWay(leap.from, to.add(velocity.scale(leap.length - leap.ticks)), progress, leap.to.roof(), leap.arc);
            leap.grip.setPos(at.x, at.y, at.z);
            leap.grip.setYRot(Mth.rotLerp((float) progress, leap.grip.getYRot(), hull.toWorldYaw(leap.to.yaw())));
            return false;
        }
        settle(leap.grip, leap.to);
        return true;
    }

    private void climbHigher() {
        climbs.values().removeIf(this::advance);
        if (age % CLIMB_INTERVAL_TICKS != 0 || !places.isDone()) return;
        for (CraftGripEntity grip : List.copyOf(clingers.keySet())) {
            HullGrips.Grip now = clingers.get(grip);
            if (climbs.containsKey(grip) || strikes.containsKey(grip)) continue;
            Mob mob = riderOf(grip);
            LivingEntity prey = nearestPrey(mob);
            if (now.roof() && prey == null) continue;
            if (hull.level().random.nextInt(prey == null ? CLIMB_ODDS : HUNT_ODDS) != 0 || prey != null && victimOf(mob) != null) continue;
            HullGrips.Grip next = prey == null ? null : findPlace(mob, now, HUNT_REACH, now.roof() ? OFF_ROOF_DOWN : CREEP_DOWN, place -> canReachFrom(place, mob, prey));
            if (next == null && now.roof()) continue;
            if (next == null) next = findPlace(mob, now, CLIMB_REACH, CLIMB_LEAST, place -> true);
            if (next == null && prey != null) next = findPlace(mob, now, CLIMB_REACH, CREEP_DOWN, place -> true);
            if (next == null) continue;
            clingers.put(grip, next);
            if (now.roof()) grip.setOnRoof(false, false, hull.state(now.hold()));
            climbs.put(grip, new Climb(grip, now, next));
            grip.setClimbing(true);
        }
    }

    private HullGrips.Grip findPlace(Mob mob, HullGrips.Grip now, double reach, double least, Predicate<HullGrips.Grip> wanted) {
        List<HullGrips.Grip> taken = taken();
        taken.remove(now);
        return places.nearest(now.feet().add(0, CLIMB_REACH / 2, 0), taken, HullGrips.ROOF_LAST, hull.level().random, place -> {
            Vec3 way = place.feet().subtract(now.feet());
            if (place.equals(now) || way.y < least || way.length() > reach || !wanted.test(place)
                    || isInBlocks(mob, hull.toWorld(place.feet()), DRAGGING_LEGS)) return false;
            for (double progress = 0.25; progress < 1; progress += 0.25) {
                if (!places.hasRoom(climbing(now, place, progress), mob.getBbWidth(), mob.getBbHeight())) return false;
            }
            return true;
        });
    }

    private boolean canReachFrom(HullGrips.Grip place, Mob mob, LivingEntity prey) {
        Vec3 eyes = hull.riderFeet(place.feet(), mob.getEyeHeight()).add(0, mob.getEyeHeight(), 0);
        return eyes.distanceTo(prey.getEyePosition()) <= HIT_REACH && isWithinArmsReach(eyes, prey);
    }

    private static Vec3 climbing(HullGrips.Grip from, HullGrips.Grip to, double progress) {
        if (from.roof() && !to.roof()) return climbing(to, from, 1 - progress);
        double up = to.roof() ? Math.min(1, progress * 1.5) : progress;
        double across = to.roof() ? Math.max(0, progress * 3 - 2) : progress;
        return new Vec3(Mth.lerp(across, from.feet().x, to.feet().x), Mth.lerp(up, from.feet().y, to.feet().y),
                Mth.lerp(across, from.feet().z, to.feet().z));
    }

    private boolean advance(Climb climb) {
        if (climb.grip.isRemoved() || !clingers.containsKey(climb.grip)) return true;
        double progress = Math.min(1, ++climb.ticks / (double) CLIMB_TICKS);
        hull.place(climb.grip, progress == 1 ? climb.to : new HullGrips.Grip(climbing(climb.from, climb.to, progress),
                Mth.rotLerp((float) progress, climb.from.yaw(), climb.to.yaw()), climb.to.hold(), false, climb.to.drop()));
        if (progress < 1) return false;
        climb.grip.setClimbing(false);
        climb.grip.setOnRoof(climb.to.roof(), climb.to.atWall(), hull.state(climb.to.hold()));
        climb.grip.setDrop(climb.to.drop());
        return true;
    }

    private void throwOff(double lostSpeed) {
        for (CraftGripEntity grip : List.copyOf(clingers.keySet())) if (grip.isPressedDown()) letGo(grip);
        var random = hull.level().random;
        boolean crash = lostSpeed > CRASH;
        boolean hardTurn = velocity.length() * Math.abs(turn) > HARD_TURN;
        boolean checkBlocks = age % SCRAPE_CHECK_TICKS == 0;
        boolean checkHolds = age % HOLD_CHECK_TICKS == 0;
        if (!crash && !hardTurn && !checkBlocks && !checkHolds) return;
        for (CraftGripEntity grip : List.copyOf(clingers.keySet())) {
            Mob mob = riderOf(grip);
            HullGrips.Grip place = clingers.get(grip);
            if (checkBlocks && !hull.isUpright() || crash && random.nextFloat() < CRASH_ODDS || hardTurn && random.nextInt(TURN_ODDS) == 0
                    || checkBlocks && isInBlocks(mob, mob.position(), DRAGGING_LEGS)
                    || checkHolds && hull.shape(place.hold()).isEmpty()) letGo(grip);
        }
    }

    private void hit() {
        strikes.entrySet().removeIf(entry -> advance(entry.getKey(), entry.getValue()));
        for (CraftGripEntity grip : clingers.keySet()) {
            if ((age + grip.getId()) % HIT_INTERVAL_TICKS != 0 || grip.tickCount < SETTLE_TICKS
                    || climbs.containsKey(grip) || strikes.containsKey(grip)) continue;
            Mob mob = riderOf(grip);
            LivingEntity victim = victimOf(mob);
            if (victim == null) continue;
            mob.swing(InteractionHand.MAIN_HAND);
            grip.setVictim(victim.getId());
            strikes.put(grip, new Strike(victim));
        }
    }

    private boolean advance(CraftGripEntity grip, Strike strike) {
        Mob mob = riderOf(grip);
        if (mob == null || !clingers.containsKey(grip)) return true;
        if (++strike.ticks == CraftGripEntity.STRIKE_LANDS_TICKS && canReach(mob, strike.victim)) mob.doHurtTarget(strike.victim);
        if (strike.ticks < CraftGripEntity.STRIKE_TICKS) return false;
        grip.setVictim(-1);
        return true;
    }

    private boolean canReach(Mob mob, LivingEntity victim) {
        return isPrey(mob, victim) && mob.getEyePosition().distanceTo(victim.getEyePosition()) <= STRIKE_REACH
                && hull.carries(victim) && isWithinArmsReach(mob, victim);
    }

    private LivingEntity victimOf(Mob mob) {
        LivingEntity nearest = null;
        double least = HIT_REACH;
        for (LivingEntity other : hull.level().getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(HIT_REACH), other -> isPrey(mob, other))) {
            double distance = mob.getEyePosition().distanceTo(other.getEyePosition());
            if (distance > least || !hull.carries(other) || !isWithinArmsReach(mob, other)) continue;
            nearest = other;
            least = distance;
        }
        return nearest;
    }

    private LivingEntity nearestPrey(Mob mob) {
        LivingEntity nearest = null;
        for (LivingEntity other : hull.level().getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(PREY_RANGE), other -> isPrey(mob, other))) {
            if (hull.carries(other) && (nearest == null || other.distanceToSqr(mob) < nearest.distanceToSqr(mob))) nearest = other;
        }
        return nearest;
    }

    boolean isWithinArmsReach(Mob mob, LivingEntity other) {
        return isWithinArmsReach(mob.getEyePosition(), other);
    }

    private boolean isWithinArmsReach(Vec3 eyes, LivingEntity other) {
        for (Vec3 to : new Vec3[]{other.getEyePosition(), other.getBoundingBox().getCenter()}) {
            if (isWayOpen(eyes, to) || isWayOpen(eyes, eyes.add(0, ARMS_UP, 0)) && isWayOpen(eyes.add(0, ARMS_UP, 0), to)) return true;
        }
        return false;
    }

    private boolean isWayOpen(Vec3 fromInWorld, Vec3 toInWorld) {
        Vec3 from = hull.toLocal(fromInWorld), to = hull.toLocal(toInWorld);
        int steps = (int) Math.ceil(from.distanceTo(to) / SIGHT_STEP);
        for (int i = 0; i <= steps; i++) {
            Vec3 at = from.lerp(to, i / (double) Math.max(1, steps));
            BlockPos pos = BlockPos.containing(at);
            for (AABB box : hull.shape(pos).toAabbs()) {
                if (box.move(pos).contains(at)) return false;
            }
        }
        return true;
    }

    private static boolean isPrey(Mob mob, LivingEntity other) {
        boolean isWanted = other instanceof Player || other == mob.getTarget()
                || other instanceof AbstractVillager && (mob instanceof Zombie || mob instanceof Raider);
        return isWanted && other.isAlive() && !other.isSpectator() && mob.canAttack(other);
    }

    void letGo(CraftGripEntity grip) {
        Mob mob = riderOf(grip);
        clingers.remove(grip);
        climbs.remove(grip);
        strikes.remove(grip);
        leaps.removeIf(leap -> leap.grip == grip);
        grip.discard();
        if (mob == null) return;
        VehicleSwarms.fellOff(mob);
        mob.setDeltaMovement(velocity);
        mob.hasImpulse = true;
    }

    void release() {
        over = true;
        flights.keySet().forEach(Flight::cancel);
        flights.clear();
        chase.end();
        for (CraftGripEntity grip : List.copyOf(clingers.keySet())) letGo(grip);
        for (Leap leap : List.copyOf(leaps)) letGo(leap.grip);
    }

    private static Mob riderOf(CraftGripEntity grip) {
        return grip.getFirstPassenger() instanceof Mob mob && mob.isAlive() ? mob : null;
    }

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
