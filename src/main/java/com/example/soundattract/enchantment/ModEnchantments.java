package com.example.soundattract.enchantment;

import com.example.soundattract.SoundAttractMod;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentCategory;
import com.example.soundattract.platform.registries.DeferredRegister;
import net.minecraft.core.registries.BuiltInRegistries;
import com.example.soundattract.platform.registries.RegistryObject;

public class ModEnchantments {
    public static final DeferredRegister<Enchantment> ENCHANTMENTS =
            DeferredRegister.create(BuiltInRegistries.ENCHANTMENT, SoundAttractMod.MOD_ID);

    public static final RegistryObject<Enchantment> CONCEAL =
            ENCHANTMENTS.register("conceal",
                    () -> new EnchantmentConceal(
                            net.minecraft.world.item.enchantment.Enchantment.Rarity.VERY_RARE,
                            EnchantmentCategory.BREAKABLE,
                            new EquipmentSlot[]{
                                    EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND,
                                    EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                                    EquipmentSlot.LEGS, EquipmentSlot.FEET
                            }
                    ));

    public static void register() {
        ENCHANTMENTS.register();
    }
}