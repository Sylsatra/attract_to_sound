package com.example.soundattract.ai;

import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.event.StealthDetectionEvents;
import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.lang.reflect.Field;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;

@GameTestHolder("soundattract_mobjump")
public final class MeleeJumpAttemptGameTests {
    @GameTest(template = "empty", batch = "elevated_pursuit")
    public void elevatedPursuitTakesPrecedenceOverIdleStrollAndRetreat(GameTestHelper helper) {
        for (BlockPos floor : BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(34, 0, 34))) {
            helper.setBlock(floor, Blocks.STONE);
        }
        for (int y = 1; y <= 4; y++) {
            helper.setBlock(21, y, 17, Blocks.STONE);
        }

        var config = SoundAttractConfig.COMMON;
        boolean previousStealth = config.enableStealthMechanics.get();
        boolean previousXray = config.enableXrayTargeting.get();
        boolean previousFlee = config.enableFleeFromUnseenAttackerGoal.get();
        config.enableFleeFromUnseenAttackerGoal.set(true);
        var zombie = helper.spawn(EntityType.ZOMBIE, 17, 1, 17);
        var level = helper.getLevel();
        FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "pillar-pursuit"));
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(21, 5, 17))));
        level.addNewPlayer(player);
        try {
            zombie.setOnGround(true);
            zombie.setYRot(90.0F);
            zombie.setYHeadRot(90.0F);
            var stroll = registeredGoal(zombie, WaterAvoidingRandomStrollGoal.class);
            var flee = registeredGoal(zombie, FleeFromUnseenAttackerGoal.class);

            int strollSeed = startStroll(zombie, stroll);
            acquirePillarTarget(helper, zombie, player);
            boolean continuedStroll = stroll.canContinueToUse();
            stroll.stop();
            zombie.getRandom().setSeed(strollSeed);
            stroll.trigger();
            boolean startedStroll = stroll.canUse();

            zombie.setTarget(null);
            zombie.setLastHurtByMob(player);
            config.enableStealthMechanics.set(true);
            config.enableXrayTargeting.set(false);
            helper.assertTrue(!StealthDetectionEvents.canMobDetectLivingEntity(zombie, player),
                    "the player who hurt the zombie must be undetectable while standing on the pillar behind it");
            int fleeSeed = startFlee(zombie, flee);
            acquirePillarTarget(helper, zombie, player);
            boolean continuedFlee = flee.canContinueToUse();
            flee.stop();
            boolean retreatPathRemained = !zombie.getNavigation().isDone();
            zombie.getNavigation().stop();
            zombie.getRandom().setSeed(fleeSeed);
            boolean startedFlee = flee.canUse();

            helper.assertTrue(zombie.getTarget() == player && !startedStroll && !continuedStroll
                            && !startedFlee && !continuedFlee && !retreatPathRemained,
                    "retained target movement: stroll start=" + startedStroll + ", stroll continue=" + continuedStroll
                            + ", flee start=" + startedFlee + ", flee continue=" + continuedFlee
                            + ", retreat path remains=" + retreatPathRemained);

            zombie.setTarget(null);
            startFlee(zombie, flee);
            flee.stop();
            zombie.getNavigation().stop();
            startStroll(zombie, stroll);
            helper.succeed();
        } finally {
            config.enableStealthMechanics.set(previousStealth);
            config.enableXrayTargeting.set(previousXray);
            config.enableFleeFromUnseenAttackerGoal.set(previousFlee);
            zombie.discard();
            player.discard();
        }
    }

    private static <T extends Goal> T registeredGoal(Mob mob, Class<T> type) {
        return mob.goalSelector.getAvailableGoals().stream().map(WrappedGoal::getGoal)
                .filter(type::isInstance).map(type::cast).findFirst().orElseThrow();
    }

    private static int startStroll(Mob mob, WaterAvoidingRandomStrollGoal stroll) {
        for (int seed = 0; seed < 32; seed++) {
            mob.getRandom().setSeed(seed);
            stroll.trigger();
            if (!stroll.canUse()) continue;
            stroll.start();
            if (stroll.canContinueToUse()) return seed;
        }
        throw new GameTestAssertException("the registered idle stroll must start on the clear floor without a combat target");
    }

    private static int startFlee(Mob mob, FleeFromUnseenAttackerGoal flee) {
        for (int seed = 0; seed < 32; seed++) {
            mob.getRandom().setSeed(seed);
            if (!flee.canUse()) continue;
            flee.start();
            var path = mob.getNavigation().getPath();
            if (flee.canContinueToUse() && path != null && path.getTarget().getX() < mob.getBlockX()) {
                return seed;
            }
            flee.stop();
        }
        throw new GameTestAssertException("the registered flee goal must be able to navigate away from the hidden attacker");
    }

    private static void acquirePillarTarget(GameTestHelper helper, Mob mob, FakePlayer player) {
        var stealth = SoundAttractConfig.COMMON.enableStealthMechanics;
        boolean previousStealth = stealth.get();
        try {
            stealth.set(false);
            mob.setTarget(player);
        } finally {
            stealth.set(previousStealth);
        }
        helper.assertTrue(mob.getTarget() == player && StealthDetectionEvents.shouldRetainUnreachableTarget(mob, player),
                "the zombie must retain the player on the four-block pillar");
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public void soundAndGroupMovementYieldToAnExistingCombatTarget(GameTestHelper helper) {
        Mob zombie = helper.spawn(EntityType.ZOMBIE, 6, 2, 6);
        Mob target = helper.spawnWithNoFreeWill(EntityType.COW, 9, 2, 6);
        zombie.setTarget(target);

        Goal[] soundAndGroupGoals = {
                new AttractionGoal(zombie, 1.0D),
                new LeaderAttractionGoal(zombie, 1.0D),
                new FollowerEdgeRelayGoal(zombie, 1.0D),
                new FollowLeaderGoal(zombie, 1.0D),
                new SoundClimbGoal(zombie)
        };
        boolean refusedTarget = true;
        for (Goal goal : soundAndGroupGoals) {
            refusedTarget &= !goal.canUse();
            goal.stop();
        }

        if (!refusedTarget || zombie.getTarget() != target) {
            helper.fail("sound/group movement took control or cleared the live combat target");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public void meleeMobJumpsAndAttacksAnElevatedTarget(GameTestHelper helper) {
        BlockPos mobSpawn = new BlockPos(7, 2, 8);
        BlockPos targetSupport = new BlockPos(8, 2, 8);
        for (int x = 5; x <= 10; x++) {
            for (int z = 5; z <= 10; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE.defaultBlockState());
                for (int y = 2; y <= 6; y++) {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
                }
            }
        }
        helper.setBlock(targetSupport, Blocks.STONE.defaultBlockState());

        Mob mob = helper.spawn(EntityType.ZOMBIE, mobSpawn);
        Mob target = helper.spawnWithNoFreeWill(EntityType.COW, new BlockPos(8, 3, 8));
        target.setNoGravity(true);
        removeGoals(mob.goalSelector);
        removeGoals(mob.targetSelector);
        mob.getNavigation().stop();
        mob.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.0D);
        mob.setDeltaMovement(0.0D, 0.0D, 0.0D);
        mob.setOnGround(true);
        mob.goalSelector.addGoal(100, new MeleeAttackGoal((PathfinderMob) mob, 1.0D, false) {
            @Override
            public boolean canUse() {
                return false;
            }

            @Override
            public boolean canContinueToUse() {
                return false;
            }
        });

        if (!MeleeJumpAttemptGoal.supports(mob)) {
            helper.fail("the zombie fixture must support the melee jump goal");
            return;
        }
        mob.setTarget(target);
        MeleeJumpAttemptGoal jumpGoal = new MeleeJumpAttemptGoal(mob);
        double startingY = mob.getY();
        setReadyTarget(jumpGoal, target.getUUID());
        jumpGoal.start();
        if (!isJumping(jumpGoal)) {
            helper.fail("the melee jump goal rejected the eligible elevated target");
            return;
        }
        if (!hasJumpRequest(mob)) {
            helper.fail("the melee jump goal did not request a jump from the mob controller");
            return;
        }
        mob.setPos(mob.getX(), startingY + 0.25D, mob.getZ());
        mob.setDeltaMovement(0.0D, 0.0D, 0.0D);
        mob.setOnGround(false);

        float startingHealth = target.getHealth();
        long startedAt = helper.getLevel().getGameTime();
        boolean[] observedJump = {false};
        boolean[] observedDamage = {false};
        boolean[] goalRunning = {true};

        helper.onEachTick(() -> {
            if (!mob.isAlive() || !target.isAlive()) {
                helper.fail("the jump fixture entity died before the attack could be observed");
                return;
            }

            if (mob.getY() > startingY + 0.15D) observedJump[0] = true;
            if (target.getHealth() < startingHealth) observedDamage[0] = true;

            if (goalRunning[0] && !jumpGoal.canContinueToUse()) {
                jumpGoal.stop();
                goalRunning[0] = false;
            }
            if (goalRunning[0]) jumpGoal.tick();

            if (observedJump[0] && observedDamage[0]) {
                mob.discard();
                target.discard();
                helper.succeed();
                return;
            }

            long elapsed = helper.getLevel().getGameTime() - startedAt;
            if (elapsed >= 90L) {
                helper.fail("melee jump did not complete: jumped=" + observedJump[0]
                        + " mobY=" + mob.getY() + " startY=" + startingY
                        + " damage=" + observedDamage[0] + " targetHealth=" + target.getHealth()
                        + " startHealth=" + startingHealth + " grounded=" + mob.onGround()
                        + " targetPos=" + target.blockPosition());
            }
        });
    }

    private static void removeGoals(net.minecraft.world.entity.ai.goal.GoalSelector selector) {
        List<Goal> goals = new ArrayList<>();
        for (WrappedGoal wrapped : selector.getAvailableGoals()) goals.add(wrapped.getGoal());
        for (Goal goal : goals) selector.removeGoal(goal);
    }

    private static void setReadyTarget(MeleeJumpAttemptGoal goal, java.util.UUID target) {
        try {
            Field field = MeleeJumpAttemptGoal.class.getDeclaredField("readyTarget");
            field.setAccessible(true);
            field.set(goal, target);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(failure);
        }
    }

    private static boolean isJumping(MeleeJumpAttemptGoal goal) {
        try {
            Field field = MeleeJumpAttemptGoal.class.getDeclaredField("jumping");
            field.setAccessible(true);
            return field.getBoolean(goal);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(failure);
        }
    }

    private static boolean hasJumpRequest(Mob mob) {
        try {
            Field field = mob.getJumpControl().getClass().getDeclaredField("jump");
            field.setAccessible(true);
            return field.getBoolean(mob.getJumpControl());
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(failure);
        }
    }
}
