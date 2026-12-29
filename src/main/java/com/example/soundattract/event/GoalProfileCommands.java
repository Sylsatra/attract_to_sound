package com.example.soundattract.event;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.ai.GoalProfileReportWriter;
import com.example.soundattract.ai.GoalProfiler;
import com.example.soundattract.config.GoalArbitrationConfig;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import com.example.soundattract.platform.event.RegisterCommandsEvent;
import com.example.soundattract.platform.event.TickEvent;
import com.example.soundattract.platform.eventbus.api.SubscribeEvent;
import com.example.soundattract.platform.fml.common.Mod;
import com.example.soundattract.platform.registries.ForgeRegistries;

import java.nio.file.Path;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = SoundAttractMod.MOD_ID)
public final class GoalProfileCommands {
    private GoalProfileCommands() {}

    @SubscribeEvent
    public static void registerCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("soundattract")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("goals")
                        .then(Commands.literal("profile")
                                .then(Commands.literal("status").executes(context -> status(context.getSource())))
                                .then(Commands.literal("stop").executes(context -> stop(context.getSource())))
                                .then(Commands.literal("start")
                                        .then(Commands.argument("seconds", IntegerArgumentType.integer(1, 600))
                                                .executes(context -> start(context.getSource(),
                                                        IntegerArgumentType.getInteger(context, "seconds"), null, null, false))
                                                .then(Commands.argument("entity", EntityArgument.entity())
                                                        .executes(context -> start(context.getSource(),
                                                                IntegerArgumentType.getInteger(context, "seconds"),
                                                                EntityArgument.getEntity(context, "entity"), null, false)))))
                                .then(Commands.literal("start_adaptive")
                                        .then(Commands.argument("seconds", IntegerArgumentType.integer(1, 600))
                                                .executes(context -> start(context.getSource(),
                                                        IntegerArgumentType.getInteger(context, "seconds"), null, null, true))
                                                .then(Commands.argument("entity", EntityArgument.entity())
                                                        .executes(context -> start(context.getSource(),
                                                                IntegerArgumentType.getInteger(context, "seconds"),
                                                                EntityArgument.getEntity(context, "entity"), null, true)))))
                                .then(Commands.literal("start_type")
                                        .then(Commands.argument("seconds", IntegerArgumentType.integer(1, 600))
                                                .then(Commands.argument("entity_type", ResourceLocationArgument.id())
                                                        .executes(context -> start(context.getSource(),
                                                                IntegerArgumentType.getInteger(context, "seconds"), null,
                                                                ResourceLocationArgument.getId(context, "entity_type").toString(), false)))))
                                .then(Commands.literal("start_type_adaptive")
                                        .then(Commands.argument("seconds", IntegerArgumentType.integer(1, 600))
                                                .then(Commands.argument("entity_type", ResourceLocationArgument.id())
                                                        .executes(context -> start(context.getSource(),
                                                                IntegerArgumentType.getInteger(context, "seconds"), null,
                                                                ResourceLocationArgument.getId(context, "entity_type").toString(), true))))))));
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        GoalProfiler.ProfileReport report = GoalProfiler.expireIfNeeded();
        if (report != null) writeReport(event.getServer(), null, report);
    }

    private static int status(net.minecraft.commands.CommandSourceStack source) {
        if (!GoalArbitrationConfig.ENABLE_PROFILE_COMMANDS.get()) {
            source.sendFailure(Component.literal("Goal profiling commands are disabled in config/soundattract/goal-arbitration.toml."));
            return 0;
        }
        if (GoalProfiler.isActive()) {
            source.sendSuccess(() -> Component.literal("Goal profile capture is active; about "
                    + GoalProfiler.remainingSeconds() + " seconds remain."), false);
        } else {
            source.sendSuccess(() -> Component.literal("No goal profile capture is active."), false);
        }
        return 1;
    }

    private static int start(net.minecraft.commands.CommandSourceStack source, int requestedSeconds,
                             Entity focusEntity, String focusEntityType, boolean adaptiveYield) {
        if (!GoalArbitrationConfig.ENABLE_PROFILE_COMMANDS.get()) {
            source.sendFailure(Component.literal("Goal profiling commands are disabled in config/soundattract/goal-arbitration.toml."));
            return 0;
        }
        int duration = Math.min(requestedSeconds, GoalArbitrationConfig.MAX_PROFILE_SECONDS.get());
        String selectedEntityType = focusEntityType;
        if (focusEntity != null && !(focusEntity instanceof Mob)) {
            source.sendFailure(Component.literal("The selected entity must be a mob."));
            return 0;
        }
        if (focusEntityType != null) {
            net.minecraft.resources.ResourceLocation typeId = net.minecraft.resources.ResourceLocation.tryParse(focusEntityType);
            if (typeId == null || ForgeRegistries.ENTITY_TYPES.getValue(typeId) == null) {
                source.sendFailure(Component.literal("Unknown entity type: " + focusEntityType));
                return 0;
            }
        } else if (focusEntity instanceof Mob mob) {
            net.minecraft.resources.ResourceLocation typeId = ForgeRegistries.ENTITY_TYPES.getKey(mob.getType());
            if (typeId != null) selectedEntityType = typeId.toString();
        }
        if (adaptiveYield && !GoalArbitrationConfig.ENABLE_ADAPTIVE_CAPTURE.get()) {
            source.sendFailure(Component.literal("Adaptive profile capture is disabled in config/soundattract/goal-arbitration.toml."));
            return 0;
        }
        java.util.UUID focusUuid = focusEntity == null ? null : focusEntity.getUUID();
        int sampleEvery = focusUuid == null ? GoalArbitrationConfig.SAMPLE_EVERY_N_MOBS.get() : 1;
        java.util.UUID initiator = source.getEntity() instanceof ServerPlayer player ? player.getUUID() : null;
        final String reportScopeType = selectedEntityType;
        if (!GoalProfiler.start(initiator, focusUuid, reportScopeType, sampleEvery, duration, adaptiveYield)) {
            source.sendFailure(Component.literal("A goal profile capture is already active. Stop it before starting another."));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Started a " + duration + " second goal profile capture"
                + (focusUuid != null ? " for entity " + focusUuid : reportScopeType != null ? " for " + reportScopeType : " across sampled mobs")
                + (adaptiveYield ? " with adaptive yielding enabled for selected mobs." : ".")), false);
        return 1;
    }

    private static int stop(net.minecraft.commands.CommandSourceStack source) {
        GoalProfiler.ProfileReport report = GoalProfiler.stop();
        if (report == null) {
            source.sendFailure(Component.literal("No goal profile capture is active."));
            return 0;
        }
        writeReport(source.getServer(), source, report);
        source.sendSuccess(() -> Component.literal("Goal profile captured; writing the offline HTML and JSON reports under config/soundattract/goal-diagnostics."), false);
        return 1;
    }

    private static void writeReport(MinecraftServer server, net.minecraft.commands.CommandSourceStack source,
                                   GoalProfiler.ProfileReport report) {
        GoalProfileReportWriter.write(report).whenComplete((files, error) -> server.execute(() -> {
            if (error != null) {
                SoundAttractMod.LOGGER.error("Failed to write goal profile report", error);
                if (source != null) source.sendFailure(Component.literal("Could not write the goal profile report: " + error.getMessage()));
                else sendToInitiator(server, report.initiator(), Component.literal("Could not write the goal profile report: " + error.getMessage()));
                return;
            }
            SoundAttractMod.LOGGER.info("Wrote goal profile: html={} json={} metrics={} events={}",
                    files.htmlPath(), files.jsonPath(), files.metricRows(), files.events());
            Component readyMessage = profileReadyMessage(files.htmlPath());
            if (source != null) source.sendSuccess(() -> readyMessage, false);
            else sendToInitiator(server, report.initiator(), readyMessage);
        }));
    }

    private static Component profileReadyMessage(Path htmlPath) {
        String absolutePath = htmlPath.toAbsolutePath().normalize().toString();
        Component link = Component.literal("Open HTML report").withStyle(style -> style
                .withColor(ChatFormatting.GREEN)
                .withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_FILE, absolutePath))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(absolutePath))));
        return Component.literal("Goal profile ready: ").append(link);
    }

    private static void sendToInitiator(MinecraftServer server, UUID initiator, Component message) {
        if (initiator == null) return;
        ServerPlayer player = server.getPlayerList().getPlayer(initiator);
        if (player != null) player.sendSystemMessage(message);
    }
}
