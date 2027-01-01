package com.example.soundattract.loot;

import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.LootTable;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

public class ModLootModifiers {
    private static final Set<ResourceLocation> MODIFIED_MARKER_TABLES = ConcurrentHashMap.newKeySet();
    private static final ConcurrentHashMap<ResourceLocation, AtomicLong> MARKER_CALLBACK_COUNTS = new ConcurrentHashMap<>();

    public static void register() {
        LootTableMarkerFunction.register();
        LootTableEvents.MODIFY.register((key, tableBuilder, source, registries) -> {
            ResourceLocation id = key.location();
            if (applyMarker(id, tableBuilder)) {
                MODIFIED_MARKER_TABLES.add(id);
                MARKER_CALLBACK_COUNTS.computeIfAbsent(id, ignored -> new AtomicLong()).incrementAndGet();
            }
        });
    }

    public static boolean wasMarkerTableModified(ResourceLocation id) {
        return id != null && MODIFIED_MARKER_TABLES.contains(id);
    }

    public static long markerCallbackCount(ResourceLocation id) {
        AtomicLong count = id == null ? null : MARKER_CALLBACK_COUNTS.get(id);
        return count == null ? 0L : count.get();
    }

    public static boolean applyMarker(ResourceLocation id, LootTable.Builder tableBuilder) {
        if (LootModifierTables.isMarkerTable(id)) {
            tableBuilder.apply(LootTableMarkerFunction.builder(id));
            return true;
        }
        return false;
    }
}



