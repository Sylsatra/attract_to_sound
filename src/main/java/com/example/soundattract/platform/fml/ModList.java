package com.example.soundattract.platform.fml;

import java.util.List;
import net.fabricmc.loader.api.FabricLoader;

/** Used by mixin plugins; must not reference game classes. */
public final class ModList {
    public record Info(String getModId) {
    }

    private static final ModList INSTANCE = new ModList();
    private final List<Info> mods = FabricLoader.getInstance().getAllMods().stream()
            .map(mod -> new Info(mod.getMetadata().getId())).toList();

    private ModList() {
    }

    public static ModList get() {
        return INSTANCE;
    }

    public boolean isLoaded(String modId) {
        return FabricLoader.getInstance().isModLoaded(modId);
    }

    public List<Info> getMods() {
        return mods;
    }
}
