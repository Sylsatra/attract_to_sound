package com.example.soundattract.integration.aeronautics;

import com.example.soundattract.config.separate.IntegrationConfig;
import com.example.soundattract.integration.vehicle.Flight;
import com.example.soundattract.integration.vehicle.ThrowArc;
import com.example.soundattract.registration.ModEntities;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.physics.mass.MassData;
import dev.ryanhcode.sable.physics.config.dimension_physics.DimensionPhysicsData;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

final class CraftSwarm {
    private static final double GRIP_SPACING = 0.8;
    private static final double GRIP_PICKINESS = 2.5;
    private static final int CLIMB_INTERVAL_TICKS = 10;
    private static final int CLIMB_ODDS = 5;
    private static final int CLIMB_TICKS = 32;
    private static final double CLIMB_REACH = 2.4;
    private static final double CLIMB_LEAST = 0.4;
    private static final double CLIMBER_WIDTH = 0.5;
    private static final double CLIMBER_HEIGHT = 1.8;
    private static final double GRAB_SPEED_MARGIN = 1.2;
    static final int MIN_GRAB_DELAY = 6;
    static final int MAX_GRAB_DELAY = 14;
    private static final int PATIENCE_TICKS = 100;
    private static final double FLING_SPIN = 1.25;
    private static final int FLING_ODDS = 40;
    private static final double FALLING = -4;
    private static final double HARD_LANDING = 2.5;
    private static final double HARD_HIT = 8;
    private static final double ROTOR_STRIKE = 4;
    private static final int GOING_DOWN_TICKS = 200;
    private static final double LEAVING_SPEED = 1;
    private static final int HOLD_CHECK_TICKS = 5;
    private static final double REGRIP_DISTANCE = 3;
    private static final double SHORT_REGRIP = 1;
    private static final int REGRIP_TICKS_PER_BLOCK = 7;
    private static final int BREAK_ODDS = 40;
    private static final int AWAIT_TICKS = 20;
    private static final int CHAIN_ODDS = 3;
    private static final double CHAINED_WIDTH = 0.4;

    private final ServerSubLevel craft;
    /** Plot space. */
    private final Vec3 approach;
    private HullGripScanner scanner;
    private HullGripScanner rescan;
    private final Map<Flight, GripSelector.Grip> flights = new HashMap<>();
    private long awaitedUntil;
    private final List<Leap> leaps = new ArrayList<>();
    private final Map<CraftGripEntity, BlockPos> holds = new HashMap<>();
    private final Map<CraftGripEntity, CraftBreaker> breaking = new HashMap<>();
    private int waitTicks;
    private final List<CraftGripEntity> grips = new ArrayList<>();
    private static final class Climb {
        final CraftGripEntity grip;
        final Vec3 from;
        final float yaw;
        final GripSelector.Grip to;
        final int duration;
        int ticks;

        Climb(CraftGripEntity grip, Vec3 from, float yaw, GripSelector.Grip to, int duration) {
            this.grip = grip;
            this.from = from;
            this.yaw = yaw;
            this.to = to;
            this.duration = duration;
        }
    }

    private final Map<CraftGripEntity, Climb> climbs = new HashMap<>();
    private final MobChains chains = new MobChains();
    private final List<GripSelector.Grip> reserved = new ArrayList<>();
    private final Vector3d gripSum = new Vector3d();
    private SwarmPile pile;
    private int outOfReachTicks;
    private boolean wasFalling;
    private double lastFallSpeed;
    private final Vector3d lastVelocity = new Vector3d();
    private final Vector3d lastSpin = new Vector3d();
    private boolean wasHeld;
    private Vec3 crashSite;
    private long goingDownUntil;
    private int pendingSpawns;
    private int grabDelay;
    private int dragTicks;

    private final Vector3d point = new Vector3d();
    private final Vector3d impulse = new Vector3d();
    private final Vector3d spin = new Vector3d();
    private final Vector3d gravity = new Vector3d();

    CraftSwarm(ServerSubLevel craft, Vec3 approachInWorld) {
        this.craft = craft;
        this.approach = craft.logicalPose().transformPositionInverse(approachInWorld);
        this.scanner = new HullGripScanner(craft);
    }

    ServerSubLevel craft() {
        return craft;
    }

    boolean holds(CraftGripEntity grip) {
        return grips.contains(grip);
    }

    MobChains chains() {
        return chains;
    }

    int clingers() {
        return grips.size();
    }

    boolean isFinished() {
        return hasCrashed() || craft.isRemoved() || (grips.isEmpty() && pendingSpawns == 0 && pile == null && flights.isEmpty() && leaps.isEmpty()
                && craft.getLevel().getGameTime() > Math.max(awaitedUntil, goingDownUntil));
    }

    boolean hasCrashed() {
        return crashSite != null;
    }

    Vec3 crashSite() {
        return crashSite;
    }

    SwarmPile pile() {
        return pile;
    }

    void startPile(SwarmPile newPile, int arrival) {
        pile = newPile;
        waitTicks = arrival;
        outOfReachTicks = 0;
    }

    /** Grips are not saved, so riders must dismount before their chunk unloads. */
    boolean isInLoadedArea() {
        Vector3d center = craft.boundingBox().center(new Vector3d());
        return craft.getLevel().isPositionEntityTicking(BlockPos.containing(center.x, center.y, center.z))
                && (pile == null || craft.getLevel().isPositionEntityTicking(BlockPos.containing(pile.base())));
    }

    void spawnClingers(int count) {
        pendingSpawns += count;
    }

    void tick() {
        if (grips.removeIf(grip -> grip.isRemoved() || !(grip.getFirstPassenger() instanceof Mob mob) || !mob.isAlive())) {
            holds.keySet().retainAll(grips);
            chains.keepOnly(grips);
            recount();
        }
        dragTicks = grips.isEmpty() ? 0 : dragTicks + 1;
        if (grips.isEmpty()) {
            stopBreaking();
            if (craft.getLevel().getGameTime() < goingDownUntil) {
                noticeCrash();
                if (hasCrashed()) return;
            } else {
                wasHeld = false;
            }
        }
        if (!grips.isEmpty()) {
            noticeCrash();
            if (hasCrashed()) return;
            flingOff();
            checkHolds();
            climbHigher();
            breakHull();
        }
        if (rescan != null) {
            rescan.step(HullGripScanner.BLOCKS_PER_TICK);
            if (rescan.isDone()) {
                scanner = rescan;
                rescan = null;
            }
        }
        if (!scanner.isDone() && craft.getLevel().getGameTime() <= awaitedUntil) scanner.step(HullGripScanner.BLOCKS_PER_TICK);
        if (!flights.isEmpty()) followThrown();
        leaps.removeIf(leap -> leap.tick(this));
        if (pile != null) tickPile();
        if (pendingSpawns == 0) return;
        if (!scanner.isDone()) {
            scanner.step(HullGripScanner.BLOCKS_PER_TICK);
        } else if (--grabDelay <= 0) {
            pendingSpawns--;
            var random = craft.getLevel().random;
            grabDelay = random.nextIntBetweenInclusive(MIN_GRAB_DELAY, MAX_GRAB_DELAY);
            Vec3 start = craft.logicalPose().transformPosition(approach);
            Mob mob = EntityType.ZOMBIE.create(craft.getLevel());
            if (mob == null) return;
            mob.moveTo(start.x, start.y, start.z, random.nextFloat() * 360, 0);
            mob.finalizeSpawn(craft.getLevel(), craft.getLevel().getCurrentDifficultyAt(mob.blockPosition()),
                    MobSpawnType.COMMAND, null);
            mob.setBaby(false);
            if (!craft.getLevel().addFreshEntity(mob)) return;
            if (!attach(mob)) {
                mob.discard();
                pendingSpawns = 0;
            }
        }
    }

    void awaitThrow() {
        awaitedUntil = craft.getLevel().getGameTime() + AWAIT_TICKS;
    }

    GripSelector.Grip holdNear(Vec3 fromInWorld) {
        return scanner.isDone() ? freeGrip(craft.logicalPose().transformPositionInverse(fromInWorld), grip -> true) : null;
    }

    Vec3 speedOf(GripSelector.Grip place) {
        var com = craft.logicalPose().position();
        Vec3 at = toWorld(place.feet());
        Vector3d speed = new Vector3d(craft.latestAngularVelocity).cross(at.x - com.x(), at.y - com.y(), at.z - com.z())
                .add(craft.latestLinearVelocity).div(20);
        return new Vec3(speed.x, speed.y, speed.z);
    }

    boolean launch(Mob mob, Vec3 from, ThrowArc arc, GripSelector.Grip place) {
        if (!hasRoom() || !isSolid(place.hold()) || !isStillFree(place)) return false;
        Flight flight = Flight.start(craft.getLevel(), mob, from, arc);
        if (flight == null) return false;
        flights.put(flight, place);
        reserved.add(place);
        return true;
    }

    private void followThrown() {
        flights.entrySet().removeIf(entry -> {
            Flight flight = entry.getKey();
            GripSelector.Grip place = entry.getValue();
            var facing = craft.logicalPose().orientation().transform(Vec3.directionFromRotation(0, place.yaw()).toVector3f().get(new Vector3d()));
            float yaw = (float) Math.toDegrees(Mth.atan2(-facing.x, facing.z));
            Flight.State state = flight.tick(riderFeet(place, flight.mob()), speedOf(place), yaw);
            if (state == Flight.State.FLYING) return false;
            cancelReservation(place);
            if (state == Flight.State.ARRIVED) {
                Mob mob = flight.mob();
                if (hang(mob, place)) flight.grip().discard();
                else flight.cancel();
            }
            return true;
        });
    }

    private void tickPile() {
        if (!scanner.isDone()) scanner.step(HullGripScanner.BLOCKS_PER_TICK);
        pile.tick(this);
        var bounds = craft.boundingBox();
        pile.crushBelow(bounds.toMojang().setMinY(bounds.minY() + CraftWatch.hullOffset(craft)));
        Vector3d center = bounds.center(new Vector3d());
        double sideways = Math.hypot(center.x - pile.base().x, center.z - pile.base().z);
        boolean outOfReach = bounds.minY() - pile.base().y > SwarmManager.maxHullHeight() + 1
                || sideways > 4 + Math.max(bounds.width(), bounds.length()) / 2;
        if (waitTicks >= 0) waitTicks--;
        boolean leaving = (center.x - pile.base().x) * craft.latestLinearVelocity.x
                + (center.z - pile.base().z) * craft.latestLinearVelocity.z > sideways * LEAVING_SPEED;
        boolean missed = outOfReach && (waitTicks < 0 || leaving);
        outOfReachTicks = missed ? outOfReachTicks + (leaving ? 5 : 1) : 0;
        boolean stuck = hasRoom() && pile.idleTicks() > PATIENCE_TICKS && waitTicks < 0;
        if (pile.isSpent() || stuck || outOfReachTicks > PATIENCE_TICKS) {
            pile.release(this);
            pile = null;
        }
    }

    private void noticeCrash() {
        double fallSpeed = craft.latestLinearVelocity.y;
        boolean stopped = fallSpeed > FALLING / 4 || fallSpeed - lastFallSpeed > HARD_LANDING;
        RigidBodyHandle handle = RigidBodyHandle.of(craft);
        handle.getLinearVelocity(point);
        handle.getAngularVelocity(spin);
        double jolt = wasHeld ? lastVelocity.distance(point) : 0;
        boolean hit = jolt > HARD_HIT;
        if (hit || wasFalling && stopped && CraftWatch.isNearGround(craft)) crashSite = CrashSite.find(craft);
        if (!hasCrashed() && jolt > ROTOR_STRIKE) strikeRotor(handle, hit);
        lastVelocity.set(point);
        lastSpin.set(spin);
        wasHeld = true;
        lastFallSpeed = fallSpeed;
        wasFalling = fallSpeed < FALLING || wasFalling && fallSpeed <= FALLING / 4;
    }

    /** Restores the craft's motion from before the blade impact. */
    private void strikeRotor(RigidBodyHandle handle, boolean hit) {
        if (!SableHooks.HAS_CREATE) return;
        boolean breaks = CrashBlast.isAvailable(craft.getLevel());
        if (!RotorBlades.strike(craft, breaks)) return;
        if (breaks) {
            goingDownUntil = craft.getLevel().getGameTime() + GOING_DOWN_TICKS;
            handle.addLinearAndAngularVelocity(new Vector3d(lastVelocity).sub(point), new Vector3d(lastSpin).sub(spin));
            point.set(lastVelocity);
            spin.set(lastSpin);
        } else if (hit) {
            crashSite = toWorld(craft.getPlot().getCenterBlock().getCenter());
        }
    }

    private void flingOff() {
        if (craft.latestAngularVelocity.length() < IntegrationConfig.SWARM_MAX_SPIN.get() * FLING_SPIN) return;
        for (CraftGripEntity grip : List.copyOf(grips)) {
            if (craft.getLevel().random.nextInt(FLING_ODDS) == 0) letGo((Mob) grip.getFirstPassenger());
        }
    }

    private void checkHolds() {
        for (CraftGripEntity grip : List.copyOf(grips)) if (grip.isPressedDown()) letGo((Mob) grip.getFirstPassenger());
        if (craft.getLevel().getGameTime() % HOLD_CHECK_TICKS != 0) return;
        for (CraftGripEntity grip : List.copyOf(grips)) {
            BlockPos hold = holds.get(grip);
            if (hold == null || grip.isRemoved()) continue;
            Mob mob = (Mob) grip.getFirstPassenger();
            boolean onCraft = craft.getPlot().contains(grip.position());
            boolean chained = chains.isLinked(grip);
            if (onCraft && isSolid(hold) && (!chained || chains.isHeld(grip, grips) && isClearOfGround(grip.position()))) continue;
            GripSelector.Grip next = onCraft ? freeHullGrip(grip.position(), place -> isWithinReach(grip.position(), place.feet())) : null;
            if (!chained && rescan == null) rescan = new HullGripScanner(craft);
            if (next == null) {
                letGo(mob);
            } else {
                Vec3 now = grip.position();
                chains.unlink(grip);
                climbs.put(grip, new Climb(grip, now, grip.getYRot(), next, 1 + (int) (next.feet().distanceTo(now) * REGRIP_TICKS_PER_BLOCK)));
                grip.setClimbing(true);
                holds.put(grip, next.hold());
            }
        }
        recount();
    }

    private boolean isWithinReach(Vec3 now, Vec3 next) {
        double distance = next.distanceTo(now);
        return distance <= REGRIP_DISTANCE && isClearOfGround(next) && (distance <= SHORT_REGRIP || isWayFree(now, next.subtract(now)));
    }

    private void breakHull() {
        if (!CraftBreaker.isAllowed(craft.getLevel())) {
            stopBreaking();
            return;
        }
        breaking.entrySet().removeIf(entry -> {
            CraftBreaker work = entry.getValue();
            if (entry.getKey().isRemoved() || !work.pos().equals(holds.get(entry.getKey()))) {
                work.stop();
                return true;
            }
            return work.tick() != CraftBreaker.Result.WORKING;
        });
        for (CraftGripEntity grip : grips) {
            if (breaking.containsKey(grip) || chains.isLinked(grip) || craft.getLevel().random.nextInt(BREAK_ODDS) != 0) continue;
            BlockPos hold = holds.get(grip);
            if (hold == null || !(grip.getFirstPassenger() instanceof Mob mob)) continue;
            CraftBreaker work = CraftBreaker.start(mob, craft, hold);
            if (work != null) breaking.put(grip, work);
        }
    }

    private void stopBreaking() {
        breaking.values().forEach(CraftBreaker::stop);
        breaking.clear();
    }

    private boolean isSolid(BlockPos pos) {
        return !craft.getLevel().getBlockState(pos).getCollisionShape(craft.getLevel(), pos).isEmpty();
    }

    void letGo(Mob mob) {
        if (!(mob.getVehicle() instanceof CraftGripEntity grip)) return;
        var com = craft.logicalPose().position();
        Vector3d arm = new Vector3d(mob.getX() - com.x(), mob.getY() - com.y(), mob.getZ() - com.z());
        Vector3d speed = new Vector3d(craft.latestAngularVelocity).cross(arm).add(craft.latestLinearVelocity).div(20);
        grip.discard();
        mob.setDeltaMovement(speed.x, speed.y, speed.z);
        mob.hasImpulse = true;
    }

    boolean hasRoom() {
        return grips.size() + reserved.size() < IntegrationConfig.SWARM_MAX_CLINGERS.get();
    }

    Vec3 riderFeet(GripSelector.Grip place, Mob mob) {
        return AeronauticsCompat.riderFeet(craft.getLevel(), place.feet(), mob.getEyeHeight());
    }

    Vec3 toWorld(Vec3 inPlot) {
        return craft.logicalPose().transformPosition(inPlot);
    }

    GripSelector.Grip reserveGrip(Vec3 fromInWorld, double up, double sideways) {
        if (!hasRoom() || !scanner.isDone()) return null;
        if (craft.latestLinearVelocity.length() > IntegrationConfig.SWARM_PREDICT_MAX_SPEED.get() * GRAB_SPEED_MARGIN) return null;
        GripSelector.Grip free = freeGrip(craft.logicalPose().transformPositionInverse(fromInWorld), grip -> {
            Vec3 jump = toWorld(grip.feet()).subtract(fromInWorld);
            return jump.y <= up && jump.y >= -3 && jump.horizontalDistance() <= sideways;
        });
        if (free == null) return null;
        reserved.add(free);
        return free;
    }

    void cancelReservation(GripSelector.Grip grip) {
        reserved.remove(grip);
    }

    private GripSelector.Grip freeGrip(Vec3 fromInPlot, Predicate<GripSelector.Grip> usable) {
        GripSelector.Grip onHull = freeHullGrip(fromInPlot, usable);
        if (onHull != null && craft.getLevel().random.nextInt(CHAIN_ODDS) != 0) return onHull;
        GripSelector.Grip onMob = MobChains.nearest(freeLegs(), fromInPlot, usable);
        return onMob == null ? onHull : onMob;
    }

    private boolean isStillFree(GripSelector.Grip place) {
        return place.host() == null ? freeHullGrip(place.feet(), place::equals) != null : freeLegs().contains(place);
    }

    private List<GripSelector.Grip> freeLegs() {
        int longest = IntegrationConfig.SWARM_CHAIN_LENGTH.get();
        List<GripSelector.Grip> free = new ArrayList<>();
        for (CraftGripEntity host : grips) {
            BlockPos hold = holds.get(host);
            if (hold == null || host.isRemoved() || climbs.containsKey(host) || isHolding(host) || chains.linksAbove(host) >= longest
                    || !craft.getPlot().contains(host.position())) continue;
            GripSelector.Grip place = MobChains.gripBelow(host, hold);
            if (isRoomFor(place)) free.add(place);
        }
        return free;
    }

    private boolean isHolding(CraftGripEntity host) {
        return chains.carries(host) || reserved.stream().anyMatch(place -> place.host() == host);
    }

    private boolean isRoomFor(GripSelector.Grip place) {
        for (CraftGripEntity grip : grips) {
            if (grip != place.host() && MobChains.isCrowded(place.feet(), grip.position())) return false;
        }
        for (GripSelector.Grip other : reserved) if (MobChains.isCrowded(place.feet(), other.feet())) return false;
        return craft.getLevel().noBlockCollision(null, chainedBody(place.feet())) && isClearOfGround(place.feet())
                && (pile == null || !pile.isCrowded(toWorld(place.feet())));
    }

    private boolean isClearOfGround(Vec3 feetInPlot) {
        return craft.getLevel().noBlockCollision(null, chainedBody(toWorld(feetInPlot)));
    }

    private static AABB chainedBody(Vec3 feet) {
        return AABB.ofSize(feet, CHAINED_WIDTH, 0, CHAINED_WIDTH).expandTowards(0, MobChains.BODY_DROP, 0);
    }

    private GripSelector.Grip freeHullGrip(Vec3 fromInPlot, Predicate<GripSelector.Grip> usable) {
        List<Vec3> taken = new ArrayList<>(grips.size() + reserved.size());
        for (CraftGripEntity grip : grips) taken.add(grip.position());
        for (GripSelector.Grip grip : reserved) taken.add(grip.feet());
        for (Climb climb : climbs.values()) taken.add(climb.to.feet());
        while (true) {
            GripSelector.Grip next = GripSelector.next(scanner.grips(), fromInPlot, taken, GRIP_SPACING, GRIP_PICKINESS,
                    craft.getLevel().random, usable);
            if (next == null || isSolid(next.hold())) return next;
            scanner.grips().removeIf(grip -> grip.hold().equals(next.hold()));
        }
    }

    boolean attach(Mob mob) {
        if (!hasRoom()) return false;
        while (!scanner.isDone()) scanner.step(HullGripScanner.BLOCKS_PER_TICK);
        GripSelector.Grip free = freeGrip(approach, grip -> true);
        return free != null && hang(mob, free);
    }

    boolean hang(Mob mob, GripSelector.Grip free) {
        if (free.host() != null && (!grips.contains(free.host()) || chains.carries(free.host()))) return false;
        CraftGripEntity grip = new CraftGripEntity(ModEntities.CRAFT_GRIP.get(), craft.getLevel());
        settle(grip, free);
        if (!craft.getLevel().addFreshEntity(grip)) return false;
        if (!mob.startRiding(grip, true)) {
            grip.discard();
            return false;
        }
        grips.add(grip);
        holds.put(grip, free.hold());
        if (free.host() != null) chains.link(grip, free.host());
        recount();
        return true;
    }

    private static void settle(CraftGripEntity grip, GripSelector.Grip place) {
        grip.moveTo(place.feet().x, place.feet().y, place.feet().z, place.yaw(), 0);
        grip.setDrop(place.drop());
    }

    private void climbHigher() {
        if (climbs.values().removeIf(this::advance)) recount();
        if (craft.getLevel().getGameTime() % CLIMB_INTERVAL_TICKS != 0 || !scanner.isDone()) return;
        for (CraftGripEntity grip : grips) {
            if (climbs.containsKey(grip) || chains.isLinked(grip) || isHolding(grip) || !craft.getPlot().contains(grip.position())
                    || craft.getLevel().random.nextInt(CLIMB_ODDS) != 0) continue;
            Vec3 now = grip.position();
            GripSelector.Grip higher = freeHullGrip(now.add(0, CLIMB_REACH, 0), place -> {
                Vec3 way = place.feet().subtract(now);
                return way.y >= CLIMB_LEAST && way.length() <= CLIMB_REACH && isWayFree(now, way);
            });
            if (higher == null) continue;
            climbs.put(grip, new Climb(grip, now, grip.getYRot(), higher, CLIMB_TICKS));
            holds.put(grip, higher.hold());
            grip.setClimbing(true);
        }
    }

    private boolean isWayFree(Vec3 from, Vec3 way) {
        for (double progress = 0.25; progress <= 1; progress += 0.25) {
            AABB body = AABB.ofSize(from.add(way.scale(progress)), CLIMBER_WIDTH, 0, CLIMBER_WIDTH).expandTowards(0, CLIMBER_HEIGHT, 0);
            if (!craft.getLevel().noBlockCollision(null, body)) return false;
        }
        return true;
    }

    private boolean advance(Climb climb) {
        if (climb.grip.isRemoved() || !grips.contains(climb.grip)) return true;
        double progress = ++climb.ticks / (double) climb.duration;
        if (progress < 1) {
            Vec3 at = climb.from.lerp(climb.to.feet(), progress);
            climb.grip.moveTo(at.x, at.y, at.z, Mth.rotLerp((float) progress, climb.yaw, climb.to.yaw()), 0);
            return false;
        }
        settle(climb.grip, climb.to);
        climb.grip.setClimbing(false);
        return true;
    }

    void adopt(CraftGripEntity grip, BlockPos hold) {
        grips.add(grip);
        holds.put(grip, hold);
        recount();
    }

    void applyForces(RigidBodyHandle handle, double seconds) {
        if (grips.isEmpty() || craft.isRemoved()) return;
        MassData mass = craft.getMassTracker();
        if (mass == null || mass.isInvalid()) return;
        var orientation = craft.logicalPose().orientation();
        double clingerMass = IntegrationConfig.SWARM_CLINGER_MASS.get();

        DimensionPhysicsData.getGravity(craft.getLevel(), craft.logicalPose().position(), gravity);
        SwarmForces.weight(grips.size(), gripSum, mass.getCenterOfMass(), orientation, gravity,
                SwarmForces.pullMass(grips.size(), clingerMass, mass.getMass(), dragTicks), seconds, point, impulse);
        handle.applyImpulseAtPoint(point, impulse);

        double yawSpeed = handle.getAngularVelocity(spin).y;
        double acceleration = SwarmForces.spinAcceleration(grips.size() * clingerMass / mass.getMass(), dragTicks,
                yawSpeed, IntegrationConfig.SWARM_MAX_SPIN.get());
        if (acceleration != 0) {
            handle.applyAngularImpulse(
                    SwarmForces.spinImpulse(acceleration, seconds, orientation, mass.getInertiaTensor(), spin));
        }
    }

    void release() {
        pendingSpawns = 0;
        stopBreaking();
        for (CraftGripEntity grip : List.copyOf(grips)) {
            if (!craft.isRemoved() && grip.getFirstPassenger() instanceof Mob mob) letGo(mob);
            grip.discard();
        }
        grips.clear();
        holds.clear();
        climbs.clear();
        chains.clear();
        flights.keySet().forEach(Flight::cancel);
        flights.clear();
        leaps.forEach(leap -> leap.cancel(this));
        leaps.clear();
        if (pile != null) pile.release(this);
        reserved.clear();
        pile = null;
        recount();
    }

    private void recount() {
        gripSum.zero();
        for (CraftGripEntity grip : grips) gripSum.add(grip.getX(), grip.getY(), grip.getZ());
    }
}
