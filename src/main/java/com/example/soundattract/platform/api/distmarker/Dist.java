package com.example.soundattract.platform.api.distmarker;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;

public enum Dist {
    CLIENT, DEDICATED_SERVER;

    public static Dist current() {
        return FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT ? CLIENT : DEDICATED_SERVER;
    }
}
