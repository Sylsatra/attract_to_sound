package com.example.soundattract.integration.taczhostiles;

import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.camo.CamoLayer;
import com.example.soundattract.camo.CamouflageCapability;
import com.example.soundattract.mixin.TaczMixinBootstrapStatus;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("soundattract_taczhostiles")
@PrefixGameTestTemplate(false)
public final class TaczHostilesTargetGateGameTests {
    @GameTest(template = "empty", timeoutTicks = 40)
    public void loadedHostileUsesMixinGateAndMobCamoLayers(GameTestHelper helper) {
        require(net.minecraftforge.fml.ModList.get().isLoaded("tacz_hostiles"),
                "the real TaCZ Hostiles mod must be loaded in this GameTest run");
        require(TaczMixinBootstrapStatus.isHostilesPluginLoaded(),
                "the optional TaCZ Hostiles Mixin plugin must run");

        for (int x = 0; x <= 8; x++) {
            for (int z = 0; z <= 36; z++) helper.setBlock(x, 0, z, Blocks.GRASS_BLOCK);
        }
        boolean oldStealth = SoundAttractConfig.COMMON.enableStealthMechanics.get();
        boolean oldFallback = SoundAttractConfig.COMMON.legacyStealthVanillaFallback.get();
        boolean oldSmartEdges = SoundAttractConfig.COMMON.edgeMobSmartBehavior.get();
        double oldRange = SoundAttractConfig.COMMON.maxStealthDetectionRange.get();
        boolean oldEnvironmentalCamo = SoundAttractConfig.COMMON.enableEnvironmentalCamouflage.get();
        boolean oldMismatchPenalty = SoundAttractConfig.COMMON.enableEnvironmentalMismatchPenalty.get();
        double oldCamoEffectiveness = SoundAttractConfig.COMMON.environmentalCamouflageMaxEffectiveness.get();
        int oldCamoThreshold = SoundAttractConfig.COMMON.environmentalCamouflageColorMatchThreshold.get();
        String oldSamplingMode = SoundAttractConfig.COMMON.environmentalCamouflageSamplingMode.get();

        EntityType<?> scavengerType = ForgeRegistries.ENTITY_TYPES.getValue(
                ResourceLocation.fromNamespaceAndPath("tacz_hostiles", "scavenger"));
        require(scavengerType != null, "TaCZ Hostiles must register its Scavenger entity type");
        Entity scavengerEntity = helper.spawn(asMobType(scavengerType), 3, 1, 3);
        require(scavengerEntity.getClass().getName().equals(
                        "com.corrinedev.tachostiles.common.entity.ScavengerEntity"),
                "the shooter fixture must be TaCZ Hostiles' actual Scavenger class");
        try {
            Class.forName("com.corrinedev.tachostiles.common.entity.behavior.TaczShootAttack", true,
                    TaczHostilesTargetGateGameTests.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            throw new AssertionError("TaCZ Hostiles' shooting behavior class must be present", e);
        }
        require(TaczMixinBootstrapStatus.isHostilesMixinApplied(),
                "the real TaCZ shooting behavior must receive Sound Attract's Mixin; last check: "
                        + TaczMixinBootstrapStatus.getHostilesLastMixinDecision());
        Mob shooter = (Mob) scavengerEntity;
        Mob target = helper.spawn(EntityType.ZOMBIE, 3, 1, 17);
        try {
            SoundAttractConfig.COMMON.enableStealthMechanics.set(true);
            SoundAttractConfig.COMMON.legacyStealthVanillaFallback.set(false);
            SoundAttractConfig.COMMON.edgeMobSmartBehavior.set(false);
            SoundAttractConfig.COMMON.maxStealthDetectionRange.set(64.0);
            SoundAttractConfig.COMMON.enableEnvironmentalCamouflage.set(true);
            SoundAttractConfig.COMMON.enableEnvironmentalMismatchPenalty.set(false);
            SoundAttractConfig.COMMON.environmentalCamouflageMaxEffectiveness.set(0.70);
            SoundAttractConfig.COMMON.environmentalCamouflageColorMatchThreshold.set(765);
            SoundAttractConfig.COMMON.environmentalCamouflageSamplingMode.set("average_area");
            shooter.setYRot(0.0F);
            shooter.setNoAi(true);
            target.setNoAi(true);
            target.setYRot(0.0F);

            require(!TaczHostilesTargetGate.shouldSuppress(shooter, target),
                    "the real Scavenger must pass the shared gate for an in-range uncamoed mob");

            int grassColor = helper.getLevel().getBlockState(target.blockPosition().below())
                    .getMapColor(helper.getLevel(), target.blockPosition().below()).col;
            var camouflageLayer = new CamoLayer(grassColor, "gametest", 5.0F, 5.0F,
                    false, helper.getLevel().getGameTime(), 1L, 0.0F, 0.0F, 0.0F);
            var capability = target.getCapability(CamouflageCapability.INSTANCE);
            require(capability.isPresent(), "the layered-camouflage capability must attach to a mob target");
            capability.ifPresent(camo -> camo.setLayers(java.util.List.of(camouflageLayer)));
            require(TaczHostilesTargetGate.shouldSuppress(shooter, target),
                    "a matching full-strength camo layer must shorten mob detection enough to suppress this shot");
            capability.ifPresent(camo -> camo.setLayers(java.util.List.of()));
            require(!TaczHostilesTargetGate.shouldSuppress(shooter, target),
                    "clearing the camo layer must restore detection at the same distance");

            var fartherTarget = helper.absolutePos(new net.minecraft.core.BlockPos(3, 1, 31));
            target.setPos(fartherTarget.getX() + 0.5D, fartherTarget.getY(), fartherTarget.getZ() + 0.5D);
            require(TaczHostilesTargetGate.shouldSuppress(shooter, target),
                    "the real Scavenger gate must reject a target beyond the configured detection range");
            target.discard();
            require(TaczHostilesTargetGate.shouldSuppress(shooter, target),
                    "the shooting gate must reject a removed target");
            helper.succeed();
        } finally {
            SoundAttractConfig.COMMON.enableStealthMechanics.set(oldStealth);
            SoundAttractConfig.COMMON.legacyStealthVanillaFallback.set(oldFallback);
            SoundAttractConfig.COMMON.edgeMobSmartBehavior.set(oldSmartEdges);
            SoundAttractConfig.COMMON.maxStealthDetectionRange.set(oldRange);
            SoundAttractConfig.COMMON.enableEnvironmentalCamouflage.set(oldEnvironmentalCamo);
            SoundAttractConfig.COMMON.enableEnvironmentalMismatchPenalty.set(oldMismatchPenalty);
            SoundAttractConfig.COMMON.environmentalCamouflageMaxEffectiveness.set(oldCamoEffectiveness);
            SoundAttractConfig.COMMON.environmentalCamouflageColorMatchThreshold.set(oldCamoThreshold);
            SoundAttractConfig.COMMON.environmentalCamouflageSamplingMode.set(oldSamplingMode);
            shooter.discard();
        }
    }

    @SuppressWarnings("unchecked")
    private static EntityType<? extends Mob> asMobType(EntityType<?> type) {
        return (EntityType<? extends Mob>) type;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
