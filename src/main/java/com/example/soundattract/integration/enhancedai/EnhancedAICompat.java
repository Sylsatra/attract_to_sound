package com.example.soundattract.integration.enhancedai;

import com.example.soundattract.config.SoundAttractConfig;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;

/** Limits for block breaking, throwing and teleporting. In the Forge version Enhanced AI can override them; it has no Fabric version. */
public class EnhancedAICompat {

    private static final int DEFAULT_MAX_Y = 256;
    private static final boolean DEFAULT_BLACKLIST_TILES = true;
    private static final boolean DEFAULT_BLACKLIST_AS_WHITELIST = false;

    private static final TagKey<Block> EMPTY_BLACKLIST = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("soundattract", "empty_block_tag"));

    public static int getMaxY() {
        return DEFAULT_MAX_Y;
    }

    public static boolean shouldBlacklistTileEntities() {
        return DEFAULT_BLACKLIST_TILES;
    }

    public static boolean isBlacklistAsWhitelist() {
        return DEFAULT_BLACKLIST_AS_WHITELIST;
    }

    public static TagKey<Block> getBlockBlacklistTag() {
        return EMPTY_BLACKLIST;
    }

    public static double getTeleportToTargetChance(Level level) {
        return SoundAttractConfig.COMMON.teleportChance.get();
    }

    public static int getTeleportCooldownTicks() {
        return SoundAttractConfig.COMMON.teleportCooldownTicks.get();
    }

    public static double getPickUpAndThrowChance(Level level) {
        return SoundAttractConfig.COMMON.pickUpChance.get();
    }

    public static int getPickUpMinDistanceToPickUp() {
        return SoundAttractConfig.COMMON.pickUpMinDistanceToPickUp.get();
    }

    public static int getPickUpMaxDistanceToThrow() {
        return SoundAttractConfig.COMMON.pickUpMaxDistanceToThrow.get();
    }

    public static double getPickUpSpeedModifier() {
        return SoundAttractConfig.COMMON.pickUpSpeedModifier.get();
    }

    public static int getPickUpCooldownTicks() {
        return SoundAttractConfig.COMMON.pickUpCooldownTicks.get();
    }
}
