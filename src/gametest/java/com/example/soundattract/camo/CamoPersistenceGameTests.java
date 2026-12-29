package com.example.soundattract.camo;

import com.example.soundattract.util.CamoUtil;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.EnchantmentTags;
import com.example.soundattract.testing.GameTestHolder;
import com.example.soundattract.testing.PrefixGameTestTemplate;
import com.example.soundattract.scents.ScentManager;

/** Worn camouflage wears off and can be removed, body camouflage survives a save, and only the looking mob's view counts. */
@GameTestHolder("soundattract_camo")
@PrefixGameTestTemplate(false)
public final class CamoPersistenceGameTests {
    private static CamoLayer mud() {
        return new CamoLayer(0x553311, "mud", 0.5f, 0.5f, false, 0L, 1L, 0f, 0f, 0f);
    }

    private static Zombie zombie(GameTestHelper helper, float yaw, double z) {
        Zombie zombie = EntityType.ZOMBIE.create(helper.getLevel());
        BlockPos origin = helper.absolutePos(BlockPos.ZERO);
        zombie.setPos(origin.getX() + 1.5, origin.getY() + 2, origin.getZ() + z);
        zombie.setYRot(yaw);
        zombie.setYHeadRot(yaw);
        zombie.setYBodyRot(yaw);
        return zombie;
    }

    private static float wornCamo(ItemStack stack) {
        CompoundTag tag = CamoUtil.hasCustomTag(stack) ? CamoUtil.getCustomTag(stack) : null;
        if (tag == null || !tag.contains("soundattract:CamoLayers")) return 0f;
        return CamoLayer.load(tag.getList("soundattract:CamoLayers", 10).getCompound(0)).durability();
    }

    @GameTest(template = "empty")
    public void wornCamoFadesWithDamage(GameTestHelper helper) {
        Zombie zombie = zombie(helper, 0, 1.5);
        zombie.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        CamoUtil.addLayerToStack(zombie.getItemBySlot(EquipmentSlot.CHEST), mud(), EquipmentSlot.CHEST);
        float before = wornCamo(zombie.getItemBySlot(EquipmentSlot.CHEST));
        com.example.soundattract.component.ModComponents.CAMOUFLAGE.get(zombie).onDamage(zombie, 1f);
        float after = wornCamo(zombie.getItemBySlot(EquipmentSlot.CHEST));
        helper.assertTrue(before > 0 && after < before, "worn camouflage must fade: " + before + " -> " + after);
        com.example.soundattract.component.ModComponents.CAMOUFLAGE.get(zombie).onDamage(zombie, 100000f);
        helper.assertTrue(wornCamo(zombie.getItemBySlot(EquipmentSlot.CHEST)) == 0f, "heavy damage must strip worn camouflage");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public void bodyCamoSurvivesSaving(GameTestHelper helper) {
        Zombie zombie = zombie(helper, 0, 1.5);
        com.example.soundattract.component.ModComponents.CAMOUFLAGE.get(zombie).setLayers(List.of(mud()));
        Zombie loaded = zombie(helper, 0, 1.5);
        loaded.load(zombie.saveWithoutId(new CompoundTag()));
        List<CamoLayer> layers = com.example.soundattract.component.ModComponents.CAMOUFLAGE.get(loaded).getLayers();
        helper.assertTrue(layers.size() == 1 && layers.get(0).color() == 0x553311, "camouflage must be saved with its owner: " + layers);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public void onlyTheLookingMobsViewCounts(GameTestHelper helper) {
        Zombie looker = zombie(helper, 0, 1.5);
        Zombie target = zombie(helper, 0, 5.5);
        helper.assertTrue(target.getVisibilityPercent(looker) > 0, "a target that faces away can still be seen");
        looker = zombie(helper, 180, 1.5);
        helper.assertTrue(target.getVisibilityPercent(looker) == 0, "a target behind the looking mob cannot be seen");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public void rejectedCamoIsRemovedFromArmor(GameTestHelper helper) {
        ItemStack chest = new ItemStack(Items.IRON_CHESTPLATE);
        CamoUtil.addLayerToStack(chest, mud(), EquipmentSlot.CHEST);
        helper.assertTrue(CamoUtil.removeCamo(chest) && wornCamo(chest) == 0f, "camouflage must be gone from the item itself");
        helper.assertTrue(ItemStack.isSameItemSameComponents(chest, new ItemStack(Items.IRON_CHESTPLATE)), "no empty data may stay behind");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public void scentTrailsAreSavedWithTheLevel(GameTestHelper helper) {
        var level = helper.getLevel();
        ScentManager.get(level).orElseThrow();
        CompoundTag saved = new CompoundTag();
        ((org.ladysnake.cca.api.v3.component.ComponentProvider) level).getComponentContainer().toTag(saved, level.registryAccess());
        helper.assertTrue(saved.getCompound("cardinal_components").contains("soundattract:scent"), "scent trails must be part of the level save: " + saved);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public void concealIsSoldAndFoundButNotOnTheTable(GameTestHelper helper) {
        var conceal = helper.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .getHolderOrThrow(com.example.soundattract.enchantment.ModEnchantments.CONCEAL);
        helper.assertTrue(conceal.is(EnchantmentTags.TRADEABLE) && conceal.is(EnchantmentTags.ON_RANDOM_LOOT)
                && conceal.is(EnchantmentTags.TREASURE) && !conceal.is(EnchantmentTags.IN_ENCHANTING_TABLE), "wrong Conceal sources");
        helper.succeed();
    }
}
