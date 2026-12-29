package com.example.soundattract.scents;

import com.example.soundattract.config.MobProfile2;
import com.example.soundattract.config.ScentProfileConfig;
import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.perception.PerceptionProfiles;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;

import java.util.Optional;

/** How well one mob smells: the scent settings, adjusted by its mob profile and its perception profiles. */
public final class MobSmell {
    /** Searching further than this costs more than a trail that far away is worth. */
    public static final double MAX_RANGE = 128.0;

    private MobSmell() {}

    /** Blocks within which the mob notices a scent; zero for a mob that cannot smell. */
    public static double range(Mob mob) {
        Optional<ScentProfileConfig> profile = profile(mob);
        if (profile.isPresent() && !profile.get().enabled()) return 0.0;
        double range = profile.flatMap(ScentProfileConfig::detectionRange)
                .orElseGet(SoundAttractConfig.COMMON.scentDetectionRadius::get);
        return Mth.clamp(range * PerceptionProfiles.smell(mob), 0.0, MAX_RANGE);
    }

    /** Oldest scent the mob still follows. Scents disappear after the configured time whatever a profile says. */
    public static long maxAge(Mob mob) {
        int lifetime = SoundAttractConfig.COMMON.scentNodeDurationTicks.get();
        return profile(mob).flatMap(ScentProfileConfig::nodeDurationTicks)
                .map(ticks -> Mth.clamp(ticks, 0, lifetime)).orElse(lifetime);
    }

    public static int ambushTicks(Mob mob) {
        return profile(mob).flatMap(ScentProfileConfig::ambushDurationTicks).map(ticks -> Math.max(0, ticks))
                .orElseGet(SoundAttractConfig.COMMON.scentAmbushDurationTicks::get);
    }

    private static Optional<ScentProfileConfig> profile(Mob mob) {
        MobProfile2 profile = SoundAttractConfig.getMatchingProfile(mob);
        return profile == null ? Optional.empty() : profile.scentConfig();
    }
}
