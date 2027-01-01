package com.example.soundattract.integration.csgrenades;

import com.example.soundattract.config.DebugLoggingConfig;
import com.example.soundattract.config.DebugLogLimiter;
import net.neoforged.neoforge.common.NeoForge;

public class CsGrenadesIntegration {

    public static void register() {
        if (!CsGrenadesCompat.isLoaded()) return;
        DebugLogLimiter.info(DebugLoggingConfig.Feature.CS_GRENADES, "CS Grenades mod detected; registering integration event handlers.");
        NeoForge.EVENT_BUS.register(CsGrenadesEventHandler.class);
    }
}
