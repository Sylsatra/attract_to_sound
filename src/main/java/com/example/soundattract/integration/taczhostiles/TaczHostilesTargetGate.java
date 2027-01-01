package com.example.soundattract.integration.taczhostiles;

import com.example.soundattract.event.StealthDetectionEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;

public final class TaczHostilesTargetGate {
    private TaczHostilesTargetGate() {}

    public static boolean shouldSuppress(Mob mob, LivingEntity target) {
        return mob == null || target == null || target.isRemoved() || !target.isAlive()
                || target.level() != mob.level()
                || StealthDetectionEvents.shouldSuppressTargeting(mob, target) && !stillPursues(mob, target);
    }

    private static boolean stillPursues(Mob mob, LivingEntity target) {
        if (mob.getTarget() != target || TaczHostilesTracking.hidesPlayerFrom(mob, target)
                || StealthDetectionEvents.isFlashbangBlind(mob)) return false;
        var remembered = mob.getBrain().getMemoryInternal(MemoryModuleType.ATTACK_TARGET);
        return remembered != null && remembered.orElse(null) == target;
    }

    public static boolean isShooter(Mob mob) {
        String mod = net.minecraft.world.entity.EntityType.getKey(mob.getType()).getNamespace();
        return "tacz_hostiles".equals(mod) || "tacz_npc".equals(mod);
    }
}
