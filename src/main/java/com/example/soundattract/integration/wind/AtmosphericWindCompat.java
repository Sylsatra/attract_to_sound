package com.example.soundattract.integration.wind;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** The wind that carries scent. The weather mods the Forge version reads it from do not exist for Fabric. */
public final class AtmosphericWindCompat {
    private static final Vec3 FALLBACK_DIRECTION = new Vec3(-1.0, 0.0, 0.0);

    private AtmosphericWindCompat() {
    }

    public static WindSample sample(ServerLevel level, BlockPos position) {
        if (level == null || position == null) return WindSample.fallback();

        reportSource(level, Source.FALLBACK, 1.0, FALLBACK_DIRECTION);
        return WindSample.fallback();
    }

    private static void reportSource(ServerLevel level, Source source, double speed, Vec3 direction) {
        WindDebugLog.report(level, "wind_provider", source.name(),
                () -> "Using " + source.label() + " in " + level.dimension().location()
                        + " (speed=" + speed + ", direction=" + direction + ").");
    }

    public static Vec3 direction(ServerLevel level, BlockPos position) {
        return sample(level, position).direction();
    }

    public enum Source {
        FALLBACK("fallback wind");

        private final String label;

        Source(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public record WindSample(Vec3 direction, double speed, Source source) {
        public boolean backedByMod() {
            return source != Source.FALLBACK;
        }

        private static WindSample fallback() {
            return new WindSample(FALLBACK_DIRECTION, 1.0, Source.FALLBACK);
        }
    }
}
