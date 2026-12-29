package com.example.soundattract.camo;

import com.example.soundattract.platform.client.event.EntityRenderersEvent;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.EntityType;

@Environment(EnvType.CLIENT)
public final class CamoEntityRendererLookup {
    private CamoEntityRendererLookup() {
    }

    public static EntityRenderer<?> getRenderer(EntityRenderersEvent.AddLayers event, EntityType<?> type) {
        return event.getRenderer(type);
    }
}
