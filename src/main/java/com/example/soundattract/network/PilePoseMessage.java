package com.example.soundattract.network;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import com.example.soundattract.SoundAttractMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record PilePoseMessage(int entityId, Role role, int blockId) implements CustomPacketPayload {
    public enum Role { NONE, MOUND, PILLAR, SPAN, CROSSER, THROWER, HAMMERER }

    public static final Type<PilePoseMessage> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SoundAttractMod.MOD_ID, "pile_pose"));
    public static final StreamCodec<FriendlyByteBuf, PilePoseMessage> STREAM_CODEC = StreamCodec.of(
            (buf, message) -> buf.writeVarInt(message.entityId).writeEnum(message.role).writeVarInt(message.blockId),
            buf -> new PilePoseMessage(buf.readVarInt(), buf.readEnum(Role.class), buf.readVarInt()));
    private static final String CLIENT_TAG = "soundattractPileRole";
    private static final String CLIENT_BLOCK_TAG = "soundattractHammeredBlock";

    public static void handle(PilePoseMessage message, IPayloadContext context) {
        context.enqueueWork(() -> {
            Entity entity = context.player().level().getEntity(message.entityId);
            if (entity == null) return;
            entity.getPersistentData().putInt(CLIENT_TAG, message.role.ordinal());
            entity.getPersistentData().putInt(CLIENT_BLOCK_TAG, message.blockId);
        });
    }

    public static BlockState hammeredBlock(Entity entity) {
        return Block.stateById(entity.getPersistentData().getInt(CLIENT_BLOCK_TAG));
    }

    public static Role roleOf(Entity entity) {
        return Role.values()[entity.getPersistentData().getInt(CLIENT_TAG)];
    }

    @Override
    public Type<PilePoseMessage> type() {
        return TYPE;
    }
}
