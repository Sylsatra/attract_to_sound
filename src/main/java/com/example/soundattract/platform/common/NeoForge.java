package com.example.soundattract.platform.common;

import com.example.soundattract.platform.eventbus.EventBus;
import com.example.soundattract.platform.eventbus.api.IEventBus;

public final class NeoForge {
    public static final IEventBus EVENT_BUS = new EventBus();

    private NeoForge() {
    }
}
