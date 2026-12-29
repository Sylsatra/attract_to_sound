package com.example.soundattract.platform.event;

import com.example.soundattract.platform.common.MinecraftForge;
import com.example.soundattract.platform.event.entity.living.LivingDestroyBlockEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;

public final class ForgeEventFactory {
    private ForgeEventFactory() {
    }

    /** Whether a mob may destroy this block. */
    public static boolean onEntityDestroyBlock(LivingEntity entity, BlockPos pos, BlockState state) {
        return !MinecraftForge.EVENT_BUS.post(new LivingDestroyBlockEvent(entity, pos));
    }
}
