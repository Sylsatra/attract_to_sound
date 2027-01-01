package com.example.soundattract.ai.pile;

import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public final class PileLayout {
    public static final double LAYER_HEIGHT = 1.0;
    public static final double LEAP_HEIGHT = 2.5;
    public static final double SHORT_LEAP_HEIGHT = 1.5;
    private static final double BODY_WIDTH = 0.62;
    private static final double SLOPE_STEP = 0.9;
    private static final double SLOPE_WIDTH = 0.75;
    private static final int SLOPE_DROP = 3;
    private static final double JITTER = 0.12;
    private static final double CROWDING = 0.4;
    private static final double BEND = 0.14;
    private static final double BEND_TURN = 0.7;
    private static final int[] TOP_RINGS = {2, 2, 3, 3};
    private static final int LAYERS_PER_RING = 3;
    private static final int MIN_RINGS = 2;

    public record Slot(Vec3 feet, double angle, int layer, int ring) {
        public boolean isCore() {
            return ring == 0;
        }

        public int order() {
            return layer + ring * LAYERS_PER_RING;
        }
    }

    private static final double AROUND_PILLAR_RADIUS = 0.45;
    private static final double AROUND_PILLAR_WIDTH = 0.45;
    private static final double AT_WALL_RADIUS = 0.4;
    private static final double AT_WALL_WIDTH = 0.95;
    private static final int LOW_WALL = 9;

    private final int layers;
    private final List<Slot> slots = new ArrayList<>();
    private final double[] outerRadius;
    private final double crowdedSide;
    private final double bend;

    public PileLayout(int layers, int available, RandomSource random) {
        this.layers = layers;
        this.outerRadius = new double[layers];
        this.crowdedSide = random.nextDouble() * Math.PI * 2;
        this.bend = random.nextDouble() * Math.PI * 2;
        for (int layer = 0; layer < layers; layer++) {
            int bodies = ringSize(layers - 1 - layer);
            addRing(layer, 0, bodies, ringRadius(bodies), random);
        }
        int spare = available - slots.size();
        int lastOrder = Math.max(layers - 1, MIN_RINGS * LAYERS_PER_RING);
        for (int order = LAYERS_PER_RING; order <= lastOrder; order++) {
            for (int ring = 1; ring * LAYERS_PER_RING <= order; ring++) {
                int layer = order - ring * LAYERS_PER_RING;
                if (layer > highestLayer(ring)) continue;
                double radius = outerRadius[layer] + BODY_WIDTH;
                int bodies = (int) (Math.PI * 2 * radius / BODY_WIDTH);
                if (bodies > spare) return;
                addRing(layer, ring, bodies, radius, random);
                spare -= bodies;
            }
        }
        int ring = lastOrder / LAYERS_PER_RING + 1;
        for (int top = layers - 1 - SLOPE_DROP; top >= 0; top -= SLOPE_DROP, ring++) {
            for (int layer = 0; layer <= top; layer++) {
                double radius = outerRadius[layer] + SLOPE_STEP;
                int bodies = (int) (Math.PI * 2 * radius / SLOPE_WIDTH);
                if (bodies > spare) return;
                addRing(layer, ring, bodies, radius, random);
                spare -= bodies;
            }
        }
    }

    private PileLayout(int layers, double crowdedSide) {
        this.layers = layers;
        this.outerRadius = new double[layers];
        this.crowdedSide = crowdedSide;
        this.bend = Double.NaN;
    }

    public static PileLayout around(int layers, int bodies, RandomSource random) {
        PileLayout layout = new PileLayout(layers, random.nextDouble() * Math.PI * 2);
        int placed = 0;
        for (int layer = 0; layer < layers; layer++) {
            double above = (layers - 1.0 - layer) / layers;
            int upToHere = (int) Math.round(bodies * (1 - above * above * above));
            int left = upToHere - placed;
            placed = upToHere;
            layout.outerRadius[layer] = AROUND_PILLAR_RADIUS;
            for (int ring = 0; left > 0; ring++) {
                double radius = AROUND_PILLAR_RADIUS + ring * BODY_WIDTH;
                int inRing = Math.min(left, (int) (Math.PI * 2 * radius / AROUND_PILLAR_WIDTH));
                layout.addRing(layer, ring, inRing, radius, random);
                left -= inRing;
            }
        }
        return layout;
    }

    public static PileLayout against(int layers, double outwards, RandomSource random) {
        PileLayout layout = new PileLayout(layers, 0);
        for (int layer = 0; layer < layers; layer++) {
            int rings = (layers - 1 - layer) / (layers <= LOW_WALL ? LAYERS_PER_RING - 1 : LAYERS_PER_RING);
            for (int ring = 0; ring <= rings; ring++) {
                double radius = AT_WALL_RADIUS + ring * SLOPE_STEP;
                int bodies = Math.max(2, (int) Math.round(Math.PI * radius / (ring == rings ? SLOPE_WIDTH : AT_WALL_WIDTH)) + 1);
                for (int i = 0; i < bodies; i++) {
                    double angle = outwards + Math.PI * (i / (bodies - 1.0) - 0.5);
                    layout.slots.add(new Slot(around(angle, radius, layer * LAYER_HEIGHT).add(jitter(random)), angle, layer, ring));
                }
                layout.outerRadius[layer] = radius;
            }
        }
        return layout;
    }

    private static Vec3 jitter(RandomSource random) {
        return new Vec3((random.nextDouble() - 0.5) * JITTER, (random.nextDouble() - 0.5) * JITTER * 2, (random.nextDouble() - 0.5) * JITTER);
    }

    private int highestLayer(int ring) {
        int lowPile = ring > MIN_RINGS ? -1 : Math.max(0, Math.min(layers - 1, MIN_RINGS) - ring);
        return Math.max(layers - 1 - ring * LAYERS_PER_RING, lowPile);
    }

    private void addRing(int layer, int ring, int bodies, double radius, RandomSource random) {
        double turn = random.nextDouble() * Math.PI * 2;
        for (int i = 0; i < bodies; i++) {
            double angle = turn + Math.PI * 2 * i / bodies;
            if (ring > 0) angle -= CROWDING * Math.sin(angle - crowdedSide);
            Vec3 feet = around(angle, radius, layer * LAYER_HEIGHT).add(bendAt(layer)).add(jitter(random));
            slots.add(new Slot(feet, angle, layer, ring));
        }
        outerRadius[layer] = radius;
    }

    private Vec3 bendAt(int layer) {
        if (Double.isNaN(bend) || layer == 0) return Vec3.ZERO;
        double turn = bend + layer * BEND_TURN;
        return new Vec3(Math.cos(turn) * BEND, 0, Math.sin(turn) * BEND);
    }

    public int layers() {
        return layers;
    }

    public double footprint() {
        return outerRadius[0];
    }

    public List<Slot> slots() {
        return slots;
    }

    public double topHeight() {
        return (layers - 1) * LAYER_HEIGHT;
    }

    public List<Vec3> climb(Slot slot) {
        List<Vec3> path = new ArrayList<>();
        for (int layer = 0; layer <= slot.layer(); layer++) {
            path.add(around(slot.angle(), outerRadius[layer] + BODY_WIDTH * 0.8, layer * LAYER_HEIGHT));
        }
        path.add(slot.feet());
        return path;
    }

    public static int layersFor(double gripHeight) {
        return layersFor(gripHeight, LEAP_HEIGHT);
    }

    public static int layersFor(double gripHeight, double leap) {
        return Math.max(1, (int) Math.ceil((gripHeight - leap) / LAYER_HEIGHT) + 1);
    }

    public static int bodiesFor(int layers) {
        int bodies = 0;
        for (int i = 0; i < layers; i++) bodies += ringSize(i);
        return bodies;
    }

    private static int ringSize(int fromTop) {
        return fromTop < TOP_RINGS.length ? TOP_RINGS[fromTop] : fromTop;
    }

    private static double ringRadius(int bodies) {
        return bodies * BODY_WIDTH / (Math.PI * 2) + 0.1;
    }

    private static Vec3 around(double angle, double radius, double height) {
        return new Vec3(Math.cos(angle) * radius, height, Math.sin(angle) * radius);
    }
}
