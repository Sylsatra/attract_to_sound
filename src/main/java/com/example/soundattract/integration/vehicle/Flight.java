package com.example.soundattract.integration.vehicle;

import com.example.soundattract.integration.aeronautics.CraftGripEntity;
import com.example.soundattract.registration.ModEntities;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class Flight {
    public enum State { FLYING, ARRIVED, MISSED }

    private static final int REACH_TICKS = 6;
    private static final double REACH = 3;
    private static final double STEER = 0.05;

    private final CraftGripEntity grip;
    private int left;
    private Vec3 speed;
    private Vec3 reachedFrom, reachedWith;

    private Flight(CraftGripEntity grip, ThrowArc arc) {
        this.grip = grip;
        this.speed = arc.speed();
        this.left = arc.ticks();
    }

    public static Flight start(ServerLevel level, Mob mob, Vec3 from, ThrowArc arc) {
        CraftGripEntity grip = new CraftGripEntity(ModEntities.CRAFT_GRIP.get(), level);
        grip.moveTo(from.x, from.y, from.z, mob.yBodyRot, 0);
        grip.setFlying(true);
        if (!level.addFreshEntity(grip)) return null;
        if (!mob.startRiding(grip, true)) {
            grip.discard();
            return null;
        }
        return new Flight(grip, arc);
    }

    public CraftGripEntity grip() {
        return grip;
    }

    public Mob mob() {
        return grip.getFirstPassenger() instanceof Mob mob ? mob : null;
    }

    public State tick(Vec3 place, Vec3 drift, float yaw) {
        Mob mob = mob();
        if (grip.isRemoved() || mob == null || !mob.isAlive()) return State.MISSED;
        left--;
        place = place.add(drift);
        Vec3 at = grip.position();
        Vec3 next;
        if (left >= REACH_TICKS) {
            Vec3 wanted = ThrowArc.speedFor(place.add(drift.scale(left)).subtract(at), left + 1);
            Vec3 change = wanted.subtract(speed);
            double most = change.length();
            if (most > STEER) change = change.scale(STEER / most);
            speed = speed.add(change);
            next = at.add(speed);
            speed = new Vec3(speed.x * ThrowArc.DRAG, (speed.y - ThrowArc.GRAVITY) * ThrowArc.FALL_DRAG, speed.z * ThrowArc.DRAG);
        } else {
            if (reachedFrom == null) {
                reachedFrom = at.subtract(place.subtract(drift));
                reachedWith = speed.subtract(drift);
                if (reachedFrom.length() > REACH + reachedWith.length() * REACH_TICKS / 2) return miss(mob);
            }
            next = place.add(easeIn(reachedFrom, reachedWith, REACH_TICKS, REACH_TICKS - left));
            grip.setYRot(Mth.rotLerp(1F / (left + 1), grip.getYRot(), yaw));
        }
        if (left > 0 && isBlocked(mob, next)) return miss(mob);
        grip.setPos(next);
        if (left > 0) return State.FLYING;
        grip.setFlying(false);
        return State.ARRIVED;
    }

    static Vec3 easeIn(Vec3 from, Vec3 speed, int ticks, int tick) {
        double t = tick / (double) ticks;
        double rest = (1 - t) * (1 - t);
        return from.scale((1 + 2 * t) * rest).add(speed.scale(ticks * t * rest));
    }

    private static boolean isBlocked(Mob mob, Vec3 feet) {
        AABB body = mob.getDimensions(mob.getPose()).makeBoundingBox(feet).deflate(0.05);
        return !mob.level().noBlockCollision(null, body);
    }

    private State miss(Mob mob) {
        drop(mob);
        return State.MISSED;
    }

    public void cancel() {
        Mob mob = mob();
        if (mob == null) grip.discard();
        else drop(mob);
    }

    private void drop(Mob mob) {
        Vec3 kept = speed;
        grip.discard();
        mob.setDeltaMovement(kept);
        mob.hasImpulse = true;
    }
}
