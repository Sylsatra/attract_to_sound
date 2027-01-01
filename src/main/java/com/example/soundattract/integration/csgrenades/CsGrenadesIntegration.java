package com.example.soundattract.integration.csgrenades;

import com.example.soundattract.config.DebugLoggingConfig;
import com.example.soundattract.config.DebugLogLimiter;
import net.minecraftforge.common.MinecraftForge;

public class CsGrenadesIntegration {

    public static void register() {
        if (!CsGrenadesCompat.isLoaded()) {
            DebugLogLimiter.info(DebugLoggingConfig.Feature.CS_GRENADES, "CS Grenades mod not detected; skipping integration registration.");
            return;
        }
        DebugLogLimiter.info(DebugLoggingConfig.Feature.CS_GRENADES, "CS Grenades mod detected; registering integration event handlers.");
        CsGrenadesEventHandler.registerGrenadeEvent(MinecraftForge.EVENT_BUS);
    }
}