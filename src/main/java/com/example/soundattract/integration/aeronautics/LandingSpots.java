package com.example.soundattract.integration.aeronautics;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class LandingSpots extends SavedData {
    private static final String NAME = "soundattract_landing_spots";
    static final int MAX_SPOTS = 16;
    static final long FORGET_AFTER_TICKS = 3 * 24000;
    private static final double MERGE_DISTANCE = 12;

    static final class Spot {
        Vec3 at;
        int visits;
        long lastUsed;

        Spot(Vec3 at, int visits, long lastUsed) {
            this.at = at;
            this.visits = visits;
            this.lastUsed = lastUsed;
        }
    }

    private final List<Spot> spots = new ArrayList<>();

    static LandingSpots of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(LandingSpots::new, LandingSpots::load), NAME);
    }

    static LandingSpots load(CompoundTag tag, HolderLookup.Provider registries) {
        LandingSpots loaded = new LandingSpots();
        for (Tag entry : tag.getList("spots", Tag.TAG_COMPOUND)) {
            CompoundTag spot = (CompoundTag) entry;
            loaded.spots.add(new Spot(new Vec3(spot.getDouble("x"), spot.getDouble("y"), spot.getDouble("z")),
                    spot.getInt("visits"), spot.getLong("lastUsed")));
        }
        return loaded;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Spot spot : spots) {
            CompoundTag entry = new CompoundTag();
            entry.putDouble("x", spot.at.x);
            entry.putDouble("y", spot.at.y);
            entry.putDouble("z", spot.at.z);
            entry.putInt("visits", spot.visits);
            entry.putLong("lastUsed", spot.lastUsed);
            list.add(entry);
        }
        tag.put("spots", list);
        return tag;
    }

    void visit(Vec3 at, long now) {
        forgetOld(now);
        setDirty();
        for (Spot spot : spots) {
            if (spot.at.distanceToSqr(at) > MERGE_DISTANCE * MERGE_DISTANCE) continue;
            spot.visits++;
            spot.lastUsed = now;
            spot.at = spot.at.lerp(at, 1.0 / Math.min(spot.visits, 4));
            return;
        }
        if (spots.size() >= MAX_SPOTS) spots.remove(spots.stream().min(Comparator.comparingLong(spot -> spot.lastUsed)).orElseThrow());
        spots.add(new Spot(at, 1, now));
    }

    List<Spot> known(int minVisits, long now) {
        forgetOld(now);
        return spots.stream().filter(spot -> spot.visits >= minVisits).toList();
    }

    void forgetAll() {
        spots.clear();
        setDirty();
    }

    private void forgetOld(long now) {
        if (spots.removeIf(spot -> now - spot.lastUsed > FORGET_AFTER_TICKS)) setDirty();
    }
}
