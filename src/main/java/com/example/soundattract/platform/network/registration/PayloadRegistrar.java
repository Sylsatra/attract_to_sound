package com.example.soundattract.platform.network.registration;

import com.example.soundattract.platform.api.distmarker.Dist;
import com.example.soundattract.platform.network.ClientPayloads;
import com.example.soundattract.platform.network.handling.IPayloadContext;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public final class PayloadRegistrar {
    public <T extends CustomPacketPayload> void playToServer(CustomPacketPayload.Type<T> type,
            StreamCodec<? super RegistryFriendlyByteBuf, T> codec, BiConsumer<T, IPayloadContext> handler) {
        PayloadTypeRegistry.playC2S().register(type, codec);
        ServerPlayNetworking.registerGlobalReceiver(type, (message, context) -> {
            if (!context.player().hasDisconnected()) handler.accept(message, context::player);
        });
    }

    public <T extends CustomPacketPayload> void playToClient(CustomPacketPayload.Type<T> type,
            StreamCodec<? super RegistryFriendlyByteBuf, T> codec, BiConsumer<T, IPayloadContext> handler) {
        PayloadTypeRegistry.playS2C().register(type, codec);
        if (Dist.current() == Dist.CLIENT) ClientPayloads.listen(type, handler);
    }
}
