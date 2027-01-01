package com.example.soundattract.mixin.taczhostiles;

import com.example.soundattract.integration.taczhostiles.TaczHostilesDebug;
import com.example.soundattract.mixin.TaczMixinBootstrapStatus;
import net.neoforged.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

public final class TaczHostilesMixinPlugin implements IMixinConfigPlugin {
    private static final String SHOOT_BEHAVIOR = "com.corrinedev.tachostiles.common.entity.behavior.TaczShootAttack";
    private static final String SCAVENGER = "com.corrinedev.tachostiles.common.entity.AbstractScavEntity";

    @Override
    public void onLoad(String mixinPackage) {
        TaczMixinBootstrapStatus.markHostilesPluginLoaded();
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return (SHOOT_BEHAVIOR.equals(targetClassName) || SCAVENGER.equals(targetClassName)) && isHostilesDiscovered();
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return isHostilesDiscovered() ? List.of("TaczShootAttackMixin", "TaczHostilesTrackingMixin") : List.of();
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        if (SHOOT_BEHAVIOR.equals(targetClassName)) {
            TaczHostilesDebug.logMixinApplied(mixinClassName);
        }
    }

    private static boolean isHostilesDiscovered() {
        LoadingModList loadingMods = LoadingModList.get();
        return loadingMods != null && loadingMods.getModFileById("tacz_hostiles") != null;
    }
}
