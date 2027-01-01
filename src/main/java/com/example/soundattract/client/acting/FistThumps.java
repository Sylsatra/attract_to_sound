package com.example.soundattract.client.acting;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.integration.aeronautics.AeronauticsCompat;
import com.example.soundattract.integration.aeronautics.CraftGripEntity;
import com.example.soundattract.network.PilePoseMessage;
import com.example.soundattract.registration.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = SoundAttractMod.MOD_ID, value = Dist.CLIENT)
public final class FistThumps {
    private static final double AUDIBLE = 16;
    private static final int QUIET_TICKS = 3;
    private static final float THUMP_VOLUME = 0.15F;

    private static long lastThump;

    private FistThumps() {}

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || minecraft.isPaused() || Math.abs(level.getGameTime() - lastThump) < QUIET_TICKS) return;
        Vec3 ear = minecraft.gameRenderer.getMainCamera().getPosition();
        double nearest = AUDIBLE * AUDIBLE;
        Mob loudest = null;
        Vec3 from = null;
        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof Mob mob) || !MobActing.landsAFist(mob)) continue;
            Vec3 at = AeronauticsCompat.toWorld(level, mob.position());
            double distance = at.distanceToSqr(ear);
            if (distance >= nearest) continue;
            nearest = distance;
            loudest = mob;
            from = at;
        }
        if (loudest == null) return;
        lastThump = level.getGameTime();
        play(level, loudest, from);
    }

    private static void play(ClientLevel level, Mob mob, Vec3 at) {
        float pitch = 0.85F + 0.3F * level.random.nextFloat();
        level.playLocalSound(at.x, at.y, at.z, ModSounds.FIST_THUMP.get(), SoundSource.HOSTILE, THUMP_VOLUME, pitch, false);
        BlockState block = mob.getVehicle() instanceof CraftGripEntity grip ? grip.hitBlock() : PilePoseMessage.hammeredBlock(mob);
        if (block.isAir()) return;
        SoundType sound = block.getSoundType();
        level.playLocalSound(at.x, at.y, at.z, sound.getHitSound(), SoundSource.HOSTILE, (sound.getVolume() + 1) / 8, sound.getPitch() * 0.5F * pitch, false);
    }
}
