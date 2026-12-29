package com.example.soundattract.mixin.platform;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.example.soundattract.platform.common.NeoForge;
import com.example.soundattract.platform.event.tick.PlayerTickEvent;
import com.example.soundattract.platform.event.entity.living.LivingDamageEvent;
import com.example.soundattract.platform.event.entity.player.PlayerInteractEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class PlayerEventsMixin {
    @Inject(method = "tick", at = @At("HEAD"))
    private void soundattract$tickStart(CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Pre((Player) (Object) this));
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void soundattract$tickEnd(CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post((Player) (Object) this));
    }

    @ModifyExpressionValue(method = "actuallyHurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getDamageAfterMagicAbsorb(Lnet/minecraft/world/damagesource/DamageSource;F)F"))
    private float soundattract$damage(float amount, DamageSource source) {
        LivingDamageEvent.Pre event = new LivingDamageEvent.Pre((Player) (Object) this, source, amount);
        NeoForge.EVENT_BUS.post(event);
        return event.getNewDamage();
    }

    @Inject(method = "interactOn", at = @At("HEAD"), cancellable = true)
    private void soundattract$interact(Entity target, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        Player player = (Player) (Object) this;
        if (!player.isSpectator()
                && NeoForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(player, player.getItemInHand(hand), target))) {
            cir.setReturnValue(InteractionResult.SUCCESS);
        }
    }
}
