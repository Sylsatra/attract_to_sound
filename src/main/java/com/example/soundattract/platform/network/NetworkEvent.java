package com.example.soundattract.platform.network;

import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

public final class NetworkEvent {
    private NetworkEvent() {
    }

    public static final class Context {
        private final ServerPlayer sender;

        public Context(@Nullable ServerPlayer sender) {
            this.sender = sender;
        }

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
