package com.example.soundattract.integration.aeronautics;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import org.joml.Vector3d;

import java.util.Locale;

final class SwarmCommands {
    private static final double MAX_DISTANCE = 96;

    private SwarmCommands() {}

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("soundattract")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("swarm")
                        .then(Commands.literal("attach")
                                .then(Commands.argument("count", IntegerArgumentType.integer(1, 64))
                                        .executes(context -> attach(context.getSource(),
                                                IntegerArgumentType.getInteger(context, "count")))))
                        .then(Commands.literal("release").executes(context -> release(context.getSource())))
                        .then(Commands.literal("status").executes(context -> status(context.getSource())))));
    }

    private static int attach(CommandSourceStack source, int count) {
        ServerSubLevel craft = nearestCraft(source);
        if (craft == null) {
            source.sendFailure(Component.literal("No craft within " + (int) MAX_DISTANCE + " blocks."));
            return 0;
        }
        CraftSwarm swarm = SwarmManager.swarmFor(craft, source.getPosition());
        if (swarm == null) {
            source.sendFailure(Component.literal("Swarms are off in the config, or too many craft are already swarmed."));
            return 0;
        }
        swarm.spawnClingers(count);
        source.sendSuccess(() -> Component.literal("Up to " + count + " zombies are grabbing the craft."), true);
        return count;
    }

    private static int release(CommandSourceStack source) {
        int released = SwarmManager.swarms().stream().mapToInt(CraftSwarm::clingers).sum();
        SwarmManager.releaseAll();
        source.sendSuccess(() -> Component.literal("Released " + released + " zombies."), true);
        return released;
    }

    private static int status(CommandSourceStack source) {
        for (CraftSwarm swarm : SwarmManager.swarms()) {
            ServerSubLevel craft = swarm.craft();
            source.sendSuccess(() -> Component.literal(String.format(Locale.ROOT,
                    "Craft at y %.1f: %d in the pile, %d hanging, mass %.1f, falling %.1f m/s, turning %.1f rad/s",
                    craft.logicalPose().position().y(), swarm.pile() == null ? 0 : swarm.pile().size(), swarm.clingers(), craft.getMassTracker().getMass(),
                    -craft.latestLinearVelocity.y, craft.latestAngularVelocity.y)), false);
        }
        source.sendSuccess(() -> Component.literal(String.format(Locale.ROOT,
                "%d swarms, %.0f microseconds of swarm code per tick",
                SwarmManager.swarms().size(), SwarmManager.averageMicros())), false);
        return SwarmManager.swarms().size();
    }

    private static ServerSubLevel nearestCraft(CommandSourceStack source) {
        ServerSubLevelContainer container = SubLevelContainer.getContainer(source.getLevel());
        if (container == null) return null;
        ServerSubLevel nearest = null;
        double nearestDistance = MAX_DISTANCE * MAX_DISTANCE;
        Vector3d from = new Vector3d(source.getPosition().x, source.getPosition().y, source.getPosition().z);
        for (ServerSubLevel craft : container.getAllSubLevels()) {
            double distance = craft.boundingBox().center(new Vector3d()).distanceSquared(from);
            if (!craft.isRemoved() && distance < nearestDistance) {
                nearest = craft;
                nearestDistance = distance;
            }
        }
        return nearest;
    }
}
