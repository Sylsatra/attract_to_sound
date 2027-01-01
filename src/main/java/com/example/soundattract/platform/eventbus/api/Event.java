package com.example.soundattract.platform.eventbus.api;

public class Event {
    private boolean canceled;

    public boolean isCancelable() {
        return false;
    }

    public final boolean isCanceled() {
        return canceled;
    }

    public final void setCanceled(boolean cancel) {
        if (!isCancelable()) throw new UnsupportedOperationException(getClass().getName() + " cannot be cancelled");
        canceled = cancel;
    }
}
