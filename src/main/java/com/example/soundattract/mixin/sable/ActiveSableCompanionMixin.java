package com.example.soundattract.mixin.sable;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.ryanhcode.sable.ActiveSableCompanion;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.world.level.Level;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.spongepowered.asm.mixin.Mixin;

/** Sable 2.0.7 throws if an entity is tracked on a craft removed in the same tick. */
@Mixin(value = ActiveSableCompanion.class, remap = false)
public abstract class ActiveSableCompanionMixin {
    @WrapMethod(method = "getVelocity(Lnet/minecraft/world/level/Level;Ldev/ryanhcode/sable/companion/SubLevelAccess;Lorg/joml/Vector3dc;Lorg/joml/Vector3d;)Lorg/joml/Vector3d;")
    private Vector3d soundattract$removedCraftStandsStill(Level level, SubLevelAccess craft, Vector3dc position, Vector3d result, Operation<Vector3d> original) {
        if (craft instanceof ServerSubLevel removed && removed.isRemoved()) return result.zero();
        return original.call(level, craft, position, result);
    }
}
