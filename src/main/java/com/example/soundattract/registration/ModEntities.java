package com.example.soundattract.registration;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.integration.vehicle.CraftGripEntity;
import com.example.soundattract.platform.registries.DeferredRegister;
import com.example.soundattract.platform.registries.RegistryObject;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public final class ModEntities {
    private static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(BuiltInRegistries.ENTITY_TYPE, SoundAttractMod.MOD_ID);

    public static final RegistryObject<EntityType<CraftGripEntity>> CRAFT_GRIP =
            ENTITY_TYPES.register("craft_grip", () -> EntityType.Builder
                    .<CraftGripEntity>of(CraftGripEntity::new, MobCategory.MISC)
                    .sized(0.1F, 0.1F)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .fireImmune()
                    .noSave()
                    .noSummon()
                    .build("craft_grip"));

    public static void register() {
        ENTITY_TYPES.register();
    }

    private ModEntities() {}
}
