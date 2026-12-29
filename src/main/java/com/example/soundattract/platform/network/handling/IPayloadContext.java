package com.example.soundattract.platform.network.handling;

import net.minecraft.world.entity.player.Player;

/** Where a message came from. Handlers already run on the game thread. */
public interface IPayloadContext {
    /** The player who sent it, or on a client its own player. */
    Player player();

    default void enqueueWork(Runnable work) {
        work.run();
    }
}
