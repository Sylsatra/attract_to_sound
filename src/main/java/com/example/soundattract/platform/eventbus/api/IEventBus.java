package com.example.soundattract.platform.eventbus.api;

import java.util.function.Consumer;

public interface IEventBus {
    /** Registers the listeners of an object, or the static listeners of a class. */
    void register(Object listener);

    <T extends Event> void addListener(EventPriority priority, boolean receiveCanceled, Class<T> type, Consumer<T> listener);

    default <T extends Event> void addListener(Class<T> type, Consumer<T> listener) {
        addListener(EventPriority.NORMAL, false, type, listener);
    }

    /** @return whether a listener cancelled the event */
    boolean post(Event event);

    /** Whether anything listens to this kind of event; lets hot paths skip making one. */
    boolean hasListeners(Class<? extends Event> type);
}
