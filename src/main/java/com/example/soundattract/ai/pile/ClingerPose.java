package com.example.soundattract.ai.pile;

/** Limb angles, in radians, of a mob hanging from a vehicle by its hands or reaching up in a pile. */
public record ClingerPose(float headX, float rightArmX, float leftArmX, float armSpread, float legX, float legKick) {
    private static final float MAX_TRAIL = 1.3F;

    /** Reaching up from within the pile, clawing for the next hold. The legs keep still, or it looks like walking. */
    public static ClingerPose inPile(float age, int seed) {
        float time = age + (seed * 37 % 100);
        float claw = (float) Math.sin(time * 0.28F);
        return new ClingerPose(-0.5F, -2.55F + 0.45F * claw, -2.55F - 0.45F * claw, 0.12F, 0, 0);
    }

    /** Hunched on a roof, hammering on it. */
    public static ClingerPose onRoof(float age, int seed) {
        float time = age + (seed * 37 % 100);
        float hammer = (float) Math.sin(time * 0.35F);
        return new ClingerPose(0.55F, -0.95F + 0.55F * hammer, -0.95F - 0.55F * hammer, 0.1F, 0, 0);
    }

    /**
     * @param age      ticks including the partial tick
     * @param seed     entity id, so that neighbours do not move in step
     * @param turnRate how fast the mob is being swung around, in degrees per tick
     */
    public static ClingerPose at(float age, int seed, float turnRate) {
        float time = age + (seed * 37 % 100);
        float struggle = (float) Math.sin(time * 0.23F);
        float sway = (float) Math.sin(time * 0.09F) * 0.12F;
        float trail = Math.min(MAX_TRAIL, Math.abs(turnRate) * 0.06F);
        return new ClingerPose(
                -0.45F + sway,
                (float) -Math.PI + 0.12F * struggle,
                (float) -Math.PI - 0.12F * struggle,
                0.18F,
                0.12F + sway + trail,
                0.30F * (float) Math.sin(time * 0.31F) * (1 - trail / (2 * MAX_TRAIL)));
    }
}
