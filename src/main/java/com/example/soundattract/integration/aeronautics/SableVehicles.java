package com.example.soundattract.integration.aeronautics;

import net.minecraft.world.level.block.state.BlockState;
import com.example.soundattract.config.separate.IntegrationConfig;
import com.example.soundattract.integration.vehicle.HullGrips;
import com.example.soundattract.integration.vehicle.VehicleHull;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.physics.mass.MassData;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3ic;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3d;

import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;

final class SableVehicles {
    private static final double DRAG = 6;
    private static final double TAKEN_OFF = 3;
    private static final double MIN_UPRIGHT = 0.6;
    private static final int LEAST_BLOCKS = 4;

    private SableVehicles() {}

    static void find(ServerLevel level, Consumer<VehicleHull> found) {
        ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        if (container == null) return;
        for (ServerSubLevel craft : container.getAllSubLevels()) {
            if (!craft.isRemoved() && craft.getPlot().getBoundingBox() != null && !isAirborne(craft) && !SwarmManager.isUnderAttack(craft)) {
                found.accept(new Hull(craft));
            }
        }
    }

    private static boolean isAirborne(ServerSubLevel craft) {
        var bounds = craft.boundingBox();
        Vec3 bottom = new Vec3((bounds.minX() + bounds.maxX()) / 2, bounds.minY(), (bounds.minZ() + bounds.maxZ()) / 2);
        return bounds.minY() - CraftWatch.ground(craft.getLevel(), bottom) > TAKEN_OFF && CraftNoiseEmitter.totalThrust(craft) > 0;
    }

    private record Hull(ServerSubLevel craft) implements VehicleHull {
        @Override
        public Object key() {
            return craft;
        }

        @Override
        public ServerLevel level() {
            return craft.getLevel();
        }

        @Override
        public boolean isGone() {
            return craft.isRemoved();
        }

        @Override
        public int leastBlocks() {
            return LEAST_BLOCKS;
        }

        @Override
        public Vec3 toWorld(Vec3 local) {
            return craft.logicalPose().transformPosition(local);
        }

        @Override
        public Vec3 riderFeet(Vec3 localFeet, double eyeHeight) {
            return AeronauticsCompat.riderFeet(level(), localFeet, eyeHeight);
        }

        @Override
        public boolean isUpright() {
            return craft.logicalPose().transformNormal(new Vec3(0, 1, 0)).y > MIN_UPRIGHT;
        }

        @Override
        public Vec3 toLocal(Vec3 world) {
            return craft.logicalPose().transformPositionInverse(world);
        }

        @Override
        public float toWorldYaw(float localYaw) {
            Vec3 facing = craft.logicalPose().transformNormal(Vec3.directionFromRotation(0, localYaw));
            return (float) Math.toDegrees(Math.atan2(-facing.x, facing.z));
        }

        @Override
        public AABB bounds() {
            return craft.boundingBox().toMojang();
        }

        @Override
        public Iterator<BlockPos> blocks() {
            BoundingBox3ic box = craft.getPlot().getBoundingBox();
            return box == null ? Collections.emptyIterator()
                    : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()).iterator();
        }

        @Override
        public BlockState state(BlockPos local) {
            return craft.getLevel().getBlockState(local);
        }

        @Override
        public VoxelShape shape(BlockPos local) {
            return craft.getLevel().getBlockState(local).getCollisionShape(craft.getLevel(), local);
        }

        @Override
        public boolean isSeat(BlockPos local) {
            return BuiltInRegistries.BLOCK.getKey(craft.getLevel().getBlockState(local).getBlock()).getPath().contains("seat");
        }

        @Override
        public boolean isWheel(BlockPos local) {
            return BuiltInRegistries.BLOCK.getKey(craft.getLevel().getBlockState(local).getBlock()).getPath().equals("wheel_mount");
        }

        @Override
        public boolean carries(Entity entity) {
            return entity.level() == craft.getLevel() && bounds().inflate(1).contains(entity.position());
        }

        @Override
        public void place(CraftGripEntity grip, HullGrips.Grip at) {
            grip.moveTo(at.feet().x, at.feet().y, at.feet().z, at.yaw(), 0);
        }

        @Override
        public void slow(double share, double freeSpeed) {
            MassData mass = craft.getMassTracker();
            if (mass == null || mass.isInvalid()) return;
            var speed = craft.latestLinearVelocity;
            double now = Math.hypot(speed.x, speed.z), least = freeSpeed * 20 * (1 - share);
            if (now <= least) return;
            double lost = Math.min(now - least, now * share * DRAG / 20);
            Vector3d brake = new Vector3d(speed.x, 0, speed.z).mul(-mass.getMass() * lost / now);
            craft.logicalPose().orientation().transformInverse(brake);
            RigidBodyHandle.of(craft).applyLinearImpulse(brake);
        }

        @Override
        public boolean isHeardAlready() {
            return IntegrationConfig.ENABLE_CRAFT_NOISE.get() && CraftNoiseEmitter.totalThrust(craft) > 0;
        }

        @Override
        public boolean handOver(List<CraftGripEntity> grips, List<HullGrips.Grip> places) {
            if (!isAirborne(craft)) return false;
            CraftSwarm swarm = SwarmManager.swarmFor(craft, bounds().getCenter());
            if (swarm == null) return false;
            for (int i = 0; i < grips.size(); i++) swarm.adopt(grips.get(i), places.get(i).hold());
            return true;
        }
    }
}
