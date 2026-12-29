package com.example.soundattract.perception;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.tracking.SoundTracker;
import net.minecraft.core.BlockPos;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = SoundAttractMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ProfileSoundEvents {
    private ProfileSoundEvents() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onSound(PlayLevelSoundEvent event) {
        if (event.getLevel().isClientSide || event.getSound() == null || event.getNewVolume() <= 0) return;
        var sound = event.getSound().value();
        if (!SoundResponses.recognizes(sound.getLocation())) return;
        BlockPos pos;
        if (event instanceof PlayLevelSoundEvent.AtEntity atEntity) {
            pos = atEntity.getEntity().blockPosition();
        } else if (event instanceof PlayLevelSoundEvent.AtPosition atPosition) {
            pos = BlockPos.containing(atPosition.getPosition());
        } else {
            return;
        }
        double range = 16 * Math.max(0.5, Math.min(2, event.getNewVolume()));
        SoundTracker.addSound(sound, pos, event.getLevel().dimension().location().toString(),
            range, 1, Math.min(100, SoundAttractConfig.COMMON.soundLifetimeTicks.get()));
    }
}
