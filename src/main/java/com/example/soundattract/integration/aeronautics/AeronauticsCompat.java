package com.example.soundattract.integration.aeronautics;

import com.example.soundattract.SoundAttractMod;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

/** Safe to call without Sable. Must not reference Sable classes. */
public final class AeronauticsCompat {
    public static final String ROTOR_SOUND_ID = "soundattract:craft_rotor";
    private static volatile boolean active;

    private AeronauticsCompat() {}

    public static void init() {
        if (!ModList.get().isLoaded("sable")) return;
        try {
            SableHooks.register();
            active = true;
        } catch (LinkageError e) {
            disable(e);
        }
    }

    public static boolean isActive() {
        return active;
    }

    public static Vec3 toWorld(Level level, Vec3 position) {
        if (!active) return position;
        try {
            return SableHooks.toWorld(level, position);
        } catch (LinkageError e) {
            disable(e);
            return position;
        }
    }

    /** Sable anchors a rider on a tilted craft at eye height. */
    static Vec3 riderFeet(Level level, Vec3 feetInPlot, double eyeHeight) {
        return toWorld(level, feetInPlot.add(0, eyeHeight, 0)).subtract(0, eyeHeight, 0);
    }

    /** The place is any position in the plot of the craft. */
    static boolean isInHull(Level level, Vec3 place, AABB body) {
        if (!active) return false;
        try {
            return SableHooks.isInHull(level, place, body);
        } catch (LinkageError e) {
            disable(e);
            return false;
        }
    }

    static Vec3 raise(Level level, Vec3 position, double lift) {
        if (!active) return position.add(0, lift, 0);
        try {
            return SableHooks.raise(level, position, lift);
        } catch (LinkageError e) {
            disable(e);
            return position;
        }
    }

    public static boolean isChasingCraft(net.minecraft.world.entity.Mob mob) {
        if (!active) return false;
        try {
            return CraftChase.isChasing(mob);
        } catch (LinkageError e) {
            disable(e);
            return false;
        }
    }

    static float worldYaw(Entity grip) {
        if (!active) return grip.getYRot();
        try {
            return SableHooks.worldYaw(grip);
        } catch (LinkageError e) {
            disable(e);
            return grip.getYRot();
        }
    }

    /** Sable restores the stored position of a rider on dismount. */
    static void forgetPlaceOnHull(Entity rider) {
        if (!active) return;
        try {
            SableHooks.forgetPlaceOnHull(rider);
        } catch (LinkageError e) {
            disable(e);
        }
    }

    /** Client only. */
    public static boolean hasEyesInHull(Entity entity, float partialTick) {
        if (!active) return false;
        try {
            return CraftLight.hasEyesInHull(entity, partialTick);
        } catch (LinkageError e) {
            disable(e);
            return false;
        }
    }

    static void disable(LinkageError cause) {
        if (active) {
            active = false;
            try {
                SwarmManager.releaseAll();
            } catch (LinkageError ignored) {
            }
        }
        SoundAttractMod.LOGGER.error("This Sable version is not compatible. Create: Aeronautics support is off.", cause);
    }
}
