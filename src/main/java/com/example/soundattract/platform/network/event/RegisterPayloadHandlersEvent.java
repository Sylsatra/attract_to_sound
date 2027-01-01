package com.example.soundattract.platform.network.event;

import com.example.soundattract.platform.network.registration.PayloadRegistrar;

public final class RegisterPayloadHandlersEvent {
    public PayloadRegistrar registrar(String version) {
        return new PayloadRegistrar();
    }
}
