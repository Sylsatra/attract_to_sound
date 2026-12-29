package com.example.soundattract.mixin.platform;

import com.example.soundattract.platform.common.MinecraftForge;
import com.example.soundattract.platform.event.entity.EntityJoinLevelEvent;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Environment(EnvType.CLIENT)
@Mixin(ClientLevel.class)
public abstract class ClientLevelEventsMixin {
    @Inject(method = "addEntity", at = @At("HEAD"), cancellable = true)
    private void soundattract$join(int id, Entity entity, CallbackInfo ci) {
        if (MinecraftForge.EVENT_BUS.post(new EntityJoinLevelEvent(entity, (ClientLevel) (Object) this, false))) ci.cancel();
    }
}
