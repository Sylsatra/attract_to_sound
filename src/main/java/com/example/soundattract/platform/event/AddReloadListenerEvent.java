package com.example.soundattract.platform.event;

import com.example.soundattract.platform.eventbus.api.Event;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.packs.resources.PreparableReloadListener;

/** The server is about to load its data packs. */
public class AddReloadListenerEvent extends Event {
    private final RegistryAccess registryAccess;
    private final List<PreparableReloadListener> listeners = new ArrayList<>();

    public AddReloadListenerEvent(RegistryAccess registryAccess) {
        this.registryAccess = registryAccess;
    }

    public RegistryAccess getRegistryAccess() {
        return registryAccess;
    }

    public void addListener(PreparableReloadListener listener) {
        listeners.add(listener);
    }

    public List<PreparableReloadListener> getListeners() {
        return listeners;
    }
}
