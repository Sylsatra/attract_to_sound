package com.example.soundattract.platform.common;

import com.example.soundattract.platform.eventbus.EventBus;
import com.example.soundattract.platform.eventbus.api.IEventBus;

public final class MinecraftForge {
    public static final IEventBus EVENT_BUS = new EventBus();

    private MinecraftForge() {
    }
}
