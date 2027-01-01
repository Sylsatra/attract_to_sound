package com.example.soundattract.integration.vehicle;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import com.example.soundattract.ai.pile.HangingPlace;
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

public final class CraftGripEntity extends Entity {
    private static final int EMPTY_TICKS_BEFORE_REMOVAL = 20;
    private static final int MAX_LIFT_OUT_OF_GROUND = 6;
    public static final int STRIKE_LANDS_TICKS = 7;
    public static final int STRIKE_TICKS = 12;
    private static final EntityDataAccessor<Boolean> ON_ROOF =
            SynchedEntityData.defineId(CraftGripEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> AT_WALL =
            SynchedEntityData.defineId(CraftGripEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<BlockState> HIT_BLOCK =
            SynchedEntityData.defineId(CraftGripEntity.class, EntityDataSerializers.BLOCK_STATE);
    private static final EntityDataAccessor<Float> DROP =
            SynchedEntityData.defineId(CraftGripEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> CLIMBING =
            SynchedEntityData.defineId(CraftGripEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> FLYING =
            SynchedEntityData.defineId(CraftGripEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> VICTIM =
            SynchedEntityData.defineId(CraftGripEntity.class, EntityDataSerializers.INT);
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

    public boolean isAtWall() {
        return entityData.get(AT_WALL);
    }

    public BlockState hitBlock() {
        return entityData.get(HIT_BLOCK);
    }

    public void setOnRoof(boolean onRoof, boolean atWall, BlockState block) {
        entityData.set(HIT_BLOCK, block);
        entityData.set(ON_ROOF, onRoof);
        entityData.set(AT_WALL, atWall);
    }

    public double drop() {
        return entityData.get(DROP);
    }

    public void setDrop(double drop) {
        entityData.set(DROP, (float) drop);
    }

    public boolean isClimbing() {
        return entityData.get(CLIMBING);
    }

    public void setClimbing(boolean climbing) {
        entityData.set(CLIMBING, climbing);
    }

    public int victim() {
        return entityData.get(VICTIM);
    }

    public void setVictim(int id) {
        entityData.set(VICTIM, id);
    }

    public boolean isFlying() {
        return entityData.get(FLYING);
    }

    public void setFlying(boolean flying) {
        entityData.set(FLYING, flying);
    }

    /** Contraption-local coordinates. */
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
        // Must run before removal: vanilla repositions riders of a removed vehicle.
        if (!level().isClientSide) ejectPassengers();
        super.remove(reason);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(ON_ROOF, false);
        entityData.define(AT_WALL, false);
        entityData.define(HIT_BLOCK, Blocks.AIR.defaultBlockState());
        entityData.define(DROP, (float) HangingPlace.LOWEST);
        entityData.define(CLIMBING, false);
        entityData.define(FLYING, false);
        entityData.define(VICTIM, -1);
        entityData.define(CARRIER, -1);
        entityData.define(PLACE, new Vector3f());
        entityData.define(PLACE_YAW, 0F);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
