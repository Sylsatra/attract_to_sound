package com.example.soundattract.testing;

import com.mojang.authlib.GameProfile;
import net.minecraft.server.level.ServerLevel;

/** A player without a connection. */
public final class FakePlayer extends net.fabricmc.fabric.api.entity.FakePlayer {
    public FakePlayer(ServerLevel level, GameProfile profile) {
        super(level, profile);
    }
}
