package com.example.soundattract.mixin.platform;

import com.example.soundattract.platform.common.MinecraftForge;
import com.example.soundattract.platform.event.PlayLevelSoundEvent;
import com.example.soundattract.platform.event.level.BlockEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
public abstract class ServerLevelEventsMixin {
    @Inject(method = "updateNeighborsAt", at = @At("HEAD"))
    private void soundattract$notify(BlockPos pos, Block block, CallbackInfo ci) {
        MinecraftForge.EVENT_BUS.post(new BlockEvent.NeighborNotifyEvent((ServerLevel) (Object) this, pos));
    }

    @Inject(method = "updateNeighborsAtExceptFromFacing", at = @At("HEAD"))
    private void soundattract$notify(BlockPos pos, Block block, Direction except, CallbackInfo ci) {
        MinecraftForge.EVENT_BUS.post(new BlockEvent.NeighborNotifyEvent((ServerLevel) (Object) this, pos));
    }

    @Inject(method = "playSeededSound(Lnet/minecraft/world/entity/player/Player;DDDLnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V", at = @At("HEAD"))
    private void soundattract$sound(@Nullable Player except, double x, double y, double z, Holder<SoundEvent> sound,
                                    SoundSource source, float volume, float pitch, long seed, CallbackInfo ci) {
        MinecraftForge.EVENT_BUS.post(new PlayLevelSoundEvent.AtPosition((ServerLevel) (Object) this, new Vec3(x, y, z), sound, volume));
    }

    @Inject(method = "playSeededSound(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V", at = @At("HEAD"))
    private void soundattract$sound(@Nullable Player except, Entity entity, Holder<SoundEvent> sound, SoundSource source,
                                    float volume, float pitch, long seed, CallbackInfo ci) {
        MinecraftForge.EVENT_BUS.post(new PlayLevelSoundEvent.AtEntity(entity, sound, volume));
    }
}
