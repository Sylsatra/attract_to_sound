package com.example.soundattract.gametest.mixin;

import java.util.List;
import net.fabricmc.fabric.impl.gametest.FabricGameTestModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = FabricGameTestModInitializer.class, remap = false)
abstract class FabricGameTestModInitializerMixin {
    @Redirect(method = "onInitialize", at = @At(value = "INVOKE", target =
            "Lnet/fabricmc/loader/api/FabricLoader;getEntrypointContainers(Ljava/lang/String;Ljava/lang/Class;)Ljava/util/List;"))
    private List<EntrypointContainer<Object>> soundattract$selectGameTestEntrypoints(
            FabricLoader loader, String key, Class<Object> type) {
        List<EntrypointContainer<Object>> entrypoints = loader.getEntrypointContainers(key, type);
        if (System.getProperty("soundattract.gameTestGroup", "").isBlank()) return entrypoints;
        return entrypoints.stream()
                .filter(entrypoint -> entrypoint.getProvider().getMetadata().getId().equals("soundattract-gametest"))
                .toList();
    }
}
