package com.example.soundattract.platform.network.event;

import com.example.soundattract.platform.network.registration.PayloadRegistrar;

/** The mod can say which messages it sends. */
public final class RegisterPayloadHandlersEvent {
    public PayloadRegistrar registrar(String version) {
        return new PayloadRegistrar();
    }
}
