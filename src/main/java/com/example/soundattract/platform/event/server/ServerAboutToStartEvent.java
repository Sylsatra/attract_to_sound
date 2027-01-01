package com.example.soundattract.platform.event.server;

import com.example.soundattract.platform.eventbus.api.Event;
import net.minecraft.server.MinecraftServer;

public class ServerAboutToStartEvent extends Event {
    private final MinecraftServer server;

    public ServerAboutToStartEvent(MinecraftServer server) {
        this.server = server;
    }

    public MinecraftServer getServer() {
        return server;
    }
}
