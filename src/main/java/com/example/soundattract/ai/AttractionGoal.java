package com.example.soundattract.ai;

import com.example.soundattract.config.DebugLoggingConfig;

import java.util.EnumSet;

import com.example.soundattract.runtime.DynamicScanCooldownManager;
import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.event.SoundAttractionEvents;
import com.example.soundattract.tracking.SoundTracker;
import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.util.ScentQueryHelper;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class AttractionGoal extends Goal {

    private final Mob mob;
    private final double moveSpeed;
    private BlockPos targetSoundPos;
    private double currentTargetWeight = -1.0;
    private BlockPos lastPos = null;
    private int stuckTicks = 0;
    private int scanCooldownCounter = 0;
    private SoundTracker.SoundRecord cachedSound = null;
    private boolean isPursuingSound = false;
    private int pursuingSoundTicksRemaining = 0;
    private BlockBreakerPosGoal blockBreakerGoal = null;
    private SoundTracker.SoundRecord soundResultCache = null;
    private long cacheTick = -1L;
    private long soundViewRevision = -1L;
    private double cachedHearingScale = 1;
    private java.util.List<com.example.soundattract.perception.SoundResponses.Rule> cachedResponses = java.util.List.of();
    private boolean scanBudgetGrantedForCurrentCall;
    private long lastMoveToTick = -1L;
    private BlockPos lastMoveToTarget = null;
    private long lastObservedSoundRevision = -1L;
    private static final int MOVE_TO_COOLDOWN_TICKS = 20;

    private long lastSeenSoundSequence = -1L;
    private long lastScanBypassTick = -1L;
    private static final int CUSTOM_NPCS_BYPASS_MIN_INTERVAL_TICKS = 5;
    private boolean highWeightOverrideActive = false;

    public AttractionGoal(Mob mob, double moveSpeed) {
        this.mob = mob;
        this.moveSpeed = SoundAttractConfig.COMMON.mobMoveSpeed.get();
        this.setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    private int scanCooldownTicks() {
        return DynamicScanCooldownManager.currentScanCooldownTicks;
    }

    private void refreshScanCooldownOnNewSoundForCustomNpcs() {
        long nowTick = this.mob.level().getGameTime();
        if (this.lastScanBypassTick >= 0 && (nowTick - this.lastScanBypassTick) < CUSTOM_NPCS_BYPASS_MIN_INTERVAL_TICKS) {
            return;
        }
        long seq = SoundTracker.getSoundSequence();
        if (seq != this.lastSeenSoundSequence) {
            this.lastSeenSoundSequence = seq;
            this.scanCooldownCounter = 0;
            this.lastScanBypassTick = nowTick;
        }
    }

    private void refreshScanCooldownOnSoundChange() {
        long nowTick = this.mob.level().getGameTime();
        long revision = SoundTracker.getSoundViewRevision(
                this.mob.level().dimension().location().toString());
        if (revision == this.lastObservedSoundRevision
                || this.lastScanBypassTick >= 0L
                && nowTick - this.lastScanBypassTick < CUSTOM_NPCS_BYPASS_MIN_INTERVAL_TICKS) {
            return;
        }
        this.lastObservedSoundRevision = revision;
        this.scanCooldownCounter = 0;
        this.lastScanBypassTick = nowTick;
    }

    private boolean hasSoundAttractionPolicy() {
        return SoundAttractionEvents.getCachedAttractedEntityTypes().contains(this.mob.getType())
                || SoundAttractConfig.getMatchingProfile(this.mob) != null
                || com.example.soundattract.perception.SoundResponses.hasAttractionProfile(this.mob.getType());
    }

    private double getArrivalDistance() {
        return SoundAttractConfig.COMMON.arrivalDistance.get();
    }

    private boolean shouldSuppressTargeting() {
        return SoundAttractConfig.COMMON.enableStealthMechanics.get()
                && com.example.soundattract.event.StealthDetectionEvents.shouldSuppressTargeting(this.mob);
    }

    @Override
    public boolean canUse() {
        if (!com.example.soundattract.integration.WatdMovementBridge.canScan(this.mob)) return false;
        if (LivingWallCoordinator.isControlled(this.mob)) {
            return false;
        }
        if (this.mob.isVehicle() || this.mob.isSleeping() || shouldSuppressTargeting()) {
            return false;
        }

        if (CombatTargetGuard.ignoresSounds(this.mob)) {
            return false;
        }

        if (SoundAttractConfig.COMMON.raidLeaderOnlySoundScan.get()) {
            Mob leader = MobGroupManager.getLeader(this.mob);
            if (leader != null && leader != this.mob && RaidManager.isRaidAdvancing(leader)) {
                return false;
            }
        }

        boolean customNpcs = SoundAttractionEvents.isCustomNpcsMob(this.mob);
        if (!customNpcs && !hasSoundAttractionPolicy()) {
            return false;
        }

        refreshScanCooldownOnSoundChange();
        if (customNpcs) {
            refreshScanCooldownOnNewSoundForCustomNpcs();
        }

        if (scanCooldownCounter > 0) {
            scanCooldownCounter--;
            return false;
        }
        long now = this.mob.level().getGameTime();
        long currentSoundRevision = SoundTracker.getSoundViewRevision(
                this.mob.level().dimension().location().toString());
        long cacheTtl = this.isPursuingSound ? 6L : 1L;
        boolean hasCurrentScan = this.cacheTick >= 0L && now - this.cacheTick < cacheTtl
                && this.soundViewRevision == currentSoundRevision;
        if (!hasCurrentScan && !CueScanBudget.tryAcquire(this.mob)) {
            return false;
        }
        scanCooldownCounter = Math.max(0, scanCooldownTicks() - Math.floorMod(mob.getUUID().hashCode(), 3));

        SoundTracker.SoundRecord newSound;
        scanBudgetGrantedForCurrentCall = true;
        try {
            newSound = findInterestingSoundRecord();
        } finally {
            scanBudgetGrantedForCurrentCall = false;
        }
        if (newSound == null) {
            return false;
        }

        if (SoundAttractConfig.COMMON.scentOverrideSoundPriority.get()) {
            int maxAge = SoundAttractConfig.COMMON.arrowScentNodeDurationTicks.get();
            double radius = com.example.soundattract.scents.MobSmell.range(this.mob);
            com.example.soundattract.util.ScentQueryCache.Result scent =
                com.example.soundattract.util.ScentQueryHelper.computeFreshScentInfo(this.mob, maxAge, radius);
            if (scent != null && scent.hasFresh()) {
                double threshold = SoundAttractConfig.COMMON.scentOverrideSoundWeightThreshold.get();
                double multiplier = SoundAttractConfig.COMMON.scentVsSoundHybridMultiplier.get();
                if (newSound.weight < threshold) {
                    if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.SOUND_ATTRACTION)) {
                        com.example.soundattract.config.DebugLogLimiter.info(com.example.soundattract.config.DebugLoggingConfig.Feature.SOUND_ATTRACTION, "[AttractionGoal] Scent overrides low-weight sound ({} < {}) for {}",
                                newSound.weight, threshold, this.mob.getName().getString());
                    }
                    return false;
                }
                if (newSound.weight < scent.strongestStrength() * multiplier) {
                    if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.SOUND_ATTRACTION)) {
                        com.example.soundattract.config.DebugLogLimiter.info(com.example.soundattract.config.DebugLoggingConfig.Feature.SOUND_ATTRACTION, "[AttractionGoal] Scent strength {} beats sound weight {} for {}",
                                scent.strongestStrength(), newSound.weight, this.mob.getName().getString());
                    }
                    return false;
                }
            }
        }

        if (com.example.soundattract.integration.WatdMovementBridge.offer(this.mob, newSound.pos)) return false;

        if (this.mob.getTarget() != null && this.mob.getTarget().isAlive()) {
            double threshold = SoundAttractConfig.COMMON.highSoundWeightTargetOverride.get();
            if (threshold > 0 && newSound.weight >= threshold && isEligibleForOverride()) {
                if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.SOUND_ATTRACTION)) {
                    com.example.soundattract.config.DebugLogLimiter.info(com.example.soundattract.config.DebugLoggingConfig.Feature.SOUND_ATTRACTION, "[AttractionGoal] Mob {} dropping target for high-weight sound ({}).", this.mob.getName().getString(), newSound.weight);
                }
                this.mob.setTarget(null);
                this.highWeightOverrideActive = true;
                this.isPursuingSound = true;
                this.pursuingSoundTicksRemaining = 600;
            } else if (SoundAttractConfig.COMMON.skipSoundScanWhenHasTarget.get()
                    || CombatTargetGuard.hasRetainedElevatedTarget(this.mob)) {
                return false;
            }
        }

        if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.SOUND_ATTRACTION)) {
            com.example.soundattract.config.DebugLogLimiter.info(com.example.soundattract.config.DebugLoggingConfig.Feature.SOUND_ATTRACTION, 
                    "[AttractionGoal] Mob {} found sound: pos={}, range={}, weight={}",
                    mob.getName().getString(),
                    newSound.pos,
                    newSound.range,
                    newSound.weight
            );
        }
        this.targetSoundPos = newSound.pos;
        this.currentTargetWeight = newSound.weight;
        this.cachedSound = newSound;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        if (com.example.soundattract.integration.WatdMovementBridge.managed(this.mob)) return false;
        if (LivingWallCoordinator.isControlled(this.mob)) {
            return false;
        }
        if ((!hasSoundAttractionPolicy() && !SoundAttractionEvents.isCustomNpcsMob(this.mob))
                || this.mob.isVehicle() || this.mob.isSleeping() || shouldSuppressTargeting()) {
            return false;
        }

        SoundTracker.SoundRecord bestSoundNow = null;
        boolean checkedNearestSound = false;
        if (this.mob.getTarget() != null && this.mob.getTarget().isAlive()) {
            double threshold = SoundAttractConfig.COMMON.highSoundWeightTargetOverride.get();
            if (threshold > 0) {
                bestSoundNow = getCachedNearestSound();
                checkedNearestSound = true;
            }
            if (bestSoundNow != null && bestSoundNow.weight >= threshold && isEligibleForOverride()) {
                this.mob.setTarget(null);
                this.highWeightOverrideActive = true;
            } else if (SoundAttractConfig.COMMON.skipSoundScanWhenHasTarget.get()
                    || CombatTargetGuard.hasRetainedElevatedTarget(this.mob)) {
                return false;
            }
        }
        if (this.targetSoundPos == null) {
            return false;
        }

        if (this.mob.getNavigation().isDone()) {
            BlockPos destination = null;
            destination = this.targetSoundPos;

            if (destination != null && this.mob.blockPosition().distSqr(destination) < 4.0D) {
                return SoundAttractConfig.COMMON.enableBlockBreaking.get()
                        && (BlockBreakerPosGoal.isSoundSourceBlock(this.mob, this.cachedSound)
                                || BlockBreakerPosGoal.isWayBlocked(this.mob, destination));
            }

        }



        if (!checkedNearestSound) {
            bestSoundNow = getCachedNearestSound();
        }
        if (bestSoundNow == null) {

            return false;
        }

        if (bestSoundNow.pos.equals(this.targetSoundPos)) {
            this.cachedSound = bestSoundNow;
            this.currentTargetWeight = bestSoundNow.weight;
            return true;
        }

        double switchRatio = SoundAttractConfig.COMMON.soundSwitchRatio.get();
        if (bestSoundNow.weight > this.currentTargetWeight * switchRatio) {
            if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.SOUND_ATTRACTION)) {
                com.example.soundattract.config.DebugLogLimiter.info(com.example.soundattract.config.DebugLoggingConfig.Feature.SOUND_ATTRACTION, "[AttractionGoal] Mob {} is switching from target {} (weight {}) to {} (weight {})", mob.getName().getString(), this.targetSoundPos, this.currentTargetWeight, bestSoundNow.pos, bestSoundNow.weight);
            }
            return false;
        }

        return true;
    }

    protected boolean isBiomassBypass() {
        return false;
    }

    protected java.util.Collection<net.minecraft.world.level.ChunkPos> getExtendedListeningChunks() {
        return null;
    }

    private SoundTracker.SoundRecord getCachedNearestSound() {
        return getCachedNearestSound(false);
    }

    private SoundTracker.SoundRecord getCachedNearestSound(boolean budgetGranted) {
        double hearingScale = com.example.soundattract.perception.PerceptionProfiles.hearing(this.mob);
        var responses = com.example.soundattract.perception.SoundResponses.active(this.mob);
        if (Double.compare(hearingScale, this.cachedHearingScale) != 0 || !responses.equals(this.cachedResponses)) {
            this.cacheTick = -1;
            this.soundResultCache = null;
            this.cachedSound = null;
            this.cachedResponses = responses;
        }
        long currentTick = this.mob.level().getGameTime();
        long currentSoundRevision = SoundTracker.getSoundViewRevision(
                this.mob.level().dimension().location().toString());
        long cacheTtl = this.isPursuingSound ? 6L : 1L;
        if (this.cacheTick >= 0L && (currentTick - this.cacheTick) < cacheTtl
                && this.soundViewRevision == currentSoundRevision) {
            return this.soundResultCache;
        }
        if (!budgetGranted && !CueScanBudget.tryAcquire(this.mob)) {
            SoundTracker.SoundRecord candidate = this.soundResultCache;
            if (SoundTracker.getLiveRecord(candidate) != null) return candidate;
            return SoundTracker.getLiveRecord(this.cachedSound) == null ? null : this.cachedSound;
        }

        this.cacheTick = currentTick;
        this.cachedHearingScale = hearingScale;

        this.soundResultCache = SoundTracker.findNearestSound(
            this.mob,
            this.mob.level(),
            this.mob.blockPosition(),
            this.mob.getEyePosition(),
            this.cachedSound != null ? this.cachedSound.soundId : null,
            this.getExtendedListeningChunks(),
            this.isBiomassBypass()
        );
        this.soundViewRevision = SoundTracker.getSoundViewRevision(
                this.mob.level().dimension().location().toString());
        return this.soundResultCache;
    }

    @Override
    public void start() {
        MobMoods.investigates(mob, true);
        MobMoods.rushes(mob, highWeightOverrideActive || SoundTracker.overridesTargets(currentTargetWeight));
    }

    @Override
    public void stop() {
        MobMoods.stopsInvestigating(mob);
        com.example.soundattract.integration.GoalRouteAdapter.cancel(mob, this);
        if (!CombatTargetGuard.hasLiveTarget(this.mob)) this.mob.getNavigation().stop();
        this.targetSoundPos = null;
        this.currentTargetWeight = -1.0;
        this.cachedSound = null;
        this.soundResultCache = null;
        this.cacheTick = -1L;
        this.soundViewRevision = -1L;
        this.isPursuingSound = false;
        this.pursuingSoundTicksRemaining = 0;
        this.lastMoveToTick = -1L;
        this.lastMoveToTarget = null;
        this.highWeightOverrideActive = false;
        if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.SOUND_ATTRACTION)) {
            com.example.soundattract.config.DebugLogLimiter.info(com.example.soundattract.config.DebugLoggingConfig.Feature.SOUND_ATTRACTION, "AttractionGoal stop: " + mob.getName().getString());
        }
    }

    @Override
    public void tick() {
        MobMoods.rushes(mob, highWeightOverrideActive || SoundTracker.overridesTargets(currentTargetWeight));
        if (com.example.soundattract.integration.GoalRouteAdapter.enabled()) com.example.soundattract.integration.GoalRouteAdapter.advance(mob, this, path -> com.example.soundattract.pathfinding.PursuitMoveExecutor.isPathSafe(mob, path));
        if (LivingWallCoordinator.isControlled(this.mob)) {
            return;
        }

        if (this.blockBreakerGoal != null && this.mob.goalSelector.getAvailableGoals().stream().filter(goal -> goal.isRunning()).anyMatch(g -> g.getGoal() == this.blockBreakerGoal)) {

            SoundTracker.SoundRecord bestPossibleSound = getCachedNearestSound();

            if (bestPossibleSound != null && this.cachedSound != null && !areSoundsEffectivelySame(bestPossibleSound, this.cachedSound)) {
                double switchRatio = SoundAttractConfig.COMMON.soundSwitchRatio.get();

                if (bestPossibleSound.weight > this.cachedSound.weight * switchRatio) {

                    if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.SOUND_ATTRACTION)) {
                        com.example.soundattract.config.DebugLogLimiter.info(com.example.soundattract.config.DebugLoggingConfig.Feature.SOUND_ATTRACTION, "[AttractionGoal] Mining mob {} found a better sound ({} > {}). Stopping block breaking.", this.mob.getName().getString(), bestPossibleSound.weight, this.cachedSound.weight);
                    }
                    BlockBreakerManager.scheduleRemove(this.mob, this.blockBreakerGoal);
                    this.blockBreakerGoal = null;
                    this.stop();
                    return;
                }
            }

            if (lastPos != null && mob.position().distanceToSqr(Vec3.atCenterOf(lastPos)) >= 1.0) {
                BlockBreakerManager.scheduleRemove(this.mob, this.blockBreakerGoal);
                this.blockBreakerGoal = null;
                this.stuckTicks = 0;
                this.lastPos = this.mob.blockPosition();
            }
            return;
        }
        SoundTracker.SoundRecord fresh = findInterestingSoundRecord();
        double switchRatio = SoundAttractConfig.COMMON.soundSwitchRatio.get();
        if (fresh != null) {

            if (this.targetSoundPos != null && fresh.pos.equals(this.targetSoundPos)) {
                this.cachedSound = fresh;
                this.currentTargetWeight = fresh.weight;
            } else {
                boolean isBetterByWeight = fresh.weight > this.currentTargetWeight * switchRatio;
                boolean isTieButCloser = false;
                if (!isBetterByWeight && this.targetSoundPos != null && Math.abs(fresh.weight - this.currentTargetWeight) < 0.001) {
                    double freshDistSq = fresh.pos.distSqr(this.mob.blockPosition());
                    double currentDistSq = this.targetSoundPos.distSqr(this.mob.blockPosition());
                    isTieButCloser = freshDistSq < currentDistSq;
                }
                if (isBetterByWeight || isTieButCloser) {
                    this.targetSoundPos = fresh.pos;
                    this.cachedSound = fresh;
                    this.currentTargetWeight = fresh.weight;
                    this.mob.getNavigation().stop();
                }
            }
        }
        if (targetSoundPos == null) {
            if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.SOUND_ATTRACTION)) {
                com.example.soundattract.config.DebugLogLimiter.info(com.example.soundattract.config.DebugLoggingConfig.Feature.SOUND_ATTRACTION, 
                        "AttractionGoal tick: targetSoundPos is null for "
                        + mob.getName().getString() + ", goal will likely stop."
                );
            }
            return;
        }
        startSoundSourceBreakerIfArrived();

        if (scanCooldownCounter > 0) {
            scanCooldownCounter--;
        }

        double arrivalDist = SoundAttractConfig.COMMON.arrivalDistance.get();
        if (mob.position().distanceToSqr(Vec3.atCenterOf(targetSoundPos)) < arrivalDist * arrivalDist) {
            this.mob.getLookControl().setLookAt(
                    targetSoundPos.getX() + 0.5,
                    targetSoundPos.getY() + 0.5,
                    targetSoundPos.getZ() + 0.5,
                    (float)this.mob.getMaxHeadYRot(),
                    (float)this.mob.getMaxHeadXRot()
            );
        }

        if (lastPos != null && mob.position().distanceToSqr(Vec3.atCenterOf(lastPos)) < 1.0) {
            stuckTicks++;
        } else {

            stuckTicks = 0;

            if (this.blockBreakerGoal != null) {
                BlockBreakerManager.scheduleRemove(this.mob, this.blockBreakerGoal);
                this.blockBreakerGoal = null;
            }
        }

        if (stuckTicks == 0) {
            lastPos = mob.blockPosition();
        }

        if (stuckTicks >= 40 && SoundAttractConfig.COMMON.enableBlockBreaking.get()) {

            if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.SOUND_ATTRACTION) && stuckTicks == 40) {
                com.example.soundattract.config.DebugLogLimiter.info(com.example.soundattract.config.DebugLoggingConfig.Feature.SOUND_ATTRACTION, "[AttractionGoal DEBUG] Mob {} truly stuck. stuckTicks: {}, navigation.isStuck(): {}", mob.getName().getString(), stuckTicks, this.mob.getNavigation().isStuck());
            }

            if (this.blockBreakerGoal == null) {

                BlockPos destination = this.targetSoundPos;

                if (this.mob.getNavigation().isDone()) {

                    if (destination != null && (this.mob.blockPosition().distSqr(destination) > 4.0
                            || BlockBreakerPosGoal.isWayBlocked(this.mob, destination))) {

                        stuckTicks++;

                        if (stuckTicks >= 20 && SoundAttractConfig.COMMON.enableBlockBreaking.get()) {

                            if (this.blockBreakerGoal == null) {
                                if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.SOUND_ATTRACTION)) {
                                    com.example.soundattract.config.DebugLogLimiter.info(com.example.soundattract.config.DebugLoggingConfig.Feature.SOUND_ATTRACTION, "[AttractionGoal] Mob {} navigation is DONE and it's far from its goal. Deploying BlockBreakerPosGoal.", mob.getName().getString());
                                }

                                double timeMultiplier = SoundAttractConfig.COMMON.blockBreakingTimeMultiplier.get();
                                boolean toolOnly = SoundAttractConfig.COMMON.blockBreakingToolOnly.get();
                                boolean properTool = SoundAttractConfig.COMMON.blockBreakingProperToolOnly.get();

                                BlockBreakerPosGoal newGoal = BlockBreakerPosGoal.forSoundSource(
                                        this.mob, destination, this.cachedSound, timeMultiplier, toolOnly, properTool, properTool);
                                BlockBreakerManager.scheduleAdd(this.mob, newGoal, 1);

                                this.blockBreakerGoal = newGoal;
                            }
                        }
                    } else {

                        stuckTicks = 0;
                    }
                } else {

                    stuckTicks = 0;

                    if (this.blockBreakerGoal != null) {
                        BlockBreakerManager.scheduleRemove(this.mob, this.blockBreakerGoal);
                        this.blockBreakerGoal = null;
                    }
                }

            }
        }

        SoundTracker.SoundRecord currentPursuedSound = this.cachedSound;
        if (currentPursuedSound == null || !currentPursuedSound.pos.equals(this.targetSoundPos)) {
            if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.SOUND_ATTRACTION)) {
                com.example.soundattract.config.DebugLogLimiter.info(com.example.soundattract.config.DebugLoggingConfig.Feature.SOUND_ATTRACTION, 
                        "AttractionGoal tick: Cached sound mismatch for {} during expiration check. Target: {}, Cached: {}",
                        mob.getName().getString(),
                        targetSoundPos,
                        (currentPursuedSound != null ? currentPursuedSound.pos : "null")
                );
            }
            currentPursuedSound = null;
        }

        if (currentPursuedSound == null || currentPursuedSound.ticksRemaining <= 0) {
            if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.SOUND_ATTRACTION)) {
                com.example.soundattract.config.DebugLogLimiter.info(com.example.soundattract.config.DebugLoggingConfig.Feature.SOUND_ATTRACTION, 
                        "AttractionGoal tick: Sound at " + targetSoundPos
                        + " (from cache) expired or removed for " + mob.getName().getString()
                );
            }
            targetSoundPos = null;
            return;
        }

        boolean targetChanged = this.lastMoveToTarget == null || !this.lastMoveToTarget.equals(this.targetSoundPos);
        long nowTick = this.mob.level().getGameTime();
        boolean cooldownElapsed = (this.lastMoveToTick < 0) || (nowTick - this.lastMoveToTick >= MOVE_TO_COOLDOWN_TICKS);
        boolean navDone = this.mob.getNavigation().isDone();
        boolean shouldRecalc = targetChanged || navDone || cooldownElapsed || this.mob.getNavigation().isStuck();
        if (shouldRecalc && this.targetSoundPos != null) {
            if (com.example.soundattract.pathfinding.PursuitNavigation.maybeMoveTo(
                    this.mob, Vec3.atCenterOf(targetSoundPos), this.moveSpeed))
                com.example.soundattract.integration.GoalRouteAdapter.request(mob, this, this.moveSpeed);
            this.lastMoveToTick = nowTick;
            this.lastMoveToTarget = this.targetSoundPos;
        }

        if (isPursuingSound && this.cachedSound != null) {
            if (pursuingSoundTicksRemaining > 0) {
                pursuingSoundTicksRemaining--;
                if (pursuingSoundTicksRemaining <= 0) {
                    isPursuingSound = false;
                    if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.SOUND_ATTRACTION)) {
                        com.example.soundattract.config.DebugLogLimiter.info(com.example.soundattract.config.DebugLoggingConfig.Feature.SOUND_ATTRACTION, 
                                "AttractionGoal tick: " + mob.getName().getString()
                                + " pursuit timer expired. Will re-evaluate sounds."
                        );
                    }
                }
            }
        } else if (!isPursuingSound) {
            pursuingSoundTicksRemaining = 0;
        }

        if (mob.position().distanceToSqr(Vec3.atCenterOf(targetSoundPos))
                < getArrivalDistance() * getArrivalDistance()) {
            if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.SOUND_ATTRACTION)) {
                com.example.soundattract.config.DebugLogLimiter.info(com.example.soundattract.config.DebugLoggingConfig.Feature.SOUND_ATTRACTION, 
                        "AttractionGoal tick: " + mob.getName().getString()
                        + " arrived at " + targetSoundPos
                        + ". Scan cooldown will apply if it re-evaluates canUse."
                );
            }
        }
    }

    protected SoundTracker.SoundRecord findInterestingSoundRecord() {
        return findInterestingSoundRecord(scanBudgetGrantedForCurrentCall);
    }

    private void startSoundSourceBreakerIfArrived() {
        if (this.blockBreakerGoal != null || !SoundAttractConfig.COMMON.enableBlockBreaking.get()
                || this.cachedSound == null || this.targetSoundPos == null
                || !this.mob.getNavigation().isDone()
                || this.mob.blockPosition().distSqr(this.targetSoundPos) >= 4.0D
                || !BlockBreakerPosGoal.isSoundSourceBlock(this.mob, this.cachedSound)) return;
        double timeMultiplier = SoundAttractConfig.COMMON.blockBreakingTimeMultiplier.get();
        boolean toolOnly = SoundAttractConfig.COMMON.blockBreakingToolOnly.get();
        boolean properTool = SoundAttractConfig.COMMON.blockBreakingProperToolOnly.get();
        this.blockBreakerGoal = BlockBreakerPosGoal.forSoundSource(this.mob, this.targetSoundPos,
                this.cachedSound, timeMultiplier, toolOnly, properTool, properTool);
        BlockBreakerManager.scheduleAdd(this.mob, this.blockBreakerGoal, 1);
    }

    private SoundTracker.SoundRecord findInterestingSoundRecord(boolean budgetGranted) {
        Level level = this.mob.level();
        if (level.isClientSide()) {
            return null;
        }

        BlockPos mobPos = this.mob.blockPosition();
        SoundTracker.SoundRecord bestSoundOverall = getCachedNearestSound(budgetGranted);

        SoundTracker.SoundRecord currentTargetSound = this.cachedSound;
        if (currentTargetSound != null && bestSoundOverall != null
                && !areSoundsEffectivelySame(currentTargetSound, bestSoundOverall)) {
            double switchRatio = SoundAttractConfig.COMMON.soundSwitchRatio.get();
            boolean canSwitch = bestSoundOverall.weight > currentTargetSound.weight * switchRatio
                    || (Math.abs(bestSoundOverall.weight - currentTargetSound.weight) < 0.001
                    && bestSoundOverall.pos.distSqr(mobPos)
                    < currentTargetSound.pos.distSqr(mobPos));
            if (!canSwitch) {
                this.isPursuingSound = true;
                this.pursuingSoundTicksRemaining = DynamicScanCooldownManager.currentScanCooldownTicks;
                return currentTargetSound;
            }
        }

        if (bestSoundOverall != null) {
            this.isPursuingSound = true;
            this.pursuingSoundTicksRemaining = DynamicScanCooldownManager.currentScanCooldownTicks;
        } else {
            this.isPursuingSound = false;
            this.pursuingSoundTicksRemaining = 0;
        }
        this.cachedSound = bestSoundOverall;
        return bestSoundOverall;
    }


    private boolean shouldOverrideTarget() {
        double threshold = SoundAttractConfig.COMMON.highSoundWeightTargetOverride.get();
        if (threshold <= 0) return false;
        boolean isEligible = MobGroupManager.getLeader(this.mob) == this.mob
                || MobGroupManager.isEdgeMob(this.mob)
                || MobGroupManager.isDeserter(this.mob);
        if (!isEligible) return false;
        if (RaidManager.isRaidAdvancing(this.mob) || RaidManager.isRaidTicking(this.mob)) return false;
        if (!CueScanBudget.tryAcquire(this.mob)) return false;
        SoundTracker.SoundRecord best = SoundTracker.findNearestSound(
                this.mob, this.mob.level(),
                this.mob.blockPosition(), this.mob.getEyePosition(), null);
        if (best == null || best.weight < threshold) return false;
        this.targetSoundPos = best.pos;
        this.currentTargetWeight = best.weight;
        this.cachedSound = best;
        this.highWeightOverrideActive = true;
        return true;
    }

    private boolean isEligibleForOverride() {
        return !RaidManager.isRaidAdvancing(this.mob) && !RaidManager.isRaidTicking(this.mob);
    }

    private boolean areSoundsEffectivelySame(SoundTracker.SoundRecord s1, SoundTracker.SoundRecord s2) {
        if (s1 == null || s2 == null) {
            return s1 == s2;
        }
        return s1.pos.equals(s2.pos)
                && (s1.soundId != null && s1.soundId.equals(s2.soundId))
                && Math.abs(s1.range - s2.range) < 0.1
                && Math.abs(s1.weight - s2.weight) < 0.01;
    }

    public boolean isPursuingSound() {
        return isPursuingSound;
    }

    public BlockPos getTargetSoundPos() {
        return this.targetSoundPos;
    }

    public double getCurrentTargetWeight() {
        return this.currentTargetWeight;
    }

    public boolean isHighWeightOverrideActive() {
        return this.highWeightOverrideActive;
    }
}
