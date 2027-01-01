package com.example.soundattract.network;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record MobMoodMessage(int entityId, Mood mood, Reaction reaction) {
    public enum Mood { NONE, INVESTIGATE, CHASE, BREAK }

    public enum Reaction { NONE, HEAR, SPOT }

    private static final String MOOD_TAG = "soundattractMood";
    private static final String REACTION_TAG = "soundattractReaction";
    private static final String REACTED_AT_TAG = "soundattractReactedAt";

    public static void encode(MobMoodMessage message, FriendlyByteBuf buffer) {
        buffer.writeVarInt(message.entityId);
        buffer.writeEnum(message.mood);
        buffer.writeEnum(message.reaction);
    }

    public static MobMoodMessage decode(FriendlyByteBuf buffer) {
        return new MobMoodMessage(buffer.readVarInt(), buffer.readEnum(Mood.class), buffer.readEnum(Reaction.class));
    }

    public static void handle(MobMoodMessage message, Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHandler.handle(message)));
        context.setPacketHandled(true);
    }

    private static void apply(MobMoodMessage message, Entity entity) {
        CompoundTag data = entity.getPersistentData();
        data.putInt(MOOD_TAG, message.mood.ordinal());
        if (message.reaction == Reaction.NONE) return;
        data.putInt(REACTION_TAG, message.reaction.ordinal());
        data.putInt(REACTED_AT_TAG, entity.tickCount);
    }

    public static Mood moodOf(Entity entity) {
        return Mood.values()[entity.getPersistentData().getInt(MOOD_TAG)];
    }

    public static Reaction reactionOf(Entity entity) {
        return Reaction.values()[entity.getPersistentData().getInt(REACTION_TAG)];
    }

    public static int reactedAt(Entity entity) {
        return entity.getPersistentData().getInt(REACTED_AT_TAG);
    }

    private static class ClientHandler {
        private static void handle(MobMoodMessage message) {
            net.minecraft.client.multiplayer.ClientLevel level = net.minecraft.client.Minecraft.getInstance().level;
            Entity entity = level == null ? null : level.getEntity(message.entityId);
            if (entity != null) apply(message, entity);
        }
    }
}
