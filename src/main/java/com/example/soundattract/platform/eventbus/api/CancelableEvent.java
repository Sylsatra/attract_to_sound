package com.example.soundattract.platform.eventbus.api;

public class CancelableEvent extends Event {
    @Override
    public boolean isCancelable() {
        return true;
    }
}
