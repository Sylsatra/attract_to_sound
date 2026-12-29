package com.example.soundattract.integration.relentlessundead;

import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.platform.registries.ForgeRegistries;
import net.minecraft.world.entity.Mob;

/** Settings for climbing mobs. In the Forge version Relentless Undead can override them; it has no Fabric version. */
public class RelentlessUndeadIntegration {
    public static boolean getEffectiveZombiesIgnoreHeight() {
        return SoundAttractConfig.COMMON.zombiesIgnoreHeight.get();
    }

    public static boolean getEffectiveZombiesCanStack() {
        return SoundAttractConfig.COMMON.zombiesCanStack.get();
    }

    public static double getEffectiveZombieFallDamageMultiplier() {
        return SoundAttractConfig.COMMON.zombieFallDamageMultiplier.get();
    }

    public static boolean isMobEligibleForClimbing(Mob mob) {
        return SoundAttractConfig.COMMON.enableRelentlessClimbing.get()
                && SoundAttractConfig.COMMON.relentlessEligibleMobs.get().contains(ForgeRegistries.ENTITY_TYPES.getKey(mob.getType()).toString());
    }
}
