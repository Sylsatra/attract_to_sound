package com.example.soundattract.platform.event.server;

import com.example.soundattract.platform.eventbus.api.Event;
import net.minecraft.server.MinecraftServer;

/** The first tick is next. */
public class ServerStartedEvent extends Event {
    private final MinecraftServer server;

    public ServerStartedEvent(MinecraftServer server) {
        this.server = server;
    }

    public MinecraftServer getServer() {
        return server;
    }
}
