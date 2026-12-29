package com.example.soundattract.util;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.config.DebugLogLimiter;
import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.quantified.QuantifiedCacheCompat;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import com.example.soundattract.platform.eventbus.api.SubscribeEvent;
import com.example.soundattract.platform.fml.common.EventBusSubscriber;
import com.example.soundattract.platform.event.server.ServerStoppedEvent;
import com.example.soundattract.platform.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

@EventBusSubscriber(modid = SoundAttractMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class EnvironmentalCamoColor {
    private record CacheEntry(Optional<Integer> color, long gameTime) {}
    private static final int NO_COLOR = -1;

    private static final Cache<String, CacheEntry> LOCAL_CACHE = Caffeine.newBuilder()
            .maximumSize(8192)
            .expireAfterWrite(10, TimeUnit.MINUTES)
            .build();
    private static volatile boolean viewerBackdropHealthy = true;

    private EnvironmentalCamoColor() {}

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        LOCAL_CACHE.invalidateAll();
        viewerBackdropHealthy = true;
    }

    public static EnvironmentalCamoSettings.SamplingMode parseMode(String raw) {
        return EnvironmentalCamoSettings.parseMode(raw);
    }

    public static boolean shouldUseViewerBackdrop(double tps, boolean currentlyUsingViewer, double minTps, double recoveryTps) {
        return EnvironmentalCamoSettings.shouldUseViewerBackdrop(tps, currentlyUsingViewer, minTps, recoveryTps);
    }

    public static int parseHexColor(String raw, int fallback) {
        return EnvironmentalCamoSettings.parseHexColor(raw, fallback);
    }

    public static Optional<Integer> getEnvironmentalColor(LivingEntity target, Mob looker, Level level, Supplier<Optional<Integer>> averageFallback) {
        if (target == null || level == null) {
            return fallback(averageFallback);
        }

        EnvironmentalCamoSettings.SamplingMode mode = parseMode(SoundAttractConfig.COMMON.environmentalCamouflageSamplingMode.get());
        if (mode == EnvironmentalCamoSettings.SamplingMode.AVERAGE_AREA) {
            return fallback(averageFallback);
        }

        double tps = estimateTps();
        viewerBackdropHealthy = shouldUseViewerBackdrop(
                tps,
                viewerBackdropHealthy,
                SoundAttractConfig.COMMON.envBackdropMinTps.get(),
                SoundAttractConfig.COMMON.envBackdropRecoveryTps.get());

        if (!viewerBackdropHealthy) {
            logFallback("low_tps", tps);
            return mode == EnvironmentalCamoSettings.SamplingMode.HYBRID ? fallback(averageFallback) : Optional.empty();
        }

        Optional<Integer> backdrop = cachedBackdropColor(target, looker, level);
        if (backdrop.isPresent()) {
            return backdrop;
        }

        return mode == EnvironmentalCamoSettings.SamplingMode.HYBRID ? fallback(averageFallback) : Optional.empty();
    }

    private static Optional<Integer> cachedBackdropColor(LivingEntity target, Mob looker, Level level) {
        String key = cacheKey(target, looker, level);
        long ttl = Math.max(1L, SoundAttractConfig.COMMON.envBackdropCacheTtlTicks.get());

        if (QuantifiedCacheCompat.isUsable()) {
            return QuantifiedCacheCompat.getCached(
                    "soundattract_env_backdrop_color",
                    key,
                    () -> computeBackdropColor(target, looker, level),
                    ttl,
                    8192L
            );
        }

        long now = level.getGameTime();
        CacheEntry existing = LOCAL_CACHE.getIfPresent(key);
        if (existing != null && (now - existing.gameTime()) <= ttl) {
            return existing.color();
        }

        Optional<Integer> computed = computeBackdropColor(target, looker, level);
        LOCAL_CACHE.put(key, new CacheEntry(computed, now));
        if (LOCAL_CACHE.asMap().size() > 8192) {
            LOCAL_CACHE.cleanUp();
        }
        return computed;
    }

    private static Optional<Integer> computeBackdropColor(LivingEntity target, Mob looker, Level level) {
        if (target == null || looker == null || level == null || target.level() != level || looker.level() != level) {
            return Optional.empty();
        }

        Vec3 eye = looker.getEyePosition();
        List<Vec3> samples = samplePoints(target, eye);
        int limit = Math.max(1, Math.min(SoundAttractConfig.COMMON.envBackdropSampleRays.get(), samples.size()));
        int maxDistance = Math.max(1, SoundAttractConfig.COMMON.envBackdropMaxDistance.get());
        BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
        int r = 0, g = 0, b = 0;
        int sampleCount = 0;

        for (int i = 0; i < limit; i++) {
            int color = sampleRayColor(level, eye, samples.get(i), maxDistance, probe);
            if (color != NO_COLOR) {
                r += (color >> 16) & 0xFF;
                g += (color >> 8) & 0xFF;
                b += color & 0xFF;
                sampleCount++;
            }
        }

        int minSamples = Math.max(1, SoundAttractConfig.COMMON.envBackdropMinSamples.get());
        if (sampleCount < minSamples) {
            if (DebugLogLimiter.allow(DebugLogLimiter.Channel.CAMOUFLAGE_BACKDROP)) {
                com.example.soundattract.config.DebugLogLimiter.info(com.example.soundattract.config.DebugLoggingConfig.Feature.CAMOUFLAGE, "[EnvBackdrop] Found {} backdrop samples, need {}.", sampleCount, minSamples);
            }
            return Optional.empty();
        }

        int average = ((r / sampleCount) << 16) | ((g / sampleCount) << 8) | (b / sampleCount);
        if (DebugLogLimiter.allow(DebugLogLimiter.Channel.CAMOUFLAGE_BACKDROP)) {
            com.example.soundattract.config.DebugLogLimiter.info(com.example.soundattract.config.DebugLoggingConfig.Feature.CAMOUFLAGE, "[EnvBackdrop] Backdrop color: 0x{} from {} samples.",
                    Integer.toHexString(average).toUpperCase(java.util.Locale.ROOT), sampleCount);
        }
        return Optional.of(average);
    }

    private static int sampleRayColor(Level level, Vec3 eye, Vec3 targetSample, int maxDistance, BlockPos.MutableBlockPos probe) {
        Vec3 dir = targetSample.subtract(eye);
        if (dir.lengthSqr() < 1.0e-8) return NO_COLOR;
        dir = dir.normalize();

        for (int i = 1; i <= maxDistance; i++) {
            probe.set(targetSample.x + dir.x * i, targetSample.y + dir.y * i, targetSample.z + dir.z * i);
            if (!level.isLoaded(probe)) {
                return NO_COLOR;
            }
            BlockState state = level.getBlockState(probe);
            if (!state.isAir()) {
                try {
                    int color = state.getMapColor(level, probe.immutable()).col;
                    return color == 0 ? NO_COLOR : color & 0xFFFFFF;
                } catch (Throwable ignored) {
                    return NO_COLOR;
                }
            }
        }

        if (SoundAttractConfig.COMMON.envBackdropUseSkyColor.get() && level.isLoaded(probe) && level.canSeeSky(probe)) {
            return skyColor(level);
        }
        return NO_COLOR;
    }

    private static List<Vec3> samplePoints(LivingEntity target, Vec3 eye) {
        Vec3 base = target.position();
        double height = Math.max(0.5D, target.getBbHeight());
        double width = Math.max(0.3D, target.getBbWidth());
        Vec3 torso = base.add(0.0D, height * 0.55D, 0.0D);
        Vec3 head = base.add(0.0D, height * 0.90D, 0.0D);
        Vec3 feet = base.add(0.0D, Math.min(0.25D, height * 0.20D), 0.0D);

        Vec3 view = torso.subtract(eye);
        Vec3 right = view.cross(new Vec3(0.0D, 1.0D, 0.0D));
        if (right.lengthSqr() < 1.0e-8) {
            right = new Vec3(1.0D, 0.0D, 0.0D);
        } else {
            right = right.normalize();
        }
        double side = width * 0.45D;

        List<Vec3> samples = new ArrayList<>(5);
        samples.add(torso);
        samples.add(head);
        samples.add(feet);
        samples.add(torso.add(right.scale(side)));
        samples.add(torso.add(right.scale(-side)));
        return samples;
    }

    private static Optional<Integer> fallback(Supplier<Optional<Integer>> averageFallback) {
        return averageFallback == null ? Optional.empty() : averageFallback.get();
    }

    private static String cacheKey(LivingEntity target, Mob looker, Level level) {
        BlockPos targetPos = target.blockPosition();
        int cell = Math.max(1, SoundAttractConfig.COMMON.envBackdropViewerCellSize.get());
        int viewerX = looker == null ? 0 : (int) Math.floor(looker.getX() / (double) cell);
        int viewerY = looker == null ? 0 : (int) Math.floor(looker.getY() / (double) cell);
        int viewerZ = looker == null ? 0 : (int) Math.floor(looker.getZ() / (double) cell);
        return new StringBuilder(160)
                .append(level.dimension().location()).append('|')
                .append(target.getUUID()).append('|')
                .append(targetPos.getX()).append(',').append(targetPos.getY()).append(',').append(targetPos.getZ()).append('|')
                .append(viewerX).append(',').append(viewerY).append(',').append(viewerZ).append('|')
                .append(target.getPose().name()).append('|')
                .append(viewerBackdropHealthy ? "viewer" : "fallback")
                .toString();
    }

    private static int skyColor(Level level) {
        if (level.isRaining() || level.isThundering()) {
            return parseHexColor(SoundAttractConfig.COMMON.envBackdropRainSkyColor.get(), 0x596772);
        }
        long dayTime = level.getDayTime() % 24000L;
        boolean isDay = dayTime >= 0L && dayTime < 12000L;
        return isDay
                ? parseHexColor(SoundAttractConfig.COMMON.envBackdropDaySkyColor.get(), 0x77ADFF)
                : parseHexColor(SoundAttractConfig.COMMON.envBackdropNightSkyColor.get(), 0x0B1026);
    }

    private static double estimateTps() {
        try {
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            if (server == null) return 20.0D;
            long averageTickTimeNanos = server.getAverageTickTimeNanos();
            if (averageTickTimeNanos <= 0L) return 20.0D;
            double averageTickTimeMillis = averageTickTimeNanos / 1_000_000.0D;
            return Math.max(1.0D, Math.min(20.0D, 1000.0D / averageTickTimeMillis));
        } catch (Throwable ignored) {
            return 20.0D;
        }
    }

    private static void logFallback(String reason, double tps) {
        if (DebugLogLimiter.allow(DebugLogLimiter.Channel.CAMOUFLAGE_FALLBACK)) {
            com.example.soundattract.config.DebugLogLimiter.info(com.example.soundattract.config.DebugLoggingConfig.Feature.CAMOUFLAGE, "[EnvBackdrop] Using average-area fallback: {} at {} TPS.", reason, tps);
        }
    }
}
