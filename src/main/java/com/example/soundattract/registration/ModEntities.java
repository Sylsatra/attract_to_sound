package com.example.soundattract.registration;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.integration.aeronautics.CraftGripEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEntities {
    private static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, SoundAttractMod.MOD_ID);

    /** Registered regardless of installed mods to keep client and server registries in sync. */
    public static final DeferredHolder<EntityType<?>, EntityType<CraftGripEntity>> CRAFT_GRIP =
            ENTITY_TYPES.register("craft_grip", () -> EntityType.Builder
                    .<CraftGripEntity>of(CraftGripEntity::new, MobCategory.MISC)
                    .sized(0.1F, 0.1F)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .setShouldReceiveVelocityUpdates(false)
                    .fireImmune()
                    .noSave()
                    .noSummon()
                    .build("craft_grip"));

    public static void register(IEventBus bus) {
        ENTITY_TYPES.register(bus);
    }

    private ModEntities() {}
}
