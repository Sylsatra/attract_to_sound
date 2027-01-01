package com.example.soundattract.integration.aeronautics;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.config.separate.IntegrationConfig;
import com.simibubi.create.content.contraptions.ControlledContraptionEntity;
import com.simibubi.create.content.contraptions.IControlContraption;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.SubLevelHelper;
import dev.ryanhcode.sable.api.block.propeller.BlockEntitySubLevelPropellerActor;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

final class RotorBlades {
    static final ResourceKey<DamageType> ROTOR = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(SoundAttractMod.MOD_ID, "rotor"));
    private static final int INTERVAL_TICKS = 2;
    private static final double SECONDS = INTERVAL_TICKS / 20.0;
    static final double SLOWEST_THAT_HURTS = 6;
    private static final double DAMAGE_PER_SPEED = 0.6;
    private static final double PUSH_PER_SPEED = 0.03;
    private static final double MAX_PUSH = 0.9;
    private static final double SMALL_PROPELLER_RADIUS = 1.5;
    private static final double SMALLEST_SWIVEL_ROTOR = 1.6;
    private static final int MAX_BLOCKS = 4096;
    private static final int SPLINTERS = 12;
    private static final int DROP_ODDS = 3;

    private static final Set<ControlledContraptionEntity> TURNING = Collections.newSetFromMap(new WeakHashMap<>());

    private RotorBlades() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent event) -> {
            if (!event.getLevel().isClientSide && event.getEntity() instanceof ControlledContraptionEntity contraption) TURNING.add(contraption);
        });
    }

    static void tick(MinecraftServer server) {
        if (server.getTickCount() % INTERVAL_TICKS != 0 || IntegrationConfig.ROTOR_MAX_DAMAGE.get() <= 0) return;
        for (ServerLevel level : server.getAllLevels()) {
            ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
            if (container == null || container.getAllSubLevels().isEmpty()) continue;
            for (RotorDisc rotor : rotors(level, container)) cut(level, rotor);
        }
    }

    static List<RotorDisc> rotors(ServerLevel level, ServerSubLevelContainer container) {
        List<RotorDisc> rotors = new ArrayList<>();
        for (ControlledContraptionEntity contraption : List.copyOf(TURNING)) {
            if (contraption.isRemoved()) TURNING.remove(contraption);
            else if (contraption.level() == level && contraption.getContraption() != null) addContraption(contraption, rotors);
        }
        for (ServerSubLevel craft : container.getAllSubLevels()) {
            if (craft.isRemoved() || craft.getPlot().getBoundingBox() == null) continue;
            addPropellers(craft, rotors);
            addSwivelPart(craft, rotors);
        }
        return rotors;
    }

    private static void addContraption(ControlledContraptionEntity contraption, List<RotorDisc> rotors) {
        SubLevel craft = Sable.HELPER.getContaining(contraption.level(), contraption.position());
        var axis = contraption.getRotationAxis();
        if (craft == null || craft.isRemoved() || axis == null || contraption.getContraption().getBlocks().isEmpty()) return;
        Vec3 middle = Vec3.atCenterOf(BlockPos.ZERO);
        BlockPos far = BlockPos.ZERO;
        for (BlockPos pos : contraption.getContraption().getBlocks().keySet()) {
            if (fromAxis(pos, axis) > fromAxis(far, axis)) far = pos;
        }
        double reach = Math.sqrt(fromAxis(far, axis));
        if (reach == 0) return;
        Vec3 now = contraption.toGlobalVector(Vec3.atCenterOf(far), 1), before = contraption.toGlobalVector(Vec3.atCenterOf(far), 0);
        double angle = 2 * Math.asin(Math.min(1, now.distanceTo(before) / 2 / reach));
        if (angle * 20 * (reach + 0.5) < SLOWEST_THAT_HURTS) return;
        Vec3 hub = contraption.toGlobalVector(middle, 1);
        Vec3 up = contraption.toGlobalVector(middle.add(Vec3.atLowerCornerOf(
                net.minecraft.core.Direction.get(net.minecraft.core.Direction.AxisDirection.POSITIVE, axis).getNormal())), 1).subtract(hub);
        if (up.cross(now.subtract(hub)).dot(now.subtract(before)) < 0) angle = -angle;
        var pose = craft.logicalPose();
        List<Vec3> blocks = new ArrayList<>();
        for (BlockPos pos : contraption.getContraption().getBlocks().keySet()) {
            blocks.add(pose.transformPosition(contraption.toGlobalVector(Vec3.atCenterOf(pos), 1)));
        }
        rotors.add(RotorDisc.ofBlocks(pose.transformPosition(hub), pose.transformNormal(up).normalize(), angle * 20, blocks));
    }

    static boolean strike(ServerSubLevel craft, boolean breaks) {
        ServerLevel level = craft.getLevel();
        var parts = SubLevelHelper.getConnectedChain(craft);
        boolean struck = false;
        for (ControlledContraptionEntity contraption : List.copyOf(TURNING)) {
            if (contraption.isRemoved() || contraption.level() != level || contraption.getContraption() == null
                    || !parts.contains(Sable.HELPER.getContaining(level, contraption.position()))) continue;
            List<RotorDisc> rotor = new ArrayList<>();
            addContraption(contraption, rotor);
            if (rotor.isEmpty() || !CrashSite.touches(level, rotor.get(0))) continue;
            struck = true;
            if (breaks) shatter(level, contraption);
        }
        return struck;
    }

    private static void shatter(ServerLevel level, ControlledContraptionEntity contraption) {
        SubLevel craft = Sable.HELPER.getContaining(level, contraption.position());
        BlockPos anchor = contraption.getContraption().anchor;
        contraption.getContraption().getBlocks().forEach((pos, info) -> {
            Vec3 at = craft.logicalPose().transformPosition(contraption.toGlobalVector(Vec3.atCenterOf(pos), 1));
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, info.state()), at.x, at.y, at.z, SPLINTERS, 0.3, 0.3, 0.3, 0.15);
            ItemStack item = new ItemStack(info.state().getBlock());
            if (!item.isEmpty() && level.random.nextInt(DROP_ODDS) == 0) level.addFreshEntity(new ItemEntity(level, at.x, at.y, at.z, item));
        });
        Vec3 hub = craft.logicalPose().transformPosition(contraption.position());
        level.playSound(null, hub.x, hub.y, hub.z, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.BLOCKS, 2, 0.7F);
        TURNING.remove(contraption);
        BlockPos bearing = null;
        for (Direction side : Direction.values()) {
            if (level.getBlockEntity(anchor.relative(side)) instanceof IControlContraption control && control.isAttachedTo(contraption)) bearing = anchor.relative(side);
        }
        contraption.discard();
        if (bearing != null) level.destroyBlock(bearing, true);
    }

    private static double fromAxis(BlockPos pos, net.minecraft.core.Direction.Axis axis) {
        double along = pos.get(axis);
        return pos.distSqr(BlockPos.ZERO) - along * along;
    }

    private static void addPropellers(ServerSubLevel craft, List<RotorDisc> rotors) {
        for (var actor : craft.getPlot().getBlockEntityActors()) {
            if (!(actor instanceof BlockEntitySubLevelPropellerActor source) || !(actor instanceof KineticBlockEntity block)
                    || actor instanceof IControlContraption) continue;
            var propeller = source.getPropeller();
            double spin = block.getSpeed() * Math.PI / 30;
            if (propeller == null || !propeller.isActive() || Math.abs(spin) * SMALL_PROPELLER_RADIUS < SLOWEST_THAT_HURTS) continue;
            Vec3 axis = craft.logicalPose().transformNormal(Vec3.atLowerCornerOf(propeller.getBlockDirection().getNormal())).normalize();
            rotors.add(RotorDisc.full(craft.logicalPose().transformPosition(Vec3.atCenterOf(block.getBlockPos())), axis, spin, SMALL_PROPELLER_RADIUS));
        }
    }

    private static void addSwivelPart(ServerSubLevel craft, List<RotorDisc> rotors) {
        double turn = craft.latestAngularVelocity.length();
        if (turn < 1) return;
        var box = craft.getPlot().getBoundingBox();
        double size = Math.max(box.maxX() - box.minX(), Math.max(box.maxY() - box.minY(), box.maxZ() - box.minZ())) + 1;
        if (turn * size < SLOWEST_THAT_HURTS || size / 2 < SMALLEST_SWIVEL_ROTOR) return;
        ServerSubLevel main = craft;
        for (SubLevel each : SubLevelHelper.getConnectedChain(craft)) {
            if (each instanceof ServerSubLevel part && !part.isRemoved() && part.getMassTracker().getMass() > main.getMassTracker().getMass()) main = part;
        }
        if (main == craft) return;
        Vector3d spin = new Vector3d(craft.latestAngularVelocity).sub(main.latestAngularVelocity);
        double speed = spin.length();
        if (speed * size < SLOWEST_THAT_HURTS || (double) (box.maxX() - box.minX() + 1) * (box.maxY() - box.minY() + 1) * (box.maxZ() - box.minZ() + 1) > MAX_BLOCKS) return;
        var pose = craft.logicalPose();
        List<Vec3> blocks = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            if (!craft.getLevel().getBlockState(pos).isAir()) blocks.add(pose.transformPosition(Vec3.atCenterOf(pos)));
        }
        if (blocks.isEmpty()) return;
        var hub = pose.position();
        rotors.add(RotorDisc.ofBlocks(new Vec3(hub.x(), hub.y(), hub.z()), new Vec3(spin.x / speed, spin.y / speed, spin.z / speed), speed, blocks));
    }

    private static void cut(ServerLevel level, RotorDisc rotor) {
        if (rotor.tipSpeed() < SLOWEST_THAT_HURTS) return;
        DamageSource source = null;
        for (LivingEntity body : level.getEntitiesOfClass(LivingEntity.class, rotor.bounds(), RotorBlades::canBeCut)) {
            double speed = rotor.speedThrough(body.getBoundingBox(), SECONDS);
            if (speed < SLOWEST_THAT_HURTS) continue;
            if (source == null) source = level.damageSources().source(ROTOR);
            Vec3 heading = rotor.heading(body.getBoundingBox().getCenter());
            if (!body.hurt(source, (float) Math.min(IntegrationConfig.ROTOR_MAX_DAMAGE.get(), speed * DAMAGE_PER_SPEED))) continue;
            if (body.isPassenger()) continue;
            double push = Math.min(MAX_PUSH, speed * PUSH_PER_SPEED);
            body.push(heading.x * push, heading.y * push + push / 3, heading.z * push);
            body.hurtMarked = true;
        }
    }

    private static boolean canBeCut(LivingEntity body) {
        if (!body.isAlive() || body.isSpectator() || body.isPassenger() && !CraftGripEntity.isClinging(body)) return false;
        return !(body instanceof Player) || IntegrationConfig.ROTOR_HURTS_PLAYERS.get();
    }
}
