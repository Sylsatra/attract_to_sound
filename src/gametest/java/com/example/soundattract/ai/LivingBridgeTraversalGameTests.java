package com.example.soundattract.ai;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import com.example.soundattract.testing.GameTestHolder;
import com.example.soundattract.testing.PrefixGameTestTemplate;

@GameTestHolder("soundattract_contention")
@PrefixGameTestTemplate(false)
public final class LivingBridgeTraversalGameTests {
    @GameTest(template = "empty")
    public void safeExistingThreatRouteSkipsBridgeTargetScan(GameTestHelper helper) throws Exception {
        ServerLevel level = helper.getLevel();
        for (int x = 1; x <= 8; x++) {
            for (int z = 1; z <= 5; z++) helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        }
        Mob worker = helper.spawn(EntityType.ZOMBIE, 2.5F, 1.0F, 2.5F);
        worker.setNoAi(true);
        worker.setPersistenceRequired();
        BlockPos threat = helper.absolutePos(new BlockPos(6, 1, 2));

        Method findTargets = LivingWallCoordinator.class.getDeclaredMethod("findClusterTargets",
                ServerLevel.class, List.class, BlockPos.class);
        findTargets.setAccessible(true);
        List<?> firstScan = (List<?>) findTargets.invoke(null, level, List.of(worker), threat);
        helper.assertTrue(firstScan.isEmpty(), "a safe walkable route to the threat should suppress bridge scanning");

        Method stateMethod = LivingWallCoordinator.class.getDeclaredMethod("state", ServerLevel.class);
        stateMethod.setAccessible(true);
        Object state = stateMethod.invoke(null, level);
        Field routeCacheField = state.getClass().getDeclaredField("safeThreatRoutes");
        routeCacheField.setAccessible(true);
        Map<?, ?> routeCache = (Map<?, ?>) routeCacheField.get(state);
        helper.assertTrue(!routeCache.isEmpty(), "the safe threat route result should be cached");

        List<?> cachedScan = (List<?>) findTargets.invoke(null, level, List.of(worker), threat);
        helper.assertTrue(cachedScan.isEmpty(), "the cached safe route should keep bridge scanning suppressed");
        helper.succeed();
    }
}
