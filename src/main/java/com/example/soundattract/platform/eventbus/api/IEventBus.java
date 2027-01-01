package com.example.soundattract.platform.eventbus.api;

import java.util.function.Consumer;

public interface IEventBus {
    void register(Object listener);

    <T extends Event> void addListener(EventPriority priority, boolean receiveCanceled, Class<T> type, Consumer<T> listener);

    default <T extends Event> void addListener(Class<T> type, Consumer<T> listener) {
        addListener(EventPriority.NORMAL, false, type, listener);
    }

    boolean post(Event event);

    boolean hasListeners(Class<? extends Event> type);
}
