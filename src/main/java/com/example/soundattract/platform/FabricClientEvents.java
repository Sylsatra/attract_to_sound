package com.example.soundattract.platform;

import com.example.soundattract.platform.client.event.RenderLevelStageEvent;
import com.example.soundattract.platform.common.NeoForge;
import com.example.soundattract.platform.event.tick.LevelTickEvent;
import com.example.soundattract.platform.client.event.ClientTickEvent;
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
        ClientTickEvents.START_CLIENT_TICK.register(client -> post(new ClientTickEvent.Pre()));
        ClientTickEvents.END_CLIENT_TICK.register(client -> post(new ClientTickEvent.Post()));
        ClientTickEvents.START_WORLD_TICK.register(level -> post(new LevelTickEvent.Pre(level)));
        ClientTickEvents.END_WORLD_TICK.register(level -> post(new LevelTickEvent.Post(level)));
        ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> post(new EntityLeaveLevelEvent(entity, level)));
        WorldRenderEvents.AFTER_TRANSLUCENT.register(context ->
                post(new RenderLevelStageEvent(RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS,
                        context.matrixStack(), context.tickCounter(), context.camera())));
    }

    private static void post(com.example.soundattract.platform.eventbus.api.Event event) {
        NeoForge.EVENT_BUS.post(event);
    }
}
