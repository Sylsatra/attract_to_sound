package com.example.soundattract.platform.client.event;

import com.example.soundattract.platform.eventbus.api.Event;

/** About the connection of this client. */
public class ClientPlayerNetworkEvent {
    /** The client leaves a world or server. */
    public static class LoggingOut extends Event {
    }
}
