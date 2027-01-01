package com.example.soundattract.ai;

import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.tracking.SoundTracker;
import com.example.soundattract.event.StealthDetectionEvents;
import net.minecraft.world.entity.Mob;

final class CombatTargetGuard {
    private CombatTargetGuard() {}

    static boolean hasLiveTarget(Mob mob) {
        return mob != null && mob.getTarget() != null && mob.getTarget().isAlive()
                && mob.getTarget().level() == mob.level();
    }

    static boolean ignoresSounds(Mob mob) {
        return SoundAttractConfig.COMMON.skipSoundScanWhenHasTarget.get() && hasLiveTarget(mob) && !mayDropTargetForSound(mob);
    }

    static boolean mayDropTargetForSound(Mob mob) {
        return SoundTracker.isOverridingSoundInRange(mob)
                && !RaidManager.isRaidAdvancing(mob) && !RaidManager.isRaidTicking(mob)
                && (MobGroupManager.getLeader(mob) == mob || MobGroupManager.isEdgeMob(mob) || MobGroupManager.isDeserter(mob));
    }

    static boolean hasRetainedElevatedTarget(Mob mob) {
        return StealthDetectionEvents.shouldRetainUnreachableTarget(mob, mob.getTarget());
    }

}
