package com.example.soundattract.ai.pile;

import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The shape of a zombie pile: a core of rings one block apart, two bodies at the top and more towards the ground.
 * Bodies the core does not need go around its lower layers, which turns the column into a mound.
 */
public final class PileLayout {
    public static final double LAYER_HEIGHT = 1.0;
    /** How far above its own feet a mob at the top can jump and still grab on. */
    public static final double LEAP_HEIGHT = 2.5;
    private static final double BODY_WIDTH = 0.62;
    private static final double JITTER = 0.12;
    private static final int[] TOP_RINGS = {2, 2, 3, 3};
    /** How many layers the core is ahead of each ring around it, both in height and in building order. */
    private static final int LAYERS_PER_RING = 3;
    /** Even a low pile gets this many rings, so that a big horde makes a mound and not two mobs on top of two others. */
    private static final int MIN_RINGS = 2;

    /** Where a body's feet go, relative to the pile's base, and the angle it climbs up at. Ring 0 is the core. */
    public record Slot(Vec3 feet, double angle, int layer, int ring) {
        public boolean isCore() {
            return ring == 0;
        }

        public int order() {
            return layer + ring * LAYERS_PER_RING;
        }
    }

    /** Close enough to overlap the pillar a little, so that the heap has no hollow in it. */
    private static final double AROUND_PILLAR_RADIUS = 0.45;
    private static final double AROUND_PILLAR_WIDTH = 0.45;

    private final int layers;
    private final List<Slot> slots = new ArrayList<>();
    private final double[] outerRadius;

    public PileLayout(int layers, int available, RandomSource random) {
        this.layers = layers;
        this.outerRadius = new double[layers];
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
    }

    private PileLayout(int layers) {
        this.layers = layers;
        this.outerRadius = new double[layers];
    }

    /** Bodies heaped around a pillar that already stands: many at its foot, fewer and fewer towards the top. */
    public static PileLayout around(int layers, int bodies, RandomSource random) {
        PileLayout layout = new PileLayout(layers);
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

    private int highestLayer(int ring) {
        int lowPile = ring > MIN_RINGS ? -1 : Math.max(0, Math.min(layers - 1, MIN_RINGS) - ring);
        return Math.max(layers - 1 - ring * LAYERS_PER_RING, lowPile);
    }

    private void addRing(int layer, int ring, int bodies, double radius, RandomSource random) {
        double turn = random.nextDouble() * Math.PI * 2;
        for (int i = 0; i < bodies; i++) {
            double angle = turn + Math.PI * 2 * i / bodies;
            Vec3 feet = around(angle, radius, layer * LAYER_HEIGHT).add(
                    (random.nextDouble() - 0.5) * JITTER, (random.nextDouble() - 0.5) * JITTER * 2,
                    (random.nextDouble() - 0.5) * JITTER);
            slots.add(new Slot(feet, angle, layer, ring));
        }
        outerRadius[layer] = radius;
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

    /** From the ground, up the outside of the pile, then in to the slot. */
    public List<Vec3> climb(Slot slot) {
        List<Vec3> path = new ArrayList<>();
        for (int layer = 0; layer <= slot.layer(); layer++) {
            path.add(around(slot.angle(), outerRadius[layer] + BODY_WIDTH * 0.8, layer * LAYER_HEIGHT));
        }
        path.add(slot.feet());
        return path;
    }

    /** Fewest layers from which a hanging place this far above the ground can be reached. */
    public static int layersFor(double gripHeight) {
        return Math.max(1, (int) Math.ceil((gripHeight - LEAP_HEIGHT) / LAYER_HEIGHT) + 1);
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
