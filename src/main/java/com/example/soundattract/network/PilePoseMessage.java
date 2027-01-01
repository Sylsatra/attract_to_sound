package com.example.soundattract.network;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record PilePoseMessage(int entityId, Role role, int blockId) {
    public enum Role { NONE, MOUND, PILLAR, SPAN, CROSSER, THROWER, HAMMERER }

    private static final String CLIENT_TAG = "soundattractPileRole";
    private static final String CLIENT_BLOCK_TAG = "soundattractHammeredBlock";

    public static void encode(PilePoseMessage message, FriendlyByteBuf buffer) {
        buffer.writeVarInt(message.entityId);
        buffer.writeEnum(message.role);
        buffer.writeVarInt(message.blockId);
    }

    public static PilePoseMessage decode(FriendlyByteBuf buffer) {
        return new PilePoseMessage(buffer.readVarInt(), buffer.readEnum(Role.class), buffer.readVarInt());
    }

    public static void handle(PilePoseMessage message, Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHandler.apply(message)));
        context.setPacketHandled(true);
    }

    public static BlockState hammeredBlock(Entity entity) {
        return Block.stateById(entity.getPersistentData().getInt(CLIENT_BLOCK_TAG));
    }

    public static Role roleOf(Entity entity) {
        return Role.values()[entity.getPersistentData().getInt(CLIENT_TAG)];
    }

    private static class ClientHandler {
        private static void apply(PilePoseMessage message) {
            net.minecraft.client.multiplayer.ClientLevel level = net.minecraft.client.Minecraft.getInstance().level;
            Entity entity = level == null ? null : level.getEntity(message.entityId);
            if (entity == null) return;
            entity.getPersistentData().putInt(CLIENT_TAG, message.role.ordinal());
            entity.getPersistentData().putInt(CLIENT_BLOCK_TAG, message.blockId);
        }
    }
}
