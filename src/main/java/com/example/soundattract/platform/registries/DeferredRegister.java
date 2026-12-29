package com.example.soundattract.platform.registries;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

/** Collects entries for one registry and adds them all when the mod starts. */
public final class DeferredRegister<T> {
    private final Registry<T> registry;
    private final String namespace;
    private final List<Runnable> pending = new ArrayList<>();

    private DeferredRegister(Registry<T> registry, String namespace) {
        this.registry = registry;
        this.namespace = namespace;
    }

    @SuppressWarnings("unchecked")
    public static <T> DeferredRegister<T> create(ResourceKey<? extends Registry<T>> registry, String namespace) {
        return create((Registry<T>) BuiltInRegistries.REGISTRY.get(registry.location()), namespace);
    }

    public static <T> DeferredRegister<T> create(Registry<T> registry, String namespace) {
        return new DeferredRegister<>(registry, namespace);
    }

    public <I extends T> DeferredHolder<T, I> register(String name, Supplier<I> factory) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(namespace, name);
        DeferredHolder<T, I> entry = new DeferredHolder<>(id);
        pending.add(() -> entry.set(Registry.register(registry, id, factory.get())));
        return entry;
    }

    public void register() {
        pending.forEach(Runnable::run);
        pending.clear();
    }
}
