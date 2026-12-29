package com.example.soundattract.integration.vehicle;

import com.example.soundattract.ai.LivingWallCoordinator;
import com.example.soundattract.config.separate.IntegrationConfig;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Which mobs go for vehicles. Needs neither Create nor Sable. */
public final class SwarmMobs {
    /** The configured list the answers below were made from. */
    private static List<? extends String> ids;
    private static final Map<EntityType<?>, Boolean> IS_SWARM_TYPE = new HashMap<>();

    private SwarmMobs() {}

    public static boolean isSwarmType(Mob mob) {
        List<? extends String> configured = IntegrationConfig.SWARM_MOBS.get();
        if (configured != ids) {
            ids = configured;
            IS_SWARM_TYPE.clear();
        }
        return IS_SWARM_TYPE.computeIfAbsent(mob.getType(), type -> ids.contains(BuiltInRegistries.ENTITY_TYPE.getKey(type).toString()));
    }

    public static boolean isFree(Mob mob) {
        return mob.isAlive() && !mob.isPassenger() && !mob.isVehicle() && !mob.isBaby() && !mob.isNoAi()
                && !mob.isLeashed() && !mob.hasCustomName() && !LivingWallCoordinator.isControlled(mob)
                && isSwarmType(mob);
    }
}
