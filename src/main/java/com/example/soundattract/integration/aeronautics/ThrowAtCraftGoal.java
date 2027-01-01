package com.example.soundattract.integration.aeronautics;

import com.example.soundattract.config.separate.IntegrationConfig;
import com.example.soundattract.integration.enhancedai.EnhancedAICompat;
import com.example.soundattract.integration.vehicle.ThrowArc;
import com.example.soundattract.integration.vehicle.ThrowMobGoal;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class ThrowAtCraftGoal extends ThrowMobGoal {
    private static final int LEAD_TICKS = 30;
    private static final double MAX_THROW_SPEED = 1.4;
    private static final double WALKING_SPEED = 2;
    private static final double MAX_DISTANCE = 13;
    private static final double CRAFT_SIZE = 5;

    private static final int CHOOSE_TICKS = 20;

    private ServerSubLevel craft;
    private CraftSwarm swarm;
    private GripSelector.Grip place;
    private int chosenAt;

    ThrowAtCraftGoal(Mob mob) {
        super(mob, MAX_THROW_SPEED);
    }

    @Override
    protected boolean isEnabled() {
        return AeronauticsCompat.isActive() && IntegrationConfig.SWARM_THROW_AT_CRAFT.get()
                && IntegrationConfig.ENABLE_CRAFT_SWARM.get() && mob.level() instanceof ServerLevel level
                && !CraftWatch.running(level).isEmpty();
    }

    @Override
    protected boolean findTarget(ServerLevel level) {
        craft = null;
        for (ServerSubLevel each : CraftWatch.running(level)) {
            if (throwersAt(each) < IntegrationConfig.SWARM_MAX_THROWERS.get() && SwarmManager.canThrowAt(each)
                    && isReachable(each, LEAD_TICKS)) {
                craft = each;
                break;
            }
        }
        return craft != null;
    }

    @Override
    protected boolean mayTakePart(Mob candidate) {
        return super.mayTakePart(candidate) && !SwarmManager.isNeededInPile(candidate);
    }

    @Override
    protected Object target() {
        return craft;
    }

    @Override
    protected void forgetTarget() {
        craft = null;
        swarm = null;
        place = null;
    }

    @Override
    protected boolean isTargetGone() {
        return craft == null || craft.isRemoved();
    }

    @Override
    protected boolean isStillWorthIt() {
        return SwarmManager.canThrowAt(craft) && isReachable(craft, 0);
    }

    private boolean isReachable(ServerSubLevel craft, int needed) {
        double reach = craft.latestLinearVelocity.length() < WALKING_SPEED ? EnhancedAICompat.getPickUpMaxDistanceToThrow() : range();
        return CraftWatch.holdHeight(craft) - mob.getY() <= range() && CraftWatch.comesNear(craft, mob.position(), reach, needed);
    }

    @Override
    protected double range() {
        return Math.min(MAX_DISTANCE, EnhancedAICompat.getPickUpMaxDistanceToThrow());
    }

    @Override
    protected Vec3 aim() {
        swarm = SwarmManager.canThrowAt(craft) ? SwarmManager.swarmFor(craft, mob.position()) : null;
        if (swarm == null) return null;
        swarm.awaitThrow();
        if (place == null || mob.tickCount - chosenAt >= CHOOSE_TICKS) {
            place = swarm.holdNear(mob.position());
            chosenAt = mob.tickCount;
        }
        return place == null ? null : swarm.riderFeet(place, mob);
    }

    @Override
    protected Vec3 targetSpeed() {
        return swarm.speedOf(place);
    }

    @Override
    protected boolean isClear(Vec3 from, Vec3 to) {
        HitResult hit = mob.level().clip(new ClipContext(from.add(0, 1, 0), to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob));
        return hit.getType() == HitResult.Type.MISS || AeronauticsCompat.toWorld(mob.level(), hit.getLocation()).distanceTo(to) < CRAFT_SIZE;
    }

    @Override
    protected boolean launch(Mob thrown, Vec3 from, ThrowArc arc) {
        if (swarm.launch(thrown, from, arc, place)) return true;
        place = null;
        return false;
    }
}
