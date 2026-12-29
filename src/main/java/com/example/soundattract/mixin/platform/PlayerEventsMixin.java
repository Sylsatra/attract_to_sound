package com.example.soundattract.mixin.platform;

import com.example.soundattract.platform.common.MinecraftForge;
import com.example.soundattract.platform.event.TickEvent;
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
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class PlayerEventsMixin {
    @Inject(method = "tick", at = @At("HEAD"))
    private void soundattract$tickStart(CallbackInfo ci) {
        MinecraftForge.EVENT_BUS.post(new TickEvent.PlayerTickEvent(TickEvent.Phase.START, (Player) (Object) this));
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void soundattract$tickEnd(CallbackInfo ci) {
        MinecraftForge.EVENT_BUS.post(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, (Player) (Object) this));
    }

    @ModifyVariable(method = "actuallyHurt", ordinal = 1, at = @At(value = "INVOKE", ordinal = 0, shift = At.Shift.AFTER,
            target = "Lnet/minecraft/world/entity/player/Player;setAbsorptionAmount(F)V"))
    private float soundattract$damage(float amount, DamageSource source) {
        LivingDamageEvent event = new LivingDamageEvent((Player) (Object) this, source, amount);
        MinecraftForge.EVENT_BUS.post(event);
        return event.getAmount();
    }

    @Inject(method = "interactOn", at = @At("HEAD"), cancellable = true)
    private void soundattract$interact(Entity target, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        Player player = (Player) (Object) this;
        if (!player.isSpectator()
                && MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(player, player.getItemInHand(hand), target))) {
            cir.setReturnValue(InteractionResult.SUCCESS);
        }
    }
}
