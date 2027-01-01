package com.example.soundattract.scents;

import com.example.soundattract.config.MobProfile2;
import com.example.soundattract.config.ScentProfileConfig;
import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.perception.PerceptionProfiles;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;

import java.util.Optional;

public final class MobSmell {
    public static final double MAX_RANGE = 128.0;

    private MobSmell() {}

    public static double range(Mob mob) {
        Optional<ScentProfileConfig> profile = profile(mob);
        if (profile.isPresent() && !profile.get().enabled()) return 0.0;
        double range = profile.flatMap(ScentProfileConfig::detectionRange)
                .orElseGet(SoundAttractConfig.COMMON.scentDetectionRadius::get);
        return Mth.clamp(range * PerceptionProfiles.smell(mob), 0.0, MAX_RANGE);
    }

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
