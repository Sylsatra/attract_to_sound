package com.example.soundattract.platform.network;

import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/** Sends messages. Whoever does not have this mod, or another version of it, is left out. */
public final class PacketDistributor {
    private PacketDistributor() {
    }

    public static void sendToServer(CustomPacketPayload message) {
        ClientPayloads.send(message);
    }

    public static void sendToPlayer(ServerPlayer player, CustomPacketPayload message) {
        if (player.connection != null && ServerPlayNetworking.canSend(player, message.type())) ServerPlayNetworking.send(player, message);
    }

    public static void sendToPlayersTrackingEntity(Entity entity, CustomPacketPayload message) {
        for (ServerPlayer player : PlayerLookup.tracking(entity)) if (player != entity) sendToPlayer(player, message);
    }

    public static void sendToPlayersTrackingEntityAndSelf(Entity entity, CustomPacketPayload message) {
        sendToPlayersTrackingEntity(entity, message);
        if (entity instanceof ServerPlayer self) sendToPlayer(self, message);
    }
}
