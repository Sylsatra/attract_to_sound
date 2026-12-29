package com.example.soundattract.camo;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.platform.api.distmarker.Dist;
import com.example.soundattract.platform.client.event.ClientPlayerNetworkEvent;
import com.example.soundattract.platform.client.event.RenderLivingEvent;
import com.example.soundattract.platform.event.level.LevelEvent;
import com.example.soundattract.platform.eventbus.api.SubscribeEvent;
import com.example.soundattract.platform.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = SoundAttractMod.MOD_ID, value = Dist.CLIENT)
public class CamoRuntimeEvents {

    @SubscribeEvent
    public static void onRenderLivingPre(RenderLivingEvent.Pre event) {
        ArmorValidationTracker.clearForEntity(event.getEntity());
    }

    @SubscribeEvent
    public static void onClientLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            CamoTextureGenerator.clearCaches();
        }
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        CamoTextureGenerator.clearCaches();
    }
}
