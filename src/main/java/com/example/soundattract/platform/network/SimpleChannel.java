package com.example.soundattract.platform.network;

import io.netty.handler.codec.DecoderException;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/** This mod's messages, sent over one channel with a number in front. Other versions of the mod ignore them. */
public final class SimpleChannel {
    private record Message<M>(int id, BiConsumer<M, FriendlyByteBuf> encoder, Function<FriendlyByteBuf, M> decoder,
                              BiConsumer<M, Supplier<NetworkEvent.Context>> handler) {
    }

    private final ResourceLocation id;
    private final Map<Class<?>, Message<?>> byClass = new HashMap<>();
    private final Map<Integer, Message<?>> byId = new HashMap<>();

    public SimpleChannel(ResourceLocation id) {
        this.id = id;
    }

    public ResourceLocation id() {
        return id;
    }

    public <M> void message(Class<M> type, int number, BiConsumer<M, FriendlyByteBuf> encoder,
                            Function<FriendlyByteBuf, M> decoder, BiConsumer<M, Supplier<NetworkEvent.Context>> handler) {
        Message<M> message = new Message<>(number, encoder, decoder, handler);
        byClass.put(type, message);
        byId.put(number, message);
    }

    /** Starts receiving what clients send. */
    public void listenOnServer() {
        ServerPlayNetworking.registerGlobalReceiver(id, (server, player, listener, buffer, reply) -> {
            Runnable work = read(buffer, player);
            server.execute(() -> {
                if (!player.hasDisconnected()) work.run();
            });
        });
    }

    /** Reads one message on the network thread; the result must run on the game thread. */
    public Runnable read(FriendlyByteBuf buffer, @Nullable ServerPlayer sender) {
        int number = buffer.readUnsignedByte();
        Message<?> message = byId.get(number);
        if (message == null) throw new DecoderException("Unknown message " + number + " on " + id);
        return read(message, buffer, sender);
    }

    private static <M> Runnable read(Message<M> message, FriendlyByteBuf buffer, ServerPlayer sender) {
        M value = message.decoder.apply(buffer);
        return () -> message.handler.accept(value, () -> new NetworkEvent.Context(sender));
    }

    @SuppressWarnings("unchecked")
    public <M> FriendlyByteBuf write(M message) {
        Message<M> type = (Message<M>) byClass.get(message.getClass());
        if (type == null) throw new IllegalArgumentException("Not a registered message: " + message.getClass());
        FriendlyByteBuf buffer = PacketByteBufs.create();
        buffer.writeByte(type.id);
        type.encoder.accept(message, buffer);
        return buffer;
    }

    public void send(PacketDistributor.Target target, Object message) {
        if (target.players().isEmpty()) return;
        FriendlyByteBuf buffer = null;
        for (ServerPlayer player : target.players()) {
            if (!ServerPlayNetworking.canSend(player, id)) continue;
            if (buffer == null) buffer = write(message);
            ServerPlayNetworking.send(player, id, PacketByteBufs.copy(buffer));
        }
    }

    public void sendToServer(Object message) {
        ClientChannel.send(this, message);
    }
}
