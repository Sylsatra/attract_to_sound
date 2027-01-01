package com.example.soundattract.integration.vehicle;

import com.example.soundattract.ai.pile.MobRoles;
import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.config.separate.IntegrationConfig;
import com.example.soundattract.integration.aeronautics.CraftGripEntity;
import com.example.soundattract.integration.enhancedai.EnhancedAICompat;
import com.example.soundattract.network.PilePoseMessage.Role;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;

public abstract class ThrowMobGoal extends Goal {
    private static final double PARTNER_DISTANCE = 8;
    private static final int WALK_TICKS = 80;
    private static final int LIFT_TICKS = 10;
    private static final int CARRY_TICKS = 200;
    private static final int LOOK_INTERVAL = 10;
    private static final double CLOSE = 4;
    private static final List<ThrowMobGoal> ACTIVE = new ArrayList<>();

    protected final Mob mob;
    private final double maxSpeed;
    private Mob partner;
    private int ticks;
    private int lookAgainAt;
    private double lastEffort;
    private int restUntil;

    protected ThrowMobGoal(Mob mob, double maxSpeed) {
        this.mob = mob;
        this.maxSpeed = maxSpeed;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    protected abstract boolean isEnabled();

    protected abstract boolean findTarget(ServerLevel level);

    protected abstract Object target();

    protected abstract void forgetTarget();

    protected abstract boolean isTargetGone();

    protected abstract boolean isStillWorthIt();

    protected abstract Vec3 aim();

    protected abstract Vec3 targetSpeed();

    protected abstract double range();

    protected double arriving() {
        return 0;
    }

    protected abstract boolean isClear(Vec3 from, Vec3 to);

    protected abstract boolean launch(Mob thrown, Vec3 from, ThrowArc arc);

    protected boolean mayTakePart(Mob candidate) {
        return SwarmMobs.isFree(candidate);
    }

    public static boolean isBusy(Mob mob) {
        for (ThrowMobGoal goal : ACTIVE) {
            if (goal.mob == mob || goal.partner == mob) return true;
        }
        return false;
    }

    public static void clear() {
        List.copyOf(ACTIVE).forEach(ThrowMobGoal::stop);
        ACTIVE.clear();
    }

    @Override
    public boolean canUse() {
        if (!isEnabled() || mob.tickCount < restUntil || !(mob.level() instanceof ServerLevel level)
                || mob.getRandom().nextDouble() >= EnhancedAICompat.getPickUpAndThrowChance(level)) return false;
        if (!mayTakePart(mob) || !isIn(SoundAttractConfig.COMMON.pickUpCanPickUpTag.get(), mob)) return false;
        ACTIVE.removeIf(goal -> goal.mob.isRemoved());
        if (!findTarget(level)) return false;
        String tag = SoundAttractConfig.COMMON.pickUpCanBePickedUpTag.get();
        partner = level.getEntitiesOfClass(Mob.class, mob.getBoundingBox().inflate(PARTNER_DISTANCE, 2, PARTNER_DISTANCE),
                        other -> other != mob && other.onGround() && mayTakePart(other) && isIn(tag, other))
                .stream().min(Comparator.comparingDouble(mob::distanceToSqr)).orElse(null);
        return partner != null;
    }

    private static boolean isIn(String id, Mob mob) {
        ResourceLocation location = id == null ? null : ResourceLocation.tryParse(id);
        if (location == null || id.isBlank()) return true;
        TagKey<EntityType<?>> tag = TagKey.create(Registries.ENTITY_TYPE, location);
        return BuiltInRegistries.ENTITY_TYPE.getTag(tag).map(set -> set.size() == 0).orElse(true) || mob.getType().is(tag);
    }

    protected static int throwersAt(Object target) {
        int count = 0;
        for (ThrowMobGoal goal : ACTIVE) {
            if (goal.target() == target) count++;
        }
        return count;
    }

    @Override
    public void start() {
        ticks = 0;
        ACTIVE.add(this);
        walkTo(partner.position());
    }

    @Override
    public boolean canContinueToUse() {
        if (partner == null || !partner.isAlive() || isTargetGone() || CraftGripEntity.isClinging(mob)) return false;
        if (!isCarrying()) return ticks < WALK_TICKS && !partner.isPassenger();
        if (ticks >= CARRY_TICKS) return false;
        if (ticks < lookAgainAt) return true;
        lookAgainAt = ticks + LOOK_INTERVAL;
        return isStillWorthIt();
    }

    private boolean isCarrying() {
        return partner.getVehicle() == mob;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        if (partner == null || !partner.isAlive() || isTargetGone()) return;
        ticks++;
        if (isCarrying()) {
            Vec3 aim = aim();
            if (aim == null) return;
            mob.getLookControl().setLookAt(aim.x, aim.y, aim.z);
            if (ticks >= LIFT_TICKS && throwAt(aim)) partner = null;
            else if (ticks % LOOK_INTERVAL == 0) follow(aim);
            return;
        }
        mob.getLookControl().setLookAt(partner);
        partner.getNavigation().stop();
        if (mob.distanceToSqr(partner) > 4) {
            if (ticks % LOOK_INTERVAL == 0) walkTo(partner.position());
        } else if (partner.startRiding(mob)) {
            MobRoles.set(mob, Role.THROWER);
            ticks = 0;
            lastEffort = 0;
            lookAgainAt = 0;
            mob.getNavigation().stop();
            // Vanilla stops MOVE and LOOK goals of a mob with a controlling passenger.
            setFlags(EnumSet.noneOf(Flag.class));
        }
    }

    private void follow(Vec3 aim) {
        if (mob.position().subtract(aim).horizontalDistance() > CLOSE) walkTo(new Vec3(aim.x, mob.getY(), aim.z));
        else mob.getNavigation().stop();
    }

    private void walkTo(Vec3 at) {
        mob.getNavigation().moveTo(at.x, at.y, at.z, EnhancedAICompat.getPickUpSpeedModifier());
    }

    private boolean throwAt(Vec3 aim) {
        Vec3 from = mob.position().add(0, mob.getBbHeight(), 0);
        ThrowArc arc = ThrowArc.to(from, aim, targetSpeed(), maxSpeed, arriving());
        double effort = arc == null ? Double.MAX_VALUE : arc.speed().length();
        boolean gettingEasier = effort < lastEffort - 0.001;
        lastEffort = effort;
        if (gettingEasier) return false;
        if (arc == null || arc.meetsAt().distanceTo(from) > range() || !isClear(from, arc.meetsAt())) return false;
        if (!launch(partner, from, arc)) return false;
        mob.swing(InteractionHand.MAIN_HAND);
        mob.playSound(SoundEvents.AXE_STRIP, 3, 1.5F);
        return true;
    }

    @Override
    public void stop() {
        ACTIVE.remove(this);
        MobRoles.end(mob, mob.getUUID(), Role.THROWER);
        if (partner != null && isCarrying()) partner.stopRiding();
        partner = null;
        forgetTarget();
        mob.getNavigation().stop();
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        restUntil = mob.tickCount + EnhancedAICompat.getPickUpCooldownTicks();
    }
}
