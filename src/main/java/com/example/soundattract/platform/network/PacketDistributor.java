package com.example.soundattract.platform.network;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/** Who should get a message. */
public final class PacketDistributor<T> {
    public record Target(Collection<ServerPlayer> players) {
    }

    public static final PacketDistributor<ServerPlayer> PLAYER = new PacketDistributor<>(List::of);
    public static final PacketDistributor<Entity> TRACKING_ENTITY = new PacketDistributor<>(PlayerLookup::tracking);
    public static final PacketDistributor<Entity> TRACKING_ENTITY_AND_SELF = new PacketDistributor<>(entity -> {
        if (!(entity instanceof ServerPlayer self)) return PlayerLookup.tracking(entity);
        Set<ServerPlayer> players = new LinkedHashSet<>(PlayerLookup.tracking(entity));
        players.add(self);
        return players;
    });

    private final Function<T, Collection<ServerPlayer>> players;

    private PacketDistributor(Function<T, Collection<ServerPlayer>> players) {
        this.players = players;
    }

    public Target with(Supplier<? extends T> subject) {
        return new Target(players.apply(subject.get()));
    }
}
