package com.example.soundattract.integration.aeronautics;

import org.joml.Matrix3dc;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;

final class SwarmForces {
    static final int SPIN_RAMP_TICKS = 40;
    static final int PULL_RAMP_TICKS = 160;
    private static final double FULL_SPIN_LOAD = 0.25;
    static final double MAX_PULL_SHARE = 0.6;
    static final double TILT = 0.25;

    private SwarmForces() {}

    static double pullMass(int clingers, double clingerMass, double craftMass, int dragTicks) {
        return Math.min(clingers * clingerMass, craftMass * MAX_PULL_SHARE) * ramp(dragTicks, PULL_RAMP_TICKS);
    }

    static void weight(int clingers, Vector3dc gripSum, Vector3dc centerOfMass, Quaterniondc orientation, Vector3dc gravity,
                       double pullMass, double seconds, Vector3d point, Vector3d impulse) {
        gripSum.div(clingers, point);
        centerOfMass.lerp(point, TILT, point);
        orientation.transformInverse(gravity, impulse).mul(pullMass * seconds);
    }

    static double spinAcceleration(double loadShare, int dragTicks, double yawSpeed, double maxSpin) {
        if (loadShare <= 0 || Math.abs(yawSpeed) >= maxSpin) return 0;
        double strength = Math.min(1, loadShare / FULL_SPIN_LOAD);
        double perSecond = maxSpin / (SPIN_RAMP_TICKS / 20.0);
        return Math.copySign(perSecond * ramp(dragTicks, SPIN_RAMP_TICKS) * strength, yawSpeed < 0 ? -1 : 1);
    }

    static Vector3d spinImpulse(double acceleration, double seconds, Quaterniondc orientation,
                                Matrix3dc localInertia, Vector3d dest) {
        orientation.transformInverse(dest.set(0, acceleration * seconds, 0));
        return localInertia.transform(dest);
    }

    private static double ramp(int dragTicks, int fullAfter) {
        return Math.min(1, dragTicks / (double) fullAfter);
    }
}
