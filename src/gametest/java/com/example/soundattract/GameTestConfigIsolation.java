package com.example.soundattract;

import com.electronwill.nightconfig.core.file.FileWatcher;
import com.example.soundattract.platform.event.server.ServerAboutToStartEvent;
import com.example.soundattract.platform.eventbus.api.SubscribeEvent;
import com.example.soundattract.platform.fml.common.EventBusSubscriber;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;

@EventBusSubscriber(modid = SoundAttractMod.MOD_ID)
public final class GameTestConfigIsolation {
    private GameTestConfigIsolation() {}

    @SubscribeEvent
    public static void onServerAboutToStart(ServerAboutToStartEvent event) {
        if (!(event.getServer() instanceof net.minecraft.gametest.framework.GameTestServer)) return;
        for (ModConfig config : ModConfigs.getFileMap().values()) {
            if (config.getModId().equals(SoundAttractMod.MOD_ID) && config.getLoadedConfig() != null) {
                FileWatcher.defaultInstance().removeWatch(config.getFullPath());
            }
        }
    }
}
