package com.example.soundattract.platform.fml;

import com.example.soundattract.platform.api.distmarker.Dist;
import java.util.function.Supplier;

public final class DistExecutor {
    private DistExecutor() {
    }

    /** Runs client-only (or server-only) code. The double supplier keeps its classes unloaded on the other side. */
    public static void unsafeRunWhenOn(Dist dist, Supplier<Runnable> code) {
        if (Dist.current() == dist) code.get().run();
    }
}
