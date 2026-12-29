package com.example.soundattract.platform.client.event;

import com.example.soundattract.platform.eventbus.api.Event;


/** The client ticks. */
public class ClientTickEvent {
    private ClientTickEvent() {
    }

    /** At the start of the tick. */
    public static class Pre extends Event {
    }

    /** At the end of the tick. */
    public static class Post extends Event {
    }
}
