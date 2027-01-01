package com.example.soundattract.camo;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.scents.ScentManager;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public class CamoAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, SoundAttractMod.MOD_ID);

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<CamouflageCapability>> CAMOUFLAGE =
            ATTACHMENT_TYPES.register("camouflage", () -> AttachmentType.builder(CamouflageCapability::new)
                    .serialize(new IAttachmentSerializer<CompoundTag, CamouflageCapability>() {
                        @Override
                        public CamouflageCapability read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider provider) {
                            CamouflageCapability camo = new CamouflageCapability();
                            camo.deserializeNBT(tag);
                            return camo;
                        }

                        @Override
                        public CompoundTag write(CamouflageCapability camo, HolderLookup.Provider provider) {
                            return camo.getLayers().isEmpty() ? null : camo.serializeNBT();
                        }
                    }).build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<ScentManager>> SCENT =
            ATTACHMENT_TYPES.register("scent", () -> AttachmentType.builder(holder -> new ScentManager((Level) holder))
                    .serialize(new IAttachmentSerializer<CompoundTag, ScentManager>() {
                        @Override
                        public ScentManager read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider provider) {
                            ScentManager scents = new ScentManager((Level) holder);
                            scents.deserializeNBT(tag);
                            return scents;
                        }

                        @Override
                        public CompoundTag write(ScentManager scents, HolderLookup.Provider provider) {
                            return scents.serializeNBT();
                        }
                    }).build());

    public static void register(IEventBus modEventBus) {
        ATTACHMENT_TYPES.register(modEventBus);
    }
}
