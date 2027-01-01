package com.example.soundattract.mixin;

public final class TaczMixinBootstrapStatus {
    private static volatile boolean npcPluginLoaded;
    private static volatile boolean hostilesPluginLoaded;

    private TaczMixinBootstrapStatus() {
    }

    public static void markNpcPluginLoaded() {
        npcPluginLoaded = true;
    }

    public static void markHostilesPluginLoaded() {
        hostilesPluginLoaded = true;
    }

    public static boolean isNpcPluginLoaded() {
        return npcPluginLoaded;
    }

    public static boolean isHostilesPluginLoaded() {
        return hostilesPluginLoaded;
    }
}
