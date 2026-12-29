package com.example.soundattract.config;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Optional;

/** Scent settings of a mob profile. What it leaves out follows the scent config. */
public record ScentProfileConfig(
    boolean enabled,
    Optional<Double> detectionRange,
    Optional<Integer> nodeDurationTicks,
    Optional<Integer> ambushDurationTicks
) {
    public static final Codec<ScentProfileConfig> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.BOOL.optionalFieldOf("enabled", true).forGetter(ScentProfileConfig::enabled),
        Codec.DOUBLE.optionalFieldOf("detection_range").forGetter(ScentProfileConfig::detectionRange),
        Codec.INT.optionalFieldOf("node_duration_ticks").forGetter(ScentProfileConfig::nodeDurationTicks),
        Codec.INT.optionalFieldOf("ambush_duration_ticks").forGetter(ScentProfileConfig::ambushDurationTicks)
    ).apply(instance, ScentProfileConfig::new));
}
