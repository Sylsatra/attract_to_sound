package com.example.soundattract.integration.spore;

import com.Harbinger.Spore.Sentities.Organoids.Vigil;
import com.Harbinger.Spore.Sentities.Organoids.Verwa;
import com.Harbinger.Spore.core.Sentities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.List;

public class BiomassSoundHandler {

    @SubscribeEvent
    public static void onServerTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }
        BiomassSoundSystem.processTick(serverLevel);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        BiomassSoundSystem.clear();
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel serverLevel) {
            BiomassSoundSystem.clearLevel(serverLevel);
        }
    }

    public static void triggerHiveAlert(ServerLevel level, BlockPos pos) {
        AABB area = new AABB(pos).inflate(64);
        List<Vigil> vigils = level.getEntitiesOfClass(Vigil.class, area);
        
        for (Vigil vigil : vigils) {
            vigil.setTrigger(3);
            vigil.setWaveSize(10); 
        }

        if (!vigils.isEmpty() || level.random.nextFloat() < 0.3f) {
            Verwa verwa = new Verwa(Sentities.VERVA.get(), level);
            verwa.moveTo(pos.getX(), pos.getY(), pos.getZ());
            verwa.finalizeSpawn((ServerLevelAccessor) level, level.getCurrentDifficultyAt(pos), MobSpawnType.EVENT, null);
            level.addFreshEntity(verwa);
        }
    }
}
