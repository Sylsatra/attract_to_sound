package com.example.soundattract.camo;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.network.PacketCamoRemoval;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import com.example.soundattract.platform.api.distmarker.Dist;
import com.example.soundattract.platform.client.event.RenderLivingEvent;
import com.example.soundattract.platform.eventbus.api.SubscribeEvent;
import com.example.soundattract.platform.fml.common.EventBusSubscriber;
import com.example.soundattract.platform.network.PacketDistributor;

@EventBusSubscriber(modid = SoundAttractMod.MOD_ID, value = Dist.CLIENT)
public class CamoValidationEvents {

    @SubscribeEvent
    public static void onRenderLivingPost(RenderLivingEvent.Post event) {
        if (!(event.getEntity() instanceof Player player)) return;
        
        if (player != Minecraft.getInstance().player || player.isInvisible()) return;

        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.getType() != EquipmentSlot.Type.HUMANOID_ARMOR) continue;

            ItemStack stack = player.getItemBySlot(slot);
            if (stack.isEmpty()) continue;

            if (com.example.soundattract.util.CamoUtil.hasCustomTag(stack) && (com.example.soundattract.util.CamoUtil.getCustomTag(stack).contains("soundattract:CamoLayers") || com.example.soundattract.util.CamoUtil.getCustomTag(stack).contains("soundattract:CamoStrength"))) {
                
                if (!ArmorValidationTracker.wasSlotValidated(player, slot)) {
                    
                    PacketDistributor.sendToServer(new PacketCamoRemoval(slot));
                    com.example.soundattract.util.CamoUtil.removeCamo(stack);
                }
            }
        }
    }
}
