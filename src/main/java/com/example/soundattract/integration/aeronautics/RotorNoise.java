package com.example.soundattract.integration.aeronautics;

record RotorNoise(double range, double weight) {
    static final double HALF_THRUST = 1_000.0;

    static RotorNoise of(double thrust, double minRange, double maxRange, double minWeight, double maxWeight) {
        if (!(thrust > 0)) return null;
        double loudness = Double.isInfinite(thrust) ? 1 : thrust / (thrust + HALF_THRUST);
        return new RotorNoise(
                between(minRange, maxRange, loudness),
                between(minWeight, maxWeight, loudness));
    }

    private static double between(double a, double b, double amount) {
        double low = Math.min(a, b);
        return low + (Math.max(a, b) - low) * amount;
    }
}
