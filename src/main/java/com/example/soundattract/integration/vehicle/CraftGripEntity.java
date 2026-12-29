package com.example.soundattract.integration.vehicle;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * An invisible hold for one mob on a vehicle. Both sides work out where it is from the vehicle itself, so the mob needs no
 * pathfinding, collision or movement packets of its own.
 */
public final class CraftGripEntity extends Entity {
    private static final int EMPTY_TICKS_BEFORE_REMOVAL = 20;
    private static final int MAX_LIFT_OUT_OF_GROUND = 6;
    private static final EntityDataAccessor<Boolean> ON_ROOF =
            SynchedEntityData.defineId(CraftGripEntity.class, EntityDataSerializers.BOOLEAN);
    /** The contraption it is fixed to, or -1. Both sides then work out the position themselves, so it never lags behind. */
    private static final EntityDataAccessor<Integer> CARRIER =
            SynchedEntityData.defineId(CraftGripEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Vector3f> PLACE =
            SynchedEntityData.defineId(CraftGripEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Float> PLACE_YAW =
            SynchedEntityData.defineId(CraftGripEntity.class, EntityDataSerializers.FLOAT);
    private int emptyTicks;

    public CraftGripEntity(EntityType<? extends CraftGripEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    public static boolean isClinging(Entity entity) {
        return entity.getVehicle() instanceof CraftGripEntity;
    }

    public boolean isOnRoof() {
        return entityData.get(ON_ROOF);
    }

    public void setOnRoof(boolean onRoof) {
        entityData.set(ON_ROOF, onRoof);
    }

    /** Fixes it to a place on a contraption, given in the contraption's own coordinates. */
    public void attachTo(Entity carrier, Vec3 place, float yaw) {
        entityData.set(PLACE, place.toVector3f());
        entityData.set(PLACE_YAW, yaw);
        entityData.set(CARRIER, carrier.getId());
        followCarrier();
    }

    private Entity carrier() {
        int id = entityData.get(CARRIER);
        return id < 0 ? null : level().getEntity(id);
    }

    private void followCarrier() {
        Entity carrier = carrier();
        Vec3 at = carrier == null ? null : VehicleCompat.toWorld(carrier, new Vec3(entityData.get(PLACE)));
        if (at == null) return;
        setPos(at);
        setYRot(VehicleCompat.toWorldYaw(carrier, entityData.get(PLACE_YAW)));
    }

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps, boolean teleport) {
        if (carrier() == null) super.lerpTo(x, y, z, yaw, pitch, steps, teleport);
    }

    @Override
    public void tick() {
        followCarrier();
        if (level().isClientSide) return;
        emptyTicks = getPassengers().isEmpty() ? emptyTicks + 1 : 0;
        if (emptyTicks >= EMPTY_TICKS_BEFORE_REMOVAL) discard();
    }

    @Override
    protected void positionRider(Entity passenger, MoveFunction move) {
        if (!hasPassenger(passenger)) return;
        move.accept(passenger, getX(), getY(), getZ());
        // The client works out the facing itself, so a turning vehicle does not cost a rotation packet per mob.
        if (level().isClientSide && passenger instanceof LivingEntity mob) {
            float yaw = getYRot();
            mob.setYRot(yaw);
            mob.setYBodyRot(yaw);
            mob.setYHeadRot(yaw);
        }
    }

    @Override
    public boolean shouldRiderSit() {
        return false;
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return getPassengers().isEmpty();
    }

    /**
     * Let go where the mob is seen, and never in the ground. A crashing vehicle pushes mobs into
     * the ground, where they would suffocate, so those come out on top.
     */
    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        Vec3 at = passenger.position();
        for (int up = 0; up <= MAX_LIFT_OUT_OF_GROUND; up++) {
            Vec3 spot = up == 0 ? at : new Vec3(at.x, Math.floor(at.y) + up, at.z);
            if (!isInGround(passenger, spot)) return spot;
        }
        return at;
    }

    private boolean isInGround(LivingEntity mob, Vec3 feet) {
        AABB body = mob.getDimensions(mob.getPose()).makeBoundingBox(feet).deflate(1.0E-3);
        return BlockPos.betweenClosedStream(body).anyMatch(pos -> level().getBlockState(pos).getCollisionShape(level(), pos)
                .toAabbs().stream().anyMatch(box -> box.move(pos).intersects(body)));
    }

    @Override
    public void remove(RemovalReason reason) {
        // Must happen first: once a vehicle is removed, vanilla puts the rider on top of it.
        if (!level().isClientSide) ejectPassengers();
        super.remove(reason);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(ON_ROOF, false);
        entityData.define(CARRIER, -1);
        entityData.define(PLACE, new Vector3f());
        entityData.define(PLACE_YAW, 0F);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
