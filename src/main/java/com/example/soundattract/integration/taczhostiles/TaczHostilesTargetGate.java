package com.example.soundattract.integration.taczhostiles;

import com.example.soundattract.event.StealthDetectionEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;

/** Shared validity and stealth gate for TaCZ Hostiles firing and its focused tests. */
public final class TaczHostilesTargetGate {
    private TaczHostilesTargetGate() {}

    public static boolean shouldSuppress(Mob mob, LivingEntity target) {
        return mob == null || target == null || target.isRemoved() || !target.isAlive()
                || target.level() != mob.level()
                || StealthDetectionEvents.shouldSuppressTargeting(mob, target) && !stillPursues(mob, target);
    }

    /**
     * A shooter that has lost track of its target keeps it for the stealth grace period, like any other mob. It may
     * fire for as long as it does: otherwise it would stand there aiming at, say, a crawling player without shooting.
     */
    private static boolean stillPursues(Mob mob, LivingEntity target) {
        if (mob.getTarget() != target || TaczHostilesTracking.hidesPlayerFrom(mob, target)
                || StealthDetectionEvents.isFlashbangBlind(mob)) return false;
        var remembered = mob.getBrain().getMemoryInternal(MemoryModuleType.ATTACK_TARGET);
        return remembered != null && remembered.orElse(null) == target;
    }

    /** These mobs shoot from where they stand, so a target they cannot reach is no reason to keep one they cannot see. */
    public static boolean isShooter(Mob mob) {
        String mod = net.minecraft.world.entity.EntityType.getKey(mob.getType()).getNamespace();
        return "tacz_hostiles".equals(mod) || "tacz_npc".equals(mod);
    }
}
