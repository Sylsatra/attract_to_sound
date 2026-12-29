package com.example.soundattract.platform.event.server;

import com.example.soundattract.platform.eventbus.api.Event;
import net.minecraft.server.MinecraftServer;

/** The worlds are loaded. */
public class ServerStartingEvent extends Event {
    private final MinecraftServer server;

    public ServerStartingEvent(MinecraftServer server) {
        this.server = server;
    }

    public MinecraftServer getServer() {
        return server;
    }
}
