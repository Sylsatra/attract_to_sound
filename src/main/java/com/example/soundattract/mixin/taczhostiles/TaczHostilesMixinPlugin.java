package com.example.soundattract.mixin.taczhostiles;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import java.util.List;
import java.util.Set;

public final class TaczHostilesMixinPlugin implements IMixinConfigPlugin {
    public void onLoad(String mixinPackage) { com.example.soundattract.mixin.TaczMixinBootstrapStatus.markHostilesPluginLoaded(); }
    public String getRefMapperConfig() { return null; }
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        boolean accepted = (targetClassName.equals(
                "com.corrinedev.tachostiles.common.entity.behavior.TaczShootAttack")
                && mixinClassName.equals("com.example.soundattract.mixin.taczhostiles.TaczShootAttackMixin"))
                || (targetClassName.equals("com.corrinedev.tachostiles.common.entity.AbstractScavEntity")
                && mixinClassName.equals("com.example.soundattract.mixin.taczhostiles.TaczHostilesTrackingMixin"));
        // This target class only exists when the optional TaCZ Hostiles mod is present.
        // Avoid querying ModList during Mixin transformation, which can happen before it is ready.
        com.example.soundattract.mixin.TaczMixinBootstrapStatus.recordHostilesMixinDecision(
                targetClassName, mixinClassName, accepted);
        return accepted;
    }
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}
    public List<String> getMixins() { return List.of("TaczHostilesTrackingMixin"); }
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        if (targetClassName.equals("com.corrinedev.tachostiles.common.entity.behavior.TaczShootAttack")
                && mixinClassName.equals("com.example.soundattract.mixin.taczhostiles.TaczShootAttackMixin")) {
            com.example.soundattract.mixin.TaczMixinBootstrapStatus.markHostilesMixinApplied();
        }
    }
}
