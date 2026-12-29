package com.example.soundattract.perception;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.tracking.SoundTracker;
import net.minecraft.core.BlockPos;
import com.example.soundattract.platform.event.PlayLevelSoundEvent;
import com.example.soundattract.platform.eventbus.api.EventPriority;
import com.example.soundattract.platform.eventbus.api.SubscribeEvent;
import com.example.soundattract.platform.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = SoundAttractMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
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
