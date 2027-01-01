package com.example.soundattract.integration.aeronautics;

import com.example.soundattract.config.separate.IntegrationConfig;
import com.example.soundattract.tracking.SoundTracker;
import dev.ryanhcode.sable.api.block.propeller.BlockEntityPropeller;
import dev.ryanhcode.sable.api.block.propeller.BlockEntitySubLevelPropellerActor;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.joml.Vector3d;

/** The propeller loop sound is client-side only; this emits the server-side noise. */
final class CraftNoiseEmitter {
    static final String SOUND_ID = AeronauticsCompat.ROTOR_SOUND_ID;
    static final int INTERVAL_TICKS = 20;
    /** One tick shorter than the emit interval to avoid overlapping noises. */
    private static final int LIFETIME_TICKS = INTERVAL_TICKS - 1;

    private CraftNoiseEmitter() {}

    static void tick(ServerLevel level) {
        ServerSubLevelContainer craft = SubLevelContainer.getContainer(level);
        if (craft == null) return;
        for (ServerSubLevel subLevel : craft.getAllSubLevels()) {
            if (!subLevel.isRemoved()) emit(level, subLevel, totalThrust(subLevel));
        }
    }

    static double totalThrust(ServerSubLevel craft) {
        double total = 0;
        for (var actor : craft.getPlot().getBlockEntityActors()) {
            if (actor instanceof BlockEntitySubLevelPropellerActor source) {
                BlockEntityPropeller propeller = source.getPropeller();
                if (propeller != null && propeller.isActive()) total += Math.abs(propeller.getThrust());
            }
        }
        return total;
    }

    static void emit(ServerLevel level, ServerSubLevel craft, double thrust) {
        RotorNoise noise = RotorNoise.of(thrust,
                IntegrationConfig.CRAFT_NOISE_MIN_RANGE.get(), IntegrationConfig.CRAFT_NOISE_MAX_RANGE.get(),
                IntegrationConfig.CRAFT_NOISE_MIN_WEIGHT.get(), IntegrationConfig.CRAFT_NOISE_MAX_WEIGHT.get());
        if (noise == null) return;
        Vector3d center = craft.boundingBox().center(new Vector3d());
        SoundTracker.addSound(null, BlockPos.containing(center.x, center.y, center.z),
                level.dimension().location().toString(), noise.range(), noise.weight(), LIFETIME_TICKS, SOUND_ID);
    }
}
