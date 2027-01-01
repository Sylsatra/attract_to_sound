package com.example.soundattract.integration.aeronautics;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import com.example.soundattract.ai.pile.HangingPlace;
import com.example.soundattract.integration.vehicle.VehicleCompat;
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
    private static final int MAX_HELD_LIFT = 1;
    private static final double MAX_SQUEEZE = 1.5;
    private static final double MAX_STEP_ASIDE = 1.5;
    private static final int[] STEP_HEIGHTS = {0, 1, -1};
    private static final int THROW_TICKS = 13;
    private static final EntityDataAccessor<Boolean> IN_PILE =
            SynchedEntityData.defineId(CraftGripEntity.class, EntityDataSerializers.BOOLEAN);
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
    private static final EntityDataAccessor<Boolean> LEAPING =
            SynchedEntityData.defineId(CraftGripEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> THROWING =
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
    private boolean isPressedDown;
    private int throwTicks;

    public CraftGripEntity(EntityType<? extends CraftGripEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    public static boolean isClinging(Entity entity) {
        return entity.getVehicle() instanceof CraftGripEntity;
    }

    public boolean isInPile() {
        return entityData.get(IN_PILE);
    }

    void setInPile(boolean inPile) {
        entityData.set(IN_PILE, inPile);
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

    public boolean isPressedDown() {
        return isPressedDown;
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

    public boolean isLeaping() {
        return entityData.get(LEAPING);
    }

    void setLeaping(boolean leaping) {
        entityData.set(LEAPING, leaping);
    }

    public boolean isThrowing() {
        return entityData.get(THROWING);
    }

    void playThrow() {
        throwTicks = THROW_TICKS;
        entityData.set(THROWING, true);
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
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        if (carrier() == null) super.lerpTo(x, y, z, yaw, pitch, steps);
    }

    @Override
    public void tick() {
        followCarrier();
        if (level().isClientSide) return;
        if (throwTicks > 0 && --throwTicks == 0) entityData.set(THROWING, false);
        emptyTicks = getPassengers().isEmpty() ? emptyTicks + 1 : 0;
        if (emptyTicks >= EMPTY_TICKS_BEFORE_REMOVAL) discard();
    }

    @Override
    protected void positionRider(Entity passenger, MoveFunction move) {
        if (!hasPassenger(passenger)) return;
        Vec3 feet = position();
        if (!isInPile() && !isFlying() && !isLeaping()) {
            // Sable anchors a rider on a tilted craft at eye height.
            Vec3 eyes = new Vec3(0, passenger.getEyeHeight(), 0);
            Vec3 inWorld = AeronauticsCompat.toWorld(level(), feet.add(eyes)).subtract(eyes);
            double lift = liftOutOfGround(inWorld);
            isPressedDown = lift > MAX_HELD_LIFT;
            if (isPressedDown && passenger.position().distanceTo(inWorld.add(0, lift, 0)) > MAX_SQUEEZE) return;
            if (lift > 0) feet = AeronauticsCompat.raise(level(), feet, lift);
        }
        move.accept(passenger, feet.x, feet.y, feet.z);
        AeronauticsCompat.forgetPlaceOnHull(passenger);
        if (level().isClientSide && passenger instanceof LivingEntity mob) {
            float yaw = AeronauticsCompat.worldYaw(this);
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
        if (isFree(passenger, at)) return at;
        for (double aside = 0.5; aside <= MAX_STEP_ASIDE; aside += 0.5) {
            for (int up : STEP_HEIGHTS) {
                for (int turn = 0; turn < 8; turn++) {
                    Vec3 spot = at.add(new Vec3(aside, up, 0).yRot(turn * (float) Math.PI / 4));
                    if (isFree(passenger, spot)) return spot;
                }
            }
        }
        for (int up = 0; up <= MAX_LIFT_OUT_OF_GROUND; up++) {
            Vec3 spot = up == 0 ? at : new Vec3(at.x, Math.floor(at.y) + up, at.z);
            if (!isInGround(passenger, spot)) return spot;
        }
        return at;
    }

    private boolean isFree(LivingEntity mob, Vec3 feet) {
        return !isInGround(mob, feet)
                && !AeronauticsCompat.isInHull(level(), position(), mob.getDimensions(mob.getPose()).makeBoundingBox(feet).deflate(0.05));
    }

    private double liftOutOfGround(Vec3 feet) {
        double y = feet.y;
        for (int step = 0; step <= MAX_LIFT_OUT_OF_GROUND; step++) {
            AABB legs = new AABB(feet.x - 0.25, y, feet.z - 0.25, feet.x + 0.25, y + 0.9, feet.z + 0.25).deflate(1.0E-3);
            double top = y;
            for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(legs.minX, legs.minY, legs.minZ), BlockPos.containing(legs.maxX, legs.maxY, legs.maxZ))) {
                for (AABB box : level().getBlockState(pos).getCollisionShape(level(), pos).toAabbs()) {
                    if (box.move(pos).intersects(legs)) top = Math.max(top, pos.getY() + box.maxY);
                }
            }
            if (top == y) return y - feet.y;
            y = top;
        }
        return y - feet.y;
    }

    private boolean isInGround(LivingEntity mob, Vec3 feet) {
        AABB body = mob.getDimensions(mob.getPose()).makeBoundingBox(feet).deflate(1.0E-3);
        return BlockPos.betweenClosedStream(body).anyMatch(pos -> level().getBlockState(pos).getCollisionShape(level(), pos)
                .toAabbs().stream().anyMatch(box -> box.move(pos).intersects(body)));
    }

    @Override
    public void remove(RemovalReason reason) {
        // Must run before removal: vanilla would use the vehicle's plot coordinates.
        if (!level().isClientSide) ejectPassengers();
        super.remove(reason);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(IN_PILE, false);
        builder.define(ON_ROOF, false);
        builder.define(AT_WALL, false);
        builder.define(HIT_BLOCK, Blocks.AIR.defaultBlockState());
        builder.define(DROP, (float) HangingPlace.LOWEST);
        builder.define(CLIMBING, false);
        builder.define(FLYING, false);
        builder.define(LEAPING, false);
        builder.define(THROWING, false);
        builder.define(VICTIM, -1);
        builder.define(CARRIER, -1);
        builder.define(PLACE, new Vector3f());
        builder.define(PLACE_YAW, 0F);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
