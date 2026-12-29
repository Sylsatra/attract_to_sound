package com.example.soundattract.platform.registries;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.Registry;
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

    public static <T> DeferredRegister<T> create(Registry<T> registry, String namespace) {
        return new DeferredRegister<>(registry, namespace);
    }

    public <I extends T> RegistryObject<I> register(String name, Supplier<I> factory) {
        ResourceLocation id = new ResourceLocation(namespace, name);
        RegistryObject<I> entry = new RegistryObject<>(id);
        pending.add(() -> entry.set(Registry.register(registry, id, factory.get())));
        return entry;
    }

    public void register() {
        pending.forEach(Runnable::run);
        pending.clear();
    }
}
