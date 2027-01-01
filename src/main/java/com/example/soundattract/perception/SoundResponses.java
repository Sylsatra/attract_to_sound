package com.example.soundattract.perception;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class SoundResponses extends SimpleJsonResourceReloadListener {
    public enum Response {
        BOTH, ATTRACT, FEAR, IGNORE;

        public boolean attracts() { return this == BOTH || this == ATTRACT; }
        public boolean fears() { return this == BOTH || this == FEAR; }
    }

    public record Rule(ResourceLocation id, Set<String> entities, Set<String> tags, Set<String> withoutTags,
                       Set<String> conditions, Set<String> sounds, Set<String> prefixes, boolean allSounds, int priority,
                       Response response, double rangeScale, double weightScale) {
        boolean matchesSound(ResourceLocation sound) {
            if (allSounds) return true;
            if (sound == null) return false;
            return sounds.contains(sound.toString()) || prefixes.stream().anyMatch(sound.toString()::startsWith);
        }
    }

    public record Result(Response response, double rangeScale, double weightScale) {}

    private static final Result DEFAULT = new Result(Response.BOTH, 1, 1);
    private record CachedResponses(PerceptionProfiles.StateKey state, List<Rule> active) {}
    private static final com.github.benmanes.caffeine.cache.Cache<Mob, CachedResponses> ACTIVE =
        com.github.benmanes.caffeine.cache.Caffeine.newBuilder().weakKeys().maximumSize(16384).build();
    private static volatile boolean dynamic;
    private static volatile List<Rule> rules = List.of();
    private static volatile Map<EntityType<?>, List<Rule>> byType = new ConcurrentHashMap<>();
    private static volatile Set<String> soundIds = Set.of();
    private static volatile Set<String> soundPrefixes = Set.of();

    public SoundResponses() {
        super(new Gson(), "sound_responses");
    }

    private static double scale(com.google.gson.JsonObject json, String key) {
        double value = json.has(key) ? json.get(key).getAsDouble() : 1;
        if (!Double.isFinite(value) || value < 0.1 || value > 4) throw new IllegalArgumentException(key);
        return value;
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> elements, ResourceManager manager, ProfilerFiller profiler) {
        var loaded = new ArrayList<Rule>();
        elements.forEach((id, element) -> {
            try {
                var json = element.getAsJsonObject();
                var entities = PerceptionProfiles.strings(json.get("entities"));
                var conditions = PerceptionProfiles.strings(json.get("conditions"));
                var sounds = PerceptionProfiles.strings(json.get("sounds"));
                var prefixes = PerceptionProfiles.strings(json.get("sound_prefixes"));
                boolean allSounds = json.has("all_sounds") && json.get("all_sounds").getAsBoolean();
                if (entities.isEmpty() || sounds.isEmpty() && prefixes.isEmpty() && !allSounds
                        || !PerceptionProfiles.CONDITIONS.containsAll(conditions)
                        || sounds.stream().anyMatch(s -> ResourceLocation.tryParse(s) == null)
                        || prefixes.stream().anyMatch(s -> s.isBlank() || !s.contains(":"))) {
                    throw new IllegalArgumentException("Invalid selectors");
                }
                loaded.add(new Rule(id, entities, PerceptionProfiles.strings(json.get("tags")),
                    PerceptionProfiles.strings(json.get("without_tags")), conditions, sounds, prefixes, allSounds,
                    json.has("priority") ? json.get("priority").getAsInt() : 0,
                    Response.valueOf(json.get("response").getAsString().toUpperCase(java.util.Locale.ROOT)),
                    scale(json, "range_scale"), scale(json, "weight_scale")));
            } catch (RuntimeException invalid) {
                LogUtils.getLogger().warn("Invalid sound response {}", id, invalid);
            }
        });
        loaded.sort(Comparator.comparingInt(Rule::priority).reversed().thenComparing(Rule::id));
        ACTIVE.invalidateAll();
        dynamic = loaded.stream().anyMatch(r -> r.conditions().contains("hungry") || r.conditions().contains("fleeing"));
        rules = List.copyOf(loaded);
        soundIds = loaded.stream().flatMap(rule -> rule.sounds().stream()).collect(java.util.stream.Collectors.toUnmodifiableSet());
        soundPrefixes = loaded.stream().flatMap(rule -> rule.prefixes().stream()).collect(java.util.stream.Collectors.toUnmodifiableSet());
        byType = new ConcurrentHashMap<>();
        com.example.soundattract.tracking.SoundTracker.invalidatePerception();
    }

    public static List<Rule> active(Mob mob) {
        if (rules.isEmpty()) return List.of();
        var candidates = forType(mob.getType());
        if (candidates.isEmpty()) return List.of();
        var state = PerceptionProfiles.stateKey(mob, dynamic);
        CachedResponses cached = ACTIVE.getIfPresent(mob);
        if (cached != null && cached.state().equals(state)) return cached.active();
        var active = candidates.stream().filter(rule -> PerceptionProfiles.matchesState(
            rule.tags(), rule.withoutTags(), rule.conditions(), mob)).toList();
        ACTIVE.put(mob, new CachedResponses(state, active));
        return active;
    }

    private static List<Rule> forType(EntityType<?> type) {
        if (rules.isEmpty()) return List.of();
        return byType.computeIfAbsent(type, key -> rules.stream()
            .filter(rule -> PerceptionProfiles.matchesType(rule.entities(), key)).toList());
    }

    public static boolean hasAttractionProfile(EntityType<?> type) {
        return forType(type).stream().anyMatch(rule -> rule.response().attracts());
    }

    public static boolean hasFearProfile(EntityType<?> type) {
        return forType(type).stream().anyMatch(rule -> rule.response().fears());
    }

    public static Result resolve(List<Rule> active, ResourceLocation sound) {
        for (var rule : active) {
            if (rule.matchesSound(sound)) return new Result(rule.response(), rule.rangeScale(), rule.weightScale());
        }
        return DEFAULT;
    }

    public static double maxRange(List<Rule> active) {
        double max = 1;
        for (var rule : active) max = Math.max(max, rule.rangeScale());
        return max;
    }

    public static boolean recognizes(ResourceLocation sound) {
        if (sound == null) return false;
        String id = sound.toString();
        return soundIds.contains(id) || soundPrefixes.stream().anyMatch(id::startsWith);
    }
}
