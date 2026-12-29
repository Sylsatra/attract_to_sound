package com.example.soundattract.platform.common;

import com.example.soundattract.platform.eventbus.EventBus;
import com.example.soundattract.platform.eventbus.api.IEventBus;

/** The bus for things that happen in the game. Named as in the NeoForge version so that the shared code reads the same. */
public final class NeoForge {
    public static final IEventBus EVENT_BUS = new EventBus();

    private NeoForge() {
    }
}
