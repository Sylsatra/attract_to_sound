package com.example.soundattract.platform.eventbus;

import com.example.soundattract.platform.eventbus.api.Event;
import com.example.soundattract.platform.eventbus.api.EventPriority;
import com.example.soundattract.platform.eventbus.api.IEventBus;
import com.example.soundattract.platform.eventbus.api.SubscribeEvent;
import java.lang.invoke.LambdaMetafactory;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Calls listeners in priority order, then in the order they were registered. A listener for a class also gets its
 * subclasses. Registration is rare and copies; posting reads one array without locking.
 */
public final class EventBus implements IEventBus {
    private record Entry(Class<?> type, EventPriority priority, boolean receiveCanceled, Consumer<Event> listener) {
    }

    private static final Entry[] NONE = new Entry[0];
    private final List<Entry> all = new ArrayList<>();
    private volatile Map<Class<?>, Entry[]> byType = new ConcurrentHashMap<>();

    @Override
    public void register(Object listener) {
        boolean statics = listener instanceof Class<?>;
        Class<?> owner = statics ? (Class<?>) listener : listener.getClass();
        for (Method method : owner.getMethods()) {
            SubscribeEvent subscribe = method.getAnnotation(SubscribeEvent.class);
            if (subscribe == null || Modifier.isStatic(method.getModifiers()) != statics) continue;
            Class<?>[] parameters = method.getParameterTypes();
            if (parameters.length != 1 || !Event.class.isAssignableFrom(parameters[0])) {
                throw new IllegalArgumentException("Not an event listener: " + method);
            }
            add(new Entry(parameters[0], subscribe.priority(), subscribe.receiveCanceled(),
                    caller(method, statics ? null : listener)));
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends Event> void addListener(EventPriority priority, boolean receiveCanceled, Class<T> type,
                                              Consumer<T> listener) {
        add(new Entry(type, priority, receiveCanceled, (Consumer<Event>) listener));
    }

    private synchronized void add(Entry entry) {
        all.add(entry);
        byType = new ConcurrentHashMap<>();
    }

    @Override
    public boolean post(Event event) {
        for (Entry entry : listeners(event.getClass())) {
            if (entry.receiveCanceled || !event.isCanceled()) entry.listener.accept(event);
        }
        return event.isCanceled();
    }

    @Override
    public boolean hasListeners(Class<? extends Event> type) {
        return listeners(type).length > 0;
    }

    private Entry[] listeners(Class<?> type) {
        Entry[] found = byType.get(type);
        return found != null ? found : find(type);
    }

    private synchronized Entry[] find(Class<?> type) {
        List<Entry> matching = new ArrayList<>();
        for (Entry entry : all) if (entry.type.isAssignableFrom(type)) matching.add(entry);
        matching.sort(Comparator.comparing(Entry::priority));
        Entry[] result = matching.isEmpty() ? NONE : matching.toArray(Entry[]::new);
        byType.put(type, result);
        return result;
    }

    /** A direct call instead of reflection, because some of these run for every mob on every tick. */
    @SuppressWarnings("unchecked")
    private static Consumer<Event> caller(Method method, Object instance) {
        try {
            MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(method.getDeclaringClass(), MethodHandles.lookup());
            MethodHandle handle = lookup.unreflect(method);
            MethodType factory = instance == null ? MethodType.methodType(Consumer.class)
                    : MethodType.methodType(Consumer.class, method.getDeclaringClass());
            MethodHandle made = LambdaMetafactory.metafactory(lookup, "accept", factory,
                    MethodType.methodType(void.class, Object.class), handle,
                    MethodType.methodType(void.class, method.getParameterTypes()[0])).getTarget();
            return (Consumer<Event>) (instance == null ? made.invoke() : made.invoke(instance));
        } catch (Throwable e) {
            throw new IllegalStateException("Cannot call event listener " + method, e);
        }
    }
}
