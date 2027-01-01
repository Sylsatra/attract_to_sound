package com.example.soundattract.platform.registries;

import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;

public final class DeferredHolder<R, T extends R> implements Supplier<T> {
    private final ResourceLocation id;
    private T value;

    DeferredHolder(ResourceLocation id) {
        this.id = id;
    }

    void set(T value) {
        this.value = value;
    }

    public ResourceLocation getId() {
        return id;
    }

    public boolean isPresent() {
        return value != null;
    }

    @Override
    public T get() {
        if (value == null) throw new IllegalStateException(id + " is not registered yet");
        return value;
    }
}
