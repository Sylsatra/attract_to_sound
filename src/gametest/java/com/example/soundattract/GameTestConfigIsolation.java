package com.example.soundattract;

import com.electronwill.nightconfig.core.file.FileWatcher;
import com.example.soundattract.platform.event.server.ServerAboutToStartEvent;
import com.example.soundattract.platform.eventbus.api.SubscribeEvent;
import com.example.soundattract.platform.fml.common.Mod;
import net.minecraftforge.fml.config.ConfigTracker;
import net.minecraftforge.fml.config.ModConfig;

/**
 * Tests change config values and put them back. Each change writes the file, and Forge would then reload it on another
 * thread, which can undo the next change and leave a test's value on disk for later runs.
 */
@Mod.EventBusSubscriber(modid = SoundAttractMod.MOD_ID)
public final class GameTestConfigIsolation {
    private GameTestConfigIsolation() {}

    @SubscribeEvent
    public static void onServerAboutToStart(ServerAboutToStartEvent event) {
        if (!(event.getServer() instanceof net.minecraft.gametest.framework.GameTestServer)) return;
        for (ModConfig config : ConfigTracker.INSTANCE.fileMap().values()) {
            if (config.getModId().equals(SoundAttractMod.MOD_ID) && config.getConfigData() != null) {
                FileWatcher.defaultInstance().removeWatch(config.getFullPath());
            }
        }
    }
}
