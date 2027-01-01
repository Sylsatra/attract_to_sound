package com.example.soundattract.integration.aeronautics;

import com.example.soundattract.config.separate.IntegrationConfig;
import com.example.soundattract.tracking.SoundTracker;
import dev.ryanhcode.sable.api.block.propeller.BlockEntitySubLevelPropellerActor;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

final class BreakCraftGoal extends Goal {
    static final double REACH = 3;
    private static final double SOUND_RANGE = 16;
    private static final double NEAR_CRAFT = 8;
    private static final double IN_MELEE = 3;
    private static final int LOOK_INTERVAL = 20;
    private static final int REST_TICKS = 200;

    private final Mob mob;
    private ServerSubLevel craft;
    private CraftBreaker work;
    private int nextLook;
    private int broken;

    BreakCraftGoal(Mob mob) {
        this.mob = mob;
        this.nextLook = mob.tickCount + mob.getRandom().nextInt(LOOK_INTERVAL);
    }

    @Override
    public boolean canUse() {
        if (mob.tickCount < nextLook) return false;
        nextLook = mob.tickCount + LOOK_INTERVAL;
        if (!CraftBreaker.isAllowed(mob.level()) || !SwarmManager.isFree(mob)) return false;
        craft = craftInReach();
        return craft != null && begin();
    }

    private boolean begin() {
        LivingEntity target = mob.getTarget();
        boolean aboard = target != null && craft.boundingBox().toMojang().inflate(1).contains(target.position());
        if (target != null && !aboard && (mob.distanceTo(target) < IN_MELEE
                || !craft.boundingBox().toMojang().inflate(NEAR_CRAFT).contains(target.position()))) return false;
        if (target == null && SoundTracker.getNearbySounds(mob.level(), mob.blockPosition(), SOUND_RANGE).isEmpty()) return false;
        if (aboard) broken = 0;
        BlockPos pos = choose(aboard);
        work = pos == null ? null : CraftBreaker.start(mob, craft, pos);
        return work != null;
    }

    private ServerSubLevel craftInReach() {
        ServerSubLevelContainer container = SubLevelContainer.getContainer((ServerLevel) mob.level());
        if (container == null) return null;
        var box = mob.getBoundingBox().inflate(REACH);
        for (SubLevel near : container.queryIntersecting(new BoundingBox3d(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ))) {
            if (near instanceof ServerSubLevel found && !found.isRemoved() && CraftBreaker.hasRoom(found)) return found;
        }
        return null;
    }

    private BlockPos choose(boolean keyPartsFirst) {
        Vec3 eyes = craft.logicalPose().transformPositionInverse(mob.getEyePosition());
        List<BlockPos> all = new ArrayList<>();
        List<BlockPos> key = new ArrayList<>();
        int reach = (int) Math.ceil(REACH);
        for (BlockPos pos : BlockPos.withinManhattan(BlockPos.containing(eyes), reach, reach, reach)) {
            if (pos.getCenter().distanceToSqr(eyes) > REACH * REACH || !CraftBreaker.canBreak(mob, pos)) continue;
            all.add(pos.immutable());
            if (keyPartsFirst && isKeyPart(pos)) key.add(pos.immutable());
        }
        List<BlockPos> from = key.isEmpty() ? all : key;
        return from.isEmpty() ? null : from.get(mob.getRandom().nextInt(from.size()));
    }

    private boolean isKeyPart(BlockPos pos) {
        if (mob.level().getBlockEntity(pos) instanceof BlockEntitySubLevelPropellerActor) return true;
        BlockState state = mob.level().getBlockState(pos);
        String name = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        return name.contains("engine") || name.contains("bearing") || name.contains("propeller") || name.contains("motor");
    }

    @Override
    public boolean canContinueToUse() {
        return work != null;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        if (work == null) return;
        if (!SwarmManager.isFree(mob) || work.distance() > REACH + 1) {
            work.stop();
            work = null;
            return;
        }
        Vec3 at = craft.logicalPose().transformPosition(Vec3.atCenterOf(work.pos()));
        mob.getLookControl().setLookAt(at.x, at.y, at.z);
        CraftBreaker.Result result = work.tick();
        if (result == CraftBreaker.Result.WORKING) return;
        work = null;
        if (result == CraftBreaker.Result.BROKEN && ++broken >= IntegrationConfig.SWARM_RANDOM_BREAK_LIMIT.get()) {
            broken = 0;
            nextLook = mob.tickCount + REST_TICKS;
        }
    }

    @Override
    public void stop() {
        if (work != null) work.stop();
        work = null;
        craft = null;
    }
}
