package com.example.foreignmod.testgoal;

import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/** Test-only foreign-mod goal used to exercise namespace-aware arbitration rules. */
public final class ForeignProbeGoal extends Goal {
    public ForeignProbeGoal() {
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        return false;
    }
}
