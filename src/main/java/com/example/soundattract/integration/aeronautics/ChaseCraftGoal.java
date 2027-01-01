package com.example.soundattract.integration.aeronautics;

import com.example.soundattract.tracking.SoundTracker;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.Map;
import java.util.WeakHashMap;

final class ChaseCraftGoal extends Goal {
    private static final double RUN_SPEED = 1.25;
    private static final int THINK_TICKS = 10;
    private static final int LISTEN_TICKS = 40;
    private static final int DISTRACTED_TICKS = 200;
    private static final int SHIFT_TICKS = 100;
    private static final double SAME_PLACE = 3;
    private static final double SAME_WAY = 0.25;
    private static final int PATHS_PER_TICK = 8;

    private static final Map<Mob, Integer> DISTRACTED = new WeakHashMap<>();
    private static int pathTick;
    private static int paths;

    private final Mob mob;
    private double angle;
    private double share;
    private int nextThought;
    private int nextListen;
    private int nextShift;
    private Vec3 goingTo;

    ChaseCraftGoal(Mob mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        takePlace();
    }

    private void takePlace() {
        angle = mob.getRandom().nextDouble() * Math.PI * 2;
        share = mob.getRandom().nextDouble();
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
        return CraftChase.isChasing(mob) && CraftChase.wantsToChase(mob) && SwarmManager.isFree(mob);
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        goingTo = null;
        nextThought = mob.tickCount + mob.getRandom().nextInt(THINK_TICKS);
        nextListen = mob.tickCount + LISTEN_TICKS / 2 + mob.getRandom().nextInt(LISTEN_TICKS);
        nextShift = mob.tickCount + SHIFT_TICKS + mob.getRandom().nextInt(SHIFT_TICKS);
    }

    @Override
    public void tick() {
        ServerSubLevel craft = CraftChase.craftOf(mob);
        if (craft == null) return;
        if (!craft.isRemoved()) {
            var at = craft.logicalPose().position();
            mob.getLookControl().setLookAt(at.x(), at.y(), at.z());
        }
        if (SwarmManager.isRecruited(mob)) {
            goingTo = null;
            return;
        }
        if (mob.getTarget() == null && mob.tickCount >= nextListen) {
            nextListen = mob.tickCount + LISTEN_TICKS;
            if (hearsSomethingLouder()) {
                DISTRACTED.put(mob, mob.tickCount + DISTRACTED_TICKS);
                CraftChase.giveUp(mob);
                return;
            }
        }
        if (mob.tickCount < nextThought) return;
        if (mob.tickCount >= nextShift) {
            nextShift = mob.tickCount + SHIFT_TICKS + mob.getRandom().nextInt(SHIFT_TICKS);
            if (mob.getNavigation().isDone()) takePlace();
        }
        Vec3 to = CraftChase.destination(mob, angle, share);
        if (to == null) {
            nextThought = mob.tickCount + THINK_TICKS;
            return;
        }
        boolean underWay = goingTo != null && !mob.getNavigation().isDone();
        double off = Math.max(SAME_PLACE, SAME_WAY * mob.position().distanceTo(to));
        if (underWay && goingTo.distanceToSqr(to) < off * off || !underWay && mob.position().distanceToSqr(to) < SAME_PLACE) {
            nextThought = mob.tickCount + THINK_TICKS;
        } else if (mayFindPath(mob.level().getServer().getTickCount())) {
            nextThought = mob.tickCount + THINK_TICKS * 2;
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

    private boolean hearsSomethingLouder() {
        SoundTracker.SoundRecord best = SoundTracker.findNearestSound(mob, mob.level(), mob.blockPosition(), mob.getEyePosition());
        return best != null && !AeronauticsCompat.ROTOR_SOUND_ID.equals(best.soundId) && best.weight > CraftChase.noiseWeight(mob);
    }

    @Override
    public void stop() {
        goingTo = null;
        if (!SwarmManager.isRecruited(mob) && mob.getTarget() == null) mob.getNavigation().stop();
    }
}
