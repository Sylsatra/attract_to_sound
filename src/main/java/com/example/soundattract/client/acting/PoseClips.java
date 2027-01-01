package com.example.soundattract.client.acting;

import com.example.soundattract.SoundAttractMod;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;

import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Clips from assets/soundattract/animations/soundattract.animation.json, overridable per clip by resource packs.
 * Variations use the suffixes _2, _3, etc. */
public final class PoseClips implements ResourceManagerReloadListener {
    private static final ResourceLocation FILE =
            ResourceLocation.fromNamespaceAndPath(SoundAttractMod.MOD_ID, "animations/soundattract.animation.json");
    private static final List<String> MODEL_FOLDERS = List.of("optifine/cem", "emf/cem");
    private static final String PREFIX = "animation.soundattract.";
    private static final PoseClip NOTHING = PoseClip.parse(JsonParser.parseString("{\"animation_length\":1}").getAsJsonObject());

    private static final PoseClip[] NO_VARIATIONS = {NOTHING};

    private static Map<String, PoseClip[]> clips = Map.of();

    private static boolean otherAnimations;

    static boolean hasOtherAnimations() {
        return otherAnimations;
    }

    static PoseClip get(String name, int seed) {
        PoseClip[] variations = clips.getOrDefault(name, NO_VARIATIONS);
        return variations.length == 1 ? variations[0] : variations[pick(seed, variations.length)];
    }

    static int pick(int seed, int count) {
        return Math.floorMod((seed * 0x9E3779B9) >>> 15, count);
    }

    static Map<String, PoseClip[]> variations(Map<String, PoseClip> all) {
        Map<String, PoseClip[]> grouped = new HashMap<>();
        for (String name : all.keySet()) {
            List<PoseClip> variations = new ArrayList<>();
            for (PoseClip clip = all.get(name); clip != null; clip = all.get(name + "_" + (variations.size() + 1))) variations.add(clip);
            grouped.put(name, variations.toArray(PoseClip[]::new));
        }
        return grouped;
    }

    @Override
    public void onResourceManagerReload(ResourceManager manager) {
        Map<String, PoseClip> loaded = new HashMap<>();
        for (Resource resource : manager.getResourceStack(FILE)) {
            try (Reader reader = resource.openAsReader()) {
                loaded.putAll(read(JsonParser.parseReader(reader).getAsJsonObject()));
            } catch (Exception e) {
                SoundAttractMod.LOGGER.error("Cannot read {} of {}", FILE, resource.sourcePackId(), e);
            }
        }
        clips = variations(loaded);
        otherAnimations = MODEL_FOLDERS.stream()
                .anyMatch(folder -> !manager.listResources(folder, file -> file.getPath().endsWith(".jem")).isEmpty());
    }

    static Map<String, PoseClip> read(JsonObject file) {
        Map<String, PoseClip> all = new HashMap<>();
        for (Map.Entry<String, JsonElement> entry : file.getAsJsonObject("animations").entrySet()) {
            if (entry.getKey().startsWith(PREFIX)) {
                all.put(entry.getKey().substring(PREFIX.length()), PoseClip.parse(entry.getValue().getAsJsonObject()));
            }
        }
        return all;
    }
}
