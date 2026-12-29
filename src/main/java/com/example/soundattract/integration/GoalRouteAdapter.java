package com.example.soundattract.integration;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.pathfinder.Path;
import com.example.soundattract.platform.fml.ModList;
import java.lang.reflect.Method;
import java.util.function.Predicate;

public final class GoalRouteAdapter {
    private GoalRouteAdapter() {}

    public static boolean enabled() {
        try {
            return Api.METHODS != null && (boolean) Api.METHODS[4].invoke(null);
        } catch (ReflectiveOperationException | LinkageError unavailable) {
            return false;
        }
    }

    private static final class Api {
        static final Method[] METHODS = resolve();

        private static Method[] resolve() {
            if (!ModList.get().isLoaded("bzom") && !ModList.get().isLoaded("ese")) return null;
            try {
                var type = Class.forName("org.brs.ese.pathfinding.GoalRoutes");
                return new Method[] {
                    type.getMethod("request", Mob.class, Object.class, double.class),
                    type.getMethod("advance", Mob.class, Object.class, Predicate.class),
                    type.getMethod("cancel", Mob.class, Object.class),
                    type.getMethod("tryMove", Mob.class, net.minecraft.core.BlockPos.class, double.class, Predicate.class),
                    type.getMethod("enabled")
                };
            } catch (ReflectiveOperationException | LinkageError unavailable) {
                return null;
            }
        }
    }

    private static void invoke(int index, Object... args) {
        if ((index != 2 && !enabled()) || Api.METHODS == null) return;
        try {
            Api.METHODS[index].invoke(null, args);
        } catch (ReflectiveOperationException | LinkageError unavailable) {
        }
    }

    public static boolean tryMove(Mob mob, net.minecraft.core.BlockPos destination, double speed, Predicate<Path> safe) {
        if (!enabled()) return false;
        try {
            if (Api.METHODS == null) return false;
            var method = Api.METHODS[3];
            return (boolean) method.invoke(null, mob, destination, speed, safe);
        } catch (ReflectiveOperationException | LinkageError unavailable) {
            return false;
        }
    }

    public static void request(Mob mob, Object owner, double speed) { if (enabled()) invoke(0, mob, owner, speed); }
    public static void advance(Mob mob, Object owner) { if (enabled()) invoke(1, mob, owner, null); }
    public static void advance(Mob mob, Object owner, Predicate<Path> safe) { if (enabled()) invoke(1, mob, owner, safe); }
    public static void cancel(Mob mob, Object owner) { invoke(2, mob, owner); }
}
