package com.example.soundattract.quantified;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.quantified.bridge.QuantifiedOptionalBridge;
import com.example.soundattract.platform.fml.ModList;

import java.util.concurrent.atomic.AtomicBoolean;

public final class QuantifiedIntegration {
    private static final AtomicBoolean INIT = new AtomicBoolean(false);

    private QuantifiedIntegration() {
    }

    public static void bootstrap() {
        if (!INIT.compareAndSet(false, true)) return;
        if (!ModList.get().isLoaded("quantified")) return;
        try {
            if (!SoundAttractConfig.COMMON.enableQuantifiedIntegration.get()) return;
        } catch (Throwable ignored) {
        }

        try {
            if (!QuantifiedOptionalBridge.isAvailable()) {
                if (SoundAttractConfig.COMMON.debugLogging.get()) {
                    com.example.soundattract.config.DebugLogLimiter.debug(com.example.soundattract.config.DebugLoggingConfig.Feature.WORKERS, "[Quantified] Quantified API 2.0 bridge unavailable; falling back to local workers/cache.");
                }
                return;
            }

            if (SoundAttractConfig.COMMON.debugLogging.get()) {
                com.example.soundattract.config.DebugLogLimiter.debug(com.example.soundattract.config.DebugLoggingConfig.Feature.WORKERS, "[Quantified] Successfully initialized with Quantified API 2.0");
            }
        } catch (Throwable t) {
            if (SoundAttractConfig.COMMON.debugLogging.get()) {
                com.example.soundattract.config.DebugLogLimiter.debug(com.example.soundattract.config.DebugLoggingConfig.Feature.WORKERS, "[Quantified] Initialization failed: {}", t.getMessage());
            }
        }
    }
}
