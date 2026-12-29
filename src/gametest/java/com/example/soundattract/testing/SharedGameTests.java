package com.example.soundattract.testing;

import com.example.soundattract.GameTestConfigIsolation;
import com.example.soundattract.platform.common.NeoForge;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.impl.gametest.FabricGameTestHelper;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.StructureUtils;
import net.minecraft.gametest.framework.TestFunction;

/**
 * The tests shared with the NeoForge version. One group runs at a time, because they change settings and count on an empty
 * neighbourhood; choose it with -Dsoundattract.gameTestGroup.
 */
public final class SharedGameTests {
    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        String group = System.getProperty("soundattract.gameTestGroup", "");
        List<TestFunction> found = new ArrayList<>();
        if (group.isEmpty()) return found;
        NeoForge.EVENT_BUS.register(GameTestConfigIsolation.class);
        for (String name : classes()) {
            Class<?> type;
            try {
                type = Class.forName(name);
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException(e);
            }
            GameTestHolder holder = type.getAnnotation(GameTestHolder.class);
            if (holder == null || !holder.value().equals(group)) continue;
            for (Method method : type.getDeclaredMethods()) {
                GameTestGenerator generator = method.getAnnotation(GameTestGenerator.class);
                if (generator != null) found.addAll(generated(method));
                GameTest test = method.getAnnotation(GameTest.class);
                if (test != null) found.add(function(type, method, test));
            }
        }
        if (found.isEmpty()) throw new IllegalStateException("No tests in group " + group);
        return found;
    }

    @SuppressWarnings("unchecked")
    private static Collection<TestFunction> generated(Method method) {
        try {
            method.setAccessible(true);
            return (Collection<TestFunction>) method.invoke(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static TestFunction function(Class<?> type, Method method, GameTest test) {
        String owner = type.getSimpleName().toLowerCase(Locale.ROOT);
        String name = owner + "." + method.getName().toLowerCase(Locale.ROOT);
        PrefixGameTestTemplate prefix = method.getAnnotation(PrefixGameTestTemplate.class);
        if (prefix == null) prefix = type.getAnnotation(PrefixGameTestTemplate.class);
        String template = test.template().isEmpty() ? method.getName().toLowerCase(Locale.ROOT) : test.template();
        if (prefix == null || prefix.value()) template = owner + "." + template;
        method.setAccessible(true);
        return new TestFunction(test.batch(), name, type.getAnnotation(GameTestHolder.class).value() + ":" + template,
                StructureUtils.getRotationForRotationSteps(test.rotationSteps()), test.timeoutTicks(), test.setupTicks(),
                test.required(), test.manualOnly(), test.attempts(), test.requiredSuccesses(), test.skyAccess(),
                Modifier.isStatic(method.getModifiers()) ? helper -> FabricGameTestHelper.invokeTestMethod(helper, method, null)
                        : FabricGameTestHelper.getTestMethodInvoker(method));
    }

    private static List<String> classes() {
        try (var input = SharedGameTests.class.getResourceAsStream("/shared-game-tests.txt")) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8).lines().filter(line -> !line.isBlank()).toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
