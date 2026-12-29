package com.example.soundattract.pathfinding;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.properties.Half;
import com.example.soundattract.testing.GameTestHolder;
import com.example.soundattract.testing.PrefixGameTestTemplate;

@GameTestHolder("soundattract_trapdoor_navigation")
@PrefixGameTestTemplate(false)
public final class TrapdoorNavigationHelperGameTests {

    @GameTest(template = "empty", timeoutTicks = 40)
    public void blockedMobCanJumpAcrossClosedTrapdoor(GameTestHelper helper) {
        for (int x = 0; x <= 8; x++) {
            for (int z = 0; z <= 4; z++) {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE.defaultBlockState());
            }
        }

        Mob mob = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 2.5F, 1.0F, 2.5F);
        mob.setOnGround(true);
        BlockPos jumpTarget = helper.absolutePos(new BlockPos(7, 1, 2));
        require(mob.getNavigation().moveTo(jumpTarget.getX() + 0.5D, jumpTarget.getY(), jumpTarget.getZ() + 0.5D, 1.0D),
                "test mob could not create a direct ground path");
        var path = mob.getNavigation().getPath();
        require(path != null && !path.isDone() && path.getNextNode() != null,
                "test mob has no next navigation node");
        require(path.getNodeCount() > 1, "test mob path does not advance beyond its start node");
        path.setNextNodeIndex(1);

        double dx = path.getNextNode().x + 0.5D - mob.getX();
        double dz = path.getNextNode().z + 0.5D - mob.getZ();
        double distance = Math.sqrt(dx * dx + dz * dz);
        require(distance > 0.001D, "test path has no horizontal direction");
        BlockPos frontFeet = BlockPos.containing(mob.getX() + dx / distance * 0.5D,
                mob.getY(), mob.getZ() + dz / distance * 0.5D);
        helper.getLevel().setBlockAndUpdate(frontFeet, Blocks.OAK_TRAPDOOR.defaultBlockState()
                .setValue(TrapDoorBlock.OPEN, false));

        mob.setYRot(-90.0F);
        mob.horizontalCollision = true;
        require(mob.onGround(), "jump fixture mob must be grounded");
        require(helper.getLevel().getBlockState(frontFeet).is(net.minecraft.tags.BlockTags.TRAPDOORS),
                "jump fixture must place a trapdoor in front of the mob");
        require(helper.getLevel().getBlockState(frontFeet.above()).getCollisionShape(helper.getLevel(), frontFeet.above()).isEmpty(),
                "jump fixture needs clear space above the trapdoor");
        BlockPos mobFeet = mob.blockPosition();
        require(helper.getLevel().getBlockState(mobFeet.above(2)).getCollisionShape(helper.getLevel(), mobFeet.above(2)).isEmpty(),
                "jump fixture needs clear space above the mob");
        double landingDx = path.getNextNode().x + 0.5D - mob.getX();
        double landingDz = path.getNextNode().z + 0.5D - mob.getZ();
        double landingLength = Math.sqrt(landingDx * landingDx + landingDz * landingDz);
        BlockPos landing = BlockPos.containing(mob.getX() + landingDx / landingLength * 2.0D, mob.getY(),
                mob.getZ() + landingDz / landingLength * 2.0D);
        require(!HazardClassifier.isDangerous(helper.getLevel(), mob, net.minecraft.world.phys.Vec3.atBottomCenterOf(landing)),
                "jump fixture landing must be safe: " + landing);
        require(TrapdoorNavigationHelper.tryJumpOverTrapdoor(mob),
                "closed trapdoor collision should trigger the existing safe jump fallback: frontFeet=" + frontFeet + ", mob=" + mob.position() + ", next=" + path.getNextNode().asBlockPos());
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public void closedTrapdoorJumpFallbackRequiresTrapdoorCollision(GameTestHelper helper) {
        for (int x = 0; x <= 8; x++) {
            for (int z = 0; z <= 4; z++) {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE.defaultBlockState());
            }
        }

        Mob mob = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 2.5F, 1.0F, 2.5F);
        mob.setOnGround(true);
        BlockPos jumpTarget = helper.absolutePos(new BlockPos(7, 1, 2));
        require(mob.getNavigation().moveTo(jumpTarget.getX() + 0.5D, jumpTarget.getY(), jumpTarget.getZ() + 0.5D, 1.0D),
                "test mob could not create a direct ground path");
        mob.horizontalCollision = true;
        require(!TrapdoorNavigationHelper.shouldJumpOverTrapdoor(helper.getLevel(), mob),
                "unrelated horizontal collision must not trigger the trapdoor jump fallback");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public void pursuitRoutesAroundAClosedTrapdoorCrowdedByMobs(GameTestHelper helper) {
        for (int x = 0; x <= 8; x++) {
            for (int z = 0; z <= 6; z++) {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE.defaultBlockState());
            }
        }

        BlockPos trapdoor = new BlockPos(4, 0, 3);
        helper.setBlock(trapdoor, Blocks.OAK_TRAPDOOR.defaultBlockState()
                .setValue(TrapDoorBlock.OPEN, false)
                .setValue(TrapDoorBlock.HALF, Half.TOP));
        BlockPos trapdoorFeet = helper.absolutePos(trapdoor.above());
        Mob pursuer = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 2.5F, 1.0F, 3.5F);
        pursuer.setOnGround(true);
        HazardClassifier.markPursuer(pursuer);

        BlockPos target = helper.absolutePos(new BlockPos(6, 1, 3));
        var clearPath = pursuer.getNavigation().createPath(target, 0);
        require(clearPath != null && clearPath.canReach(), "clear trapdoor route should remain reachable");

        Mob first = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 4.20F, 1.0F, 3.25F);
        Mob second = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 4.50F, 1.0F, 3.50F);
        Mob third = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 4.80F, 1.0F, 3.75F);
        first.setOnGround(true);
        second.setOnGround(true);
        third.setOnGround(true);
        BlockPos absoluteTrapdoor = helper.absolutePos(trapdoor);
        require(TrapdoorNavigationHelper.isCrowdedClosedTrapdoor(helper.getLevel(), absoluteTrapdoor),
                "mobs standing across a closed trapdoor should register as a crowd");

        pursuer.setTarget(first);
        require(HazardClassifier.isActivePursuer(pursuer), "test zombie must remain an active pursuer");
        var detourPath = pursuer.getNavigation().createPath(target, 0);
        require(detourPath != null && detourPath.canReach(), "a detour around the crowded trapdoor should remain reachable");
        require(!containsNode(detourPath, trapdoorFeet), "pursuit route should avoid the crowded trapdoor tile");
        helper.succeed();
    }

    private static boolean containsNode(net.minecraft.world.level.pathfinder.Path path, BlockPos target) {
        for (int index = 0; index < path.getNodeCount(); index++) {
            if (path.getNode(index).asBlockPos().equals(target)) return true;
        }
        return false;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
