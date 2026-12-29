package com.example.soundattract.platform.network;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

/** The client half of {@link SimpleChannel}, apart so that a server never loads client classes. */
@Environment(EnvType.CLIENT)
public final class ClientChannel {
    private ClientChannel() {
    }

    public static void listen(SimpleChannel channel) {
        ClientPlayNetworking.registerGlobalReceiver(channel.id(), (client, listener, buffer, reply) ->
                client.execute(channel.read(buffer, null)));
    }

    static void send(SimpleChannel channel, Object message) {
        if (Minecraft.getInstance().getConnection() == null || !ClientPlayNetworking.canSend(channel.id())) return;
        ClientPlayNetworking.send(channel.id(), channel.write(message));
    }
}
