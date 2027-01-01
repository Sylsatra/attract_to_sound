package com.example.soundattract.ai;

import com.example.soundattract.config.SoundAttractConfig;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;

import java.util.UUID;

@GameTestHolder("soundattract_breaking")
public final class BreakInGameTests {
    private static final int TIMEOUT = 700;
    private static final BlockPos DOORWAY = new BlockPos(8, 1, 7);

    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "break_door")
    public void mobBreaksADoorToReachAPlayerRightBehindIt(GameTestHelper helper) {
        Room room = new Room(helper, true, false, 9);
        room.door(false);
        helper.succeedWhen(() -> {
            helper.assertTrue(!helper.getBlockState(DOORWAY).is(Blocks.OAK_DOOR), "the door still stands, " + room.describe());
            room.assertReached();
            room.assertWallStands();
            room.close();
        });
    }

    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "break_gravel")
    public void mobBreaksGravelBehindAnOpenDoor(GameTestHelper helper) {
        Room room = new Room(helper, true, false, 11);
        room.door(true);
        BlockPos gravel = DOORWAY.east();
        for (BlockPos pos : new BlockPos[]{gravel.north(), gravel.south()}) room.pillar(pos, Blocks.BEDROCK.defaultBlockState());
        helper.setBlock(gravel, Blocks.GRAVEL);
        helper.succeedWhen(() -> {
            helper.assertTrue(!helper.getBlockState(gravel).is(Blocks.GRAVEL), "the gravel is still there, " + room.describe());
            helper.assertBlockPresent(Blocks.OAK_DOOR, DOORWAY);
            room.assertReached();
            room.assertWallStands();
            room.close();
        });
    }

    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "break_tool_rule")
    public void mobWithoutAPickaxeLeavesStoneAndBreaksTheSofterWall(GameTestHelper helper) {
        Room room = new Room(helper, true, true, 11);
        room.pillar(DOORWAY, Blocks.STONE.defaultBlockState());
        helper.succeedWhen(() -> {
            helper.assertBlockPresent(Blocks.STONE, DOORWAY);
            helper.assertBlockPresent(Blocks.STONE, DOORWAY.above());
            room.assertReached();
            room.close();
        });
    }

    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "break_disabled")
    public void mobBreaksNothingWhenBlockBreakingIsOff(GameTestHelper helper) {
        Room room = new Room(helper, false, false, 11);
        room.pillar(DOORWAY, Blocks.DIRT.defaultBlockState());
        helper.runAfterDelay(400, () -> {
            helper.assertBlockPresent(Blocks.DIRT, DOORWAY);
            helper.assertBlockPresent(Blocks.DIRT, DOORWAY.above());
            room.assertWallStands();
            room.close();
            helper.succeed();
        });
    }

    private static final class Room {
        private final GameTestHelper helper;
        private final Mob zombie;
        private final FakePlayer player;
        private final boolean wasBreaking = SoundAttractConfig.COMMON.enableBlockBreaking.get();
        private final boolean wasProperTool = SoundAttractConfig.COMMON.blockBreakingProperToolOnly.get();
        private final boolean wasStealth = SoundAttractConfig.COMMON.enableStealthMechanics.get();
        private boolean open = true;

        Room(GameTestHelper helper, boolean breaking, boolean properTool, int playerX) {
            this.helper = helper;
            forceChunks(true);
            SoundAttractConfig.COMMON.enableBlockBreaking.set(breaking);
            SoundAttractConfig.COMMON.blockBreakingProperToolOnly.set(properTool);
            SoundAttractConfig.COMMON.enableStealthMechanics.set(false);
            for (int x = 3; x <= 13; x++) for (int z = 5; z <= 9; z++) for (int y = 0; y <= 3; y++) {
                boolean isShell = y == 0 || y == 3 || x == 3 || x == 13 || z == 5 || z == 9;
                Block block = isShell ? Blocks.BEDROCK : x == DOORWAY.getX() && z != DOORWAY.getZ() ? Blocks.OAK_LOG : Blocks.AIR;
                helper.setBlock(new BlockPos(x, y, z), block);
            }
            zombie = helper.spawn(EntityType.ZOMBIE, 5, 1, 7);
            zombie.setPersistenceRequired();
            zombie.goalSelector.removeAllGoals(goal -> goal.getClass().getName().startsWith("insane96mcp."));
            var level = helper.getLevel();
            player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "break-in"));
            player.setGameMode(GameType.SURVIVAL);
            player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(playerX, 1, 7))));
            level.addNewPlayer(player);
            helper.onEachTick(() -> {
                if (open && zombie.getTarget() != player) zombie.setTarget(player);
            });
        }

        void door(boolean isOpen) {
            BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.EAST).setValue(DoorBlock.OPEN, isOpen);
            helper.getLevel().setBlock(helper.absolutePos(DOORWAY), door, Block.UPDATE_CLIENTS);
            helper.getLevel().setBlock(helper.absolutePos(DOORWAY.above()), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_CLIENTS);
        }

        void pillar(BlockPos pos, BlockState state) {
            helper.setBlock(pos, state);
            helper.setBlock(pos.above(), state);
        }

        void assertWallStands() {
            for (BlockPos pos : new BlockPos[]{DOORWAY.north(), DOORWAY.south()}) {
                helper.assertBlockPresent(Blocks.OAK_LOG, pos);
                helper.assertBlockPresent(Blocks.OAK_LOG, pos.above());
            }
        }

        void assertReached() {
            helper.assertTrue(zombie.distanceTo(player) < 1.6 && zombie.hasLineOfSight(player),
                    "the zombie must reach the player, " + describe());
        }

        String describe() {
            Vec3 at = zombie.position().subtract(Vec3.atLowerCornerOf(helper.absolutePos(BlockPos.ZERO)));
            var path = zombie.getNavigation().createPath(player, 0);
            StringBuilder wall = new StringBuilder();
            for (int z = 6; z <= 8; z++) for (int y = 1; y <= 2; y++) wall.append(helper.getBlockState(new BlockPos(DOORWAY.getX(), y, z)).getBlock()).append(' ');
            return "wall " + wall + ", path " + (path == null ? "none" : path.canReach() + " " + path.getNodeCount()) + ", zombie at " + at + ", in reach " + zombie.isWithinMeleeAttackRange(player) + ", sees the player " + zombie.hasLineOfSight(player) + ", baby " + zombie.isBaby() + ", target " + zombie.getTarget() + ", doing "
                    + zombie.goalSelector.getAvailableGoals().stream().filter(goal -> goal.isRunning()).map(goal -> goal.getGoal().getClass().getSimpleName()).toList();
        }

        private void forceChunks(boolean force) {
            BlockPos from = helper.absolutePos(new BlockPos(3, 1, 5)), to = helper.absolutePos(new BlockPos(13, 1, 9));
            for (int x = from.getX() >> 4; x <= to.getX() >> 4; x++) {
                for (int z = from.getZ() >> 4; z <= to.getZ() >> 4; z++) helper.getLevel().setChunkForced(x, z, force);
            }
        }

        void close() {
            open = false;
            forceChunks(false);
            SoundAttractConfig.COMMON.enableBlockBreaking.set(wasBreaking);
            SoundAttractConfig.COMMON.blockBreakingProperToolOnly.set(wasProperTool);
            SoundAttractConfig.COMMON.enableStealthMechanics.set(wasStealth);
            zombie.discard();
            player.discard();
        }
    }
}
