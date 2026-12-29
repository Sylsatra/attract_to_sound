package com.example.soundattract.event;

import com.example.soundattract.ai.AttractionGoal;
import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.pathfinding.FlowFieldManager;
import com.example.soundattract.scents.ScentManager;
import com.example.soundattract.tracking.SoundTracker;
import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.gametest.GameTestHolder;

@GameTestHolder("soundattract_awareness")
public final class SensingFixesGameTests {
    @GameTest(template = "empty", batch = "same_sound_two_places")
    public void theSameSoundAtTwoPlacesIsHeardAtBoth(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        String dimension = level.dimension().location().toString();
        String id = "minecraft:entity.generic.explode";
        for (double range : new double[]{40, 120}) {
            BlockPos first = helper.absolutePos(new BlockPos(2, 1, range > 64 ? 3 : 2));
            BlockPos second = first.east();
            try {
                SoundTracker.addSound(null, first, dimension, range, 5, 100, id);
                SoundTracker.addSound(null, second, dimension, range, 5, 100, id);
                List<SoundTracker.SoundRecord> heard = SoundTracker.getNearbySounds(level, dimension, first, null).stream()
                        .filter(record -> id.equals(record.soundId)).toList();
                helper.assertTrue(heard.size() == 2, "range " + range + ": heard " + heard.size() + " of 2");
                for (SoundTracker.SoundRecord record : heard) {
                    helper.assertTrue(SoundTracker.getLiveRecord(record) == record, "range " + range + ": a sound was dropped");
                }
            } finally {
                SoundTracker.removeSoundAt(first, dimension);
                SoundTracker.removeSoundAt(second, dimension);
            }
        }
        helper.succeed();
    }

    /** The scent trail runs before the near-miss check and must not use up the flight still to be checked. */
    @GameTest(template = "empty", batch = "arrow_last_segment")
    public void aStuckArrowStillReportsItsLastFlightButNotToItsShooter(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Mob shooter = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(3, 2, 2));
        Mob passed = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(3, 2, 4));
        for (Mob mob : List.of(shooter, passed)) mob.goalSelector.addGoal(0, new AttractionGoal(mob, 1.0));
        AbstractArrow arrow = EntityType.ARROW.create(level);
        arrow.setNoGravity(true);
        Vec3 start = Vec3.atCenterOf(helper.absolutePos(new BlockPos(0, 3, 3)));
        arrow.setPos(start);
        arrow.setDeltaMovement(Vec3.ZERO);
        level.addFreshEntity(arrow);
        var state = new ArrowInvestigationEvents.ArrowState(start, level.getGameTime(), shooter.getUUID(), true);
        ArrowInvestigationEvents.ARROWS.put(
                new ArrowInvestigationEvents.ArrowKey(level.dimension().location(), arrow.getId()), state);
        arrow.setPos(start.add(12, 0, 0));
        ArrowScentEvents.onProjectileTick(new TickEvent.LevelTickEvent(net.minecraftforge.fml.LogicalSide.SERVER, TickEvent.Phase.END, level, () -> true));
        new ArrowInvestigationEvents().onServerTick(new TickEvent.LevelTickEvent(net.minecraftforge.fml.LogicalSide.SERVER, TickEvent.Phase.END, level, () -> true));
        arrow.discard();
        helper.assertTrue(state.notifiedMobIds.contains(passed.getUUID()), "the mob the arrow passed was not told");
        helper.assertTrue(!state.notifiedMobIds.contains(shooter.getUUID()), "the shooter was told about its own arrow");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "walking_scent_climate")
    public void climateChangesTheScentLeftWhileWalking(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "scent-test"));
        double before = SoundAttractConfig.COMMON.tempHeavyDecayThreshold.get();
        boolean enabledBefore = SoundAttractConfig.COMMON.enableScentSystem.get();
        try {
            SoundAttractConfig.COMMON.enableScentSystem.set(true);
            SoundAttractConfig.COMMON.tempHeavyDecayThreshold.set(0.5);
            Vec3 start = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2, 2, 2)));
            player.setPos(start);
            ScentEvents.onPlayerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
            player.setPos(start.add(12, 0, 0));
            ScentEvents.onPlayerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
            float expected = com.example.soundattract.scents.ScentBiomeModifier.getDurationModifier(level, player.blockPosition());
            helper.assertTrue(expected != 1.0f, "the fixture needs a climate that changes scent");
            var node = level.getCapability(ScentManager.INSTANCE).orElseThrow(IllegalStateException::new).getAllNodes().stream()
                    .filter(n -> player.getUUID().equals(n.getOwnerUUID())).findFirst().orElse(null);
            helper.assertTrue(node != null && Math.abs(node.getStrength() - expected) < 0.01f,
                    "scent " + (node == null ? "missing" : node.getStrength()) + ", expected " + expected);
        } finally {
            SoundAttractConfig.COMMON.tempHeavyDecayThreshold.set(before);
            SoundAttractConfig.COMMON.enableScentSystem.set(enabledBefore);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public void flowFieldTargetsTheRightBlockAtNegativeCoordinates(GameTestHelper helper) throws Exception {
        Mob mob = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(2, 2, 2));
        var key = FlowFieldManager.class.getDeclaredMethod("getKey", Mob.class, int.class, Vec3.class);
        key.setAccessible(true);
        String found = (String) key.invoke(null, mob, 1, new Vec3(-10.5, -59.5, -20.5));
        helper.assertTrue(found.endsWith("_-11_-60_-21"), "flow field target " + found);
        helper.succeed();
    }
}
