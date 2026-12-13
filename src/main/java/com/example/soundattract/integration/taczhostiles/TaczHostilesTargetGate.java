package com.example.soundattract.integration.taczhostiles;

import com.example.soundattract.event.StealthDetectionEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

/** Shared validity and stealth gate for TaCZ Hostiles firing and its focused tests. */
public final class TaczHostilesTargetGate {
    private TaczHostilesTargetGate() {}

    public static boolean shouldSuppress(Mob mob, LivingEntity target) {
        return mob == null || target == null || target.isRemoved() || !target.isAlive()
                || target.level() != mob.level()
                || StealthDetectionEvents.shouldSuppressTargeting(mob, target);
    }
}
