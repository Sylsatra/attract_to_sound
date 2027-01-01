package com.example.soundattract.ai.pile;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class HeldMobs {
    private static final double MAX_STEP = 0.45;
    private static final double MAX_RISE = 1.01;
    private static final double MAX_LAG = 1.2;

    private HeldMobs() {}

    static void move(ServerLevel level, Mob mob, Vec3 place, boolean isSettled) {
        Vec3 now = mob.position();
        Vec3 to = place;
        if (!isSettled && !isFree(level, place) && isFree(level, now)) {
            to = new Vec3(place.x, Math.floor(place.y) + 1, place.z);
            if (to.y - place.y > MAX_RISE || !isFree(level, to)) to = now;
        }
        Vec3 next = towards(now, to);
        if (!isSettled && isFree(level, now) && !isFree(level, next)) {
            next = to.y > now.y ? towards(now, new Vec3(now.x, to.y, now.z)) : towards(now, new Vec3(to.x, now.y, to.z));
            if (!isFree(level, next)) next = now;
        }
        mob.setPos(next);
    }

    private static Vec3 towards(Vec3 from, Vec3 to) {
        Vec3 way = to.subtract(from);
        double distance = way.length();
        return distance > MAX_STEP ? from.add(way.scale(MAX_STEP / distance)) : to;
    }

    static boolean isBehind(Mob mob, Vec3 place) {
        return mob.position().distanceToSqr(place) > MAX_LAG * MAX_LAG;
    }

    static boolean isFree(ServerLevel level, Vec3 feet) {
        return PillarMound.isClearOfBlocks(level, null, new AABB(feet.x - 0.25, feet.y + 0.2, feet.z - 0.25, feet.x + 0.25, feet.y + 1.8, feet.z + 0.25));
    }
}
