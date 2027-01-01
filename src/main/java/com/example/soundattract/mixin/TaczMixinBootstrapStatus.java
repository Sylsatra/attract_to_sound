package com.example.soundattract.mixin;

public final class TaczMixinBootstrapStatus {
    private static volatile boolean npcPluginLoaded;
    private static volatile boolean hostilesPluginLoaded;
    private static volatile boolean hostilesMixinApplied;
    private static volatile String hostilesLastMixinDecision = "not checked";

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

    public static void markHostilesMixinApplied() {
        hostilesMixinApplied = true;
    }

    public static boolean isHostilesMixinApplied() {
        return hostilesMixinApplied;
    }

    public static void recordHostilesMixinDecision(String targetClass, String mixinClass, boolean accepted) {
        hostilesLastMixinDecision = targetClass + " | " + mixinClass + " | accepted=" + accepted;
    }

    public static String getHostilesLastMixinDecision() {
        return hostilesLastMixinDecision;
    }
}
