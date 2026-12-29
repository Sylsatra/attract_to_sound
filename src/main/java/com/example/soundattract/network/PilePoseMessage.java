package com.example.soundattract.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Tells clients which mobs to draw climbing, because their part in a living bridge is otherwise only known to the server. */
public record PilePoseMessage(int entityId, Role role) {
    public enum Role { NONE, MOUND, PILLAR }

    private static final String CLIENT_TAG = "soundattractPileRole";

    public static void encode(PilePoseMessage message, FriendlyByteBuf buffer) {
        buffer.writeVarInt(message.entityId);
        buffer.writeEnum(message.role);
    }

    public static PilePoseMessage decode(FriendlyByteBuf buffer) {
        return new PilePoseMessage(buffer.readVarInt(), buffer.readEnum(Role.class));
    }

    public static void handle(PilePoseMessage message, Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHandler.apply(message)));
        context.setPacketHandled(true);
    }

    public static Role roleOf(Entity entity) {
        return Role.values()[entity.getPersistentData().getInt(CLIENT_TAG)];
    }

    private static class ClientHandler {
        private static void apply(PilePoseMessage message) {
            net.minecraft.client.multiplayer.ClientLevel level = net.minecraft.client.Minecraft.getInstance().level;
            Entity entity = level == null ? null : level.getEntity(message.entityId);
            // Kept on the client's copy of the mob, so it is forgotten together with the mob.
            if (entity != null) entity.getPersistentData().putInt(CLIENT_TAG, message.role.ordinal());
        }
    }
}
