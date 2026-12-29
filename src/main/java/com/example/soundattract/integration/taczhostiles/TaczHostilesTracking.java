package com.example.soundattract.integration.taczhostiles;

import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.event.StealthDetectionEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.behavior.PositionTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.player.Player;
import net.tslat.smartbrainlib.api.core.behaviour.custom.target.SetPlayerLookTarget;

public final class TaczHostilesTracking {
    private TaczHostilesTracking() {}

    public static boolean hidesPlayerFrom(Mob mob, Entity entity) {
        return entity instanceof Player player && player.isInvisible()
                && !mob.level().isClientSide()
                && SoundAttractConfig.COMMON.enableStealthMechanics.get()
                && !SoundAttractConfig.isStealthBypassed(mob);
    }

    public static void forgetInvisiblePlayers(Mob mob) {
        if (mob.level().isClientSide() || !SoundAttractConfig.COMMON.enableStealthMechanics.get()) return;

        var brain = mob.getBrain();
        var attack = brain.getMemoryInternal(MemoryModuleType.ATTACK_TARGET);
        boolean lostBrainTarget = attack != null && hidesPlayerFrom(mob, attack.orElse(null));
        if (lostBrainTarget) {
            brain.eraseMemory(MemoryModuleType.ATTACK_TARGET);
        }

        boolean lostMobTarget = hidesPlayerFrom(mob, mob.getTarget());
        if (lostMobTarget) {
            mob.setTarget(null);
        }

        var look = brain.getMemoryInternal(MemoryModuleType.LOOK_TARGET);
        if (look != null && tracksInvisiblePlayer(mob, look.orElse(null))) {
            brain.eraseMemory(MemoryModuleType.LOOK_TARGET);
        }

        var walk = brain.getMemoryInternal(MemoryModuleType.WALK_TARGET);
        var destination = walk == null ? null : walk.orElse(null);
        if (destination != null && tracksInvisiblePlayer(mob, destination.getTarget())) {
            brain.eraseMemory(MemoryModuleType.WALK_TARGET);
            mob.getNavigation().stop();
        } else if (destination == null && (lostBrainTarget || lostMobTarget)) {
            mob.getNavigation().stop();
        }
    }

    /** The brain and the mob must agree on the target. When Sound Attract refuses one, only the brain would keep it. */
    public static void dropRefusedTarget(Mob mob, LivingEntity target) {
        if (mob.level().isClientSide() || target == null || mob.getTarget() == target) return;
        var attack = mob.getBrain().getMemoryInternal(MemoryModuleType.ATTACK_TARGET);
        if (attack != null && attack.orElse(null) == target) mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
    }

    private static boolean tracksInvisiblePlayer(Mob mob, PositionTracker tracker) {
        return tracker instanceof EntityTracker entityTracker && hidesPlayerFrom(mob, entityTracker.getEntity());
    }

    public static final class VisiblePlayerLookTarget extends SetPlayerLookTarget<Mob> {
        @Override
        protected boolean defaultPredicate(Mob mob, Player player) {
            return !hidesPlayerFrom(mob, player) && super.defaultPredicate(mob, player)
                    && StealthDetectionEvents.canMobSense(mob, player);
        }
    }
}
