package com.example.soundattract.platform.fml;

import com.example.soundattract.platform.eventbus.EventBus;
import com.example.soundattract.platform.eventbus.api.IEventBus;

public final class ModBus {
    public static final IEventBus INSTANCE = new EventBus();

    private ModBus() {
    }
}
