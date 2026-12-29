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

/** Once for each entity that is added, before it is in the world. Fabric's own event also repeats when a chunk wakes up. */
@Mixin(PersistentEntitySectionManager.class)
public abstract class EntityJoinMixin {
    @Inject(method = "addEntity", at = @At("HEAD"), cancellable = true)
    private void soundattract$join(EntityAccess added, boolean loaded, CallbackInfoReturnable<Boolean> cir) {
        if (added instanceof Entity entity && MinecraftForge.EVENT_BUS.post(new EntityJoinLevelEvent(entity, entity.level(), loaded))) {
            cir.setReturnValue(false);
        }
    }
}
