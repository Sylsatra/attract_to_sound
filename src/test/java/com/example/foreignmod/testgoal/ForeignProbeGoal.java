package com.example.foreignmod.testgoal;

import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

public final class ForeignProbeGoal extends Goal {
    public ForeignProbeGoal() {
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        return false;
    }
}
