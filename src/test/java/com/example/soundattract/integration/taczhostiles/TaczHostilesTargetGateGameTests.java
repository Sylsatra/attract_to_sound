package com.example.soundattract.integration.taczhostiles;

import com.example.soundattract.camo.CamoLayer;
import com.example.soundattract.camo.CamoAttachments;
import com.example.soundattract.config.SoundAttractConfig;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("soundattract_taczhostiles")
@PrefixGameTestTemplate(false)
public final class TaczHostilesTargetGateGameTests {
    @GameTest(template = "empty", timeoutTicks = 20)
    public void invisiblePlayerIsRemovedFromTrackingMemories(GameTestHelper helper) {
        Mob mob = helper.spawnWithNoFreeWill(EntityType.PIGLIN, 2, 1, 2);
        FakePlayer player = new FakePlayer(helper.getLevel(),
                new GameProfile(java.util.UUID.randomUUID(), "invisible-test"));
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2, 1, 5))));
        boolean oldStealth = SoundAttractConfig.COMMON.enableStealthMechanics.get();
        try {
            SoundAttractConfig.COMMON.enableStealthMechanics.set(true);
            var brain = mob.getBrain();
            brain.setMemory(MemoryModuleType.ATTACK_TARGET, player);
            brain.setMemory(MemoryModuleType.LOOK_TARGET, new EntityTracker(player, true));
            brain.setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(new EntityTracker(player, false), 1.0F, 0));
            TaczHostilesTracking.forgetInvisiblePlayers(mob);
            helper.assertTrue(brain.getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null) == player
                            && brain.hasMemoryValue(MemoryModuleType.LOOK_TARGET)
                            && brain.hasMemoryValue(MemoryModuleType.WALK_TARGET),
                    "the tracking helper must preserve visible-player targets");

            player.setInvisible(true);
            TaczHostilesTracking.forgetInvisiblePlayers(mob);
            helper.assertTrue(!brain.hasMemoryValue(MemoryModuleType.ATTACK_TARGET)
                            && !brain.hasMemoryValue(MemoryModuleType.LOOK_TARGET)
                            && !brain.hasMemoryValue(MemoryModuleType.WALK_TARGET),
                    "the tracking helper must clear all live references to the invisible player");

            var soundDestination = new WalkTarget(helper.absolutePos(new BlockPos(4, 1, 4)), 1.0F, 0);
            brain.setMemory(MemoryModuleType.WALK_TARGET, soundDestination);
            TaczHostilesTracking.forgetInvisiblePlayers(mob);
            helper.assertTrue(brain.getMemory(MemoryModuleType.WALK_TARGET).orElse(null) == soundDestination,
                    "the tracking helper must preserve a position-only investigation");
            player.setInvisible(false);
            helper.assertTrue(!TaczHostilesTracking.hidesPlayerFrom(mob, player),
                    "the player must become eligible when invisibility ends");
            helper.succeed();
        } finally {
            SoundAttractConfig.COMMON.enableStealthMechanics.set(oldStealth);
            player.discard();
            mob.discard();
        }
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public void shootingGateRejectsMissingAndRemovedTargets(GameTestHelper helper) {
        for (int x = 0; x <= 8; x++) {
            for (int z = 0; z <= 36; z++) helper.setBlock(x, 0, z, Blocks.GRASS_BLOCK);
        }
        Mob shooter = helper.spawn(EntityType.ZOMBIE, 3, 1, 3);
        Mob target = helper.spawn(EntityType.ZOMBIE, 3, 1, 17);
        boolean oldStealth = SoundAttractConfig.COMMON.enableStealthMechanics.get();
        boolean oldFallback = SoundAttractConfig.COMMON.legacyStealthVanillaFallback.get();
        boolean oldSmartEdges = SoundAttractConfig.COMMON.edgeMobSmartBehavior.get();
        double oldRange = SoundAttractConfig.COMMON.maxStealthDetectionRange.get();
        boolean oldEnvironmentalCamo = SoundAttractConfig.COMMON.enableEnvironmentalCamouflage.get();
        boolean oldMismatchPenalty = SoundAttractConfig.COMMON.enableEnvironmentalMismatchPenalty.get();
        double oldCamoEffectiveness = SoundAttractConfig.COMMON.environmentalCamouflageMaxEffectiveness.get();
        int oldCamoThreshold = SoundAttractConfig.COMMON.environmentalCamouflageColorMatchThreshold.get();
        String oldSamplingMode = SoundAttractConfig.COMMON.environmentalCamouflageSamplingMode.get();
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
            target.setYRot(0.0F);
            target.setNoAi(true);

            helper.assertTrue(TaczHostilesTargetGate.shouldSuppress(shooter, null),
                    "the optional shooting gate must reject a missing target");
            helper.assertTrue(TaczHostilesTargetGate.shouldSuppress(null, target),
                    "the optional shooting gate must reject a missing shooter");

            helper.assertTrue(!TaczHostilesTargetGate.shouldSuppress(shooter, target),
                    "an in-range uncamoed target in front of the shooter should pass the gate");
            int grassColor = helper.getLevel().getBlockState(target.blockPosition().below())
                    .getMapColor(helper.getLevel(), target.blockPosition().below()).col;
            var camouflage = target.getData(CamoAttachments.CAMOUFLAGE);
            camouflage.setLayers(java.util.List.of(new CamoLayer(grassColor, "gametest", 5.0F, 5.0F,
                    false, helper.getLevel().getGameTime(), 1L, 0.0F, 0.0F, 0.0F)));
            helper.assertTrue(TaczHostilesTargetGate.shouldSuppress(shooter, target),
                    "environment-matched camouflage must reduce mob detection enough to suppress this shot");
            camouflage.setLayers(java.util.List.of());
            helper.assertTrue(!TaczHostilesTargetGate.shouldSuppress(shooter, target),
                    "clearing camouflage must restore detection at the same distance");

            SoundAttractConfig.COMMON.maxStealthDetectionRange.set(20.0);
            var farther = helper.absolutePos(new net.minecraft.core.BlockPos(3, 1, 31));
            target.setPos(farther.getX() + 0.5D, farther.getY(), farther.getZ() + 0.5D);
            helper.assertTrue(TaczHostilesTargetGate.shouldSuppress(shooter, target),
                    "a target beyond realistic detection range must be rejected");
            target.discard();
            helper.assertTrue(TaczHostilesTargetGate.shouldSuppress(shooter, target),
                    "the optional shooting gate must reject a removed target");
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
            target.discard();
        }
    }
}
