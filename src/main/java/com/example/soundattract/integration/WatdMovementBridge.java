package com.example.soundattract.integration;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import com.example.soundattract.platform.fml.ModList;

import java.lang.reflect.Method;

public final class WatdMovementBridge {
    private record Access(Method delegate, Method leader) {}
    private static final Access ACCESS = resolve();

    private WatdMovementBridge() {}

    private static Access resolve() {
        if (!ModList.get().isLoaded("watd_core")) return null;
        try {
            var type = Class.forName("org.brs.watd.core.common.ai.SoundArbitration");
            return new Access(type.getMethod("delegate", Mob.class, BlockPos.class),
                type.getMethod("leader", Mob.class));
        } catch (ReflectiveOperationException | LinkageError unavailable) {
            return null;
        }
    }

    public static boolean managed(Mob mob) {
        if (ACCESS == null || mob == null || !com.example.soundattract.component.LivingBridgeEntityData.get(mob).contains("watd_core:spawn", 10)) return false;
        try {
            return (boolean) ACCESS.delegate.invoke(null, mob, null);
        } catch (ReflectiveOperationException failure) {
            return false;
        }
    }

    public static boolean canScan(Mob mob) {
        if (!managed(mob)) return true;
        try {
            return ACCESS.leader.invoke(null, mob) == mob;
        } catch (ReflectiveOperationException failure) {
            return false;
        }
    }

    public static boolean offer(Mob mob, BlockPos pos) {
        if (!managed(mob)) return false;
        try {
            return (boolean) ACCESS.delegate.invoke(null, mob, pos);
        } catch (ReflectiveOperationException failure) {
            return false;
        }
    }
}
