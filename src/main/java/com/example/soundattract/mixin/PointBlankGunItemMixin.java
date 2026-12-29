package com.example.soundattract.mixin;

import com.example.soundattract.config.DebugLoggingConfig;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.integration.pointblank.PointBlankIntegration;
import com.vicmatskiv.pointblank.item.FireModeInstance;
import com.vicmatskiv.pointblank.item.GunItem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.UUID;

@Mixin(value = GunItem.class, priority = 1100, remap = false)
public abstract class PointBlankGunItemMixin {

    @Inject(
            method = "hitScanTarget(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;IILnet/minecraft/world/phys/HitResult;DLjava/util/List;)V",
            at = @At("HEAD"),
            remap = false
    )
    private void soundattract$onFire(Player player,
                                     ItemStack itemStack,
                                     int slotIndex,
                                     int correlationId,
                                     HitResult hitResult,
                                     double maxHitScanDistance,
                                     List<?> blockPosToDestroy,
                                     CallbackInfo ci) {
        if (!com.example.soundattract.config.SoundAttractConfig.serverReady() ||
            !com.example.soundattract.config.SoundAttractConfig.SERVER.enablePointBlankIntegration.get()) {
            return;
        }
        if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.POINT_BLANK)) {
            com.example.soundattract.config.DebugLogLimiter.info(com.example.soundattract.config.DebugLoggingConfig.Feature.POINT_BLANK, "[PBMixin] hitScanTarget hooked for {} with item {}", player, itemStack);
        }
        if (player instanceof ServerPlayer serverPlayer) {
            PointBlankIntegration.onGunShoot(serverPlayer, itemStack);
        }
    }

    @Inject(
            method = "handleClientProjectileFireRequest(Lnet/minecraft/server/level/ServerPlayer;Lcom/vicmatskiv/pointblank/item/FireModeInstance;Ljava/util/UUID;IIZDDDDDDIJ)V",
            at = @At("RETURN"),
            remap = false,
            require = 0
    )
    private void soundattract$onProjectileFire(ServerPlayer player, FireModeInstance fireModeInstance, UUID stateId,
                                               int slotIndex, int correlationId, boolean isAiming,
                                               double spawnX, double spawnY, double spawnZ,
                                               double directionX, double directionY, double directionZ,
                                               int targetEntityId, long requestSeed, CallbackInfo ci) {
        if (!SoundAttractConfig.serverReady() || !SoundAttractConfig.SERVER.enablePointBlankIntegration.get()) {
            return;
        }
        PointBlankIntegration.onGunShoot(player, player.getInventory().getItem(slotIndex));
    }

    @Inject(
            method = "handleClientReloadRequest(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/item/ItemStack;Ljava/util/UUID;ILcom/vicmatskiv/pointblank/item/FireModeInstance;)V",
            at = @At("HEAD"),
            remap = false
    )
    private void soundattract$onReloadRequest(ServerPlayer player,
                                              ItemStack itemStack,
                                              UUID clientStateId,
                                              int slotIndex,
                                              FireModeInstance fireModeInstance,
                                              CallbackInfo ci) {
        if (!com.example.soundattract.config.SoundAttractConfig.serverReady() ||
            !com.example.soundattract.config.SoundAttractConfig.SERVER.enablePointBlankIntegration.get()) {
            return;
        }
        if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.POINT_BLANK)) {
            com.example.soundattract.config.DebugLogLimiter.info(com.example.soundattract.config.DebugLoggingConfig.Feature.POINT_BLANK, "[PBMixin] handleClientReloadRequest hooked for {} with item {}", player, itemStack);
        }
        PointBlankIntegration.onGunReload(player, itemStack);
    }
}