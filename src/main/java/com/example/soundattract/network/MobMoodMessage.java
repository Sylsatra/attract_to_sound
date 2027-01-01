package com.example.soundattract.network;

import com.example.soundattract.SoundAttractMod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import com.example.soundattract.platform.network.handling.IPayloadContext;

public record MobMoodMessage(int entityId, Mood mood, Reaction reaction) implements CustomPacketPayload {
    public enum Mood { NONE, INVESTIGATE, CHASE, BREAK }

    public enum Reaction { NONE, HEAR, SPOT }

    private static final String MOOD_TAG = "soundattractMood";
    private static final String REACTION_TAG = "soundattractReaction";
    private static final String REACTED_AT_TAG = "soundattractReactedAt";

    public static final Type<MobMoodMessage> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SoundAttractMod.MOD_ID, "mob_mood"));
    public static final StreamCodec<FriendlyByteBuf, MobMoodMessage> STREAM_CODEC = StreamCodec.of(
            (buf, message) -> buf.writeVarInt(message.entityId).writeEnum(message.mood).writeEnum(message.reaction),
            buf -> new MobMoodMessage(buf.readVarInt(), buf.readEnum(Mood.class), buf.readEnum(Reaction.class)));

    public static void handle(MobMoodMessage message, IPayloadContext context) {
        context.enqueueWork(() -> {
            Entity entity = context.player().level().getEntity(message.entityId);
            if (entity != null) apply(message, entity);
        });
    }

    private static void apply(MobMoodMessage message, Entity entity) {
        CompoundTag data = com.example.soundattract.component.LivingBridgeEntityData.get(entity);
        data.putInt(MOOD_TAG, message.mood.ordinal());
        if (message.reaction == Reaction.NONE) return;
        data.putInt(REACTION_TAG, message.reaction.ordinal());
        data.putInt(REACTED_AT_TAG, entity.tickCount);
    }

    public static Mood moodOf(Entity entity) {
        return Mood.values()[com.example.soundattract.component.LivingBridgeEntityData.get(entity).getInt(MOOD_TAG)];
    }

    public static Reaction reactionOf(Entity entity) {
        return Reaction.values()[com.example.soundattract.component.LivingBridgeEntityData.get(entity).getInt(REACTION_TAG)];
    }

    public static int reactedAt(Entity entity) {
        return com.example.soundattract.component.LivingBridgeEntityData.get(entity).getInt(REACTED_AT_TAG);
    }

    @Override
    public Type<MobMoodMessage> type() {
        return TYPE;
    }
}
