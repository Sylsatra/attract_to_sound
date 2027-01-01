package com.example.soundattract.tracking;

import com.example.soundattract.integration.aeronautics.AeronauticsCompat;
import com.example.soundattract.config.DebugLoggingConfig;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

import javax.annotation.Nullable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.config.SoundOverride;
import com.example.soundattract.data.DataDrivenTags;
import com.example.soundattract.quantified.QuantifiedCacheCompat;
import com.example.soundattract.worker.WorkerScheduler.SoundCandidate;
import com.example.soundattract.worker.WorkerScheduler.SoundScoreRequest;
import com.example.soundattract.worker.WorkerScheduler.SoundScoreResult;
import com.example.soundattract.worker.WorkSchedulerManager;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.minecraft.core.registries.BuiltInRegistries;

@EventBusSubscriber(modid = SoundAttractMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public class SoundTracker {

    private static final AtomicLong SOUND_SEQUENCE = new AtomicLong(0L);
    private static final AtomicLong SOUND_VIEW_REVISION = new AtomicLong(0L);
    private static final Map<String, AtomicLong> SOUND_DIMENSION_REVISIONS = new ConcurrentHashMap<>();

    public static long getSoundSequence() {
        return SOUND_SEQUENCE.get();
    }

    public static long getSoundViewRevision() {
        return SOUND_VIEW_REVISION.get();
    }

    public static long getSoundViewRevision(String dimensionKey) {
        AtomicLong revision = dimensionKey == null ? null : SOUND_DIMENSION_REVISIONS.get(dimensionKey);
        return revision == null ? 0L : revision.get();
    }

    public static class SoundRecord {

        public final SoundEvent sound;
        public final String soundId;
        public final BlockPos pos;
        public int ticksRemaining;
        public final String dimensionKey;
        public final double range;
        public final double weight;
        public long clueSignalId;

        public SoundRecord(SoundEvent sound, String soundId, BlockPos pos, int lifetime, String dimensionKey, double range, double weight) {
            this.sound = sound;
            this.soundId = soundId;
            this.pos = pos;
            this.ticksRemaining = lifetime;
            this.dimensionKey = dimensionKey;
            this.range = range;
            this.weight = weight;
        }

        public boolean isPlayerProduced() {
            return this instanceof VirtualSoundRecord || (soundId != null && soundId.contains(":virtual#"));
        }

        public SoundRecord(SoundEvent sound, BlockPos pos, int lifetime, String dimensionKey, double range, double weight) {
            this(sound, sound != null && sound.getLocation() != null ? sound.getLocation().toString() : null, pos, lifetime, dimensionKey, range, weight);
        }
    }

    public static String buildIntegrationSoundId(ResourceLocation baseId, @Nullable String metadata) {
        if (baseId == null) {
            return metadata == null ? null : metadata.trim();
        }
        if (metadata == null || metadata.isBlank()) {
            return baseId.toString();
        }
        String trimmed = metadata.trim();
        StringBuilder sanitized = new StringBuilder(trimmed.length());
        for (int i = 0; i < trimmed.length(); i++) {
            char ch = trimmed.charAt(i);
            if (Character.isWhitespace(ch)) {
                sanitized.append('_');
                continue;
            }
            if (ch == ';' || ch == '|' || ch == ',' || ch == '#') {
                sanitized.append('/');
                continue;
            }
            sanitized.append(Character.toLowerCase(ch));
        }
        return baseId + "#" + sanitized;
    }

    @Nullable
    public static ResourceLocation extractBaseSoundLocation(@Nullable String soundId) {
        if (soundId == null || soundId.isBlank()) {
            return null;
        }
        int idx = soundId.indexOf('#');
        String base = idx >= 0 ? soundId.substring(0, idx) : soundId;
        return ResourceLocation.tryParse(base);
    }

    @Nullable
    public static String extractIntegrationMetadata(@Nullable String soundId) {
        if (soundId == null) {
            return null;
        }
        int idx = soundId.indexOf('#');
        if (idx < 0 || idx + 1 >= soundId.length()) {
            return null;
        }
        return soundId.substring(idx + 1);
    }

    public static class VirtualSoundRecord extends SoundRecord {

        public final UUID sourcePlayer;
        public final String animationClass;

        public VirtualSoundRecord(String soundId, BlockPos pos, int lifetime, String dimensionKey, double range, double weight, UUID sourcePlayer, String animationClass) {
            super(null, soundId, pos, lifetime, dimensionKey, range, weight);
            this.sourcePlayer = sourcePlayer;
            this.animationClass = animationClass;
        }
    }

    private static final class SoundSnapshot {
        final SoundEvent sound;
        final String soundId;
        final BlockPos pos;
        final int ticksRemaining;
        final String dimensionKey;
        final double range;
        final double weight;
        final long clueSignalId;
        final ResourceLocation baseSoundLocation;

        SoundSnapshot(SoundEvent sound, String soundId, BlockPos pos, int ticksRemaining, String dimensionKey,
                      double range, double weight, long clueSignalId) {
            this(sound, soundId, pos, ticksRemaining, dimensionKey, range, weight, clueSignalId,
                    extractBaseSoundLocation(soundId));
        }

        SoundSnapshot(SoundEvent sound, String soundId, BlockPos pos, int ticksRemaining, String dimensionKey,
                      double range, double weight, long clueSignalId, ResourceLocation baseSoundLocation) {
            this.sound = sound;
            this.soundId = soundId;
            this.pos = pos;
            this.ticksRemaining = ticksRemaining;
            this.dimensionKey = dimensionKey;
            this.range = range;
            this.weight = weight;
            this.clueSignalId = clueSignalId;
            this.baseSoundLocation = baseSoundLocation;
        }
    }

    private record SoundViewKey(String dimensionKey, GridKey3D center, long gameTime, long revision, int radius, List<net.minecraft.world.level.ChunkPos> extra) {}
    private record ProfileStamp(double hearing, List<com.example.soundattract.perception.SoundResponses.Rule> responses,
                                String target, boolean skipBiomass) {}
    private record PendingProfile(long token, long revision, ProfileStamp stamp) {}
    private static final AtomicLong PROFILE_SEQUENCE = new AtomicLong(-1);
    private static final Cache<AsyncKey, PendingProfile> PENDING_PROFILES = Caffeine.newBuilder().maximumSize(16384).expireAfterWrite(10, TimeUnit.SECONDS).build();
    private static final Cache<AsyncKey, ProfileStamp> RESULT_PROFILES = Caffeine.newBuilder().maximumSize(16384).expireAfterWrite(10, TimeUnit.SECONDS).build();

    public static void invalidatePerception() {
        SOUND_VIEW_REVISION.incrementAndGet();
        SOUND_DIMENSION_REVISIONS.values().forEach(AtomicLong::incrementAndGet);
        PENDING_PROFILES.invalidateAll();
        RESULT_PROFILES.invalidateAll();
        SOUND_VIEW_CACHE.invalidateAll();
        ASYNC_BEST_SOUND_BY_MOB.invalidateAll();
        ASYNC_RESULT_GAME_TIME.invalidateAll();
        ASYNC_RESULT_SOUND_REVISION.invalidateAll();
    }
    private static final Cache<SoundViewKey, List<SoundSnapshot>> SOUND_VIEW_CACHE = Caffeine.newBuilder()
            .maximumSize(4096)
            .expireAfterWrite(2, TimeUnit.SECONDS)
            .build();

    private record MuffledResult(double range, double weight, long pos) {}

    private record AsyncKey(UUID mobId, String dimensionKey) {}

    private static final List<SoundRecord> RECENT_SOUNDS = new ArrayList<>();

    private record GridKey3D(int x, int y, int z) {

    }
    private static final Map<String, Map<GridKey3D, Map<String, SoundRecord>>> SPATIAL_SOUNDS = new ConcurrentHashMap<>();
    private static final Map<String, Double> MAX_SPATIAL_RANGE = new ConcurrentHashMap<>();
    private static final Map<String, SoundRecord> LARGE_RANGE_SOUNDS = new ConcurrentHashMap<>();
    private static final Map<String, SoundRecord> SOUND_RECORDS_BY_ID = new ConcurrentHashMap<>();
    private static final Map<String, SoundRecord> SOUND_RECORDS_BY_PLACE = new ConcurrentHashMap<>();
    private static final Map<Long, SoundRecord> SOUND_RECORDS_BY_CLUE = new ConcurrentHashMap<>();
    private static final java.util.Set<SoundRecord> OVERRIDING_SOUNDS = ConcurrentHashMap.newKeySet();
    private static final java.util.Set<String> DEDUP_SET_A = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final java.util.Set<String> DEDUP_SET_B = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static java.util.Set<String> DEDUP_THIS_TICK = DEDUP_SET_A;
    private static java.util.Set<String> DEDUP_LAST_TICK = DEDUP_SET_B;

    private static GridKey3D gridKey(BlockPos pos) {
        int x = pos.getX() >> 4;
        int y = pos.getY() >> 4;
        int z = pos.getZ() >> 4;
        return new GridKey3D(x, y, z);
    }

    private static String recordKey(String dimensionKey, String soundId) {
        return String.valueOf(dimensionKey) + "|" + String.valueOf(soundId);
    }

    private static String recordKey(SoundRecord record) {
        return record == null ? "null|null" : recordKey(record.dimensionKey, record.soundId);
    }

    private static String storageKey(String dimensionKey, String soundId, long pos) {
        return recordKey(dimensionKey, soundId) + "|" + pos;
    }

    private static String storageKey(SoundRecord record) {
        return storageKey(record.dimensionKey, record.soundId, record.pos.asLong());
    }

    private static final ReadWriteLock lock = new ReentrantReadWriteLock();
    private static final Lock readLock = lock.readLock();
    private static final Lock writeLock = lock.writeLock();
    private static final double LARGE_SOUND_RANGE_THRESHOLD = 64.0;
    private static final int MAX_SYNC_CANDIDATES = 24;


    private static final int MAX_RUNTIME_SOUNDS_TRACKED = 65536;

    private static int maxTrackedSounds() {
        try {
            return Math.min(MAX_RUNTIME_SOUNDS_TRACKED,
                    Math.max(1, SoundAttractConfig.COMMON.maxSoundsTracked.get()));
        } catch (Throwable ignored) {
            return 4096;
        }
    }

    private static int dedupSetLimit() {
        try {
            return Math.max(1024, Math.min(16384, SoundAttractConfig.COMMON.maxSoundsTracked.get() * 4));
        } catch (Throwable ignored) {
            return 4096;
        }
    }

    private static void capDedupSet(java.util.Set<String> set) {
        int limit = dedupSetLimit();
        int excess = set.size() - limit;
        if (excess <= 0) {
            return;
        }
        Iterator<String> iterator = set.iterator();
        while (excess-- > 0 && iterator.hasNext()) {
            iterator.next();
            iterator.remove();
        }
    }

    private static void addRecordToCollections(SoundRecord r) {
        if (r.range > LARGE_SOUND_RANGE_THRESHOLD) {
            LARGE_RANGE_SOUNDS.put(storageKey(r), r);
        } else {
            MAX_SPATIAL_RANGE.merge(r.dimensionKey, r.range, Math::max);
            SPATIAL_SOUNDS.computeIfAbsent(r.dimensionKey, k -> new ConcurrentHashMap<>())
                .computeIfAbsent(gridKey(r.pos), k -> new ConcurrentHashMap<>()).put(storageKey(r), r);
        }
        SOUND_RECORDS_BY_ID.put(recordKey(r), r);
        SOUND_RECORDS_BY_PLACE.put(storageKey(r), r);
        if (overridesTargets(r.weight)) OVERRIDING_SOUNDS.add(r);
        SOUND_VIEW_REVISION.incrementAndGet();
        SOUND_DIMENSION_REVISIONS.computeIfAbsent(r.dimensionKey, ignored -> new AtomicLong()).incrementAndGet();
        r.clueSignalId = com.example.soundattract.ai.ClueDirector.onSoundAccepted(
                r.dimensionKey, r.pos, r.ticksRemaining, r.range, r.weight, null);
        if (r.clueSignalId != 0L) SOUND_RECORDS_BY_CLUE.put(r.clueSignalId, r);
    }

    public static boolean isLiveClueEvidence(long clueSignalId, String dimensionKey, BlockPos position) {
        if (clueSignalId == 0L || dimensionKey == null || position == null) return false;
        SoundRecord record = SOUND_RECORDS_BY_CLUE.get(clueSignalId);
        return record != null && record.clueSignalId == clueSignalId && record.ticksRemaining > 0
                && dimensionKey.equals(record.dimensionKey) && position.equals(record.pos)
                && SOUND_RECORDS_BY_PLACE.get(storageKey(record)) == record;
    }

    public static SoundRecord getLiveClueEvidence(long clueSignalId, String dimensionKey, BlockPos position) {
        if (!isLiveClueEvidence(clueSignalId, dimensionKey, position)) return null;
        return SOUND_RECORDS_BY_CLUE.get(clueSignalId);
    }

    public static SoundRecord getLiveClueEvidence(SoundRecord candidate) {
        if (candidate == null || candidate.soundId == null || candidate.pos == null) return null;
        SoundRecord live = candidate.dimensionKey == null ? null : SOUND_RECORDS_BY_PLACE.get(storageKey(candidate));
        return live != null && live.ticksRemaining > 0 && live.pos.equals(candidate.pos)
                && live.dimensionKey.equals(candidate.dimensionKey) ? live : null;
    }

    public static SoundRecord getLiveRecord(SoundRecord candidate) {
        if (candidate == null || candidate.soundId == null || candidate.pos == null) return null;
        SoundRecord live = candidate.dimensionKey == null ? null : SOUND_RECORDS_BY_PLACE.get(storageKey(candidate));
        return live != null && live.ticksRemaining > 0 && live.pos.equals(candidate.pos)
                && live.dimensionKey.equals(candidate.dimensionKey) ? live : null;
    }

    private static void removeRecordFromCollections(SoundRecord r) {
        if (r.clueSignalId != 0L) {
            SOUND_RECORDS_BY_CLUE.remove(r.clueSignalId, r);
            net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            ResourceLocation dimension = ResourceLocation.tryParse(r.dimensionKey);
            if (server != null && dimension != null) {
                net.minecraft.server.level.ServerLevel level = server.getLevel(net.minecraft.resources.ResourceKey.create(
                        net.minecraft.core.registries.Registries.DIMENSION, dimension));
                if (level != null) {
                    com.example.soundattract.ai.ClueDirector.onClueRemoved(level,
                            com.example.soundattract.ai.ClueDirector.Type.SOUND, r.pos, r.clueSignalId);
                }
            }
            r.clueSignalId = 0L;
        }
        if (r.range > LARGE_SOUND_RANGE_THRESHOLD) {
            LARGE_RANGE_SOUNDS.remove(storageKey(r), r);
        } else {
            Map<GridKey3D, Map<String, SoundRecord>> dimMap = SPATIAL_SOUNDS.get(r.dimensionKey);
            if (dimMap != null) {
                Map<String, SoundRecord> gridCell = dimMap.get(gridKey(r.pos));
                if (gridCell != null) {
                    gridCell.remove(storageKey(r), r);
                    if (gridCell.isEmpty()) {



                        dimMap.remove(gridKey(r.pos), gridCell);
                    }
                }
                if (dimMap.isEmpty()) {
                    SPATIAL_SOUNDS.remove(r.dimensionKey, dimMap);
                }
            }
        }
        SOUND_RECORDS_BY_ID.remove(recordKey(r), r);
        SOUND_RECORDS_BY_PLACE.remove(storageKey(r), r);
        OVERRIDING_SOUNDS.remove(r);
        SOUND_VIEW_REVISION.incrementAndGet();
        SOUND_DIMENSION_REVISIONS.computeIfAbsent(r.dimensionKey, ignored -> new AtomicLong()).incrementAndGet();
    }

    private static List<SoundSnapshot> getSoundSnapshotView(Level level, String dimensionKey, BlockPos pos,
                                                            @Nullable java.util.Collection<net.minecraft.world.level.ChunkPos> additionalChunks, int radius) {
        SoundViewKey key = new SoundViewKey(dimensionKey, gridKey(pos), level.getGameTime(), SOUND_VIEW_REVISION.get(), radius, additionalChunks == null || additionalChunks.isEmpty() ? List.of() : List.copyOf(additionalChunks));
        List<SoundSnapshot> cached = SOUND_VIEW_CACHE.getIfPresent(key);
        if (cached != null) return cached;
        List<SoundRecord> nearby = getNearbySounds(level, dimensionKey, pos, additionalChunks, radius);
        List<SoundSnapshot> snapshots = new ArrayList<>(nearby.size());
        for (SoundRecord record : nearby) {
            if (record != null && record.pos != null) {
                snapshots.add(new SoundSnapshot(record.sound, record.soundId, record.pos, record.ticksRemaining,
                        record.dimensionKey, record.range, record.weight, record.clueSignalId));
            }
        }
        List<SoundSnapshot> result = List.copyOf(snapshots);
        SOUND_VIEW_CACHE.put(key, result);
        return result;
    }

    public static List<SoundRecord> getNearbySounds(Level level, String dim, BlockPos pos, @Nullable java.util.Collection<net.minecraft.world.level.ChunkPos> additionalChunks) {
        return getNearbySounds(level, dim, pos, additionalChunks, 16);
    }

    private static boolean cellWithinRadius(GridKey3D center, GridKey3D cell, int radius) {
        long dx = Math.max(0, Math.abs((long) center.x() - cell.x()) - 1) * 16;
        long dy = Math.max(0, Math.abs((long) center.y() - cell.y()) - 1) * 16;
        long dz = Math.max(0, Math.abs((long) center.z() - cell.z()) - 1) * 16;
        return dx * dx + dy * dy + dz * dz <= (long) radius * radius;
    }

    private static List<SoundRecord> getNearbySounds(Level level, String dim, BlockPos pos, @Nullable java.util.Collection<net.minecraft.world.level.ChunkPos> additionalChunks, int radius) {
        if (level == null || dim == null || pos == null) {
            return java.util.Collections.emptyList();
        }
        List<SoundRecord> result = new ArrayList<>();
        readLock.lock();
        try {
            Map<GridKey3D, Map<String, SoundRecord>> dimMap = SPATIAL_SOUNDS.get(dim);
            if (dimMap != null && radius > 16) {
                var center = gridKey(pos);
                int cells = (radius + 15) / 16;
                int minX = center.x() - cells, maxX = center.x() + cells;
                int minY = center.y() - cells, maxY = center.y() + cells;
                int minZ = center.z() - cells, maxZ = center.z() + cells;
                long volume = (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
                if (dimMap.size() <= volume) {
                    dimMap.forEach((key, records) -> {
                        if (key.x() >= minX && key.x() <= maxX && key.y() >= minY && key.y() <= maxY
                            && key.z() >= minZ && key.z() <= maxZ && cellWithinRadius(center, key, radius)) result.addAll(records.values());
                    });
                } else {
                    for (int x = minX; x <= maxX; x++) for (int y = minY; y <= maxY; y++)
                        for (int z = minZ; z <= maxZ; z++) {
                            var cell = new GridKey3D(x, y, z);
                            if (!cellWithinRadius(center, cell, radius)) continue;
                            var records = dimMap.get(cell);
                            if (records != null) result.addAll(records.values());
                        }
                }
            } else if (dimMap != null) {
                GridKey3D centerKey = gridKey(pos);
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            GridKey3D neighborKey = new GridKey3D(
                                    centerKey.x() + dx,
                                    centerKey.y() + dy,
                                    centerKey.z() + dz);
                            Map<String, SoundRecord> list = dimMap.get(neighborKey);
                            if (list != null) {
                                result.addAll(list.values());
                            }
                        }
                    }
                }
            }
            for (SoundRecord r : LARGE_RANGE_SOUNDS.values()) {
                if (r.dimensionKey.equals(dim)) {
                    result.add(r);
                }
            }
            return result;
        } finally {
            readLock.unlock();
        }
    }


    public static List<SoundRecord> getNearbySounds(Level level, BlockPos pos, double range) {
        if (level == null || pos == null) return java.util.Collections.emptyList();

        List<SoundRecord> all = getNearbySounds(level, level.dimension().location().toString(), pos, null);
        double rangeSq = range * range;

        return all.stream()
                .filter(r -> r.pos.distSqr(pos) <= rangeSq)
                .toList();
    }

    public static void addSound(SoundEvent se,
            BlockPos pos,
            String dimensionKey,
            double range,
            double weight,
            int lifetime,
            String explicitSoundId) {

        if (pos == null || dimensionKey == null) {
            return;
        }

        String soundIdToUse = explicitSoundId;
        if (soundIdToUse == null && se != null && se.getLocation() != null) {
            soundIdToUse = se.getLocation().toString();
        }

        if (soundIdToUse == null || soundIdToUse.isBlank()) {
            return;
        }

        if (se == null && soundIdToUse.startsWith("pointblank:")) {
            weight *= 2.0;
        }

        ResourceLocation loc = extractBaseSoundLocation(soundIdToUse);

        if (!SoundAttractConfig.SOUND_ID_WHITELIST_CACHE.isEmpty()
                && !com.example.soundattract.perception.SoundResponses.recognizes(loc)
                && (loc == null || !SoundAttractConfig.SOUND_ID_WHITELIST_CACHE.contains(loc))) {
            return;
        }
        writeLock.lock();
        try {
            String dedupKey = null;
            if (soundIdToUse != null && pos != null && dimensionKey != null) {
                dedupKey = dimensionKey + "|" + soundIdToUse + "|" + pos.asLong();
                if (DEDUP_THIS_TICK.contains(dedupKey) || DEDUP_LAST_TICK.contains(dedupKey)) {
                    return;
                }
                DEDUP_THIS_TICK.add(dedupKey);
                capDedupSet(DEDUP_THIS_TICK);
            }
            for (Iterator<SoundRecord> it = RECENT_SOUNDS.iterator(); it.hasNext();) {
                SoundRecord existing = it.next();
                if (existing.dimensionKey.equals(dimensionKey)
                        && existing.pos.equals(pos)
                        && Objects.equals(existing.soundId, soundIdToUse)) {
                    if (existing.weight >= weight) {
                        return;
                    }
                    it.remove();
                    removeRecordFromCollections(existing);
                    break;
                }
            }

            int cap = maxTrackedSounds();
            if (RECENT_SOUNDS.size() >= cap) {
                SoundRecord worstRecord = null;
                int worstRecordIndex = -1;
                double minMetric = Double.MAX_VALUE;
                for (int i = 0; i < RECENT_SOUNDS.size(); i++) {
                    SoundRecord current = RECENT_SOUNDS.get(i);
                    double currentMetric = current.weight + (current.range / 1000.0);
                    if (currentMetric < minMetric) {
                        minMetric = currentMetric;
                        worstRecord = current;
                        worstRecordIndex = i;
                    }
                }
                double newMetric = weight + (range / 1000.0);
                if (worstRecord != null && newMetric > minMetric) {
                    RECENT_SOUNDS.remove(worstRecordIndex);
                    removeRecordFromCollections(worstRecord);
                } else {
                    return;
                }
            }
            SoundRecord record = new SoundRecord(se, soundIdToUse, pos, lifetime, dimensionKey, range, weight);
            RECENT_SOUNDS.add(record);
            addRecordToCollections(record);
            SOUND_SEQUENCE.incrementAndGet();

            if (net.neoforged.fml.ModList.get().isLoaded("spore")) {
                try {
                    com.example.soundattract.integration.spore.BiomassSoundSystem.recordBiomassSound(
                        net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer().getLevel(
                            net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                            net.minecraft.resources.ResourceLocation.parse(dimensionKey))),
                        pos, weight);
                } catch (Exception ignored) {}
            }
        } finally {
            writeLock.unlock();
        }
    }

    public static boolean overridesTargets(double weight) {
        double threshold = SoundAttractConfig.COMMON.highSoundWeightTargetOverride.get();
        return threshold > 0 && weight >= threshold;
    }

    public static boolean isOverridingSoundInRange(Mob mob) {
        if (OVERRIDING_SOUNDS.isEmpty()) return false;
        String dimension = mob.level().dimension().location().toString();
        for (SoundRecord sound : OVERRIDING_SOUNDS) {
            if (overridesTargets(sound.weight) && sound.dimensionKey.equals(dimension)
                    && sound.pos.distToCenterSqr(mob.position()) <= sound.range * sound.range) return true;
        }
        return false;
    }

    public static void tick() {
        writeLock.lock();
        try {
            Iterator<SoundRecord> iter = RECENT_SOUNDS.iterator();
            while (iter.hasNext()) {
                SoundRecord r = iter.next();
                r.ticksRemaining--;
                if (r.ticksRemaining <= 0) {
                    iter.remove();
                    removeRecordFromCollections(r);
                }
            }
            java.util.Set<String> previous = DEDUP_THIS_TICK;
            DEDUP_THIS_TICK = DEDUP_LAST_TICK;
            DEDUP_LAST_TICK = previous;
            DEDUP_THIS_TICK.clear();
        } finally {
            writeLock.unlock();
        }
    }

    public static void addSound(SoundEvent se, BlockPos pos, String dimensionKey, double range, double weight, int lifetime) {
        addSound(se, pos, dimensionKey, range, weight, lifetime, null);
    }

    public static void addSound(SoundEvent se, BlockPos pos, String dimensionKey) {
        int lifetime = SoundAttractConfig.COMMON.soundLifetimeTicks.get();
        addSound(se, pos, dimensionKey, 16.0, 1.0, lifetime);
    }

    public static void addVirtualSound(BlockPos pos, String dimensionKey, double range, double weight, int lifetime, UUID sourcePlayer, String animationClass) {
        if (pos == null || dimensionKey == null) {
            return;
        }
        writeLock.lock();
        try {
            RECENT_SOUNDS.removeIf(r -> {
                boolean shouldRemove = r.pos.equals(pos) && r.dimensionKey.equals(dimensionKey) && r.weight < weight;
                if (shouldRemove) {
                    removeRecordFromCollections(r);
                }
                return shouldRemove;
            });

            boolean strongerOrEqualExists = RECENT_SOUNDS.stream().anyMatch(r -> r.pos.equals(pos) && r.dimensionKey.equals(dimensionKey) && r.weight >= weight);

            if (!strongerOrEqualExists) {
                if (!makeRoomForVirtualSound(range, weight)) {
                    return;
                }
                String virtualId = "soundattract:virtual#"
                    + (sourcePlayer != null ? sourcePlayer.toString() : "unknown")
                    + "/" + (animationClass != null ? animationClass : "unknown")
                    + "/" + pos.asLong();
                VirtualSoundRecord record = new VirtualSoundRecord(virtualId, pos, lifetime, dimensionKey, range, weight, sourcePlayer, animationClass);
                RECENT_SOUNDS.add(record);
                addRecordToCollections(record);
            }
        } finally {
            writeLock.unlock();
        }
    }

    public static void removeSoundAt(BlockPos pos, String dimensionKey) {
        removeSoundAt(pos, dimensionKey, null);
    }

    public static void removeSoundAt(BlockPos pos, String dimensionKey, @Nullable String soundId) {
        writeLock.lock();
        try {
            Iterator<SoundRecord> iter = RECENT_SOUNDS.iterator();
            while (iter.hasNext()) {
                SoundRecord r = iter.next();
                if (r.pos.equals(pos) && r.dimensionKey.equals(dimensionKey)
                        && (soundId == null || Objects.equals(r.soundId, soundId))) {
                    iter.remove();
                    removeRecordFromCollections(r);
                    break;
                }
            }
        } finally {
            writeLock.unlock();
        }
    }

    private static class RaycastCacheKey {

        public final BlockPos mobPos;
        public final BlockPos soundPos;
        public final String soundId;
        public final String dimensionKey;
        public final long rangeBits;
        public final long weightBits;
        public final long gameTime;
        public final boolean skipBiomassMuffle;

        public RaycastCacheKey(BlockPos mobPos, BlockPos soundPos, String soundId, String dimensionKey,
                               double initialRange, double initialWeight, long gameTime, boolean skipBiomassMuffle) {
            this.mobPos = mobPos;
            this.soundPos = soundPos;
            this.soundId = soundId;
            this.dimensionKey = dimensionKey;
            this.rangeBits = Double.doubleToLongBits(initialRange);
            this.weightBits = Double.doubleToLongBits(initialWeight);
            this.gameTime = gameTime;
            this.skipBiomassMuffle = skipBiomassMuffle;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof RaycastCacheKey other)) {
                return false;
            }
            return java.util.Objects.equals(mobPos, other.mobPos)
                && java.util.Objects.equals(soundPos, other.soundPos)
                && java.util.Objects.equals(soundId, other.soundId)
                && java.util.Objects.equals(dimensionKey, other.dimensionKey)
                && rangeBits == other.rangeBits && weightBits == other.weightBits
                && gameTime == other.gameTime && skipBiomassMuffle == other.skipBiomassMuffle;
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(mobPos, soundPos, soundId, dimensionKey,
                    rangeBits, weightBits, gameTime, skipBiomassMuffle);
        }
    }
    private static final Map<RaycastCacheKey, double[]> RAYCAST_CACHE = new ConcurrentHashMap<>();
    private static volatile long raycastCacheTick = Long.MIN_VALUE;

    private static void rememberMuffling(RaycastCacheKey key, double[] result, int maxEntries) {
        if (RAYCAST_CACHE.size() < maxEntries) RAYCAST_CACHE.put(key, result);
    }

    private static final double NO_MUFFLING_RANGE = 1.0;
    private static final double NO_MUFFLING_WEIGHT = 1.0;

    private static final Cache<AsyncKey, String> ASYNC_BEST_SOUND_BY_MOB = asyncCache();
    private static final Cache<AsyncKey, Double> ASYNC_BEST_SOUND_RANGE = asyncCache();
    private static final Cache<AsyncKey, Double> ASYNC_BEST_SOUND_WEIGHT = asyncCache();
    private static final Cache<AsyncKey, Long> ASYNC_RESULT_GAME_TIME = asyncCache();
    private static final Cache<AsyncKey, Long> ASYNC_RESULT_SOUND_REVISION = asyncCache();
    private static final Cache<AsyncKey, Long> LAST_SUBMIT_GAME_TIME = asyncCache();
    private static final Cache<AsyncKey, Integer> LAST_CANDIDATE_HASH = asyncCache();
    private static final Cache<AsyncKey, Map<String, MuffledResult>> ASYNC_MUFFLED_BY_MOB = asyncCache();

    private static <T> Cache<AsyncKey, T> asyncCache() {
        return Caffeine.newBuilder()
                .maximumSize(8192)
                .expireAfterAccess(2, TimeUnit.MINUTES)
                .build();
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (!(event.getLevel() instanceof net.minecraft.server.level.ServerLevel level)) {
            return;
        }
        String dimension = level.dimension().location().toString();
        writeLock.lock();
        try {
            MAX_SPATIAL_RANGE.remove(dimension);
            RECENT_SOUNDS.removeIf(record -> {
                if (!dimension.equals(record.dimensionKey)) {
                    return false;
                }
                removeRecordFromCollections(record);
                return true;
            });
            DEDUP_SET_A.removeIf(key -> key.startsWith(dimension + "|"));
            DEDUP_SET_B.removeIf(key -> key.startsWith(dimension + "|"));
            ASYNC_BEST_SOUND_BY_MOB.asMap().keySet().removeIf(key -> dimension.equals(key.dimensionKey()));
            ASYNC_BEST_SOUND_RANGE.asMap().keySet().removeIf(key -> dimension.equals(key.dimensionKey()));
            ASYNC_BEST_SOUND_WEIGHT.asMap().keySet().removeIf(key -> dimension.equals(key.dimensionKey()));
            ASYNC_RESULT_GAME_TIME.asMap().keySet().removeIf(key -> dimension.equals(key.dimensionKey()));
            ASYNC_RESULT_SOUND_REVISION.asMap().keySet().removeIf(key -> dimension.equals(key.dimensionKey()));
            LAST_SUBMIT_GAME_TIME.asMap().keySet().removeIf(key -> dimension.equals(key.dimensionKey()));
            LAST_CANDIDATE_HASH.asMap().keySet().removeIf(key -> dimension.equals(key.dimensionKey()));
            ASYNC_MUFFLED_BY_MOB.asMap().keySet().removeIf(key -> dimension.equals(key.dimensionKey()));
        } finally {
            writeLock.unlock();
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        writeLock.lock();
        try {
            PENDING_PROFILES.invalidateAll();
            RESULT_PROFILES.invalidateAll();
            RECENT_SOUNDS.clear();
            SPATIAL_SOUNDS.clear();
            MAX_SPATIAL_RANGE.clear();
            LARGE_RANGE_SOUNDS.clear();
            SOUND_RECORDS_BY_ID.clear();
            SOUND_RECORDS_BY_PLACE.clear();
            OVERRIDING_SOUNDS.clear();
            SOUND_RECORDS_BY_CLUE.clear();
            DEDUP_SET_A.clear();
            DEDUP_SET_B.clear();
            RAYCAST_CACHE.clear();
            SOUND_VIEW_CACHE.invalidateAll();
            ASYNC_BEST_SOUND_BY_MOB.invalidateAll();
            ASYNC_BEST_SOUND_RANGE.invalidateAll();
            ASYNC_BEST_SOUND_WEIGHT.invalidateAll();
            ASYNC_RESULT_GAME_TIME.invalidateAll();
            ASYNC_RESULT_SOUND_REVISION.invalidateAll();
            LAST_SUBMIT_GAME_TIME.invalidateAll();
            LAST_CANDIDATE_HASH.invalidateAll();
            ASYNC_MUFFLED_BY_MOB.invalidateAll();
            SOUND_SEQUENCE.set(0L);
            SOUND_DIMENSION_REVISIONS.clear();
        } finally {
            writeLock.unlock();
        }
    }

    private static boolean makeRoomForVirtualSound(double range, double weight) {
        int cap;
        try {
            cap = maxTrackedSounds();
        } catch (Throwable ignored) {
            cap = 4096;
        }
        if (RECENT_SOUNDS.size() < cap) {
            return true;
        }
        SoundRecord worst = null;
        double worstMetric = Double.MAX_VALUE;
        for (SoundRecord current : RECENT_SOUNDS) {
            double metric = current.weight + current.range / 1000.0;
            if (metric < worstMetric) {
                worstMetric = metric;
                worst = current;
            }
        }
        double newMetric = weight + range / 1000.0;
        if (worst == null || newMetric <= worstMetric) {
            return false;
        }
        RECENT_SOUNDS.remove(worst);
        removeRecordFromCollections(worst);
        return true;
    }

    private static void drainAsyncSoundScores(Level level) {
        try {
            List<SoundScoreResult> results = WorkSchedulerManager.get().drainSoundScoreResults();
            if (results == null || results.isEmpty()) return;
            for (SoundScoreResult r : results) {
                if (r == null || r.mobUuid() == null) continue;
                if (r.soundId() != null && r.dimensionKey() != null) {
                    long nowGameTime = gameTimeForDimension(level, r.dimensionKey());
                    if (nowGameTime == Long.MIN_VALUE) {
                        continue;
                    }
                    long currentRevision = getSoundViewRevision(r.dimensionKey());
                    AsyncKey key = new AsyncKey(r.mobUuid(), r.dimensionKey());
                    ProfileStamp stamp = null;
                    if (r.soundRevision() < -1) {
                        PendingProfile pending = PENDING_PROFILES.getIfPresent(key);
                        if (pending == null || pending.token() != r.soundRevision() || pending.revision() != currentRevision) continue;
                        stamp = pending.stamp();
                    } else if (r.soundRevision() != currentRevision) continue;
                    if (stamp == null) RESULT_PROFILES.invalidate(key);
                    else RESULT_PROFILES.put(key, stamp);
                    ASYNC_BEST_SOUND_BY_MOB.put(key, r.soundId());
                    ASYNC_RESULT_GAME_TIME.put(key, nowGameTime);
                    ASYNC_RESULT_SOUND_REVISION.put(key, currentRevision);
                    Map<String, MuffledResult> muffled = ASYNC_MUFFLED_BY_MOB.getIfPresent(key);
                    if (muffled != null) {
                        MuffledResult result = muffled.get(r.soundId());
                        if (result != null) {
                            ASYNC_BEST_SOUND_RANGE.put(key, result.range());
                            ASYNC_BEST_SOUND_WEIGHT.put(key, result.weight());
                        }
                    }
                }
            }
        } catch (Throwable t) {
            if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.SOUND_TRACKING)) {
                SoundAttractMod.LOGGER.error("[SoundTracker] drainAsyncSoundScores failed", t);
            }
        }
    }

    private static long gameTimeForDimension(Level fallback, String dimensionKey) {
        if (dimensionKey == null) {
            return Long.MIN_VALUE;
        }
        if (fallback != null && dimensionKey.equals(fallback.dimension().location().toString())) {
            return fallback.getGameTime();
        }
        try {
            ResourceLocation location = ResourceLocation.tryParse(dimensionKey);
            net.minecraft.server.MinecraftServer server =
                    net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            if (location == null || server == null) {
                return Long.MIN_VALUE;
            }
            net.minecraft.server.level.ServerLevel target = server.getLevel(
                    net.minecraft.resources.ResourceKey.create(
                            net.minecraft.core.registries.Registries.DIMENSION, location));
            return target == null ? Long.MIN_VALUE : target.getGameTime();
        } catch (Throwable ignored) {
            return Long.MIN_VALUE;
        }
    }

    public static double[] applyBlockMuffling(Level level, BlockPos src, BlockPos dst, double origRange, double origWeight, String soundId, boolean skipBiomassMuffle) {
        if (level == null || src == null || dst == null) {
            return new double[]{origRange, origWeight};
        }
        if (!SoundAttractConfig.COMMON.enableBlockMuffling.get()) {
            return new double[]{origRange, origWeight};
        }

        boolean useCache = SoundAttractConfig.COMMON.enableRaycastCache.get();
        long raycastTtl = SoundAttractConfig.COMMON.raycastCacheTtlTicks.get();
        int raycastMax = SoundAttractConfig.COMMON.raycastCacheMaxEntries.get();
        String dimensionKey = level.dimension().location().toString();

        long gameTime = level.getGameTime();
        RaycastCacheKey cacheKey = useCache ? new RaycastCacheKey(dst, src, soundId, dimensionKey,
                origRange, origWeight, gameTime, skipBiomassMuffle) : null;
        if (useCache && cacheKey != null) {
            if (raycastCacheTick != gameTime) {
                raycastCacheTick = gameTime;
                RAYCAST_CACHE.clear();
            }
            double[] existing = RAYCAST_CACHE.get(cacheKey);
            if (existing != null) return existing;
        }

        if (useCache && QuantifiedCacheCompat.isUsable()) {
            String key = new StringBuilder(128)
                .append(dimensionKey).append('|')
                .append(soundId).append('|')
                .append(Double.toHexString(origRange)).append('|')
                .append(Double.toHexString(origWeight)).append('|')
                .append(skipBiomassMuffle).append('|').append(gameTime).append('|')
                .append(dst.getX()).append(',').append(dst.getY()).append(',').append(dst.getZ()).append('|')
                .append(src.getX()).append(',').append(src.getY()).append(',').append(src.getZ())
                .toString();

            double[] result = QuantifiedCacheCompat.getCached(
                "soundattract_raycast_muffling",
                key,
                () -> computeBlockMuffling(level, src, dst, origRange, origWeight, soundId, skipBiomassMuffle),
                raycastTtl,
                raycastMax
            );
            if (result != null && cacheKey != null) {
                rememberMuffling(cacheKey, result, raycastMax);
            }
            return result != null ? result : new double[]{origRange, origWeight};
        }

        double[] finalResult = computeBlockMuffling(level, src, dst, origRange, origWeight, soundId, skipBiomassMuffle);
        if (useCache) {
            rememberMuffling(cacheKey, finalResult, raycastMax);
        }
        return finalResult;
    }

    private static double[] computeBlockMuffling(Level level, BlockPos src, BlockPos dst, double origRange, double origWeight, String soundId, boolean skipBiomassMuffle) {
        if (!com.example.soundattract.los.OptimizedLOS.tryConsumeMufflingBudget()) {
            return new double[]{origRange, origWeight};
        }

        double[] result = com.example.soundattract.los.OptimizedLOS.computeMufflingDda(
                level, src, dst, origRange, origWeight, skipBiomassMuffle);

        int blocksHit = 0;
        if (result[0] < origRange || result[1] < origWeight) {
            blocksHit = 1;
        }
        if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.SOUND_TRACKING) && blocksHit > 0) {
            com.example.soundattract.config.DebugLogLimiter.debug(com.example.soundattract.config.DebugLoggingConfig.Feature.SOUND_TRACKING, "Muffling (DDA) for sound {} from {} to {}: Range: {} -> {}, Weight: {} -> {}",
                    soundId, src, dst, origRange, result[0], origWeight, result[1]);
        }

        return result;
    }

    public static boolean isCustomWool(BlockState state, Block block, Level level, BlockPos pos) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        boolean inConfig = id != null && SoundAttractConfig.CUSTOM_WOOL_BLOCKS_CACHE.contains(id);

        boolean enableDataDriven = SoundAttractConfig.COMMON.enableDataDriven.get();
        boolean inTag = false;
        if (enableDataDriven) {
            try {
                inTag = state.is(DataDrivenTags.MUFFLING_WOOL);
            } catch (Exception ignored) {}
        }

        if (!enableDataDriven) {
            if (inConfig) return true;
        } else {
            String priority = SoundAttractConfig.COMMON.datapackPriority.get();
            boolean datapackOverConfig = "datapack_over_config".equalsIgnoreCase(priority);
            if (datapackOverConfig) {
                if (inTag) return true;
                if (inConfig) return true;
            } else {
                if (inConfig) return true;
                if (inTag) return true;
            }
        }

        try {
            return state.is(BlockTags.WOOL);
        } catch (Exception e) {
            if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.SOUND_TRACKING)) {
                SoundAttractMod.LOGGER.warn("Exception checking BlockTags.WOOL for block {} at {}. Defaulting to false.", BuiltInRegistries.BLOCK.getKey(block), pos, e);
            }
            return false;
        }
    }

    public static boolean isCustomSolid(BlockState state, Block block, Level level, BlockPos pos) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        boolean inConfig = id != null && SoundAttractConfig.CUSTOM_SOLID_BLOCKS_CACHE.contains(id);

        boolean enableDataDriven = SoundAttractConfig.COMMON.enableDataDriven.get();
        boolean inTag = false;
        if (enableDataDriven) {
            try {
                inTag = state.is(DataDrivenTags.MUFFLING_SOLID);
            } catch (Exception ignored) {}
        }

        if (!enableDataDriven) {
            if (inConfig) return true;
        } else {
            String priority = SoundAttractConfig.COMMON.datapackPriority.get();
            boolean datapackOverConfig = "datapack_over_config".equalsIgnoreCase(priority);
            if (datapackOverConfig) {
                if (inTag) return true;
                if (inConfig) return true;
            } else {
                if (inConfig) return true;
                if (inTag) return true;
            }
        }

        try {
            return state.isSolidRender(level, pos);
        } catch (NullPointerException npe) {
            if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.SOUND_TRACKING)) {
                SoundAttractMod.LOGGER.warn("NPE in state.isSolidRender() for block {} at {}. Defaulting to solid.", BuiltInRegistries.BLOCK.getKey(block), pos, npe);
            }
            return true;
        } catch (Exception e) {
            if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.SOUND_TRACKING)) {
                SoundAttractMod.LOGGER.error("Error in state.isSolidRender() for block {} at {}. Defaulting to solid.", BuiltInRegistries.BLOCK.getKey(block), pos, e);
            }
            return true;
        }
    }

    public static boolean isCustomNonSolid(BlockState state, Block block, Level level, BlockPos pos) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        boolean inConfig = id != null && SoundAttractConfig.CUSTOM_NON_SOLID_BLOCKS_CACHE.contains(id);

        boolean enableDataDriven = SoundAttractConfig.COMMON.enableDataDriven.get();
        boolean inTag = false;
        if (enableDataDriven) {
            try {
                inTag = state.is(DataDrivenTags.MUFFLING_NON_SOLID);
            } catch (Exception ignored) {}
        }

        if (!enableDataDriven) {
            if (inConfig) return true;
        } else {
            String priority = SoundAttractConfig.COMMON.datapackPriority.get();
            boolean datapackOverConfig = "datapack_over_config".equalsIgnoreCase(priority);
            if (datapackOverConfig) {
                if (inTag) return true;
                if (inConfig) return true;
            } else {
                if (inConfig) return true;
                if (inTag) return true;
            }
        }

        boolean isNormallySolid;
        try {
            isNormallySolid = state.isSolidRender(level, pos);
        } catch (NullPointerException npe) {
            if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.SOUND_TRACKING)) {
                SoundAttractMod.LOGGER.warn("NPE in state.isSolidRender() for block {} at {}. Defaulting to solid (meaning not 'non-solid').", BuiltInRegistries.BLOCK.getKey(block), pos, npe);
            }
            isNormallySolid = true;
        } catch (Exception e) {
            if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.SOUND_TRACKING)) {
                SoundAttractMod.LOGGER.error("Error in state.isSolidRender() for block {} at {}. Defaulting to solid.", BuiltInRegistries.BLOCK.getKey(block), pos, e);
            }
            isNormallySolid = true;
        }
        return !isNormallySolid;
    }

    public static boolean isCustomThin(BlockState state, Block block, Level level, BlockPos pos) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        boolean inConfig = id != null && SoundAttractConfig.CUSTOM_THIN_BLOCKS_CACHE.contains(id);

        boolean enableDataDriven = SoundAttractConfig.COMMON.enableDataDriven.get();
        boolean inTag = false;
        if (enableDataDriven) {
            try {
                inTag = state.is(DataDrivenTags.MUFFLING_THIN);
            } catch (Exception ignored) {}
        }

        if (!enableDataDriven) {
            if (inConfig) return true;
        } else {
            String priority = SoundAttractConfig.COMMON.datapackPriority.get();
            boolean datapackOverConfig = "datapack_over_config".equalsIgnoreCase(priority);
            if (datapackOverConfig) {
                if (inTag) return true;
                if (inConfig) return true;
            } else {
                if (inConfig) return true;
                if (inTag) return true;
            }
        }

        if (id == null) {
            return false;
        }
        String path = id.getPath();
        return path.contains("pane") || path.contains("iron_bars") || path.contains("painting") || path.contains("fence")
                || path.contains("trapdoor") || path.contains("door") || path.contains("ladder") || path.contains("scaffolding")
                || path.contains("rail");
    }

    public static boolean isCustomLiquid(BlockState state, Block block, Level level, BlockPos pos) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        boolean inConfig = id != null && SoundAttractConfig.CUSTOM_LIQUID_BLOCKS_CACHE.contains(id);

        boolean enableDataDriven = SoundAttractConfig.COMMON.enableDataDriven.get();
        boolean inTag = false;
        if (enableDataDriven) {
            try {
                inTag = state.is(DataDrivenTags.MUFFLING_LIQUID);
            } catch (Exception ignored) {}
        }

        if (!enableDataDriven) {
            return inConfig;
        }

        String priority = SoundAttractConfig.COMMON.datapackPriority.get();
        boolean datapackOverConfig = "datapack_over_config".equalsIgnoreCase(priority);
        if (datapackOverConfig) {
            return inTag || inConfig;
        } else {
            return inConfig || inTag;
        }
    }

    public static SoundRecord findNearestSound(Mob mob, Level level, BlockPos mobPos, Vec3 mobEyePos) {
        return findNearestSound(mob, level, mobPos, mobEyePos, null);
    }

    public static SoundRecord findNearestSound(Mob mob, Level level, BlockPos mobPos, Vec3 eyePos, @Nullable String currentTargetSoundId) {
        return findNearestSound(mob, level, mobPos, eyePos, currentTargetSoundId, null, false);
    }

    public static SoundRecord findNearestSound(Mob mob, Level level, BlockPos mobPos, Vec3 eyePos, @Nullable String currentTargetSoundId, @Nullable java.util.Collection<net.minecraft.world.level.ChunkPos> additionalChunks, boolean skipBiomassMuffle) {
        return findNearestSound(mob, level, mobPos, eyePos, currentTargetSoundId, additionalChunks, skipBiomassMuffle, false, null);
    }

    public static SoundRecord findNearestFearSound(Mob mob, Level level, BlockPos pos, Vec3 eyePos,
            java.util.function.Predicate<ResourceLocation> filter) {
        return findNearestSound(mob, level, pos, eyePos, null, null, false, true, filter);
    }

    private static SoundRecord findNearestSound(Mob mob, Level level, BlockPos mobPos, Vec3 eyePos,
            @Nullable String currentTargetSoundId, @Nullable java.util.Collection<net.minecraft.world.level.ChunkPos> additionalChunks,
            boolean skipBiomassMuffle, boolean fear, @Nullable java.util.function.Predicate<ResourceLocation> filter) {
        if (mob == null || level == null || mobPos == null) {
            return null;
        }
        double hearingScale = com.example.soundattract.perception.PerceptionProfiles.hearing(mob);
        var responses = com.example.soundattract.perception.SoundResponses.active(mob);
        double responseRange = com.example.soundattract.perception.SoundResponses.maxRange(responses);
        com.example.soundattract.config.MobProfile2 profile = SoundAttractConfig.getMatchingProfile(mob);
        boolean dynamicHearing = Double.compare(hearingScale, 1.0) != 0 || !responses.isEmpty();
        ProfileStamp stamp = new ProfileStamp(hearingScale, responses, currentTargetSoundId, skipBiomassMuffle);
        List<SoundSnapshot> snapshotSounds;
        long snapshotSoundRevision = -1L;
        readLock.lock();
        try {
            if (!fear) {
                try {
                    AsyncKey asyncKey = new AsyncKey(mob.getUUID(), level.dimension().location().toString());
                    String asyncBestId = ASYNC_BEST_SOUND_BY_MOB.getIfPresent(asyncKey);
                    Long when = ASYNC_RESULT_GAME_TIME.getIfPresent(asyncKey);
                    Long resultRevision = ASYNC_RESULT_SOUND_REVISION.getIfPresent(asyncKey);
                    long currentRevision = getSoundViewRevision(level.dimension().location().toString());
                    long asyncTtl = SoundAttractConfig.COMMON.asyncResultTtlTicks.get();
    
                    ProfileStamp resultStamp = RESULT_PROFILES.getIfPresent(asyncKey);
                    boolean profileMatches = resultStamp == null ? !dynamicHearing : resultStamp.equals(stamp);
                    PendingProfile pending = PENDING_PROFILES.getIfPresent(asyncKey);
                    if (pending != null && (!dynamicHearing || !pending.stamp().equals(stamp))) {
                        PENDING_PROFILES.invalidate(asyncKey);
                        LAST_SUBMIT_GAME_TIME.invalidate(asyncKey);
                        LAST_CANDIDATE_HASH.invalidate(asyncKey);
                    }
                    if (!fear && profileMatches && asyncBestId != null && when != null && resultRevision != null
                            && resultRevision.longValue() == currentRevision
                            && (level.getGameTime() - when) <= asyncTtl) {
                        Map<String, MuffledResult> scored = ASYNC_MUFFLED_BY_MOB.getIfPresent(asyncKey);
                        MuffledResult scoredPick = scored == null ? null : scored.get(asyncBestId);
                        SoundRecord asyncPick = scoredPick == null
                                ? SOUND_RECORDS_BY_ID.get(recordKey(asyncKey.dimensionKey(), asyncBestId))
                                : SOUND_RECORDS_BY_PLACE.get(storageKey(asyncKey.dimensionKey(), asyncBestId, scoredPick.pos()));
                        if (asyncPick != null && asyncPick.pos != null) {
                            Double asyncRange = ASYNC_BEST_SOUND_RANGE.getIfPresent(asyncKey);
                            Double asyncWeight = ASYNC_BEST_SOUND_WEIGHT.getIfPresent(asyncKey);
                            double effectiveRange = asyncRange != null ? asyncRange.doubleValue() : asyncPick.range;
                            double distanceSq = asyncPick.pos.distSqr(mobPos);
                            if (distanceSq <= effectiveRange * effectiveRange) {
                                double effectiveWeight = asyncWeight != null ? asyncWeight.doubleValue() : asyncPick.weight;
                                SoundRecord copy = new SoundRecord(asyncPick.sound, asyncPick.soundId, asyncPick.pos, asyncPick.ticksRemaining, asyncPick.dimensionKey, effectiveRange, effectiveWeight);
                                copy.clueSignalId = asyncPick.clueSignalId;
                                return copy;
                            }
                        }
                    } else if (when != null && (level.getGameTime() - when) > asyncTtl
                            || resultRevision != null && resultRevision.longValue() != currentRevision) {
                        ASYNC_BEST_SOUND_BY_MOB.invalidate(asyncKey);
                        ASYNC_BEST_SOUND_RANGE.invalidate(asyncKey);
                        ASYNC_BEST_SOUND_WEIGHT.invalidate(asyncKey);
                        ASYNC_MUFFLED_BY_MOB.invalidate(asyncKey);
                        ASYNC_RESULT_GAME_TIME.invalidate(asyncKey);
                        ASYNC_RESULT_SOUND_REVISION.invalidate(asyncKey);
                    }
                } catch (Throwable t) {
                    if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.SOUND_TRACKING)) {
                        SoundAttractMod.LOGGER.error("[findNearest] reading async result failed, falling back to sync", t);
                    }
                }
            }

            String dimensionKey = level.dimension().location().toString();
            double searchScale = hearingScale * responseRange;
            double maxRange = MAX_SPATIAL_RANGE.getOrDefault(dimensionKey, 0.0);
            if (profile != null) for (var override : profile.soundOverrides())
                if (Double.isFinite(override.getRange())) maxRange = Math.max(maxRange, override.getRange());
            int radius = (int) Math.min(60_000_000, Math.ceil(Math.max(16, maxRange * searchScale)));
            snapshotSounds = getSoundSnapshotView(level, dimensionKey, mobPos, additionalChunks, radius);
            snapshotSoundRevision = getSoundViewRevision(dimensionKey);
        } finally {
            readLock.unlock();
        }

        if (!fear) drainAsyncSoundScores(level);
        if (snapshotSounds.isEmpty()) {
            return null;
        }
        SoundSnapshot bestSound = null;
        double highestWeight = -1.0;
        double closestDistSqr = Double.MAX_VALUE;
        double bestSoundEffectiveRange = 0;
        double bestSoundEffectiveWeight = 0;
        double noveltyBonusValue = SoundAttractConfig.COMMON.soundNoveltyBonusWeight.get();
        int noveltyTicks = SoundAttractConfig.COMMON.soundNoveltyTimeTicks.get();
        int maxLifetime = SoundAttractConfig.COMMON.soundLifetimeTicks.get();

        boolean prepareAsyncScoring = !fear && com.example.soundattract.async.AsyncManager.canAcceptCompute();
        Map<String, SoundSnapshot> candidateRecordById = prepareAsyncScoring
                ? new HashMap<>(Math.min(snapshotSounds.size(), 128)) : java.util.Collections.emptyMap();

        SoundSnapshot[] shortlist = new SoundSnapshot[MAX_SYNC_CANDIDATES];
        double[] shortlistRange = new double[MAX_SYNC_CANDIDATES];
        double[] shortlistWeight = new double[MAX_SYNC_CANDIDATES];
        double[] shortlistNovelty = new double[MAX_SYNC_CANDIDATES];
        double[] shortlistScore = new double[MAX_SYNC_CANDIDATES];
        double[] shortlistDistSqr = new double[MAX_SYNC_CANDIDATES];
        int shortlistCount = 0;
        Map<ResourceLocation, Boolean> fearDecisions = filter == null ? null : new HashMap<>();
        boolean chasingCraft = !fear && AeronauticsCompat.isChasingCraft(mob);
        for (SoundSnapshot r : snapshotSounds) {
            String soundIdStr = r.soundId;
            if (chasingCraft && AeronauticsCompat.ROTOR_SOUND_ID.equals(soundIdStr)) continue;
            ResourceLocation rl = r.baseSoundLocation;
            if (!SoundAttractConfig.SOUND_ID_WHITELIST_CACHE.isEmpty()
                    && (rl == null || !SoundAttractConfig.SOUND_ID_WHITELIST_CACHE.contains(rl))
                    && !com.example.soundattract.perception.SoundResponses.recognizes(rl)) continue;
            var response = responses.isEmpty() ? null : com.example.soundattract.perception.SoundResponses.resolve(responses, rl);
            if (response != null && (fear ? !response.response().fears() : !response.response().attracts())) continue;
            double effectiveInitialRange = r.range, effectiveInitialWeight = r.weight;
            if (profile != null && r.soundId != null) {
                var override = profile.getSoundOverride(rl);
                if (override.isPresent()) {
                    effectiveInitialRange = override.get().getRange();
                    effectiveInitialWeight = override.get().getWeight();
                }
            }
            effectiveInitialRange *= hearingScale;
            if (response != null) {
                effectiveInitialRange *= response.rangeScale();
                effectiveInitialWeight *= response.weightScale();
            }
            double distSqr = mobPos.distSqr(r.pos);
            if (distSqr > effectiveInitialRange * effectiveInitialRange) continue;
            if (filter != null && !fearDecisions.computeIfAbsent(rl, filter::test)) continue;
            double noveltyBonus = r.ticksRemaining > maxLifetime - noveltyTicks ? noveltyBonusValue : 0;
            double approxScore = effectiveInitialWeight + noveltyBonus;

            if (shortlistCount < MAX_SYNC_CANDIDATES) {
                shortlist[shortlistCount] = r;
                shortlistRange[shortlistCount] = effectiveInitialRange;
                shortlistWeight[shortlistCount] = effectiveInitialWeight;
                shortlistNovelty[shortlistCount] = noveltyBonus;
                shortlistScore[shortlistCount] = approxScore;
                shortlistDistSqr[shortlistCount] = distSqr;
                shortlistCount++;
            } else {
                int worstIdx = 0;
                double worstScore = shortlistScore[0];
                double worstDist = shortlistDistSqr[0];
                for (int i = 1; i < shortlistCount; i++) {
                    double sc = shortlistScore[i];
                    if (sc < worstScore || (Math.abs(sc - worstScore) < 0.001 && shortlistDistSqr[i] > worstDist)) {
                        worstIdx = i;
                        worstScore = sc;
                        worstDist = shortlistDistSqr[i];
                    }
                }
                if (approxScore > worstScore || (Math.abs(approxScore - worstScore) < 0.001 && distSqr < worstDist)) {
                    shortlist[worstIdx] = r;
                    shortlistRange[worstIdx] = effectiveInitialRange;
                    shortlistWeight[worstIdx] = effectiveInitialWeight;
                    shortlistNovelty[worstIdx] = noveltyBonus;
                    shortlistScore[worstIdx] = approxScore;
                    shortlistDistSqr[worstIdx] = distSqr;
                }
            }

            if (prepareAsyncScoring && soundIdStr != null) {
                SoundSnapshot newRec = new SoundSnapshot(r.sound, r.soundId, r.pos, r.ticksRemaining,
                        r.dimensionKey, effectiveInitialRange, effectiveInitialWeight, r.clueSignalId,
                        r.baseSoundLocation);
                SoundSnapshot prev = candidateRecordById.get(soundIdStr);
                if (prev == null) {
                    candidateRecordById.put(soundIdStr, newRec);
                } else {
                    boolean better = newRec.weight > prev.weight;
                    if (!better && Math.abs(newRec.weight - prev.weight) < 1e-6) {
                        double newDistSq = newRec.pos.distSqr(mobPos);
                        double prevDistSq = prev.pos.distSqr(mobPos);
                        better = newDistSq < prevDistSq;
                    }
                    if (better) {
                        candidateRecordById.put(soundIdStr, newRec);
                    }
                }
            }
        }

            final int MAX_ASYNC_CANDIDATES = 64;
            java.util.List<SoundSnapshot> asyncFiltered = new java.util.ArrayList<>();
            if (!candidateRecordById.isEmpty()) {
                java.util.List<SoundSnapshot> uniques = new java.util.ArrayList<>(candidateRecordById.values());
                uniques.sort((a, b) -> {
                    double aNovelty = (a.ticksRemaining > (maxLifetime - noveltyTicks)) ? noveltyBonusValue : 0.0;
                    double bNovelty = (b.ticksRemaining > (maxLifetime - noveltyTicks)) ? noveltyBonusValue : 0.0;
                    double aScore = a.weight + aNovelty;
                    double bScore = b.weight + bNovelty;
                    int cmp = Double.compare(bScore, aScore);
                    if (cmp != 0) return cmp;
                    double aDist = mobPos.distSqr(a.pos);
                    double bDist = mobPos.distSqr(b.pos);
                    return Double.compare(aDist, bDist);
                });
                long now = level.getGameTime();
                int limit = Math.min(MAX_ASYNC_CANDIDATES, uniques.size());
                for (int i = 0; i < limit; i++) {
                    SoundSnapshot rec = uniques.get(i);
                    asyncFiltered.add(rec);
                }
            }

            Map<String, MuffledResult> muffledBySoundId = new HashMap<>();
            Map<String, Long> muffledPosBySoundId = new HashMap<>();
            java.util.List<SoundCandidate> asyncScoringCandidates = new java.util.ArrayList<>(asyncFiltered.size());
            if (!asyncFiltered.isEmpty()) {
                long now = level.getGameTime();
                for (SoundSnapshot rec : asyncFiltered) {
                    String soundIdStr = rec.soundId;
                    double[] muffled = applyBlockMuffling(level, rec.pos, mobPos, rec.range, rec.weight,
                        soundIdStr != null ? soundIdStr : "unknown", skipBiomassMuffle);
                    double muffledRange = muffled[0];
                    double muffledWeight = muffled[1];
                    if (soundIdStr != null) {
                        muffledBySoundId.put(soundIdStr, new MuffledResult(muffledRange, muffledWeight, rec.pos.asLong()));
                        muffledPosBySoundId.put(soundIdStr, rec.pos.asLong());
                    }
                    long ageTicks = Math.max(0L, maxLifetime - rec.ticksRemaining);
                    long occurredAt = Math.max(0L, now - ageTicks);
                    asyncScoringCandidates.add(new SoundCandidate(
                        soundIdStr,
                        rec.pos.getX() + 0.5, rec.pos.getY() + 0.5, rec.pos.getZ() + 0.5,
                        occurredAt,
                        muffledRange,
                        muffledWeight,
                        1.0
                    ));
                }
            }

            int[] order = new int[shortlistCount];
            for (int i = 0; i < shortlistCount; i++) order[i] = i;
            for (int i = 0; i < shortlistCount - 1; i++) {
                int best = i;
                for (int j = i + 1; j < shortlistCount; j++) {
                    double bestScore = shortlistScore[order[best]];
                    double candidateScore = shortlistScore[order[j]];
                    if (candidateScore > bestScore) {
                        best = j;
                    } else if (Math.abs(candidateScore - bestScore) < 0.001) {
                        double bestDist = shortlistDistSqr[order[best]];
                        double candidateDist = shortlistDistSqr[order[j]];
                        if (candidateDist < bestDist) {
                            best = j;
                        }
                    }
                }
                int tmp = order[i];
                order[i] = order[best];
                order[best] = tmp;
            }

            for (int i = 0; i < shortlistCount; i++) {
                int idx = order[i];
                SoundSnapshot r = shortlist[idx];
                double initialRange = shortlistRange[idx];
                double initialWeight = shortlistWeight[idx];
                double noveltyBonus = shortlistNovelty[idx];

                if (highestWeight >= 0 && (initialWeight + noveltyBonus) <= (highestWeight - 1e-6)) {
                    continue;
                }

                String soundIdStr = r.soundId;
                double muffledRange;
                double muffledWeight;
                MuffledResult cachedMuffled = soundIdStr != null ? muffledBySoundId.get(soundIdStr) : null;
                Long cachedPos = soundIdStr != null ? muffledPosBySoundId.get(soundIdStr) : null;
                if (cachedMuffled != null && cachedPos != null && cachedPos.longValue() == r.pos.asLong()) {
                    muffledRange = cachedMuffled.range();
                    muffledWeight = cachedMuffled.weight();
                } else {
                    double[] muffled = applyBlockMuffling(level, r.pos, mobPos, initialRange, initialWeight, soundIdStr != null ? soundIdStr : "unknown", skipBiomassMuffle);
                    muffledRange = muffled[0];
                    muffledWeight = muffled[1];
                }
                double distSqr = mobPos.distSqr(r.pos);
                double rangeSqr = muffledRange * muffledRange;
                if (distSqr > rangeSqr) {
                    continue;
                }
                double finalComparisonWeight = muffledWeight + noveltyBonus;
                if (finalComparisonWeight > highestWeight || (Math.abs(finalComparisonWeight - highestWeight) < 0.001 && distSqr < closestDistSqr)) {
                    highestWeight = finalComparisonWeight;
                    closestDistSqr = distSqr;
                    bestSound = r;
                    bestSoundEffectiveRange = muffledRange;
                    bestSoundEffectiveWeight = finalComparisonWeight;
                }
            }

            java.util.List<SoundCandidate> toSubmit = asyncScoringCandidates;
            int candidateHash = 1;
            for (SoundCandidate c : toSubmit) {
                int h = 17;
                h = 31 * h + (c.soundId == null ? 0 : c.soundId.hashCode());
                h = 31 * h + (int) Math.round(c.x * 10);
                h = 31 * h + (int) Math.round(c.z * 10);
                h = 31 * h + (int) Math.round(c.range * 100);
                h = 31 * h + (int) Math.round(c.weight * 100);
                candidateHash = 31 * candidateHash + h;
            }
            if (currentTargetSoundId != null) {
                candidateHash = 31 * candidateHash + currentTargetSoundId.hashCode();
            }

            try {
                if (!asyncScoringCandidates.isEmpty()) {
                    long now = level.getGameTime();
                    AsyncKey asyncKey = new AsyncKey(mob.getUUID(), level.dimension().location().toString());
                    Long lastSubmit = LAST_SUBMIT_GAME_TIME.getIfPresent(asyncKey);
                    Integer lastHash = LAST_CANDIDATE_HASH.getIfPresent(asyncKey);
                    Long lastAsyncWhen = ASYNC_RESULT_GAME_TIME.getIfPresent(asyncKey);
                    long asyncTtl = SoundAttractConfig.COMMON.asyncResultTtlTicks.get();
                    long submitCooldown = SoundAttractConfig.COMMON.soundScoringSubmitCooldownTicks.get();
                    boolean hasFreshAsync = lastAsyncWhen != null && (now - lastAsyncWhen) <= asyncTtl;
                    boolean withinCooldown = lastSubmit != null && (now - lastSubmit) < submitCooldown;
                    boolean unchanged = lastHash != null && lastHash.intValue() == candidateHash;
                    if (!withinCooldown || !hasFreshAsync || !unchanged) {
                    double switchRatio = SoundAttractConfig.COMMON.soundSwitchRatio.get();
                    long requestRevision = snapshotSoundRevision;
                    if (dynamicHearing) {
                        long token = PROFILE_SEQUENCE.decrementAndGet();
                        PENDING_PROFILES.put(asyncKey, new PendingProfile(token, snapshotSoundRevision, stamp));
                        requestRevision = token;
                    }
                    List<SoundScoreRequest> batch = java.util.Collections.singletonList(
                        new SoundScoreRequest(
                            mob.getUUID(),
                            mobPos.getX() + 0.5, mobPos.getY() + 0.5, mobPos.getZ() + 0.5,
                            level.getGameTime(),
                            currentTargetSoundId,
                            level.dimension().location().toString(),
                            toSubmit,
                            switchRatio,
                            noveltyBonusValue,
                            noveltyTicks,
                            requestRevision
                        )
                    );
                    if (!muffledBySoundId.isEmpty()) {
                            ASYNC_MUFFLED_BY_MOB.put(asyncKey, muffledBySoundId);
                        } else {
                            ASYNC_MUFFLED_BY_MOB.invalidate(asyncKey);
                        }
                        WorkSchedulerManager.get().submitSoundScore(batch);
                        LAST_SUBMIT_GAME_TIME.put(asyncKey, now);
                        LAST_CANDIDATE_HASH.put(asyncKey, candidateHash);
                    }
                }
            } catch (Throwable t) {
                if (DebugLoggingConfig.isEnabled(DebugLoggingConfig.Feature.SOUND_TRACKING)) {
                    SoundAttractMod.LOGGER.error("[findNearest] submitSoundScore failed", t);
                }
            }

        if (bestSound != null) {
            if (bestSound.pos == null) {
                return null;
            }
            SoundRecord copy = new SoundRecord(bestSound.sound, bestSound.soundId, bestSound.pos, bestSound.ticksRemaining, bestSound.dimensionKey, bestSoundEffectiveRange, bestSoundEffectiveWeight);
            copy.clueSignalId = bestSound.clueSignalId;
            return copy;
        }
        return null;
    }

}
