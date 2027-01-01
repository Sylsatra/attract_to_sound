package com.example.soundattract.client.acting;

import com.example.soundattract.SoundAttractMod;
import net.minecraft.world.entity.Entity;

import java.lang.reflect.Method;

/** Pauses Entity Model Features animations, which override the pose. */
final class ModelAnimationMods {
    private static final Method ENTITY_OF, PAUSE, RESUME;

    static {
        Method of = null, pause = null, resume = null;
        try {
            Class<?> api = Class.forName("traben.entity_model_features.EMFAnimationApi");
            for (Method method : api.getMethods()) {
                if (method.getParameterCount() != 1) continue;
                switch (method.getName()) {
                    case "emfEntityOf" -> {
                        if (method.getParameterTypes()[0].isAssignableFrom(Entity.class)) of = method;
                    }
                    case "pauseAllCustomAnimationsForEntity" -> pause = method;
                    case "resumeAllCustomAnimationsForEntity" -> resume = method;
                    default -> {}
                }
            }
        } catch (ClassNotFoundException e) {
        } catch (LinkageError e) {
            SoundAttractMod.LOGGER.warn("Entity Model Features cannot be paused for mobs that climb", e);
        }
        boolean complete = of != null && pause != null && resume != null;
        ENTITY_OF = complete ? of : null;
        PAUSE = pause;
        RESUME = resume;
    }

    private static boolean failed;

    private ModelAnimationMods() {}

    static void pause(Entity mob) {
        call(PAUSE, mob);
    }

    static void resume(Entity mob) {
        call(RESUME, mob);
    }

    private static void call(Method method, Entity mob) {
        if (ENTITY_OF == null || failed) return;
        try {
            method.invoke(null, ENTITY_OF.invoke(null, mob));
        } catch (ReflectiveOperationException e) {
            failed = true;
            SoundAttractMod.LOGGER.warn("Entity Model Features cannot be paused for mobs that climb", e);
        }
    }
}
