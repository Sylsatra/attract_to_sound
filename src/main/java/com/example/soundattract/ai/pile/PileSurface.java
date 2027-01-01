package com.example.soundattract.ai.pile;

import net.minecraft.world.phys.Vec3;

import java.util.Arrays;

public final class PileSurface {
    private static final int SECTORS = 16;
    private static final double BODY_REACH = 0.9;
    private static final double CLEARANCE = 0.5;

    private final double[][] width;

    public PileSurface(int layers) {
        width = new double[layers][SECTORS];
        clear(false);
    }

    public void clear(boolean aroundPillar) {
        for (double[] layer : width) Arrays.fill(layer, aroundPillar ? 0 : -1);
    }

    public void add(PileLayout.Slot slot) {
        double radius = slot.feet().horizontalDistance();
        double angle = Math.atan2(slot.feet().z, slot.feet().x);
        int spread = (int) Math.round(Math.min(Math.PI, BODY_REACH / Math.max(radius, 0.1)) * SECTORS / (Math.PI * 2));
        int middle = sector(angle);
        double[] layer = width[slot.layer()];
        for (int i = -spread; i <= spread; i++) {
            int at = Math.floorMod(middle + i, SECTORS);
            layer[at] = Math.max(layer[at], radius);
        }
    }

    public Vec3 hug(Vec3 point) {
        int layer = (int) Math.round(point.y / PileLayout.LAYER_HEIGHT);
        if (layer < 0 || layer >= width.length) return point;
        int sector = sector(Math.atan2(point.z, point.x));
        double beside = width[layer][sector];
        double below = layer == 0 ? -1 : width[layer - 1][sector];
        if (beside < 0 && below < 0) return layer == 0 ? point : null;
        double wanted = Math.max(beside < 0 ? 0 : beside + CLEARANCE, below);
        double radius = point.horizontalDistance();
        if (radius <= wanted) return point;
        return new Vec3(point.x * wanted / radius, point.y, point.z * wanted / radius);
    }

    private static int sector(double angle) {
        return Math.floorMod((int) Math.round(angle * SECTORS / (Math.PI * 2)), SECTORS);
    }
}
