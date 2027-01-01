package com.example.soundattract.integration.aeronautics;

import com.example.soundattract.config.separate.IntegrationConfig;
import dev.ryanhcode.sable.api.SubLevelHelper;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Avoids vanilla explosions: Sable: Destructive 2.2.0 handles them with wrong plot coordinates
 * and crashes chunk generation.
 */
final class CrashBlast {
    private static final List<String> CRASH_MODS = List.of("sabledestructive", "true_impact");
    private static final double POWER_PER_SIZE = 0.9;
    private static final double MIN_POWER = 3;
    private static final double MAX_POWER = 7;
    private static final double LOSS_PER_BLOCK = 0.75;
    private static final int MAX_BROKEN = 400;
    private static final int DROP_ODDS = 3;
    private static final double VIEW_DISTANCE = 128;

    private CrashBlast() {}

    static boolean hasCrashMod() {
        return CRASH_MODS.stream().anyMatch(ModList.get()::isLoaded);
    }

    static boolean isAvailable(ServerLevel level) {
        return IntegrationConfig.SWARM_CRASH_EXPLOSION.get() && hasCrashMod()
                && level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
    }

    static float power(double mass) {
        return (float) Mth.clamp(Math.cbrt(mass) * POWER_PER_SIZE, MIN_POWER, MAX_POWER);
    }

    static int explode(ServerSubLevel craft, Vec3 center) {
        if (craft.isRemoved() || !isAvailable(craft.getLevel())) return 0;
        float power = power(craft.getMassTracker().getMass());
        int broken = breakHull(craft, center, power);
        Map<ServerPlayer, Vec3> pushes = hurt(craft.getLevel(), center, power);
        for (ServerPlayer player : craft.getLevel().players()) {
            if (player.position().distanceToSqr(center) > VIEW_DISTANCE * VIEW_DISTANCE) continue;
            player.connection.send(new ClientboundExplodePacket(center.x, center.y, center.z, power, List.of(), pushes.get(player),
                    Explosion.BlockInteraction.KEEP, ParticleTypes.EXPLOSION, ParticleTypes.EXPLOSION_EMITTER, SoundEvents.GENERIC_EXPLODE));
        }
        return broken;
    }

    private static int breakHull(ServerSubLevel craft, Vec3 center, float power) {
        ServerLevel level = craft.getLevel();
        RandomSource random = level.random;
        List<BlockPos> hit = new ArrayList<>();
        for (SubLevel part : SubLevelHelper.getConnectedChain(craft)) {
            if (part.isRemoved()) continue;
            var box = part.getPlot().getBoundingBox();
            if (box.maxX() < box.minX()) continue;
            Vec3 local = part.logicalPose().transformPositionInverse(center);
            int reach = Mth.ceil(power * 1.3 / LOSS_PER_BLOCK);
            BlockPos middle = BlockPos.containing(local);
            for (BlockPos pos : BlockPos.betweenClosed(
                    Math.max(box.minX(), middle.getX() - reach), Math.max(box.minY(), middle.getY() - reach), Math.max(box.minZ(), middle.getZ() - reach),
                    Math.min(box.maxX(), middle.getX() + reach), Math.min(box.maxY(), middle.getY() + reach), Math.min(box.maxZ(), middle.getZ() + reach))) {
                if (!level.hasChunkAt(pos)) continue;
                BlockState state = level.getBlockState(pos);
                if (state.isAir() || state.getDestroySpeed(level, pos) < 0 || level.getBlockEntity(pos) instanceof Container) continue;
                double left = power * (0.7 + random.nextFloat() * 0.6) - Vec3.atCenterOf(pos).distanceTo(local) * LOSS_PER_BLOCK;
                if (left > (state.getBlock().getExplosionResistance() + 0.3) * 0.3) hit.add(pos.immutable());
            }
        }
        int broken = 0;
        for (BlockPos pos : hit) {
            if (broken >= MAX_BROKEN) break;
            if (level.hasChunkAt(pos) && !level.getBlockState(pos).isAir() && level.destroyBlock(pos, random.nextInt(DROP_ODDS) == 0)) broken++;
        }
        return broken;
    }

    private static Map<ServerPlayer, Vec3> hurt(ServerLevel level, Vec3 center, float power) {
        double reach = power * 2;
        Map<ServerPlayer, Vec3> pushes = new HashMap<>();
        for (Entity entity : level.getEntities((Entity) null, AABB.ofSize(center, reach * 2, reach * 2, reach * 2),
                entity -> entity instanceof LivingEntity && entity.isAlive() && !entity.isSpectator())) {
            Vec3 way = entity.getEyePosition().subtract(center);
            double impact = (1 - Math.sqrt(entity.distanceToSqr(center)) / reach) * Explosion.getSeenPercent(center, entity);
            if (impact <= 0) continue;
            entity.hurt(level.damageSources().explosion(null, null), (float) ((impact * impact + impact) / 2 * 7 * reach + 1));
            Vec3 push = way.normalize().scale(impact * (1 - ((LivingEntity) entity).getAttributeValue(Attributes.EXPLOSION_KNOCKBACK_RESISTANCE)));
            if (entity instanceof ServerPlayer player) {
                if (!player.isCreative() || !player.getAbilities().flying) pushes.put(player, push);
            } else {
                entity.setDeltaMovement(entity.getDeltaMovement().add(push));
                entity.hurtMarked = true;
            }
        }
        return pushes;
    }
}
