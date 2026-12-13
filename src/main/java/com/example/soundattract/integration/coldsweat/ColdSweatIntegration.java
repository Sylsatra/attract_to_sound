package com.example.soundattract.integration.coldsweat;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.config.DebugLoggingConfig;
import com.example.soundattract.config.SoundAttractConfig;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;

import java.util.List;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/** Optional adapter. This class is loaded reflectively only when Cold Sweat is present. */
public final class ColdSweatIntegration {
    private static int cursor;
    private static final Api API = loadApi();
    private static final AtomicBoolean API_FAILURE_LOGGED = new AtomicBoolean();

    private ColdSweatIntegration() {}

    public static boolean isEnabledAndLoaded() {
        return ModList.get().isLoaded("cold_sweat")
                && SoundAttractConfig.COMMON != null
                && SoundAttractConfig.COMMON.enableColdSweatIntegration.get();
    }

    public static void registerIfPresent(IEventBus eventBus) {
        if (isEnabledAndLoaded()) eventBus.register(ColdSweatIntegration.class);
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !isEnabledAndLoaded()) return;
        MinecraftServer server = event.getServer();
        if (server == null) return;
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (players.isEmpty()) return;

        int interval = Math.max(1, SoundAttractConfig.COMMON.coldSweatPollIntervalTicks.get());
        int perTick = Math.max(1, (players.size() + interval - 1) / interval);
        for (int i = 0; i < perTick && !players.isEmpty(); i++) {
            if (cursor >= players.size()) cursor = 0;
            update(players.get(cursor++));
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        ColdSweatStateCache.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        cursor = 0;
        ColdSweatStateCache.clear();
    }

    private static void update(ServerPlayer player) {
        if (player == null || player.isRemoved()) return;
        long now = player.level().getGameTime();
        ColdSweatStateCache.State state = stateForTemperature(Double.NaN, Double.NaN, Double.NaN, now);
        try {
            if (API != null && API.hasTemperatureData(player)) {
                double body = API.get(player, API.bodyTrait());
                double freezing = API.get(player, API.freezingTrait());
                double burning = API.get(player, API.burningTrait());
                state = stateForTemperature(body, freezing, burning, now);
            }
        } catch (Throwable t) {
            if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.COLD_SWEAT)
                    && API_FAILURE_LOGGED.compareAndSet(false, true)) {
                SoundAttractMod.LOGGER.warn("[ColdSweatIntegration] Failed to read temperature for {}", player.getName().getString(), t);
            }
        }
        ColdSweatStateCache.update(player.getUUID(), state);
    }

    static ColdSweatStateCache.State stateForTemperature(double body, double freezing, double burning, long now) {
        double scent = 1.0;
        double sound = 1.0;
        if (Double.isFinite(body) && Double.isFinite(freezing) && Double.isFinite(burning)) {
            if (body < freezing) {
                scent = SoundAttractConfig.COMMON.coldSweatColdScentMultiplier.get();
                sound = SoundAttractConfig.COMMON.coldSweatColdSoundMultiplier.get();
            } else if (body > burning) {
                scent = SoundAttractConfig.COMMON.coldSweatHotScentMultiplier.get();
                sound = SoundAttractConfig.COMMON.coldSweatHotSoundMultiplier.get();
            }
        }
        return new ColdSweatStateCache.State(safe(scent), safe(sound), now);
    }

    private static double safe(double value) {
        return Double.isFinite(value) && value >= 0.0 ? value : 1.0;
    }

    private static Api loadApi() {
        try {
            Class<?> temperature = Class.forName("com.momosoftworks.coldsweat.api.util.Temperature");
            Class<?> trait = Class.forName("com.momosoftworks.coldsweat.api.util.Temperature$Trait");
            Method get = temperature.getMethod("get", net.minecraft.world.entity.LivingEntity.class, trait);
            Method getTemperatures = temperature.getMethod("getTemperatures", net.minecraft.world.entity.LivingEntity.class);
            Object body = Enum.valueOf((Class<? extends Enum>) trait.asSubclass(Enum.class), "BODY");
            Object freezing = Enum.valueOf((Class<? extends Enum>) trait.asSubclass(Enum.class), "FREEZING_POINT");
            Object burning = Enum.valueOf((Class<? extends Enum>) trait.asSubclass(Enum.class), "BURNING_POINT");
            return new Api(get, getTemperatures, body, freezing, burning);
        } catch (ReflectiveOperationException | LinkageError e) {
            return null;
        }
    }

    private record Api(Method getMethod, Method getTemperaturesMethod, Object bodyTrait,
                       Object freezingTrait, Object burningTrait) {
        boolean hasTemperatureData(ServerPlayer player) throws ReflectiveOperationException {
            Object result = getTemperaturesMethod.invoke(null, player);
            return result instanceof Map<?, ?> values && !values.isEmpty();
        }

        double get(ServerPlayer player, Object trait) throws ReflectiveOperationException {
            Object value = getMethod.invoke(null, player, trait);
            return value instanceof Number number ? number.doubleValue() : Double.NaN;
        }
    }
}
