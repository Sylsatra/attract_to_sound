package com.example.soundattract.integration.coldsweat;

import com.example.soundattract.config.SoundAttractConfig;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

public final class ColdSweatStateCache {
    public record State(double scentMultiplier, double soundMultiplier, long updatedAt) {}

    private static final Cache<UUID, State> STATES = Caffeine.newBuilder().maximumSize(4096).build();

    private ColdSweatStateCache() {}

    public static void update(UUID playerId, State state) {
        if (playerId != null && state != null) STATES.put(playerId, state);
    }

    public static double scentMultiplier(ServerPlayer player, long now) {
        State state = get(player, now);
        return state == null ? 1.0 : valid(state.scentMultiplier());
    }

    public static double soundMultiplier(ServerPlayer player, long now) {
        State state = get(player, now);
        return state == null ? 1.0 : valid(state.soundMultiplier());
    }

    public static void remove(UUID playerId) {
        if (playerId != null) STATES.invalidate(playerId);
    }

    public static void clear() {
        STATES.invalidateAll();
    }

    private static State get(ServerPlayer player, long now) {
        if (player == null) return null;
        State state = STATES.getIfPresent(player.getUUID());
        if (state == null || now - state.updatedAt() > staleTicks()) return null;
        return state;
    }

    private static long staleTicks() {
        int poll = 40;
        try {
            if (SoundAttractConfig.COMMON != null && SoundAttractConfig.COMMON.coldSweatPollIntervalTicks != null) {
                poll = SoundAttractConfig.COMMON.coldSweatPollIntervalTicks.get();
            }
        } catch (Throwable ignored) {
        }
        return Math.max(40L, (long) Math.max(1, poll) * 2L + 20L);
    }

    private static double valid(double value) {
        return Double.isFinite(value) && value >= 0.0 ? value : 1.0;
    }
}
