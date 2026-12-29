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
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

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
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains("soundattract:CamoLayers")) return 0f;
        return CamoLayer.load(tag.getList("soundattract:CamoLayers", 10).getCompound(0)).durability();
    }

    @GameTest(template = "empty")
    public void wornCamoFadesWithDamage(GameTestHelper helper) {
        Zombie zombie = zombie(helper, 0, 1.5);
        zombie.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        CamoUtil.addLayerToStack(zombie.getItemBySlot(EquipmentSlot.CHEST), mud(), EquipmentSlot.CHEST);
        float before = wornCamo(zombie.getItemBySlot(EquipmentSlot.CHEST));
        zombie.getCapability(CamouflageCapability.INSTANCE).orElseThrow(IllegalStateException::new).onDamage(zombie, 1f);
        float after = wornCamo(zombie.getItemBySlot(EquipmentSlot.CHEST));
        helper.assertTrue(before > 0 && after < before, "worn camouflage must fade: " + before + " -> " + after);
        zombie.getCapability(CamouflageCapability.INSTANCE).orElseThrow(IllegalStateException::new).onDamage(zombie, 100000f);
        helper.assertTrue(wornCamo(zombie.getItemBySlot(EquipmentSlot.CHEST)) == 0f, "heavy damage must strip worn camouflage");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public void bodyCamoSurvivesSaving(GameTestHelper helper) {
        Zombie zombie = zombie(helper, 0, 1.5);
        zombie.getCapability(CamouflageCapability.INSTANCE).orElseThrow(IllegalStateException::new).setLayers(List.of(mud()));
        Zombie loaded = zombie(helper, 0, 1.5);
        loaded.load(zombie.saveWithoutId(new CompoundTag()));
        List<CamoLayer> layers = loaded.getCapability(CamouflageCapability.INSTANCE).orElseThrow(IllegalStateException::new).getLayers();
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
}
