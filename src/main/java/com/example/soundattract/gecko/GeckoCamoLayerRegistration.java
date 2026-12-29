package com.example.soundattract.gecko;

import net.minecraft.world.entity.EntityType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import com.example.soundattract.platform.client.event.EntityRenderersEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

@Environment(EnvType.CLIENT)
public final class GeckoCamoLayerRegistration {
    private GeckoCamoLayerRegistration() {
    }

    public static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            tryAddLayer(event, type);
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void tryAddLayer(EntityRenderersEvent.AddLayers event, EntityType<?> type) {
        EntityRenderer<?> renderer = event.getRenderer(type);

        if (renderer == null) {
            return;
        }

        if (!(renderer instanceof GeoEntityRenderer geoRenderer)) {
            return;
        }
        boolean alreadyRegistered = geoRenderer.getRenderLayers().stream()
                .anyMatch(layer -> layer instanceof CamoGeoLayer<?>);
        if (!alreadyRegistered) {
            geoRenderer.addRenderLayer(new CamoGeoLayer(geoRenderer));
        }
    }
}
