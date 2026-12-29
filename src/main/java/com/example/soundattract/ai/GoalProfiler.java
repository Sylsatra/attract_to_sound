package com.example.soundattract.ai;

import com.example.soundattract.config.GoalArbitrationConfig;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.core.BlockPos;
import com.example.soundattract.platform.fml.ModList;
import com.example.soundattract.platform.registries.ForgeRegistries;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Server-thread goal profiling state. Detailed timing runs only during an operator capture. */
public final class GoalProfiler {
    private static final int MAX_METRICS = 4096;
    private static final int MAX_EVENTS = 8000;
    private static final ThreadLocal<Mob> CURRENT_MOB = new ThreadLocal<>();
    private static final ThreadLocal<WrappedGoal> CURRENT_GOAL = new ThreadLocal<>();
    private static volatile Session session;

    private GoalProfiler() {}

    public static boolean needsContext() {
        return session != null || GoalArbitrationConfig.isArbitrationActive();
    }

    public static void enterMob(Mob mob) {
        if (!needsContext()) return;
        CURRENT_GOAL.remove();
        CURRENT_MOB.set(mob);
    }

    public static void exitMob() {
        if (needsContext()) {
            CURRENT_GOAL.remove();
            CURRENT_MOB.remove();
        }
    }

    public static Mob currentMob() {
        return CURRENT_MOB.get();
    }

    public static void enterGoal(WrappedGoal goal) {
        if (session != null) CURRENT_GOAL.set(goal);
    }

    public static void exitGoal() {
        CURRENT_GOAL.remove();
    }

    public static void recordNavigation(String action, BlockPos target) {
        Session active = session;
        Mob mob = CURRENT_MOB.get();
        WrappedGoal goal = CURRENT_GOAL.get();
        if (active == null || mob == null || goal == null || !active.accepts(mob)) return;
        String detail = target == null ? "" : target.getX() + "," + target.getY() + "," + target.getZ();
        active.addEvent(mob, action, goal.getGoal().getClass().getName(), "", detail, false);
    }

    public static synchronized boolean start(UUID initiator, UUID focusEntity, String focusEntityType,
                                             int sampleEvery, int durationSeconds, boolean adaptiveYield) {
        if (session != null) return false;
        session = new Session(initiator, focusEntity, focusEntityType, Math.max(1, sampleEvery),
                Math.max(1, Math.min(600, durationSeconds)), adaptiveYield);
        return true;
    }

    public static boolean isActive() {
        return session != null;
    }

    public static int remainingSeconds() {
        Session active = session;
        return active == null ? 0 : (int) Math.max(0L, (active.deadlineNanos - System.nanoTime() + 999_999_999L) / 1_000_000_000L);
    }

    public static boolean isAdaptiveYieldFor(Mob mob) {
        Session active = session;
        return active != null && active.adaptiveYield && mob != null && active.accepts(mob);
    }

    public static long begin(WrappedGoal goal) {
        Session active = session;
        Mob mob = CURRENT_MOB.get();
        if (active == null || mob == null || !active.accepts(mob)) return 0L;
        return System.nanoTime();
    }

    public static void end(WrappedGoal wrapped, String phase, long startedAt) {
        if (startedAt == 0L) return;
        Session active = session;
        Mob mob = CURRENT_MOB.get();
        if (active == null || mob == null || !active.accepts(mob)) return;
        long elapsed = Math.max(0L, System.nanoTime() - startedAt);
        active.addMetric(mob, wrapped, phase, elapsed);
    }

    public static void recordLifecycle(WrappedGoal wrapped, String action) {
        Session active = session;
        Mob mob = CURRENT_MOB.get();
        if (active != null && mob != null && active.accepts(mob)) {
            active.addEvent(mob, action, wrapped.getGoal().getClass().getName(), "", "", false);
        }
    }

    public static void recordReplacement(WrappedGoal current, WrappedGoal candidate, boolean allowed, String action) {
        Session active = session;
        Mob mob = CURRENT_MOB.get();
        if (active != null && mob != null && active.accepts(mob)) {
            active.addEvent(mob, action,
                    current.getGoal().getClass().getName(), candidate.getGoal().getClass().getName(),
                    flags(current, candidate), allowed);
        }
    }

    public static ProfileReport stop() {
        Session finished;
        synchronized (GoalProfiler.class) {
            finished = session;
            session = null;
        }
        return finished == null ? null : finished.snapshot();
    }

    public static ProfileReport expireIfNeeded() {
        Session active = session;
        if (active == null || System.nanoTime() < active.deadlineNanos) return null;
        return stop();
    }

    private static String flags(WrappedGoal a, WrappedGoal b) {
        java.util.EnumSet<net.minecraft.world.entity.ai.goal.Goal.Flag> shared = a.getFlags().clone();
        shared.retainAll(b.getFlags());
        return shared.toString();
    }

    private static String entityType(Mob mob) {
        ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(mob.getType());
        return key == null ? "unknown" : key.toString();
    }

    private static String modId(String className) {
        String normalized = className.toLowerCase(java.util.Locale.ROOT).replace("_", "");
        if (normalized.startsWith("com.example.soundattract.")) return "soundattract";
        try {
            return ModList.get().getMods().stream()
                    .map(mod -> mod.getModId())
                    .filter(id -> normalized.contains(id.toLowerCase(java.util.Locale.ROOT).replace("_", "")))
                    .findFirst().orElse("unknown");
        } catch (Throwable ignored) {
            return "unknown";
        }
    }

    private static final class Session {
        final String startedAt = Instant.now().toString();
        final long startNanos = System.nanoTime();
        final long deadlineNanos;
        final UUID initiator;
        final UUID focusEntity;
        final String focusEntityType;
        final int sampleEvery;
        final int durationSeconds;
        final boolean adaptiveYield;
        final LinkedHashMap<MetricKey, Metric> metrics = new LinkedHashMap<>();
        final ArrayList<ProfileEvent> events = new ArrayList<>();
        long sampledMobTicks;

        Session(UUID initiator, UUID focusEntity, String focusEntityType, int sampleEvery, int durationSeconds, boolean adaptiveYield) {
            this.initiator = initiator;
            this.focusEntity = focusEntity;
            this.focusEntityType = focusEntityType;
            this.sampleEvery = sampleEvery;
            this.durationSeconds = durationSeconds;
            this.adaptiveYield = adaptiveYield;
            this.deadlineNanos = startNanos + durationSeconds * 1_000_000_000L;
        }

        boolean accepts(Mob mob) {
            if (focusEntity != null) return focusEntity.equals(mob.getUUID());
            if (focusEntityType != null && !focusEntityType.equals(entityType(mob))) return false;
            return Math.floorMod(mob.getId(), sampleEvery) == 0;
        }

        void addMetric(Mob mob, WrappedGoal wrapped, String phase, long elapsed) {
            String goalClass = wrapped.getGoal().getClass().getName();
            MetricKey key = new MetricKey(entityType(mob), mob.level().dimension().location().toString(),
                    goalClass, modId(goalClass), phase);
            Metric metric = metrics.get(key);
            if (metric == null) {
                if (metrics.size() >= MAX_METRICS) return;
                metric = new Metric(key);
                metrics.put(key, metric);
            }
            metric.add(elapsed);
            sampledMobTicks++;
        }

        void addEvent(Mob mob, String action, String first, String second, String sharedFlags, boolean allowed) {
            if (events.size() >= MAX_EVENTS) return;
            events.add(new ProfileEvent((System.nanoTime() - startNanos) / 1_000_000L,
                    action, entityType(mob), mob.level().dimension().location().toString(),
                    focusEntity == null ? "" : mob.getUUID().toString(), first, second, sharedFlags, allowed));
        }

        ProfileReport snapshot() {
            List<MetricRow> rows = metrics.values().stream().map(Metric::row).toList();
            return new ProfileReport(startedAt, initiator, (System.nanoTime() - startNanos) / 1_000_000L,
                    durationSeconds, sampleEvery, focusEntityType == null ? "*" : focusEntityType,
                    focusEntity == null ? "" : focusEntity.toString(), adaptiveYield, sampledMobTicks, rows, List.copyOf(events));
        }
    }

    private record MetricKey(String entityType, String dimension, String goalClass, String modId, String phase) {}

    private static final class Metric {
        final MetricKey key;
        final long[] histogram = new long[32];
        long count;
        long totalNanos;
        long maxNanos;

        Metric(MetricKey key) { this.key = key; }

        void add(long nanos) {
            count++;
            totalNanos += nanos;
            maxNanos = Math.max(maxNanos, nanos);
            int micros = (int) Math.min(Integer.MAX_VALUE, nanos / 1000L);
            int bucket = micros == 0 ? 0 : 32 - Integer.numberOfLeadingZeros(micros);
            histogram[Math.min(histogram.length - 1, bucket)]++;
        }

        MetricRow row() {
            long threshold = (long) Math.ceil(count * 0.95);
            long seen = 0;
            int bucket = 0;
            for (; bucket < histogram.length; bucket++) {
                seen += histogram[bucket];
                if (seen >= threshold) break;
            }
            long p95Micros = bucket <= 1 ? 1 : 1L << Math.min(30, bucket - 1);
            return new MetricRow(key.entityType(), key.dimension(), key.goalClass(), key.modId(), key.phase(),
                    count, totalNanos, count == 0 ? 0 : totalNanos / count, maxNanos, p95Micros * 1000L);
        }
    }

    public record MetricRow(String entityType, String dimension, String goalClass, String modId, String phase,
                            long calls, long totalNanos, long meanNanos, long maxNanos, long estimatedP95Nanos) {}
    public record ProfileEvent(long offsetMillis, String event, String entityType, String dimension, String entityUuid,
                               String goalClass, String otherGoalClass, String sharedFlags, boolean replacementAllowed) {}
    public record ProfileReport(String startedAt, UUID initiator, long elapsedMillis, int requestedDurationSeconds, int sampleEveryNMobs,
                                String focusEntityType, String focusEntityUuid, boolean adaptiveYield, long sampledMobGoalCalls,
                                List<MetricRow> metrics, List<ProfileEvent> events) {}
}
