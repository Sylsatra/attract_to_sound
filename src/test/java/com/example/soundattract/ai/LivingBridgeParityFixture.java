package com.example.soundattract.ai;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

final class LivingBridgeParityFixture {
    private LivingBridgeParityFixture() {}

    static boolean selected() {
        return "parity".equals(System.getProperty("livingBridgeFixture"));
    }

    static void prepareTerrain(ServerLevel level, BlockPos origin) {
        for (int x = 0; x <= 23; x++) {
            for (int z = 0; z <= 17; z++) {
                boolean boundary = x == 0 || x == 23 || z == 0 || z == 17;
                for (int y = 0; y <= 24; y++) {
                    var block = boundary || y == 0 || y == 24 ? Blocks.STONE : Blocks.AIR;
                    level.setBlockAndUpdate(origin.offset(x, y, z), block.defaultBlockState());
                }
            }
        }
        for (int z = 1; z <= 14; z++) {
            for (int y = 1; y <= 3; y++) {
                level.setBlockAndUpdate(origin.offset(9, y, z), Blocks.STONE.defaultBlockState());
            }
            level.setBlockAndUpdate(origin.offset(11, 4, z), Blocks.STONE.defaultBlockState());
        }
        // Extend the landing toward the bridge without crowding its tilt path with adjacent blocks.
        level.setBlockAndUpdate(origin.offset(10, 4, 11), Blocks.STONE.defaultBlockState());
        // The trench borders the rear of the recruiting area and is contained below the floor.
        for (int z = 2; z <= 13; z++) {
            level.setBlockAndUpdate(origin.offset(1, -1, z), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(origin.offset(1, 0, z), Blocks.LAVA.defaultBlockState());
        }
    }

    static void seedWorker(Mob worker, int index) {
        worker.setUUID(new UUID(0x6c6976696e676272L, index + 1L));
        worker.getRandom().setSeed(713L + index);
    }

    static BlockPos threat(BlockPos origin) {
        return origin.offset(10, 5, 11);
    }

    static void assertWorkersStayDry(GameTestHelper helper, List<Mob> workers) {
        AABB lavaTrench = new AABB(1, -60, 2, 2, -59.05D, 14);
        for (Mob worker : workers) {
            helper.assertTrue(worker.isAlive() && !worker.isInLava() && !worker.getBoundingBox().intersects(lavaTrench),
                    "bridge worker entered lava or died: " + worker.getUUID() + " at " + worker.position());
        }
    }
}
