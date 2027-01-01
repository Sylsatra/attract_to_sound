package com.example.soundattract.ai;

import com.example.soundattract.config.DebugLoggingConfig;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.scents.MobSmell;
import com.example.soundattract.scents.ScentManager;
import com.example.soundattract.scents.ScentNode;
import com.example.soundattract.scents.ScentSourceType;
import com.example.soundattract.pathfinding.HazardClassifier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import com.example.soundattract.ai.BlockBreakerManager;
import com.example.soundattract.ai.BlockBreakerPosGoal;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.WeakHashMap;

public class FollowScentGoal extends Goal {
    private final PathfinderMob mob;
    private final ScentManager scentManager;
    private UUID targetScentOwner;
    private long lastScentTime;
    private Vec3 targetPos;
    private int ambushTimer;
    private boolean isAmbushing;

    private BlockPos lastPos = null;
    private int stuckTicks = 0;
    private BlockBreakerPosGoal blockBreakerGoal = null;

    private long pathfindingCooldownTo;
    private static final Map<net.minecraft.world.level.Level, ScanBudget> SCAN_BUDGETS = new WeakHashMap<>();

    private static final class ScanBudget {
        long tick = Long.MIN_VALUE;
        int used;
    }

    public FollowScentGoal(PathfinderMob mob) {
        this.mob = mob;
        this.scentManager = ScentManager.get(mob.level()).orElse(null);
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    public boolean isFollowingScent() {
        return targetPos != null && !isAmbushing;
    }

    public Vec3 getTargetPosition() {
        return targetPos;
    }

    @Override
    public boolean canUse() {
        if (LivingWallCoordinator.isControlled(mob)) return false;
        if (!SoundAttractConfig.COMMON.enableScentSystem.get()) return false;
        if (scentManager == null) return false;

        long currentTime = mob.level().getGameTime();
        if (currentTime < pathfindingCooldownTo) return false;

        if (SoundAttractConfig.COMMON.edgeMobSmartBehavior.get()) {
            net.minecraft.world.entity.Mob leader = com.example.soundattract.ai.MobGroupManager.getLeader(mob);
            if (leader != null && leader != mob) {
                if (!com.example.soundattract.ai.MobGroupManager.isEdgeMob(mob) &&
                    !com.example.soundattract.ai.MobGroupManager.isDeserter(mob)) {
                    return false;
                }
            }
        }

        if (mob.getRandom().nextInt(10) != 0) return false;

        if (mob.getTarget() != null && mob.getTarget().isAlive()) return false;

        if (!tryConsumeScentScanBudget(mob)) return false;

        return findScentTrail();
    }

    public static boolean tryConsumeScentScanBudget(Mob mob) {
        if (mob == null || mob.level().isClientSide()) return false;
        net.minecraft.server.MinecraftServer server = mob.level().getServer();
        if (server != null && !server.isSameThread()) return false;
        long currentTime = mob.level().getGameTime();
        ScanBudget budget = SCAN_BUDGETS.computeIfAbsent(mob.level(), ignored -> new ScanBudget());
        if (budget.tick != currentTime) {
            budget.tick = currentTime;
            budget.used = 0;
        }
        if (budget.used >= SoundAttractConfig.COMMON.scentScanBudgetPerTick.get()) return false;
        if (!CueScanBudget.tryAcquire(mob)) return false;
        budget.used++;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        if (LivingWallCoordinator.isControlled(mob)) return false;
        if (mob.getTarget() != null && mob.getTarget().isAlive()) return false;

        if (isAmbushing && ambushTimer <= 0) return false;

        return targetPos != null && mob.getNavigation().getPath() != null && !mob.getNavigation().isDone();
    }

    @Override
    public void start() {
        MobMoods.investigates(mob, false);
        this.ambushTimer = MobSmell.ambushTicks(mob);
        this.stuckTicks = 0;
        this.lastPos = null;
        if (!moveToTarget()) {
            this.targetPos = null;
        }
    }

    @Override
    public void tick() {
        if (LivingWallCoordinator.isControlled(mob)) return;
        if (targetPos == null) return;

        if (this.blockBreakerGoal != null && this.mob.goalSelector.getAvailableGoals().stream().filter(WrappedGoal::isRunning).anyMatch(g -> g.getGoal() == this.blockBreakerGoal)) {
            if (lastPos != null && mob.position().distanceToSqr(Vec3.atCenterOf(lastPos)) >= 1.0) {
                BlockBreakerManager.scheduleRemove(this.mob, this.blockBreakerGoal);
                this.blockBreakerGoal = null;
                stuckTicks = 0;
                if (!moveToTarget()) {
                    this.targetPos = null;
                }
            } else {
                lastPos = mob.blockPosition();
            }
        } else {
            if (lastPos != null && mob.position().distanceToSqr(Vec3.atCenterOf(lastPos)) < 1.0) {
                stuckTicks++;
            } else {
                stuckTicks = 0;
                if (this.blockBreakerGoal != null) {
                    BlockBreakerManager.scheduleRemove(this.mob, this.blockBreakerGoal);
                    this.blockBreakerGoal = null;
                }
            }
            lastPos = mob.blockPosition();

            if (mob.distanceToSqr(targetPos) < 4.0 && !BlockBreakerPosGoal.isWayBlocked(mob, BlockPos.containing(targetPos))) {
                stuckTicks = 0;
                if (!findScentTrail()) {
                    startAmbush();
                } else {
                    if (!moveToTarget()) {
                        this.targetPos = null;
                    }
                }
            } else if (stuckTicks > 60) {
                handleStuckMob();
            }
        }

        if (isAmbushing) {
            ambushTimer--;
        }
    }

    private void handleStuckMob() {
        if (SoundAttractConfig.COMMON.enableBlockBreaking.get() && this.blockBreakerGoal == null) {
            if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.SCENT)) {
                com.example.soundattract.config.DebugLogLimiter.info(com.example.soundattract.config.DebugLoggingConfig.Feature.SCENT, "[FollowScentGoal] Mob {} is stuck moving to scent. Deploying BlockBreakerPosGoal.", mob.getName().getString());
            }
            double timeMultiplier = SoundAttractConfig.COMMON.blockBreakingTimeMultiplier.get();
            boolean toolOnly = SoundAttractConfig.COMMON.blockBreakingToolOnly.get();
            boolean properTool = SoundAttractConfig.COMMON.blockBreakingProperToolOnly.get();

            BlockPos dest = BlockPos.containing(targetPos);
            BlockBreakerPosGoal newGoal = new BlockBreakerPosGoal(this.mob, dest, timeMultiplier, toolOnly, properTool, properTool);
            BlockBreakerManager.scheduleAdd(this.mob, newGoal, 1);
            this.blockBreakerGoal = newGoal;
            return;
        }

        if (stuckTicks > 200) {
            ScentNode freshestNode = getFreshestNodeForTarget();
            if (freshestNode != null && freshestNode.getPosition().distanceToSqr(mob.position()) < 400.0) {
                if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.SCENT)) {
                    com.example.soundattract.config.DebugLogLimiter.info(com.example.soundattract.config.DebugLoggingConfig.Feature.SCENT, "[FollowScentGoal] Mob {} stuck for >200 ticks near freshest node. Triggering ambush from outside.", mob.getName().getString());
                }
                startAmbush();
                this.targetPos = null;
            } else {
                if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.SCENT)) {
                    com.example.soundattract.config.DebugLogLimiter.info(com.example.soundattract.config.DebugLoggingConfig.Feature.SCENT, "[FollowScentGoal] Mob {} stuck for >200 ticks mid-trail. Canceling scent tracking.", mob.getName().getString());
                }
                this.targetPos = null;
            }
            if (this.blockBreakerGoal != null) {
                BlockBreakerManager.scheduleRemove(this.mob, this.blockBreakerGoal);
                this.blockBreakerGoal = null;
            }
        }
    }

    private ScentNode getFreshestNodeForTarget() {
        if (scentManager == null || targetScentOwner == null) return null;
        ChunkPos chunkPos = mob.chunkPosition();
        List<ScentNode> nodes = scentManager.getNodesInArea(chunkPos, MobSmell.range(mob));
        long currentTime = mob.level().getGameTime();
        long maxDuration = MobSmell.maxAge(mob);

        ScentNode freshestNode = null;
        for (ScentNode node : nodes) {
            if (!Objects.equals(node.getOwnerUUID(), targetScentOwner)
                    || currentTime - node.getTimestamp() > maxDuration) continue;
            if (freshestNode == null || node.getTimestamp() > freshestNode.getTimestamp()) {
                freshestNode = node;
            }
        }
        return freshestNode;
    }

    @Override
    public void stop() {
        MobMoods.stopsInvestigating(mob);
        this.targetPos = null;
        this.targetScentOwner = null;
        this.lastScentTime = 0L;
        this.ambushTimer = 0;
        this.isAmbushing = false;
        this.stuckTicks = 0;
        this.lastPos = null;
        if (this.blockBreakerGoal != null) {
            BlockBreakerManager.scheduleRemove(this.mob, this.blockBreakerGoal);
            this.blockBreakerGoal = null;
        }
        super.stop();
    }

    private void startAmbush() {
        if (isAmbushing) return;
        isAmbushing = true;

        try {
            if (!SoundAttractConfig.COMMON.enableScentRaid.get()) return;
            if (targetPos == null) return;

            net.minecraft.core.BlockPos raidTarget = net.minecraft.core.BlockPos.containing(targetPos);
            long now = mob.level().getGameTime();

            boolean smartEdge = SoundAttractConfig.COMMON.edgeMobSmartBehavior.get();
            if (smartEdge) {
                if (MobGroupManager.isEdgeMob(mob)) {
                    net.minecraft.world.entity.Mob leader = MobGroupManager.getLeader(mob);
                    if (leader != null && !RaidManager.isRaidTicking(leader) && !RaidManager.isRaidAdvancing(leader)) {
                        RaidManager.scheduleRaid(leader, raidTarget, now);
                        if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.SCENT)) {
                            com.example.soundattract.config.DebugLogLimiter.info(com.example.soundattract.config.DebugLoggingConfig.Feature.SCENT, "[FollowScentGoal] Edge mob {} triggered scent raid for leader {} at {}",
                                    mob.getName().getString(), leader.getName().getString(), raidTarget);
                        }
                    }
                }
            } else {
                net.minecraft.world.entity.Mob leader = MobGroupManager.getNearestLeader(mob);
                if (leader != null && !RaidManager.isRaidTicking(leader) && !RaidManager.isRaidAdvancing(leader)) {
                    RaidManager.scheduleRaid(leader, raidTarget, now);
                    if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.SCENT)) {
                        com.example.soundattract.config.DebugLogLimiter.info(com.example.soundattract.config.DebugLoggingConfig.Feature.SCENT, "[FollowScentGoal] Mob {} triggered scent raid via nearest leader {} at {}",
                                mob.getName().getString(), leader.getName().getString(), raidTarget);
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    private boolean moveToTarget() {
        isAmbushing = false;
        HazardClassifier.markPursuer(mob);
        boolean moved = com.example.soundattract.pathfinding.PursuitNavigation.maybeMoveTo(mob, targetPos, 1.0);
        if (!moved) {
            this.pathfindingCooldownTo = mob.level().getGameTime() + 10;
        }
        return moved;
    }

    private boolean findScentTrail() {
        if (scentManager == null) return false;

        double radius = MobSmell.range(mob);
        if (radius <= 0.0) return false;
        ChunkPos chunkPos = mob.chunkPosition();
        List<ScentNode> nodes = scentManager.getNodesInArea(chunkPos, radius);

        if (nodes.isEmpty()) return false;

        long currentTime = mob.level().getGameTime();
        long maxDuration = MobSmell.maxAge(mob);
        double radiusSq = radius * radius;
        Vec3 mobPosition = mob.position();

        if (targetScentOwner == null) {
            ScentNode freshestNode = null;
            double freshestScore = Double.NEGATIVE_INFINITY;
            for (ScentNode node : nodes) {
                long timestamp = node.getTimestamp();
                if (currentTime - timestamp > maxDuration || node.getOwnerUUID() == null
                        || !(node.getPosition().distanceToSqr(mobPosition) <= radiusSq)) continue;
                double score = timestamp * getSourceTypeWeightMultiplier(node.getSourceType());
                if (freshestNode == null || Double.compare(score, freshestScore) > 0) {
                    freshestNode = node;
                    freshestScore = score;
                }
            }

            if (freshestNode == null) return false;

            this.targetScentOwner = freshestNode.getOwnerUUID();

            ScentNode startNode = null;
            double closestDistanceSq = Double.POSITIVE_INFINITY;
            for (ScentNode node : nodes) {
                if (!targetScentOwner.equals(node.getOwnerUUID())
                        || currentTime - node.getTimestamp() > maxDuration) continue;
                double distanceSq = node.getPosition().distanceToSqr(mobPosition);
                if (distanceSq <= radiusSq && (startNode == null || Double.compare(distanceSq, closestDistanceSq) < 0)) {
                    startNode = node;
                    closestDistanceSq = distanceSq;
                }
            }
            if (startNode == null) startNode = freshestNode;

            this.targetPos = startNode.getPosition();
            this.lastScentTime = startNode.getTimestamp();
            reportSelectedScoutNode(startNode);
            if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.SCENT)) {
                com.example.soundattract.config.DebugLogLimiter.info(com.example.soundattract.config.DebugLoggingConfig.Feature.SCENT, "[FollowScentGoal] Mob {} acquired INITIAL scent trail for owner {} at {}.",
                    mob.getName().getString(), targetScentOwner, targetPos);
            }
            return true;
        } else {
            ScentNode nextNode = null;
            for (ScentNode node : nodes) {
                long timestamp = node.getTimestamp();
                if (!targetScentOwner.equals(node.getOwnerUUID()) || currentTime - timestamp > maxDuration
                        || timestamp <= lastScentTime || !(node.getPosition().distanceToSqr(mobPosition) <= radiusSq)) continue;
                if (nextNode == null || timestamp < nextNode.getTimestamp()) {
                    nextNode = node;
                }
            }

            if (nextNode != null) {
                if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.SCENT)) {
                    com.example.soundattract.config.DebugLogLimiter.info(com.example.soundattract.config.DebugLoggingConfig.Feature.SCENT, "[FollowScentGoal] Mob {} found NEXT scent node at {} (time: {}).",
                        mob.getName().getString(), nextNode.getPosition(), nextNode.getTimestamp());
                }
                this.targetPos = nextNode.getPosition();
                this.lastScentTime = nextNode.getTimestamp();
                reportSelectedScoutNode(nextNode);
                return true;
            }
        }

        return false;
    }

    private void reportSelectedScoutNode(ScentNode node) {
        if (SoundAttractConfig.COMMON.enableSecondBrain.get()
                && SoundAttractConfig.COMMON.edgeMobSmartBehavior.get()
                && MobGroupManager.isEdgeMob(mob)) {
            ClueDirector.reportScoutScent(mob, node);
        }
    }

    private static double getSourceTypeWeightMultiplier(ScentSourceType type) {
        if (type == null) return 1.0;
        return switch (type) {
            case PLAYER_WALK -> 1.0;
            case PLAYER_WIND -> 1.1;
            case ARROW_PATH, ARROW_ORIGIN -> 0.8;
            case MOB_PROJECTILE_PATH, MOB_PROJECTILE_ORIGIN -> 0.6;
        };
    }
}
