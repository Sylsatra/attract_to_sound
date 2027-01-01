package com.example.soundattract.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.Holder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.EmptyLevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PathNavigationRegion.class)
public abstract class PathNavigationRegionMixin {
    @Unique
    private EmptyLevelChunk soundattract$empty;

    @WrapOperation(method = "getChunk(II)Lnet/minecraft/world/level/chunk/ChunkAccess;",
            at = @At(value = "NEW", target = "(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/core/Holder;)Lnet/minecraft/world/level/chunk/EmptyLevelChunk;"))
    private EmptyLevelChunk soundattract$reuseEmptyChunk(Level level, ChunkPos pos, Holder<Biome> biome, Operation<EmptyLevelChunk> original) {
        if (soundattract$empty == null) soundattract$empty = original.call(level, pos, biome);
        return soundattract$empty;
    }
}
