package com.example.soundattract.ai;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.event.StealthDetectionEvents;
import com.example.soundattract.tracking.SoundTracker;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestRegistry;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import com.example.soundattract.testing.FakePlayer;
import com.example.soundattract.testing.GameTestHolder;
import com.example.soundattract.testing.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.UUID;

@GameTestHolder("soundattract_elevated_pursuit")
@PrefixGameTestTemplate(false)
public final class ElevatedPursuitGameTests {
    @GameTest(template = "empty", batch = "elevated_pursuit", timeoutTicks = 80)
    public void pillarPursuitExcludesIdleStroll(GameTestHelper helper) {
        String selector = ElevatedPursuitGameTests.class.getName() + "#pillarPursuitExcludesIdleStroll";
        long registered = GameTestRegistry.getAllTestFunctions().stream()
                .filter(test -> test.getTestName().equalsIgnoreCase("elevatedpursuitgametests.pillarpursuitexcludesidlestroll"))
                .count();
        helper.assertTrue(registered == 1L, "expected one registered pillar pursuit test, found " + registered);
        SoundAttractMod.LOGGER.info("GAMETEST_SELECTION selector={} registered={}", selector, registered);

        var level = helper.getLevel();
        for (BlockPos floor : BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(18, 0, 18))) {
            helper.setBlock(floor, Blocks.STONE.defaultBlockState());
        }
        for (int y = 1; y <= 4; y++) {
            helper.setBlock(new BlockPos(8, y, 8), Blocks.STONE.defaultBlockState());
        }

        var zombie = helper.spawn(EntityType.ZOMBIE, 5, 1, 8);
        zombie.setPersistenceRequired();
        zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        zombie.setOnGround(true);
        BlockPos idleDestination = helper.absolutePos(new BlockPos(2, 1, 8));
        Vec3 idlePosition = Vec3.atBottomCenterOf(idleDestination);
        var stroll = new WaterAvoidingRandomStrollGoal(zombie, 1.0D) {
            @Override
            protected Vec3 getPosition() {
                return idlePosition;
            }
        };

        FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "pillar-pursuit"));
        player.setGameMode(GameType.SURVIVAL);
        Vec3 target = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(8, 5, 8)));
        player.setPos(target);
        level.addNewPlayer(player);
        try {
            stroll.trigger();
            helper.assertTrue(stroll.canUse(), "the native idle goal must accept a safe destination without a target");
            installIdlePath(helper, zombie, idleDestination);
            helper.assertTrue(stroll.canContinueToUse(), "the native idle goal must continue while navigation is active");

            var stealth = SoundAttractConfig.COMMON.enableStealthMechanics;
            boolean previousStealth = stealth.get();
            try {
                stealth.set(false);
                zombie.setTarget(player);
            } finally {
                stealth.set(previousStealth);
            }
            helper.assertTrue(zombie.getTarget() == player
                            && StealthDetectionEvents.shouldRetainUnreachableTarget(zombie, player),
                    "the zombie must retain the live player above the real four-block pillar");
            helper.assertTrue(!stroll.canContinueToUse(), "an active idle stroll must yield to pillar pursuit");
            stroll.stop();
            stroll.trigger();
            helper.assertTrue(!stroll.canUse(), "an idle stroll must stay inactive while the elevated target is retained");

            verifySoundOverride(helper, zombie);
            helper.assertTrue(zombie.getTarget() == null && stroll.canUse(),
                    "idle stroll must resume when combat releases the target");
            installIdlePath(helper, zombie, idleDestination);
            helper.assertTrue(stroll.canContinueToUse(), "resumed idle stroll must continue along the active path");
            helper.succeed();
        } finally {
            zombie.discard();
            player.discard();
        }
    }

    @GameTest(template = "empty", batch = "elevated_pursuit", timeoutTicks = 80)
    public void unseenAttackerFleeYieldsToRetainedPillarTarget(GameTestHelper helper) {
        var level = helper.getLevel();
        for (BlockPos floor : BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(32, 0, 32))) {
            helper.setBlock(floor, Blocks.STONE.defaultBlockState());
        }
        for (int y = 1; y <= 4; y++) {
            helper.setBlock(new BlockPos(19, y, 16), Blocks.STONE.defaultBlockState());
        }
        Mob zombie = helper.spawn(EntityType.ZOMBIE, 16, 1, 16);
        FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "hidden-attacker"));
        player.setGameMode(GameType.SURVIVAL);
        BlockPos playerPos = helper.absolutePos(new BlockPos(19, 5, 16));
        player.setPos(playerPos.getX() + 0.5D, playerPos.getY(), playerPos.getZ() + 0.5D);
        level.addNewPlayer(player);
        try {
            zombie.setYRot(90.0F);
            zombie.setYHeadRot(90.0F);
            zombie.setLastHurtByMob(player);
            Vec3 fleePosition = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(12, 1, 16)));
            FleeFromUnseenAttackerGoal fleeGoal = new FleeFromUnseenAttackerGoal(zombie, 1.25D) {
                @Override
                protected Vec3 getFleePosition(net.minecraft.world.entity.PathfinderMob mob,
                                               Vec3 attackerPosition) {
                    return fleePosition;
                }
            };
            var stealth = SoundAttractConfig.COMMON.enableStealthMechanics;
            boolean previousStealth = stealth.get();
            try {
                stealth.set(false);
                zombie.setTarget(player);
            } finally {
                stealth.set(previousStealth);
            }
            helper.assertTrue(StealthDetectionEvents.shouldRetainUnreachableTarget(zombie, player),
                    "the elevated player must be retained as the zombie's unreachable target");
            helper.assertTrue(!StealthDetectionEvents.canMobDetectPlayer(zombie, player),
                    "the retained pillar target must be outside the zombie's direct detection");
            helper.assertTrue(!fleeGoal.canUse(),
                    "the unseen attacker flee goal must not pull a zombie away from the same retained target");

            zombie.setTarget(null);
            helper.assertTrue(fleeGoal.canUse(),
                    "the unseen attacker flee behavior must remain available after the target is released");
            helper.succeed();
        } finally {
            zombie.discard();
            player.discard();
        }
    }

    private static void installIdlePath(GameTestHelper helper, Mob mob, BlockPos destination) {
        BlockPos start = mob.blockPosition();
        helper.assertTrue(start.getX() > destination.getX() && start.getY() == destination.getY()
                        && start.getZ() == destination.getZ(),
                "the idle route must run west from the zombie: start=" + start + ", destination=" + destination);

        var level = helper.getLevel();
        var nodes = new ArrayList<Node>();
        for (int x = start.getX(); x >= destination.getX(); x--) {
            BlockPos feet = new BlockPos(x, start.getY(), start.getZ());
            helper.assertTrue(level.getBlockState(feet.below()).is(Blocks.STONE)
                            && level.getBlockState(feet).isAir() && level.getBlockState(feet.above()).isAir(),
                    "the idle route node must have stone support and clear headroom: " + feet);
            nodes.add(new Node(feet.getX(), feet.getY(), feet.getZ()));
        }

        var navigation = mob.getNavigation();
        Path idlePath = new Path(nodes, destination, true);
        helper.assertTrue(navigation.moveTo(idlePath, 1.0D) && navigation.getPath() == idlePath && !navigation.isDone(),
                "the real zombie navigation must accept the supported westward path: " + idlePath);
    }

    private static void verifySoundOverride(GameTestHelper helper, Mob mob) {
        var config = SoundAttractConfig.COMMON;
        boolean previousSkipSoundScan = config.skipSoundScanWhenHasTarget.get();
        boolean previousScentPriority = config.scentOverrideSoundPriority.get();
        double previousOverrideWeight = config.highSoundWeightTargetOverride.get();
        var target = mob.getTarget();
        try {
            config.skipSoundScanWhenHasTarget.set(false);
            config.scentOverrideSoundPriority.set(false);
            config.highSoundWeightTargetOverride.set(30.0D);

            AttractionGoal ordinarySound = goalWithCueWeight(mob, 1.0D);
            helper.assertTrue(!ordinarySound.canUse() && mob.getTarget() == target,
                    "an ordinary cue must yield to the retained pillar target even with sound scanning enabled");

            AttractionGoal overrideSound = goalWithCueWeight(mob, 60.0D);
            helper.assertTrue(overrideSound.canUse() && overrideSound.isHighWeightOverrideActive()
                            && mob.getTarget() == null,
                    "a cue above the configured override weight must still release the combat target");
        } finally {
            config.skipSoundScanWhenHasTarget.set(previousSkipSoundScan);
            config.scentOverrideSoundPriority.set(previousScentPriority);
            config.highSoundWeightTargetOverride.set(previousOverrideWeight);
        }
    }

    private static AttractionGoal goalWithCueWeight(Mob mob, double weight) {
        return new AttractionGoal(mob, 1.0D) {
            @Override
            protected SoundTracker.SoundRecord findInterestingSoundRecord() {
                return new SoundTracker.SoundRecord(null, "soundattract:player_action.walking", mob.blockPosition().west(3),
                        60, mob.level().dimension().location().toString(), 40.0D, weight);
            }
        };
    }
}
