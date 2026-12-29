package com.example.soundattract.platform.fml.common;

import com.example.soundattract.platform.api.distmarker.Dist;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

public final class Mod {
    private Mod() {
    }

    /** Marks a class with static listeners. {@link com.example.soundattract.platform.Subscribers} registers them. */
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.TYPE)
    public @interface EventBusSubscriber {
        Dist[] value() default {Dist.CLIENT, Dist.DEDICATED_SERVER};

        String modid() default "";

        Bus bus() default Bus.FORGE;

        enum Bus {
            FORGE, MOD
        }
    }
}
