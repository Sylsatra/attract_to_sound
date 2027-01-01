package com.example.soundattract.platform;

import com.example.soundattract.platform.client.event.RenderLevelEvent;
import com.example.soundattract.platform.common.MinecraftForge;
import com.example.soundattract.platform.event.TickEvent;
import com.example.soundattract.platform.event.entity.EntityLeaveLevelEvent;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;

@Environment(EnvType.CLIENT)
public final class FabricClientEvents {
    private FabricClientEvents() {
    }

    public static void register() {
        com.example.soundattract.client.acting.PoseClipsRegistration.register();
        ClientTickEvents.START_CLIENT_TICK.register(client -> post(new TickEvent.ClientTickEvent(TickEvent.Phase.START)));
        ClientTickEvents.END_CLIENT_TICK.register(client -> post(new TickEvent.ClientTickEvent(TickEvent.Phase.END)));
        ClientTickEvents.START_WORLD_TICK.register(level -> post(new TickEvent.LevelTickEvent(TickEvent.Phase.START, level)));
        ClientTickEvents.END_WORLD_TICK.register(level -> post(new TickEvent.LevelTickEvent(TickEvent.Phase.END, level)));
        ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> post(new EntityLeaveLevelEvent(entity, level)));
        WorldRenderEvents.AFTER_TRANSLUCENT.register(context ->
                post(new RenderLevelEvent(context.matrixStack(), context.tickDelta(), context.camera())));
    }

    private static void post(com.example.soundattract.platform.eventbus.api.Event event) {
        MinecraftForge.EVENT_BUS.post(event);
    }
}
