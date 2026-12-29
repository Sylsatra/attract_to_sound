package com.example.soundattract.platform.eventbus.api;

/** An event that a listener can stop from having its normal effect. */
public class CancelableEvent extends Event {
    @Override
    public boolean isCancelable() {
        return true;
    }
}
