package com.example.soundattract.mixin.sable;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.plot.heat.SubLevelHeatMapManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Sable 2.0.7 throws if a craft loses its last blocks during a split. */
@Mixin(value = SubLevelHeatMapManager.class, remap = false)
public abstract class SubLevelHeatMapManagerMixin {
    @Shadow
    @Final
    private ServerSubLevel subLevel;

    @WrapMethod(method = "split")
    private void soundattract$stopWhenNothingIsLeft(Operation<Void> original) {
        if (subLevel.isRemoved()) return;
        try {
            original.call();
        } catch (RuntimeException e) {
            if (!subLevel.isRemoved()) throw e;
        }
    }
}
