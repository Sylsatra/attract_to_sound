package com.example.soundattract.platform.registries;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;

public final class ForgeRegistries {
    public static final GameRegistry<Attribute> ATTRIBUTES = new GameRegistry<>(BuiltInRegistries.ATTRIBUTE);
    public static final GameRegistry<Block> BLOCKS = new GameRegistry<>(BuiltInRegistries.BLOCK);
    public static final GameRegistry<Enchantment> ENCHANTMENTS = new GameRegistry<>(BuiltInRegistries.ENCHANTMENT);
    public static final GameRegistry<EntityType<?>> ENTITY_TYPES = new GameRegistry<>(BuiltInRegistries.ENTITY_TYPE);
    public static final GameRegistry<Fluid> FLUIDS = new GameRegistry<>(BuiltInRegistries.FLUID);
    public static final GameRegistry<Item> ITEMS = new GameRegistry<>(BuiltInRegistries.ITEM);
    public static final GameRegistry<SoundEvent> SOUND_EVENTS = new GameRegistry<>(BuiltInRegistries.SOUND_EVENT);

    private ForgeRegistries() {
    }
}
