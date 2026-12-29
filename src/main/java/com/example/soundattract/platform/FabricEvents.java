package com.example.soundattract.platform;

import com.example.soundattract.platform.common.MinecraftForge;
import com.example.soundattract.platform.event.RegisterCommandsEvent;
import com.example.soundattract.platform.event.TagsUpdatedEvent;
import com.example.soundattract.platform.event.TickEvent;
import com.example.soundattract.platform.event.entity.EntityLeaveLevelEvent;
import com.example.soundattract.platform.event.entity.player.PlayerEvent;
import com.example.soundattract.platform.event.entity.player.PlayerInteractEvent;
import com.example.soundattract.platform.event.level.BlockEvent;
import com.example.soundattract.platform.event.level.ChunkEvent;
import com.example.soundattract.platform.event.level.LevelEvent;
import com.example.soundattract.platform.event.server.ServerAboutToStartEvent;
import com.example.soundattract.platform.event.server.ServerStartedEvent;
import com.example.soundattract.platform.event.server.ServerStartingEvent;
import com.example.soundattract.platform.event.server.ServerStoppedEvent;
import com.example.soundattract.platform.event.server.ServerStoppingEvent;
import com.example.soundattract.platform.server.ServerLifecycleHooks;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResultHolder;

/** Turns Fabric's events into the ones the shared code listens to. What Fabric has no event for is in mixin.platform. */
public final class FabricEvents {
    private static final ResourceLocation FIRST = new ResourceLocation("soundattract", "first");
    private static final ResourceLocation LAST = new ResourceLocation("soundattract", "last");

    private FabricEvents() {
    }

    public static void register() {
        // Before other mods ask for the server, and after the settings of the world were read.
        ServerLifecycleEvents.SERVER_STARTING.addPhaseOrdering(FIRST, Event.DEFAULT_PHASE);
        ServerLifecycleEvents.SERVER_STARTING.addPhaseOrdering(Event.DEFAULT_PHASE, LAST);
        ServerLifecycleEvents.SERVER_STARTING.register(FIRST, ServerLifecycleHooks::setCurrentServer);
        ServerLifecycleEvents.SERVER_STARTING.register(LAST, server -> post(new ServerAboutToStartEvent(server)));
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            post(new ServerStartingEvent(server));
            post(new ServerStartedEvent(server));
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> post(new ServerStoppingEvent(server)));
        ServerLifecycleEvents.SERVER_STOPPED.addPhaseOrdering(Event.DEFAULT_PHASE, LAST);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> post(new ServerStoppedEvent(server)));
        ServerLifecycleEvents.SERVER_STOPPED.register(LAST, server -> ServerLifecycleHooks.setCurrentServer(null));

        ServerTickEvents.START_SERVER_TICK.register(server -> post(new TickEvent.ServerTickEvent(TickEvent.Phase.START, server)));
        ServerTickEvents.END_SERVER_TICK.register(server -> post(new TickEvent.ServerTickEvent(TickEvent.Phase.END, server)));
        ServerTickEvents.START_WORLD_TICK.register(level -> post(new TickEvent.LevelTickEvent(TickEvent.Phase.START, level)));
        ServerTickEvents.END_WORLD_TICK.register(level -> post(new TickEvent.LevelTickEvent(TickEvent.Phase.END, level)));

        ServerWorldEvents.UNLOAD.register((server, level) -> post(new LevelEvent.Unload(level)));
        ServerChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> post(new ChunkEvent.Unload(level, chunk)));
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> post(new EntityLeaveLevelEvent(entity, level)));

        ServerPlayerEvents.COPY_FROM.register((before, after, alive) -> post(new PlayerEvent.Clone(after, before, !alive)));
        ServerPlayerEvents.AFTER_RESPAWN.register((before, after, alive) -> post(new PlayerEvent.PlayerRespawnEvent(after)));

        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
            post(new BlockEvent.BreakEvent(level, pos));
            return true;
        });
        UseItemCallback.EVENT.register((player, level, hand) -> {
            var stack = player.getItemInHand(hand);
            return !player.isSpectator() && post(new PlayerInteractEvent.RightClickItem(player, stack))
                    ? InteractionResultHolder.success(player.getItemInHand(hand)) : InteractionResultHolder.pass(stack);
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> post(new RegisterCommandsEvent(dispatcher)));
        CommonLifecycleEvents.TAGS_LOADED.register((registries, client) -> post(new TagsUpdatedEvent()));
    }

    private static boolean post(com.example.soundattract.platform.eventbus.api.Event event) {
        return MinecraftForge.EVENT_BUS.post(event);
    }
}
