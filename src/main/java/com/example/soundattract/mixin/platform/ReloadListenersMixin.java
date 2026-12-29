package com.example.soundattract.mixin.platform;

import com.example.soundattract.platform.common.NeoForge;
import com.example.soundattract.platform.event.AddReloadListenerEvent;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.ReloadableServerResources;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ReloadableServerResources.class)
public abstract class ReloadListenersMixin {
    @ModifyExpressionValue(method = "method_58296", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/ReloadableServerResources;listeners()Ljava/util/List;"))
    private static List<PreparableReloadListener> soundattract$addListeners(List<PreparableReloadListener> listeners,
                                                                           @Local(argsOnly = true) LayeredRegistryAccess<RegistryLayer> registries) {
        AddReloadListenerEvent event = new AddReloadListenerEvent(registries.compositeAccess());
        NeoForge.EVENT_BUS.post(event);
        List<PreparableReloadListener> all = new ArrayList<>(listeners);
        all.addAll(event.getListeners());
        return all;
    }
}
