package com.example.soundattract.integration.vehicle;

import com.example.soundattract.config.separate.IntegrationConfig;
import com.example.soundattract.integration.aeronautics.AeronauticsCompat;
import com.example.soundattract.integration.enhancedai.EnhancedAICompat;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class ThrowAtVehicleGoal extends ThrowMobGoal {
    private static final double MAX_THROW_SPEED = 1.1;
    private static final double MAX_DISTANCE = 12;
    private static final double MIN_DISTANCE = 3;
    private static final int LEAD_TICKS = 30;
    private static final double VEHICLE_SIZE = 3;

    private VehicleSwarm vehicle;
    private HullGrips.Grip spot;

    ThrowAtVehicleGoal(Mob mob) {
        super(mob, MAX_THROW_SPEED);
    }

    @Override
    protected boolean isEnabled() {
        return IntegrationConfig.VEHICLE_THROW.get() && IntegrationConfig.ENABLE_VEHICLE_CLING.get() && VehicleSwarms.any();
    }

    @Override
    protected boolean findTarget(ServerLevel level) {
        vehicle = VehicleSwarms.find(level, each -> throwersAt(each) < IntegrationConfig.SWARM_MAX_THROWERS.get()
                && each.canBeThrownAt() && isReachable(each, LEAD_TICKS));
        spot = vehicle == null ? null : vehicle.roofNear(mob.position());
        return spot != null;
    }

    private boolean isReachable(VehicleSwarm vehicle, int needed) {
        Vec3 way = vehicle.center().subtract(mob.position());
        Vec3 speed = vehicle.velocity();
        double closest = speed.horizontalDistanceSqr() < 1.0E-4 ? 0 : Math.max(needed, -(way.x * speed.x + way.z * speed.z) / speed.horizontalDistanceSqr());
        double distance = way.add(speed.scale(Math.min(closest, needed + LEAD_TICKS))).horizontalDistance();
        return distance <= range() && way.horizontalDistance() >= MIN_DISTANCE;
    }

    @Override
    protected Object target() {
        return vehicle;
    }

    @Override
    protected void forgetTarget() {
        vehicle = null;
    }

    @Override
    protected boolean isTargetGone() {
        return vehicle == null || vehicle.isOver();
    }

    @Override
    protected boolean isStillWorthIt() {
        return vehicle.canBeThrownAt() && isReachable(vehicle, 0);
    }

    @Override
    protected double range() {
        return Math.min(MAX_DISTANCE, EnhancedAICompat.getPickUpMaxDistanceToThrow());
    }

    @Override
    protected Vec3 aim() {
        return vehicle.hull.riderFeet(spot.feet(), mob.getEyeHeight());
    }

    @Override
    protected double arriving() {
        return -0.35;
    }

    @Override
    protected Vec3 targetSpeed() {
        return vehicle.velocity();
    }

    @Override
    protected boolean isClear(Vec3 from, Vec3 to) {
        HitResult hit = mob.level().clip(new ClipContext(from.add(0, 1, 0), to.add(0, 1, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob));
        return hit.getType() == HitResult.Type.MISS || AeronauticsCompat.toWorld(mob.level(), hit.getLocation()).distanceTo(to) < VEHICLE_SIZE;
    }

    @Override
    protected boolean launch(Mob thrown, Vec3 from, ThrowArc arc) {
        if (!vehicle.canBeThrownAt()) return false;
        if (vehicle.launch(thrown, from, arc, spot)) return true;
        HullGrips.Grip other = vehicle.roofNear(mob.position());
        if (other != null) spot = other;
        return false;
    }
}
