package com.example.soundattract.integration.aeronautics;

import com.example.soundattract.ai.BlockBreakerPosGoal;
import com.example.soundattract.ai.pile.MobRoles;
import com.example.soundattract.network.PilePoseMessage.Role;
import com.example.soundattract.config.separate.IntegrationConfig;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;

import java.util.HashMap;
import java.util.Map;

/** Positions are in plot space. */
final class CraftBreaker {
    enum Result { WORKING, BROKEN, STOPPED }

    /** Server thread only. */
    private static final Map<Mob, ServerSubLevel> AT_WORK = new HashMap<>();

    private final Mob mob;
    private final ServerSubLevel craft;
    private final BlockPos pos;
    private final BlockState state;
    private final int needed;
    private int ticks;
    private int shown = -1;

    private CraftBreaker(Mob mob, ServerSubLevel craft, BlockPos pos, BlockState state, int needed) {
        this.mob = mob;
        this.craft = craft;
        this.pos = pos;
        this.state = state;
        this.needed = needed;
    }

    static boolean isAllowed(Level level) {
        return IntegrationConfig.SWARM_BREAK_CRAFT.get() && level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
    }

    static boolean hasRoom(ServerSubLevel craft) {
        AT_WORK.keySet().removeIf(mob -> !mob.isAlive() || mob.isRemoved());
        return AT_WORK.values().stream().filter(other -> other == craft).count() < IntegrationConfig.SWARM_MAX_BREAKERS.get();
    }

    static CraftBreaker start(Mob mob, ServerSubLevel craft, BlockPos pos) {
        if (!isAllowed(mob.level()) || !hasRoom(craft) || !canBreak(mob, pos)) return null;
        BlockState state = mob.level().getBlockState(pos);
        AT_WORK.put(mob, craft);
        if (!mob.isPassenger()) MobRoles.set(mob, Role.HAMMERER);
        return new CraftBreaker(mob, craft, pos.immutable(), state, BlockBreakerPosGoal.ticksToBreak(mob, state, pos));
    }

    static boolean canBreak(Mob mob, BlockPos pos) {
        BlockState state = mob.level().getBlockState(pos);
        return state.getBlock().asItem() != Items.AIR && BlockBreakerPosGoal.mayBreakOnCraft(mob, pos, state) && !(mob.level().getBlockEntity(pos) instanceof Container);
    }

    BlockPos pos() {
        return pos;
    }

    Result tick() {
        Level level = mob.level();
        if (!isAllowed(level) || craft.isRemoved() || !mob.isAlive() || !level.getBlockState(pos).is(state.getBlock())) {
            stop();
            return Result.STOPPED;
        }
        ticks++;
        if (ticks % 6 == 0) mob.swing(InteractionHand.MAIN_HAND);
        if (ticks % 4 == 0) {
            SoundType sound = state.getSoundType(level, pos, mob);
            level.playSound(null, mob.blockPosition(), sound.getHitSound(), SoundSource.BLOCKS, (sound.getVolume() + 1) / 8, sound.getPitch() * 0.5F);
        }
        int progress = Math.min(9, ticks * 10 / Math.max(1, needed));
        if (progress != shown) {
            shown = progress;
            level.destroyBlockProgress(mob.getId(), pos, progress);
        }
        if (ticks < needed) return Result.WORKING;
        boolean broken = EventHooks.onEntityDestroyBlock(mob, pos, level.getBlockState(pos)) && level.destroyBlock(pos, true, mob);
        stop();
        return broken ? Result.BROKEN : Result.STOPPED;
    }

    void stop() {
        AT_WORK.remove(mob);
        MobRoles.end(mob, mob.getUUID(), Role.HAMMERER);
        mob.level().destroyBlockProgress(mob.getId(), pos, -1);
    }

    double distance() {
        return Math.sqrt(craft.logicalPose().transformPosition(Vec3.atCenterOf(pos)).distanceToSqr(mob.getEyePosition()));
    }

    static void clear() {
        AT_WORK.clear();
    }
}
