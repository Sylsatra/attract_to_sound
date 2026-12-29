package com.example.soundattract.perception;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.logging.LogUtils;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.FlyingAnimal;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class PerceptionProfiles extends SimpleJsonResourceReloadListener {
    public static final Set<String> CONDITIONS = Set.of("hunting", "hungry", "fleeing", "hurt_recently",
        "in_water", "flying", "on_ground", "baby");
    private static final ClassValue<java.util.Optional<java.lang.reflect.Method>> HUNGER = new ClassValue<>() {
        @Override
        protected java.util.Optional<java.lang.reflect.Method> computeValue(Class<?> type) {
            try {
                return java.util.Optional.of(type.getMethod("isHungry"));
            } catch (NoSuchMethodException missing) {
                return java.util.Optional.empty();
            }
        }
    };
    public record Perception(double horizontal, double vertical, double hearing, double smell) {}
    private record Rule(ResourceLocation id, Set<String> entities, Set<String> tags, Set<String> withoutTags, Set<String> conditions,
                        int priority, Double horizontal, Double vertical, double horizontalScale,
                        double verticalScale, double hearingScale, double smellScale) {}
    public record StateKey(Set<String> tags, boolean hunting, boolean hurtRecently, boolean baby,
                           boolean water, boolean flying, boolean ground, int dynamicTick) {}
    private record CachedSenses(StateKey state, double hearing, double smell) {}
    private static final com.github.benmanes.caffeine.cache.Cache<Mob, CachedSenses> SENSES =
        com.github.benmanes.caffeine.cache.Caffeine.newBuilder().weakKeys().maximumSize(16384).build();
    private static volatile boolean dynamic;
    private static volatile List<Rule> rules = List.of();

    public static StateKey stateKey(Mob mob) {
        return stateKey(mob, dynamic);
    }

    public static StateKey stateKey(Mob mob, boolean dynamic) {
        return new StateKey(Set.copyOf(mob.getTags()), mob.getTarget() != null && mob.getTarget().isAlive(),
            mob.getLastHurtByMob() != null && mob.tickCount - mob.getLastHurtByMobTimestamp() < 100,
            mob.isBaby(), mob.isInWater(), mob instanceof FlyingAnimal flyer && flyer.isFlying(),
            mob.onGround(), dynamic ? mob.tickCount : 0);
    }
    private static volatile Map<EntityType<?>, List<Rule>> byType = new ConcurrentHashMap<>();

    public PerceptionProfiles() {
        super(new Gson(), "perception_profiles");
    }

    static Set<String> strings(JsonElement value) {
        if (value == null || !value.isJsonArray()) return Set.of();
        var result = new java.util.HashSet<String>();
        for (var entry : value.getAsJsonArray()) result.add(entry.getAsString());
        return Set.copyOf(result);
    }

    private static double scale(com.google.gson.JsonObject json, String key) {
        double value = json.has(key) ? json.get(key).getAsDouble() : 1;
        if (!Double.isFinite(value) || value < 0.1 || value > 4) throw new IllegalArgumentException(key);
        return value;
    }

    private static Double angle(com.google.gson.JsonObject json, String key) {
        if (!json.has(key)) return null;
        double value = json.get(key).getAsDouble();
        if (!Double.isFinite(value) || value < 0 || value > 360) throw new IllegalArgumentException(key);
        return value;
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> elements, ResourceManager manager, ProfilerFiller profiler) {
        var loaded = new ArrayList<Rule>();
        elements.forEach((id, element) -> {
            try {
                var json = element.getAsJsonObject();
                var conditions = strings(json.get("conditions"));
                if (!CONDITIONS.containsAll(conditions))
                    throw new IllegalArgumentException("Unknown condition");
                loaded.add(new Rule(id, strings(json.get("entities")), strings(json.get("tags")), strings(json.get("without_tags")), conditions,
                    json.has("priority") ? json.get("priority").getAsInt() : 0,
                    angle(json, "horizontal"), angle(json, "vertical"), scale(json, "horizontal_scale"),
                    scale(json, "vertical_scale"), scale(json, "hearing_scale"), scale(json, "smell_scale")));
            } catch (RuntimeException invalid) {
                LogUtils.getLogger().warn("Invalid perception profile {}", id, invalid);
            }
        });
        loaded.sort(Comparator.comparingInt(Rule::priority).reversed().thenComparing(Rule::id));
        SENSES.invalidateAll();
        dynamic = loaded.stream().anyMatch(r -> r.conditions().contains("hungry") || r.conditions().contains("fleeing"));
        rules = List.copyOf(loaded);
        byType = new ConcurrentHashMap<>();
        com.example.soundattract.tracking.SoundTracker.invalidatePerception();
    }

    private static boolean matchesType(Rule rule, EntityType<?> type) {
        return matchesType(rule.entities(), type);
    }

    static boolean matchesType(Set<String> entities, EntityType<?> type) {
        var id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        if (entities.contains(id.toString())) return true;
        var holder = BuiltInRegistries.ENTITY_TYPE.getHolder(ResourceKey.create(Registries.ENTITY_TYPE, id));
        if (holder.isEmpty()) return false;
        for (var selector : entities) {
            if (!selector.startsWith("#")) continue;
            var tag = ResourceLocation.tryParse(selector.substring(1));
            if (tag != null && holder.get().is(TagKey.create(Registries.ENTITY_TYPE, tag))) return true;
        }
        return false;
    }

    private static boolean matchesState(Rule rule, Mob mob) {
        return matchesState(rule.tags(), rule.withoutTags(), rule.conditions(), mob);
    }

    private static boolean hungry(Mob mob) {
        var method = HUNGER.get(mob.getClass());
        if (method.isEmpty()) return false;
        try {
            return Boolean.TRUE.equals(method.get().invoke(mob));
        } catch (ReflectiveOperationException failure) {
            return false;
        }
    }

    static boolean matchesState(Set<String> tags, Set<String> withoutTags, Set<String> conditions, Mob mob) {
        if (!mob.getTags().containsAll(tags)) return false;
        if (withoutTags.stream().anyMatch(mob.getTags()::contains)) return false;
        for (var condition : conditions) {
            boolean matches = switch (condition) {
                case "hunting" -> mob.getTarget() != null && mob.getTarget().isAlive();
                case "hungry" -> hungry(mob);
                case "baby" -> mob.isBaby();
                case "fleeing" -> mob.getTags().contains("watd_fleeing") || mob.goalSelector.getAvailableGoals().stream().filter(goal -> goal.isRunning()).anyMatch(goal -> {
                    var name = goal.getGoal().getClass().getName();
                    return name.equals("com.example.fear_of_sound.ai.FearGoal")
                        || name.equals("com.example.firefearmod.ai.FireFearGoal");
                });
                case "hurt_recently" -> mob.getLastHurtByMob() != null && mob.tickCount - mob.getLastHurtByMobTimestamp() < 100;
                case "in_water" -> mob.isInWater();
                case "flying" -> mob instanceof FlyingAnimal flyer && flyer.isFlying();
                case "on_ground" -> mob.onGround();
                default -> false;
            };
            if (!matches) return false;
        }
        return true;
    }

    public static Perception resolve(Mob mob, double horizontal, double vertical) {
        if (rules.isEmpty()) return new Perception(Mth.clamp(horizontal, 0, 360), Mth.clamp(vertical, 0, 360), 1, 1);
        var candidates = byType.computeIfAbsent(mob.getType(), type -> rules.stream().filter(rule -> matchesType(rule, type)).toList());
        boolean hSet = false;
        boolean vSet = false;
        double hScale = 1, vScale = 1, hearing = 1, smell = 1;
        for (var rule : candidates) {
            if (!matchesState(rule, mob)) continue;
            if (!hSet && rule.horizontal() != null) { horizontal = rule.horizontal(); hSet = true; }
            if (!vSet && rule.vertical() != null) { vertical = rule.vertical(); vSet = true; }
            hScale = Mth.clamp(hScale * rule.horizontalScale(), 0.1, 4);
            vScale = Mth.clamp(vScale * rule.verticalScale(), 0.1, 4);
            hearing = Mth.clamp(hearing * rule.hearingScale(), 0.1, 4);
            smell = Mth.clamp(smell * rule.smellScale(), 0.1, 4);
        }
        return new Perception(Mth.clamp(horizontal * hScale, 0, 360), Mth.clamp(vertical * vScale, 0, 360), hearing, smell);
    }

    public static double hearing(Mob mob) {
        return rules.isEmpty() ? 1 : senses(mob).hearing();
    }

    public static double smell(Mob mob) {
        return rules.isEmpty() ? 1 : senses(mob).smell();
    }

    private static CachedSenses senses(Mob mob) {
        StateKey state = stateKey(mob);
        CachedSenses cached = SENSES.getIfPresent(mob);
        if (cached != null && cached.state().equals(state)) return cached;
        Perception perception = resolve(mob, 360, 360);
        cached = new CachedSenses(state, perception.hearing(), perception.smell());
        SENSES.put(mob, cached);
        return cached;
    }

}
