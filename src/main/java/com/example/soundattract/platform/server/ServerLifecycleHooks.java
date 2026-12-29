package com.example.soundattract.platform.server;

import net.minecraft.server.MinecraftServer;

public final class ServerLifecycleHooks {
    private static volatile MinecraftServer current;

    private ServerLifecycleHooks() {
    }

    /** The running server, or null. */
    public static MinecraftServer getCurrentServer() {
        return current;
    }

    public static void setCurrentServer(MinecraftServer server) {
        current = server;
    }
}
