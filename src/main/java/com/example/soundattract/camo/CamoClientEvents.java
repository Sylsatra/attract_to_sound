package com.example.soundattract.camo;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.integration.tacz.TaczCamoDebug;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.IllagerModel;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.AbstractIllager;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = SoundAttractMod.MOD_ID, value = Dist.CLIENT)
public class CamoClientEvents {

    @SubscribeEvent
    public static void onAddLayers(EntityRenderersEvent.AddLayers event) {
        event.getSkins().forEach(skin -> {
            PlayerRenderer renderer = event.getSkin(skin);
            if (renderer != null) {
                renderer.addLayer(new CamoRenderLayer(renderer));
            }
        });

        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            tryAddLayer(event, type);
        }

        if (ModList.get().isLoaded("geckolib")) {
            com.example.soundattract.gecko.GeckoCamoLayerRegistration.addLayers(event);
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void tryAddLayer(EntityRenderersEvent.AddLayers event, EntityType<?> type) {
        boolean traceTacz = TaczCamoDebug.isTracked(type);
        EntityRenderer<?> renderer = CamoEntityRendererLookup.getRenderer(event, type);

        if (renderer == null) {
            if (traceTacz) {
                TaczCamoDebug.logLayerStatus(type, "generic_living_renderer", "renderer_missing", null);
            }
            return;
        }

        if (renderer instanceof LivingEntityRenderer livingRenderer) {
            var model = livingRenderer.getModel();

            if (model instanceof HumanoidModel humanoid) {

                if (type != EntityType.PLAYER) {
                    livingRenderer.addLayer(new GenericMobCamoLayer(livingRenderer));
                    if (traceTacz) {
                        TaczCamoDebug.logLayerStatus(type, "generic_humanoid", "added", renderer.getClass().getName());
                    }
                }
            } else if (model instanceof IllagerModel illager) {
                livingRenderer.addLayer(new GenericMobCamoLayer.Illager((RenderLayerParent<AbstractIllager, IllagerModel<AbstractIllager>>) livingRenderer));
                if (traceTacz) {
                    TaczCamoDebug.logLayerStatus(type, "generic_illager", "added", renderer.getClass().getName());
                }
            } else if (model instanceof VillagerModel villager) {
                livingRenderer.addLayer(new GenericMobCamoLayer.VillagerLayer(livingRenderer));
                if (traceTacz) {
                    TaczCamoDebug.logLayerStatus(type, "generic_villager", "added", renderer.getClass().getName());
                }
            } else if (traceTacz) {
                TaczCamoDebug.logLayerStatus(type, "generic_living_renderer", "unsupported_model:" + model.getClass().getName(), renderer.getClass().getName());
            }
        }
    }
}
