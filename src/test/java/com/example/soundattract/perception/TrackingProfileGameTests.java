package com.example.soundattract.perception;

import com.example.soundattract.ai.FollowScentGoal;
import com.example.soundattract.config.MobProfile2;
import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.scents.MobSmell;
import com.example.soundattract.scents.ScentManager;
import com.example.soundattract.scents.ScentNode;
import com.example.soundattract.tracking.SoundTracker;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@GameTestHolder("soundattract_profilecheck")
@PrefixGameTestTemplate(false)
public final class TrackingProfileGameTests {
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void stateChangesInvalidateRules(GameTestHelper helper) {
        var level = helper.getLevel();
        var mob = EntityType.ZOMBIE.create(level);
        var pos = helper.absolutePos(new BlockPos(2, 2, 2));
        mob.setPos(pos.getX(), pos.getY(), pos.getZ());
        var soundPos = pos.offset(20, 0, 0);
        var dimension = level.dimension().location().toString();
        var sound = "soundattract:player_action.walking";
        var id = new ResourceLocation("soundattract", "profilecheck");
        boolean muffling = com.example.soundattract.config.SoundAttractConfig.COMMON.enableBlockMuffling.get();
        com.example.soundattract.config.SoundAttractConfig.COMMON.enableBlockMuffling.set(false);
        try {
            new PerceptionProfiles().apply(Map.of(id, JsonParser.parseString(
                "{\"entities\":[\"minecraft:zombie\"],\"tags\":[\"profile_test\"],\"hearing_scale\":2}")), null, null);
            new SoundResponses().apply(Map.of(id, JsonParser.parseString(
                "{\"entities\":[\"minecraft:zombie\"],\"tags\":[\"profile_test\"],\"all_sounds\":true,\"response\":\"ignore\"}")), null, null);
            SoundTracker.addSound(null, soundPos, dimension, 40, 2, 200, sound);
            helper.assertTrue(PerceptionProfiles.hearing(mob) == 1, "initial hearing");
            helper.assertTrue(SoundTracker.findNearestSound(mob, level, pos, mob.getEyePosition()) != null, "initial attraction");
            var neighbor = EntityType.ZOMBIE.create(level);
            var neighborPos = pos.offset((pos.getX() & 15) == 15 ? -1 : 1, 0, 0);
            neighbor.setPos(neighborPos.getX(), neighborPos.getY(), neighborPos.getZ());
            helper.assertTrue(SoundTracker.findNearestSound(neighbor, level, neighborPos, neighbor.getEyePosition()) != null,
                "neighbor detects the sound independently");
            mob.addTag("profile_test");
            helper.assertTrue(PerceptionProfiles.hearing(mob) == 2, "tag invalidates hearing");
            helper.assertTrue(SoundTracker.findNearestSound(mob, level, pos, mob.getEyePosition()) == null, "tag disables attraction");
            helper.assertTrue(SoundTracker.findNearestSound(neighbor, level, neighborPos, neighbor.getEyePosition()) != null, "neighbor profile remains independent");
            mob.removeTag("profile_test");
            helper.assertTrue(PerceptionProfiles.hearing(mob) == 1, "tag removal invalidates hearing");
            helper.assertTrue(SoundTracker.findNearestSound(mob, level, pos, mob.getEyePosition()) != null, "tag removal restores attraction");
            SoundTracker.removeSoundAt(soundPos, dimension, sound);
            helper.assertTrue(SoundTracker.findNearestSound(mob, level, pos, mob.getEyePosition()) == null, "removed sound is no longer selected");
            var replacementPos = soundPos.offset(1, 0, 0);
            SoundTracker.addSound(null, replacementPos, dimension, 40, 2, 200, sound);
            helper.assertTrue(SoundTracker.findNearestSound(mob, level, pos, mob.getEyePosition()) != null, "new sound is selected");
            SoundTracker.removeSoundAt(replacementPos, dimension, sound);
        } finally {
            com.example.soundattract.config.SoundAttractConfig.COMMON.enableBlockMuffling.set(muffling);
            new PerceptionProfiles().apply(Map.of(), null, null);
            new SoundResponses().apply(Map.of(), null, null);
            SoundTracker.removeSoundAt(soundPos, dimension, sound);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40, batch = "smell")
    public static void profilesChangeHowFarMobsSmell(GameTestHelper helper) throws ReflectiveOperationException {
        var config = SoundAttractConfig.COMMON;
        var level = helper.getLevel();
        var manager = level.getCapability(ScentManager.INSTANCE).orElseThrow(IllegalStateException::new);
        var chunk = new ChunkPos(helper.absolutePos(new BlockPos(2, 2, 2)));
        double y = helper.absolutePos(new BlockPos(2, 2, 2)).getY();
        var pos = new Vec3(chunk.getMinBlockX() + 2.5, y, chunk.getMinBlockZ() + 8.5);
        // Two chunks away: out of reach of a normal nose, and outside the chunks right around the mob.
        var node = new ScentNode(pos.subtract(20, 0, 0), level.getGameTime(), 1, UUID.randomUUID());
        double radius = config.scentDetectionRadius.get();
        var profiles = SoundAttractConfig.SPECIAL_MOB_PROFILES_CACHE;
        config.scentDetectionRadius.set(16.0);
        try {
            manager.addScentNode(node);
            new PerceptionProfiles().apply(Map.of(new ResourceLocation("soundattract", "smellcheck"), JsonParser.parseString(
                "{\"entities\":[\"minecraft:zombie\"],\"tags\":[\"smell_test\"],\"smell_scale\":2}")), null, null);
            var mob = zombie(level, pos);
            helper.assertTrue(MobSmell.range(mob) == 16 && !findsTrail(mob), "a normal zombie must not smell 20 blocks away");
            mob.addTag("smell_test");
            helper.assertTrue(MobSmell.range(mob) == 32 && findsTrail(mob), "smell_scale must let the zombie find the trail");
            helper.assertTrue(PerceptionProfiles.hearing(mob) == 1, "smell_scale must not change hearing");

            useMobProfile("{\"detection_range\":24}");
            var hound = zombie(level, pos);
            helper.assertTrue(MobSmell.range(hound) == 24 && findsTrail(hound), "detection_range must replace the configured range");
            helper.assertTrue(MobSmell.maxAge(hound) == config.scentNodeDurationTicks.get()
                    && MobSmell.ambushTicks(hound) == config.scentAmbushDurationTicks.get(), "unset fields must follow the config");
            useMobProfile("{\"node_duration_ticks\":50,\"ambush_duration_ticks\":7}");
            var fresh = zombie(level, pos);
            helper.assertTrue(MobSmell.range(fresh) == 16 && MobSmell.maxAge(fresh) == 50
                    && MobSmell.ambushTicks(fresh) == 7, "a mob profile must set how old a scent may be and how long to wait");
            useMobProfile("{\"enabled\":false}");
            var noseless = zombie(level, pos);
            noseless.addTag("smell_test");
            helper.assertTrue(MobSmell.range(noseless) == 0 && !findsTrail(noseless), "a disabled scent_config must stop smelling");
        } finally {
            config.scentDetectionRadius.set(radius);
            SoundAttractConfig.SPECIAL_MOB_PROFILES_CACHE = profiles;
            new PerceptionProfiles().apply(Map.of(), null, null);
            manager.cleanUpChunk(new ChunkPos(node.getBlockPos()), Long.MAX_VALUE / 2, 0);
        }
        helper.succeed();
    }

    private static Zombie zombie(ServerLevel level, Vec3 pos) {
        var mob = EntityType.ZOMBIE.create(level);
        mob.setPos(pos);
        return mob;
    }

    private static boolean findsTrail(Zombie mob) throws ReflectiveOperationException {
        var search = FollowScentGoal.class.getDeclaredMethod("findScentTrail");
        search.setAccessible(true);
        return (boolean) search.invoke(new FollowScentGoal(mob));
    }

    private static void useMobProfile(String scentConfig) {
        SoundAttractConfig.SPECIAL_MOB_PROFILES_CACHE = List.of(MobProfile2.CODEC.parse(JsonOps.INSTANCE,
            JsonParser.parseString("{\"scent_config\":" + scentConfig + "}")).getOrThrow(false, error -> {}));
    }
}
