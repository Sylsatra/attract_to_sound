package com.example.soundattract.ai;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;

/** No flags, so that a running attack goal does not block it. */
public final class DropTargetForSoundGoal extends Goal {
    public static final int PRIORITY = 0;
    private static final int HANDOVER_TICKS = 60;

    private final Mob mob;
    private WrappedGoal soundGoal;
    private long handoverEnds;

    public DropTargetForSoundGoal(Mob mob) {
        this.mob = mob;
    }

    @Override
    public boolean canUse() {
        if (!CombatTargetGuard.hasLiveTarget(mob) || !CombatTargetGuard.mayDropTargetForSound(mob)) return false;
        for (WrappedGoal goal : mob.goalSelector.getAvailableGoals()) {
            if (goal.isRunning() || !(goal.getGoal() instanceof AttractionGoal || goal.getGoal() instanceof FollowerEdgeRelayGoal)) continue;
            if (!goal.canUse() || mob.getTarget() != null) continue;
            soundGoal = goal;
            handoverEnds = mob.level().getGameTime() + HANDOVER_TICKS;
            return true;
        }
        return false;
    }

    @Override
    public boolean canContinueToUse() {
        return !soundGoal.isRunning() && mob.level().getGameTime() < handoverEnds;
    }

    @Override
    public void tick() {
        MobMoods.rushes(mob, true);
    }

    @Override
    public void stop() {
        if (!soundGoal.isRunning()) {
            soundGoal.getGoal().stop();
            MobMoods.rushes(mob, false);
        }
        soundGoal = null;
    }
}
