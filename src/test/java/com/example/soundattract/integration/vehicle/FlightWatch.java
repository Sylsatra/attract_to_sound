package com.example.soundattract.integration.vehicle;

import com.example.soundattract.integration.aeronautics.CraftGripEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

public final class FlightWatch {
    private static final int AFTER_TICKS = 5;

    private static final class Track {
        Vec3 at, step;
        int left;
    }

    private final Map<Mob, Track> tracks = new HashMap<>();
    public int throwsSeen;
    public double fastest, hardestJolt;

    public void look(Collection<? extends Mob> mobs) {
        for (Mob mob : mobs) {
            boolean flying = mob.getVehicle() instanceof CraftGripEntity grip && grip.isFlying();
            Track track = tracks.get(mob);
            if (track == null) {
                if (!flying) continue;
                throwsSeen++;
                tracks.put(mob, track = new Track());
            }
            track.left = flying ? AFTER_TICKS : track.left - 1;
            if (track.left < 0 || !(mob.getVehicle() instanceof CraftGripEntity)) {
                tracks.remove(mob);
                continue;
            }
            Vec3 at = mob.position();
            if (track.at != null) {
                Vec3 step = at.subtract(track.at);
                fastest = Math.max(fastest, step.length());
                if (track.step != null) hardestJolt = Math.max(hardestJolt, step.distanceTo(track.step));
                track.step = step;
            }
            track.at = at;
        }
    }
}
