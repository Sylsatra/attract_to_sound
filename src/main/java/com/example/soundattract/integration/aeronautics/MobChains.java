package com.example.soundattract.integration.aeronautics;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

final class MobChains {
    static final double BODY_DROP = 1.35;
    private static final double HAND_HEIGHT = 1.8;
    private static final double BEHIND = 0.2;
    private static final double CROWDED_SIDEWAYS = 0.6;
    private static final double CROWDED_HEIGHT = 1.6;
    private static final double SLIPPED = 0.3;

    private final Map<CraftGripEntity, CraftGripEntity> hosts = new HashMap<>();

    void link(CraftGripEntity grip, CraftGripEntity host) {
        hosts.put(grip, host);
    }

    void unlink(CraftGripEntity grip) {
        hosts.remove(grip);
    }

    void keepOnly(Collection<CraftGripEntity> grips) {
        hosts.keySet().retainAll(grips);
    }

    void clear() {
        hosts.clear();
    }

    CraftGripEntity hostOf(CraftGripEntity grip) {
        return hosts.get(grip);
    }

    boolean isLinked(CraftGripEntity grip) {
        return hosts.containsKey(grip);
    }

    boolean carries(CraftGripEntity grip) {
        return hosts.containsValue(grip);
    }

    boolean isHeld(CraftGripEntity grip, Collection<CraftGripEntity> grips) {
        CraftGripEntity host = hosts.get(grip);
        return host != null && grips.contains(host) && !host.isRemoved()
                && placeBelow(host.position(), host.getYRot()).distanceToSqr(grip.position()) < SLIPPED * SLIPPED;
    }

    int linksAbove(CraftGripEntity grip) {
        int links = 0;
        for (CraftGripEntity host = hosts.get(grip); host != null; host = hosts.get(host)) links++;
        return links;
    }

    static Vec3 placeBelow(Vec3 hostFeet, float hostYaw) {
        return hostFeet.subtract(Vec3.directionFromRotation(0, hostYaw).scale(BEHIND)).subtract(0, BODY_DROP, 0);
    }

    static GripSelector.Grip gripBelow(CraftGripEntity host, BlockPos hold) {
        return new GripSelector.Grip(placeBelow(host.position(), host.getYRot()), host.getYRot(), hold, HAND_HEIGHT, host);
    }

    static boolean isCrowded(Vec3 feet, Vec3 other) {
        return Math.abs(other.y - feet.y) < CROWDED_HEIGHT && other.subtract(feet).horizontalDistanceSqr() < CROWDED_SIDEWAYS * CROWDED_SIDEWAYS;
    }

    static GripSelector.Grip nearest(List<GripSelector.Grip> places, Vec3 from, Predicate<GripSelector.Grip> usable) {
        GripSelector.Grip best = null;
        for (GripSelector.Grip place : places) {
            if ((best == null || place.feet().distanceToSqr(from) < best.feet().distanceToSqr(from)) && usable.test(place)) best = place;
        }
        return best;
    }
}
