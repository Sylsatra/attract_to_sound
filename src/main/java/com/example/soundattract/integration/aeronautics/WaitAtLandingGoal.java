package com.example.soundattract.integration.aeronautics;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.Map;
import java.util.WeakHashMap;

final class WaitAtLandingGoal extends Goal {
    private static final Map<Mob, Vec3> ORDERS = new WeakHashMap<>();

    private final Mob mob;

    WaitAtLandingGoal(Mob mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    static void send(Mob mob, Vec3 to) {
        ORDERS.put(mob, to);
    }

    static boolean isSent(Mob mob) {
        return ORDERS.containsKey(mob);
    }

    static void clear() {
        ORDERS.clear();
    }

    @Override
    public boolean canUse() {
        return !ORDERS.isEmpty() && ORDERS.containsKey(mob) && SwarmManager.isFree(mob) && mob.getTarget() == null;
    }

    @Override
    public void start() {
        Vec3 to = ORDERS.get(mob);
        if (to != null) mob.getNavigation().moveTo(to.x, to.y, to.z, 1);
    }

    @Override
    public boolean canContinueToUse() {
        return canUse() && !mob.getNavigation().isDone();
    }

    @Override
    public void stop() {
        ORDERS.remove(mob);
        mob.getNavigation().stop();
    }
}
