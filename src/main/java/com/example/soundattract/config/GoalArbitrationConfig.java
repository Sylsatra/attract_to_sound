package com.example.soundattract.config;

import com.example.soundattract.ai.GoalProfiler;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraftforge.common.ForgeConfigSpec;
import com.example.soundattract.platform.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

public final class GoalArbitrationConfig {
    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue ENABLE_PROFILE_COMMANDS;
    public static final ForgeConfigSpec.IntValue MAX_PROFILE_SECONDS;
    public static final ForgeConfigSpec.IntValue SAMPLE_EVERY_N_MOBS;
    public static final ForgeConfigSpec.BooleanValue ENABLE_ADAPTIVE_CAPTURE;
    public static final ForgeConfigSpec.BooleanValue ENABLE_YIELD_RULES;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> YIELD_RULES;
    private static final AtomicReference<List<YieldRule>> PARSED_RULES = new AtomicReference<>(List.of());
    private static volatile boolean ARBITRATION_ACTIVE;

    static {
        BUILDER.comment("Goal profiling and cooperative yielding").push("goal_arbitration");
        ENABLE_PROFILE_COMMANDS = BUILDER.comment("Allow operators to capture a bounded goal profile with /soundattract goals profile.")
                .define("enableProfileCommands", true);
        MAX_PROFILE_SECONDS = BUILDER.comment("Maximum duration for one manual profile capture.")
                .defineInRange("maxProfileSeconds", 180, 5, 600);
        SAMPLE_EVERY_N_MOBS = BUILDER.comment("Profile every Nth mob for world captures. An exact entity capture profiles that entity fully.")
                .defineInRange("sampleEveryNMobs", 4, 1, 128);
        ENABLE_ADAPTIVE_CAPTURE = BUILDER.comment("Allow the explicit start_adaptive command to make sampled Sound Attract goals yield during the diagnostic capture.")
                .define("enableAdaptiveCapture", true);
        ENABLE_YIELD_RULES = BUILDER.comment("Allow explicit goalYieldRules to make matching Sound Attract goals yield to running foreign goals.")
                .define("enableYieldRules", false);
        YIELD_RULES = BUILDER.comment("Rules use 'entity_type_or_*;sound_goal_class;foreign_goal_class;entity_uuid_or_*'. Exact classes are recommended.")
                .defineList("goalYieldRules", List.of(), value -> value instanceof String text && text.length() <= 512);
        BUILDER.pop();
        SPEC = BUILDER.build();
    }

    private GoalArbitrationConfig() {}

    public static void refreshRules() {
        try {
            if (!ENABLE_YIELD_RULES.get()) {
                PARSED_RULES.set(List.of());
                ARBITRATION_ACTIVE = false;
                return;
            }
            List<YieldRule> parsed = new ArrayList<>();
            for (String raw : YIELD_RULES.get()) {
                String[] fields = raw.split(";", -1);
                if (fields.length != 4) continue;
                try {
                    String entityType = fields[0].trim();
                    String soundGoal = fields[1].trim();
                    String foreignGoal = fields[2].trim();
                    String entityUuid = fields[3].trim();
                    if (entityType.isEmpty() || soundGoal.isEmpty() || foreignGoal.isEmpty()) continue;
                    UUID uuid = entityUuid.equals("*") ? null : UUID.fromString(entityUuid);
                    parsed.add(new YieldRule(entityType, soundGoal, foreignGoal, uuid));
                } catch (IllegalArgumentException ignored) {
                }
            }
            PARSED_RULES.set(List.copyOf(parsed));
            ARBITRATION_ACTIVE = !parsed.isEmpty();
        } catch (IllegalStateException ignored) {
            PARSED_RULES.set(List.of());
            ARBITRATION_ACTIVE = false;
        }
    }

    public static boolean isArbitrationActive() {
        return ARBITRATION_ACTIVE;
    }

    public static boolean shouldYield(Mob mob, WrappedGoal current, WrappedGoal candidate) {
        List<YieldRule> rules = PARSED_RULES.get();
        if (mob == null || current == null || candidate == null || rules.isEmpty()) return false;
        Goal currentGoal = current.getGoal();
        Goal candidateGoal = candidate.getGoal();
        boolean currentSound = isSoundAttractGoal(currentGoal);
        boolean candidateSound = isSoundAttractGoal(candidateGoal);
        if (currentSound == candidateSound) return false;
        EnumSet<Goal.Flag> currentFlags = current.getFlags();
        EnumSet<Goal.Flag> candidateFlags = candidate.getFlags();
        if (currentFlags.isEmpty() || candidateFlags.isEmpty() || java.util.Collections.disjoint(currentFlags, candidateFlags)) return false;

        String entityType = ForgeRegistries.ENTITY_TYPES.getKey(mob.getType()) == null
                ? "unknown" : ForgeRegistries.ENTITY_TYPES.getKey(mob.getType()).toString();
        String soundClass = (currentSound ? currentGoal : candidateGoal).getClass().getName();
        String foreignClass = (currentSound ? candidateGoal : currentGoal).getClass().getName();
        UUID mobUuid = mob.getUUID();
        for (YieldRule rule : rules) {
            if ((!rule.entityType().equals("*") && !rule.entityType().equals(entityType))
                    || !rule.soundGoalClass().equals(soundClass)
                    || !rule.foreignGoalClass().equals(foreignClass)
                    || (rule.entityUuid() != null && !rule.entityUuid().equals(mobUuid))) continue;
            return true;
        }
        return false;
    }

    public static boolean shouldAdaptiveYield(Mob mob, WrappedGoal current, WrappedGoal candidate) {
        if (mob == null || current == null || candidate == null || !GoalProfiler.isAdaptiveYieldFor(mob)) return false;
        if (!ENABLE_ADAPTIVE_CAPTURE.get()) return false;
        boolean currentSound = isSoundAttractGoal(current.getGoal());
        boolean candidateSound = isSoundAttractGoal(candidate.getGoal());
        if (currentSound == candidateSound) return false;
        EnumSet<Goal.Flag> currentFlags = current.getFlags();
        EnumSet<Goal.Flag> candidateFlags = candidate.getFlags();
        return !currentFlags.isEmpty() && !candidateFlags.isEmpty()
                && !java.util.Collections.disjoint(currentFlags, candidateFlags);
    }

    private static boolean isSoundAttractGoal(Goal goal) {
        return goal != null && goal.getClass().getName().startsWith("com.example.soundattract.");
    }

    private record YieldRule(String entityType, String soundGoalClass, String foreignGoalClass, UUID entityUuid) {}
}
