package com.example.soundattract.platform.registries;

import java.util.Collection;
import java.util.Iterator;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;

/** A built-in registry, with the lookup names the shared code uses. */
public final class GameRegistry<T> implements Iterable<T> {
    private final Registry<T> registry;

    GameRegistry(Registry<T> registry) {
        this.registry = registry;
    }

    public ResourceLocation getKey(T value) {
        return registry.getKey(value);
    }

    /** The entry, or the registry's default (air, pig, ...) or null where it has none. */
    public T getValue(ResourceLocation id) {
        return registry.get(id);
    }

    public boolean containsKey(ResourceLocation id) {
        return registry.containsKey(id);
    }

    public Collection<T> getValues() {
        return registry.stream().toList();
    }

    @Override
    public Iterator<T> iterator() {
        return registry.iterator();
    }
}
