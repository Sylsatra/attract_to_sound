package com.example.soundattract.testing;

import java.lang.reflect.Proxy;
import net.fabricmc.loader.impl.launch.FabricLauncher;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;
import org.junit.platform.launcher.LauncherSession;
import org.junit.platform.launcher.LauncherSessionListener;

/** Unit tests run without Fabric Loader. Settings ask it whether this is a published game; if so they fall back to defaults. */
public final class PlainLoader implements LauncherSessionListener {
    @Override
    public void launcherSessionOpened(LauncherSession session) {
        Object launcher = Proxy.newProxyInstance(PlainLoader.class.getClassLoader(), new Class<?>[]{FabricLauncher.class},
                (proxy, method, arguments) -> method.getReturnType() == boolean.class ? false : null);
        try {
            var field = FabricLauncherBase.class.getDeclaredField("launcher");
            field.setAccessible(true);
            field.set(null, launcher);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
