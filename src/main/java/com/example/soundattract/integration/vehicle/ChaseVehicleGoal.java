package com.example.soundattract.integration.vehicle;

import com.example.soundattract.ai.pile.MobRoles;
import com.example.soundattract.network.PilePoseMessage.Role;
import com.example.soundattract.tracking.SoundTracker;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.Map;
import java.util.WeakHashMap;

final class ChaseVehicleGoal extends Goal {
    private static final double RUN_SPEED = 1.25;
    private static final int THINK_TICKS = 10;
    private static final int LISTEN_TICKS = 40;
    private static final int DISTRACTED_TICKS = 200;
    private static final double SAME_PLACE = 1.5;
    private static final double SAME_WAY = 0.2;
    private static final int PATHS_PER_TICK = 8;

    private static final Map<Mob, Integer> DISTRACTED = new WeakHashMap<>();
    private static int pathTick;
    private static int paths;

    private final Mob mob;
    private final double share;
    private final double behind;
    private int nextThought;
    private int nextListen;
    private Vec3 goingTo;
    private Vec3 hitting;

    ChaseVehicleGoal(Mob mob) {
        this.mob = mob;
        share = mob.getRandom().nextDouble();
        behind = mob.getRandom().nextDouble() * 2 - 1;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    static boolean isDistracted(Mob mob) {
        Integer until = DISTRACTED.get(mob);
        return until != null && mob.tickCount < until;
    }

    static void clear() {
        DISTRACTED.clear();
    }

    @Override
    public boolean canUse() {
        VehicleChase chase = VehicleChase.of(mob);
        return chase != null && chase.isWantedBy(mob) && SwarmMobs.isFree(mob);
    }

    @Override
    public void start() {
        goingTo = null;
        hitting = null;
        nextThought = mob.tickCount + mob.getRandom().nextInt(THINK_TICKS);
        nextListen = mob.tickCount + LISTEN_TICKS / 2 + mob.getRandom().nextInt(LISTEN_TICKS);
    }

    @Override
    public void tick() {
        VehicleChase chase = VehicleChase.of(mob);
        if (chase == null) return;
        Vec3 at = hitting != null ? hitting : chase.center();
        mob.getLookControl().setLookAt(at.x, at.y, at.z);
        if (mob.getTarget() == null && mob.tickCount >= nextListen) {
            nextListen = mob.tickCount + LISTEN_TICKS;
            if (hearsSomethingLouder(chase)) {
                DISTRACTED.put(mob, mob.tickCount + DISTRACTED_TICKS);
                VehicleChase.giveUp(mob);
                return;
            }
        }
        if (mob.tickCount < nextThought) return;
        hitting = chase.partToHit(mob);
        if (hitting != null) MobRoles.hammer(mob, chase.blockAt(hitting));
        else MobRoles.end(mob, mob.getUUID(), Role.HAMMERER);
        Vec3 to = chase.destination(mob, share, behind);
        if (to == null) {
            nextThought = mob.tickCount + THINK_TICKS;
            return;
        }
        boolean underWay = goingTo != null && !mob.getNavigation().isDone();
        double off = Math.max(SAME_PLACE, SAME_WAY * mob.position().distanceTo(to));
        if (underWay && goingTo.distanceToSqr(to) < off * off) {
            nextThought = mob.tickCount + THINK_TICKS;
        } else if (mayFindPath(mob.level().getServer().getTickCount())) {
            nextThought = mob.tickCount + THINK_TICKS;
            goingTo = to;
            mob.getNavigation().moveTo(to.x, to.y, to.z, RUN_SPEED);
        }
    }

    private static boolean mayFindPath(int now) {
        if (pathTick != now) {
            pathTick = now;
            paths = 0;
        }
        return paths++ < PATHS_PER_TICK;
    }

    private boolean hearsSomethingLouder(VehicleChase chase) {
        SoundTracker.SoundRecord best = SoundTracker.findNearestSound(mob, mob.level(), mob.blockPosition(), mob.getEyePosition());
        return best != null && !VehicleSwarm.SOUND_ID.equals(best.soundId) && best.weight > VehicleSwarm.NOISE_WEIGHT
                && !chase.isFromVehicle(best.pos);
    }

    @Override
    public void stop() {
        goingTo = null;
        MobRoles.end(mob, mob.getUUID(), Role.HAMMERER);
        if (mob.getTarget() == null) mob.getNavigation().stop();
    }
}
