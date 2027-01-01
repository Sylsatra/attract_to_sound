package com.example.soundattract.mixin.platform;

import com.example.soundattract.platform.common.MinecraftForge;
import com.example.soundattract.platform.event.entity.EntityJoinLevelEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Fabric's ENTITY_LOAD also fires on chunk status changes. */
@Mixin(PersistentEntitySectionManager.class)
public abstract class EntityJoinMixin {
    @Inject(method = "addEntity", at = @At("HEAD"), cancellable = true)
    private void soundattract$join(EntityAccess added, boolean loaded, CallbackInfoReturnable<Boolean> cir) {
        if (added instanceof Entity entity && MinecraftForge.EVENT_BUS.post(new EntityJoinLevelEvent(entity, entity.level(), loaded))) {
            cir.setReturnValue(false);
        }
    }
}
