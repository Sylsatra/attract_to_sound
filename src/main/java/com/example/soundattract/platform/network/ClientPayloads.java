package com.example.soundattract.platform.network;

import com.example.soundattract.platform.network.handling.IPayloadContext;
import java.util.function.BiConsumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The client half of the messages, apart so that a server never loads client classes. */
@Environment(EnvType.CLIENT)
public final class ClientPayloads {
    private ClientPayloads() {
    }

    public static <T extends CustomPacketPayload> void listen(CustomPacketPayload.Type<T> type, BiConsumer<T, IPayloadContext> handler) {
        ClientPlayNetworking.registerGlobalReceiver(type, (message, context) -> handler.accept(message, context::player));
    }

    static void send(CustomPacketPayload message) {
        if (Minecraft.getInstance().getConnection() != null && ClientPlayNetworking.canSend(message.type())) ClientPlayNetworking.send(message);
    }
}
