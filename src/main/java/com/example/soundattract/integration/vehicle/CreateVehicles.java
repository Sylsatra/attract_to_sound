package com.example.soundattract.integration.vehicle;

import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.contraptions.OrientedContraptionEntity;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.Train;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import com.example.soundattract.platform.common.MinecraftForge;
import com.example.soundattract.platform.event.entity.EntityJoinLevelEvent;

import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Consumer;

/** Create's trains and minecart contraptions. Everything that touches Create is reached from here. */
final class CreateVehicles {
    /** Blocks per tick that a train at least keeps, so that mobs alone never stop it. */
    private static final double SLOWEST_TRAIN = 0.08;
    /** Blocks per tick that mobs take off a train's speed at most, so that it brakes softly. */
    private static final double TRAIN_BRAKE = 0.02;
    private static final double CART_TOP_SPEED = 0.4;

    private static final Set<OrientedContraptionEntity> CONTRAPTIONS = Collections.newSetFromMap(new WeakHashMap<>());

    private CreateVehicles() {}

    static void register() {
        MinecraftForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, event -> {
            if (!event.getLevel().isClientSide && event.getEntity() instanceof OrientedContraptionEntity contraption) CONTRAPTIONS.add(contraption);
        });
        VehicleSwarms.addFinder(CreateVehicles::find);
    }

    private static void find(ServerLevel level, Consumer<VehicleHull> found) {
        for (OrientedContraptionEntity contraption : List.copyOf(CONTRAPTIONS)) {
            if (contraption.isRemoved()) CONTRAPTIONS.remove(contraption);
            else if (contraption.level() == level && contraption.getContraption() != null && isVehicle(contraption)) found.accept(new Hull(contraption));
        }
    }

    /** Elevators, doors, windmills and the like are other kinds of contraption. */
    private static boolean isVehicle(OrientedContraptionEntity contraption) {
        return contraption instanceof CarriageContraptionEntity || contraption.getVehicle() instanceof AbstractMinecart;
    }

    static Vec3 toWorld(Entity vehicle, Vec3 local) {
        return vehicle instanceof AbstractContraptionEntity contraption && contraption.getContraption() != null
                ? contraption.toGlobalVector(local, 1) : null;
    }

    static float toWorldYaw(Entity vehicle, float localYaw) {
        if (!(vehicle instanceof AbstractContraptionEntity contraption)) return localYaw;
        Vec3 facing = contraption.applyRotation(Vec3.directionFromRotation(0, localYaw), 1);
        return (float) Math.toDegrees(Math.atan2(-facing.x, facing.z));
    }

    private record Hull(OrientedContraptionEntity contraption) implements VehicleHull {
        @Override
        public Object key() {
            return contraption;
        }

        @Override
        public ServerLevel level() {
            return (ServerLevel) contraption.level();
        }

        @Override
        public boolean isGone() {
            return contraption.isRemoved() || contraption.getContraption() == null;
        }

        @Override
        public Vec3 toWorld(Vec3 local) {
            return contraption.toGlobalVector(local, 1);
        }

        @Override
        public Vec3 toLocal(Vec3 world) {
            return contraption.toLocalVector(world, 1);
        }

        @Override
        public float toWorldYaw(float localYaw) {
            return CreateVehicles.toWorldYaw(contraption, localYaw);
        }

        @Override
        public AABB bounds() {
            return contraption.getBoundingBox();
        }

        @Override
        public Iterator<BlockPos> blocks() {
            return List.copyOf(contraption.getContraption().getBlocks().keySet()).iterator();
        }

        @Override
        public VoxelShape shape(BlockPos local) {
            var block = contraption.getContraption().getBlocks().get(local);
            return block == null ? Shapes.empty() : block.state().getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        }

        @Override
        public boolean isSeat(BlockPos local) {
            var block = contraption.getContraption().getBlocks().get(local);
            return block != null && BuiltInRegistries.BLOCK.getKey(block.state().getBlock()).getPath().contains("seat");
        }

        /** Bogeys are narrower than the carriage above them. */
        @Override
        public boolean isWheel(BlockPos local) {
            return false;
        }

        @Override
        public boolean carries(Entity entity) {
            return entity.getVehicle() == contraption || entity.level() == contraption.level()
                    && contraption.getBoundingBox().contains(entity.position()) && contraption.collidingEntities.containsKey(entity);
        }

        @Override
        public void place(CraftGripEntity grip, HullGrips.Grip at) {
            grip.attachTo(contraption, at.feet(), at.yaw());
        }

        @Override
        public void slow(double share, double freeSpeed) {
            if (contraption instanceof CarriageContraptionEntity part) {
                Carriage carriage = part.getCarriage();
                if (carriage == null || carriage.train == null) return;
                Train train = carriage.train;
                double wanted = Math.abs(train.targetSpeed);
                if (wanted == 0) return;
                double most = Math.max(Math.min(wanted, SLOWEST_TRAIN), wanted * (1 - share));
                double speed = Math.abs(train.speed);
                if (speed > most) train.speed = Math.signum(train.speed) * Math.max(most, speed - TRAIN_BRAKE);
            } else if (contraption.getVehicle() instanceof AbstractMinecart cart) {
                Vec3 moving = cart.getDeltaMovement();
                double most = CART_TOP_SPEED * (1 - share);
                double speed = moving.horizontalDistance();
                if (speed > most) cart.setDeltaMovement(moving.x * most / speed, moving.y, moving.z * most / speed);
            }
        }
    }
}
