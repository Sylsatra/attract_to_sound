package com.example.soundattract.ai;

import com.example.soundattract.event.StealthDetectionEvents;
import net.minecraft.world.entity.Mob;

/** Keeps sound and group movement from taking control away from an active combat target. */
final class CombatTargetGuard {
    private CombatTargetGuard() {}

    static boolean hasLiveTarget(Mob mob) {
        return mob != null && mob.getTarget() != null && mob.getTarget().isAlive()
                && mob.getTarget().level() == mob.level();
    }

    static boolean hasRetainedElevatedTarget(Mob mob) {
        return StealthDetectionEvents.shouldRetainUnreachableTarget(mob, mob.getTarget());
    }

}
