package com.example.soundattract.ai;

import com.example.soundattract.config.SoundAttractConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

public final class ClearWayToPlayerGoal extends Goal {
    public static final int PRIORITY = 1;
    private static final int CHECK_INTERVAL_TICKS = 20;
    private static final int STUCK_TICKS = 40;
    private static final double STUCK_RADIUS = 1.5;
    private static final double MAX_DISTANCE = 16;
    private static final double MAX_HEIGHT_DIFFERENCE = 4;
    private static final double MAX_STEP = 1;
    private static final int BLOCKS_AHEAD = 2;
    private static final int WALK_THROUGH_TICKS = 200;
    private static final int WALK_INTERVAL_TICKS = 10;

    private final Mob mob;
    private Vec3 stuckAt;
    private long stuckSince;
    private long nextCheck;
    private long walkUntil;
    private Player player;
    private BlockPos block;
    private BlockBreakerPosGoal breaker;

    public ClearWayToPlayerGoal(Mob mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (!SoundAttractConfig.COMMON.enableBlockBreaking.get() || !(mob.getTarget() instanceof Player target) || !target.isAlive()) {
            stuckAt = null;
            return false;
        }
        long now = mob.level().getGameTime();
        walkThroughHole(target, now);
        if (stuckAt == null || mob.position().distanceTo(stuckAt) > STUCK_RADIUS) {
            stuckAt = mob.position();
            stuckSince = now;
        }
        if (now - stuckSince < STUCK_TICKS || now < nextCheck) return false;
        nextCheck = now + CHECK_INTERVAL_TICKS;
        if (!canDigTo(target) || canAttackFromHere(target)) return false;
        block = findBlock(target);
        if (block == null || canWalkTo(target)) return false;
        player = target;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        if (breaker == null || breaker.isFinished() || !breaker.canContinueToUse() || !canDigTo(player)) return false;
        long now = mob.level().getGameTime();
        if (now < nextCheck) return true;
        nextCheck = now + CHECK_INTERVAL_TICKS;
        return !canAttackFromHere(player) && !canWalkTo(player);
    }

    @Override
    public void start() {
        mob.getNavigation().stop();
        var config = SoundAttractConfig.COMMON;
        boolean properTool = config.blockBreakingProperToolOnly.get();
        BlockBreakerPosGoal next = new BlockBreakerPosGoal(mob, block, config.blockBreakingTimeMultiplier.get(),
                config.blockBreakingToolOnly.get(), properTool, properTool, block);
        if (!next.canUse()) return;
        breaker = next;
        breaker.start();
    }

    @Override
    public void tick() {
        if (breaker != null) breaker.tick();
    }

    @Override
    public void stop() {
        if (breaker != null) breaker.stop();
        breaker = null;
        block = null;
        player = null;
        nextCheck = 0;
        walkUntil = mob.level().getGameTime() + WALK_THROUGH_TICKS;
    }

    /** Vanilla attack goals do not repath without line of sight. */
    private void walkThroughHole(Player target, long now) {
        if (now >= walkUntil || (now + mob.getId()) % WALK_INTERVAL_TICKS > 1 || !mob.getNavigation().isDone()
                || !canDigTo(target) || canAttackFromHere(target)) return;
        Path path = mob.getNavigation().createPath(target, 0);
        if (path != null && path.canReach()) mob.getNavigation().moveTo(path, 1);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    private boolean canDigTo(Player target) {
        return target != null && target.isAlive() && !target.isCreative() && !target.isSpectator() && target.level() == mob.level()
                && mob.distanceTo(target) <= MAX_DISTANCE && Math.abs(target.getY() - mob.getY()) <= MAX_HEIGHT_DIFFERENCE
                && !mob.isPassenger() && !mob.isVehicle() && !LivingWallCoordinator.isControlled(mob)
                && mob.level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
    }

    private boolean canAttackFromHere(LivingEntity target) {
        return (mob instanceof RangedAttackMob || mob.isWithinMeleeAttackRange(target)) && mob.hasLineOfSight(target);
    }

    private boolean canWalkTo(LivingEntity target) {
        Path path = mob.getNavigation().createPath(target, 0);
        return path != null && path.canReach();
    }

    private BlockPos findBlock(LivingEntity target) {
        Vec3 way = target.position().subtract(mob.position());
        Direction ahead = Direction.getNearest(way.x, 0, way.z);
        BlockPos found = findBlock(ahead);
        if (found != null) return found;
        double across = ahead.getAxis() == Direction.Axis.X ? way.z : way.x;
        if (Math.abs(across) > 1) {
            found = findBlock(ahead.getAxis() == Direction.Axis.X ? Direction.getNearest(0, 0, way.z) : Direction.getNearest(way.x, 0, 0));
            if (found != null) return found;
        }
        BlockHitResult hit = mob.level().clip(new ClipContext(mob.getEyePosition(), target.getEyePosition(),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob));
        return hit.getType() == HitResult.Type.BLOCK && mayBreak(hit.getBlockPos()) ? hit.getBlockPos() : null;
    }

    private BlockPos findBlock(Direction ahead) {
        BlockPos feet = BlockPos.containing(mob.getX(), mob.getY() + 0.1, mob.getZ());
        for (int step = 1; step <= BLOCKS_AHEAD; step++) {
            BlockPos lane = feet.relative(ahead, step);
            List<BlockPos> inTheWay = blocksInTheWay(lane, ahead);
            if (inTheWay.isEmpty()) continue;
            if (inTheWay.stream().allMatch(this::mayBreak)) return inTheWay.get(0);
            for (Direction side : new Direction[]{ahead.getClockWise(), ahead.getCounterClockWise()}) {
                List<BlockPos> beside = blocksInTheWay(lane.relative(side), ahead);
                if (!beside.isEmpty() && beside.stream().allMatch(this::mayBreak)) return beside.get(0);
            }
            return null;
        }
        return null;
    }

    private List<BlockPos> blocksInTheWay(BlockPos lane, Direction ahead) {
        List<BlockPos> found = new ArrayList<>();
        int height = Mth.ceil(mob.getBbHeight());
        for (int y = 0; y < height; y++) {
            if (blocksBody(lane.above(y), ahead)) found.add(lane.above(y));
        }
        boolean isStep = found.size() == 1 && found.get(0).equals(lane) && !blocksBody(lane.above(height), ahead)
                && shapeOf(lane).max(Direction.Axis.Y) <= MAX_STEP;
        return isStep ? List.of() : found;
    }

    private boolean blocksBody(BlockPos pos, Direction ahead) {
        VoxelShape shape = shapeOf(pos);
        if (shape.isEmpty()) return false;
        double half = Math.min(mob.getBbWidth(), 0.9) / 2;
        boolean alongX = ahead.getAxis() == Direction.Axis.X;
        AABB body = new AABB(alongX ? 0 : 0.5 - half, 0, alongX ? 0.5 - half : 0, alongX ? 1 : 0.5 + half, 1, alongX ? 0.5 + half : 1);
        return shape.toAabbs().stream().anyMatch(body::intersects);
    }

    private VoxelShape shapeOf(BlockPos pos) {
        return mob.level().getBlockState(pos).getCollisionShape(mob.level(), pos);
    }

    private boolean mayBreak(BlockPos pos) {
        BlockState state = mob.level().getBlockState(pos);
        return BlockBreakerPosGoal.mayBreak(mob, pos, state) && mob.distanceToSqr(Vec3.atCenterOf(pos)) <= 4.5 * 4.5;
    }
}
