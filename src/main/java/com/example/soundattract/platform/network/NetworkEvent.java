package com.example.soundattract.platform.network;

import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

public final class NetworkEvent {
    private NetworkEvent() {
    }

    /** Where a message came from. Handlers already run on the game thread. */
    public static final class Context {
        private final ServerPlayer sender;

        public Context(@Nullable ServerPlayer sender) {
            this.sender = sender;
        }

        /** The player who sent it, or null for a message from the server. */
        @Nullable
        public ServerPlayer getSender() {
            return sender;
        }

        public void enqueueWork(Runnable work) {
            work.run();
        }

        public void setPacketHandled(boolean handled) {
        }
    }
}
