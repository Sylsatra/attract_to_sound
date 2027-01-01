package com.example.soundattract.ai.pile;

import net.minecraft.util.Mth;

public final class ClingerPose {
    private static final float MAX_TRAIL = 1.3F;
    private static final double SHOULDER_HEIGHT = 1.29;
    private static final double ARM_LENGTH = 0.6;
    private static final double LONG_REACH = 1.75;
    private static final int ONE_HANDED = 3;

    private ClingerPose() {}

    public static float armBend(double drop) {
        return (float) Math.acos(Mth.clamp((drop - SHOULDER_HEIGHT) / ARM_LENGTH, 0, 1));
    }

    public static boolean isOneHanded(int seed, double drop) {
        return drop > LONG_REACH && Math.floorMod(seed, ONE_HANDED) == 0;
    }

    public static float legTrail(float turnRate) {
        return Math.min(MAX_TRAIL, Math.abs(turnRate) * 0.06F);
    }
}
