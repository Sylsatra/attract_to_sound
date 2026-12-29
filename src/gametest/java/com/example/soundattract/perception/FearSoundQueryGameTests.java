package com.example.soundattract.perception;

import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.tracking.SoundTracker;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import com.example.soundattract.testing.GameTestHolder;
import com.example.soundattract.testing.PrefixGameTestTemplate;

@GameTestHolder("soundattract_fearcheck")
@PrefixGameTestTemplate(false)
public final class FearSoundQueryGameTests {
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void fearQueryKeepsAttractionIndependent(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 2, 2));
        var mob = EntityType.ZOMBIE.create(level);
        mob.setPos(pos.getX(), pos.getY(), pos.getZ());
        var soundPos = pos.offset(4, 0, 0);
        var dimension = level.dimension().location().toString();
        var sound = "soundattract:player_action.walking";
        boolean muffling = SoundAttractConfig.COMMON.enableBlockMuffling.get();
        SoundAttractConfig.COMMON.enableBlockMuffling.set(false);
        try {
            SoundTracker.addSound(null, soundPos, dimension, 16, 2, 200, sound);
            helper.assertTrue(SoundTracker.findNearestFearSound(mob, level, pos, mob.getEyePosition(), id -> true) != null,
                    "Fear must find an admitted sound");
            helper.assertTrue(SoundTracker.findNearestFearSound(mob, level, pos, mob.getEyePosition(), id -> false) == null,
                    "Fear must respect its filter");
            helper.assertTrue(SoundTracker.findNearestSound(mob, level, pos, mob.getEyePosition()) != null,
                    "Attraction must remain available after fear queries");
        } finally {
            SoundTracker.removeSoundAt(soundPos, dimension, sound);
            SoundAttractConfig.COMMON.enableBlockMuffling.set(muffling);
        }
        helper.succeed();
    }
}
