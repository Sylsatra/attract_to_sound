package com.example.soundattract.network;

import com.example.soundattract.SoundAttractMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import com.example.soundattract.platform.network.handling.IPayloadContext;

/** Tells clients which mobs to draw climbing, because their part in a living bridge is otherwise only known to the server. */
public record PilePoseMessage(int entityId, Role role) implements CustomPacketPayload {
    public enum Role { NONE, MOUND, PILLAR }

    public static final Type<PilePoseMessage> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SoundAttractMod.MOD_ID, "pile_pose"));
    public static final StreamCodec<FriendlyByteBuf, PilePoseMessage> STREAM_CODEC = StreamCodec.of(
            (buf, message) -> buf.writeVarInt(message.entityId).writeEnum(message.role),
            buf -> new PilePoseMessage(buf.readVarInt(), buf.readEnum(Role.class)));
    private static final String CLIENT_TAG = "soundattractPileRole";

    public static void handle(PilePoseMessage message, IPayloadContext context) {
        context.enqueueWork(() -> {
            Entity entity = context.player().level().getEntity(message.entityId);
            // Kept on the client's copy of the mob, so it is forgotten together with the mob.
            if (entity != null) com.example.soundattract.component.LivingBridgeEntityData.get(entity).putInt(CLIENT_TAG, message.role.ordinal());
        });
    }

    public static Role roleOf(Entity entity) {
        return Role.values()[com.example.soundattract.component.LivingBridgeEntityData.get(entity).getInt(CLIENT_TAG)];
    }

    @Override
    public Type<PilePoseMessage> type() {
        return TYPE;
    }
}
