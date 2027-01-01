package com.example.soundattract.scents;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.util.LazyOptional;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import com.example.soundattract.config.SoundAttractConfig;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

public class ScentManager {
    public static final Capability<ScentManager> INSTANCE = CapabilityManager.get(new CapabilityToken<>() {});
    private static final int MAX_NODES_PER_CHUNK = 512;
    private static final int MAX_PERSISTED_CHUNKS = 4096;
    private static final int CLEANUP_CHUNKS_PER_PASS = 64;
    private record AreaQueryKey(int chunkX, int chunkZ, int chunks, long revision) {}

    private final Level level;
    private int scentCleanupCursor;
    private int transientCleanupCursor;
    private final AtomicLong revision = new AtomicLong();
    private final Cache<AreaQueryKey, List<ScentNode>> areaQueryCache = Caffeine.newBuilder()
            .maximumSize(256)
            .build();

    private final Map<ChunkPos, ConcurrentLinkedQueue<ScentNode>> scentMap = Caffeine.newBuilder()
            .maximumSize(MAX_PERSISTED_CHUNKS)
            .<ChunkPos, ConcurrentLinkedQueue<ScentNode>>build()
            .asMap();
    private final Map<ChunkPos, ConcurrentLinkedQueue<ScentNode>> transientScentMap = Caffeine.newBuilder()
            .maximumSize(MAX_PERSISTED_CHUNKS)
            .<ChunkPos, ConcurrentLinkedQueue<ScentNode>>build()
            .asMap();
    private final Cache<UUID, Set<ChunkPos>> windChunksByOwner = Caffeine.newBuilder()
            .maximumSize(4096)
            .evictionListener((UUID owner, Set<ChunkPos> chunks, com.github.benmanes.caffeine.cache.RemovalCause cause) -> {
                if (owner == null || chunks == null) {
                    return;
                }
                for (ChunkPos chunkPos : chunks) {
                    ConcurrentLinkedQueue<ScentNode> queue = transientScentMap.get(chunkPos);
                    if (queue != null) {
                        queue.removeIf(node -> owner.equals(node.getOwnerUUID())
                                && node.getSourceType() == ScentSourceType.PLAYER_WIND);
                        if (queue.isEmpty()) {
                            transientScentMap.remove(chunkPos, queue);
                        }
                    }
                }
            })
            .build();

    public ScentManager(Level level) {
        this.level = level;
    }

    public void addScentNode(ScentNode node) {
        if (!isUsableNode(node)) {
            return;
        }
        ChunkPos chunkPos = new ChunkPos(node.getBlockPos());
        ConcurrentLinkedQueue<ScentNode> queue = scentMap.computeIfAbsent(chunkPos, k -> new ConcurrentLinkedQueue<>());
        queue.add(node);
        while (queue.size() > MAX_NODES_PER_CHUNK) {
            queue.poll();
        }
        revision.incrementAndGet();
        publishDirectorClue(node);
    }

    public synchronized void replaceWindNodes(UUID owner, List<ScentNode> nodes) {
        if (owner == null) {
            return;
        }
        Set<ChunkPos> previousChunks = windChunksByOwner.asMap().remove(owner);
        if (previousChunks != null) {
            for (ChunkPos chunkPos : previousChunks) {
                ConcurrentLinkedQueue<ScentNode> queue = transientScentMap.get(chunkPos);
                if (queue == null) {
                    continue;
                }
                queue.removeIf(node -> owner.equals(node.getOwnerUUID())
                        && node.getSourceType() == ScentSourceType.PLAYER_WIND);
                if (queue.isEmpty()) {
                    transientScentMap.remove(chunkPos, queue);
                }
            }
        }
        if (nodes == null) {
            revision.incrementAndGet();
            return;
        }
        for (ScentNode node : nodes) {
            if (!isUsableNode(node)) {
                continue;
            }
            ChunkPos chunkPos = new ChunkPos(node.getBlockPos());
            ConcurrentLinkedQueue<ScentNode> queue = transientScentMap.computeIfAbsent(chunkPos, key -> new ConcurrentLinkedQueue<>());
            queue.add(node);
            windChunksByOwner.asMap().computeIfAbsent(owner, ignored -> ConcurrentHashMap.newKeySet()).add(chunkPos);
            while (queue.size() > MAX_NODES_PER_CHUNK) {
                queue.poll();
            }
            publishDirectorClue(node);
        }
        revision.incrementAndGet();
    }

    public void clearWindNodes(UUID owner) {
        replaceWindNodes(owner, null);
    }


    public List<ScentNode> getNodesInArea(ChunkPos centerChunk) {
        return getNodesInArea(centerChunk, 16.0);
    }

    public List<ScentNode> getNodesInArea(ChunkPos centerChunk, double radius) {
        if (centerChunk == null) {
            return List.of();
        }
        int chunks = chunksAround(radius);
        AreaQueryKey key = new AreaQueryKey(centerChunk.x, centerChunk.z, chunks, revision.get());
        return areaQueryCache.get(key, ignored -> collectNodesInArea(centerChunk, chunks));
    }

    private static int chunksAround(double radius) {
        return Math.max(1, (int) Math.ceil(Math.min(radius, MobSmell.MAX_RANGE) / 16.0));
    }

    @Nullable
    public ScentNode findFreshPlayerScentAt(BlockPos samplePosition, long now, long maxAge, double radius) {
        if (samplePosition == null || !Double.isFinite(radius) || radius < 0.0) return null;
        double radiusSq = radius * radius;
        ScentNode best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        List<ConcurrentLinkedQueue<ScentNode>> nodeLists = new ArrayList<>();
        int reach = (int) Math.ceil(radius);
        for (int x = (samplePosition.getX() - reach) >> 4; x <= (samplePosition.getX() + reach) >> 4; x++) {
            for (int z = (samplePosition.getZ() - reach) >> 4; z <= (samplePosition.getZ() + reach) >> 4; z++) {
                ChunkPos chunk = new ChunkPos(x, z);
                if (!level.isLoaded(chunk.getWorldPosition())) continue;
                ConcurrentLinkedQueue<ScentNode> stored = scentMap.get(chunk);
                ConcurrentLinkedQueue<ScentNode> transientNodes = transientScentMap.get(chunk);
                if (stored != null) nodeLists.add(stored);
                if (transientNodes != null) nodeLists.add(transientNodes);
            }
        }
        for (ConcurrentLinkedQueue<ScentNode> nodes : nodeLists) {
            for (ScentNode node : nodes) {
                if (node.getOwnerUUID() == null || now < node.getTimestamp() || now - node.getTimestamp() > maxAge
                        || (node.getSourceType() != ScentSourceType.PLAYER_WALK
                        && node.getSourceType() != ScentSourceType.PLAYER_WIND)
                        || node.getPosition().distanceToSqr(Vec3.atCenterOf(samplePosition)) > radiusSq) continue;
                double score = node.getTimestamp() + node.getStrength() * 0.01;
                if (score > bestScore) {
                    best = node;
                    bestScore = score;
                }
            }
        }
        return best;
    }

    private List<ScentNode> collectNodesInArea(ChunkPos centerChunk, int chunks) {
        List<ScentNode> result = new ArrayList<>();

        for (int x = -chunks; x <= chunks; x++) {
            for (int z = -chunks; z <= chunks; z++) {
                ChunkPos pos = new ChunkPos(centerChunk.x + x, centerChunk.z + z);

                if (level.isLoaded(pos.getWorldPosition())) {
                    ConcurrentLinkedQueue<ScentNode> nodes = scentMap.get(pos);
                    if (nodes != null) {
                        result.addAll(nodes);
                    }
                    ConcurrentLinkedQueue<ScentNode> transientNodes = transientScentMap.get(pos);
                    if (transientNodes != null) {
                        result.addAll(transientNodes);
                    }
                }
            }
        }
        return List.copyOf(result);
    }

    public void forEachNodeInArea(ChunkPos centerChunk, double radius, java.util.function.Consumer<ScentNode> consumer) {
        if (centerChunk == null || consumer == null) return;
        int chunks = chunksAround(radius);
        for (int x = -chunks; x <= chunks; x++) {
            for (int z = -chunks; z <= chunks; z++) {
                ChunkPos pos = new ChunkPos(centerChunk.x + x, centerChunk.z + z);
                if (!level.isLoaded(pos.getWorldPosition())) continue;
                ConcurrentLinkedQueue<ScentNode> nodes = scentMap.get(pos);
                if (nodes != null) nodes.forEach(consumer);
                ConcurrentLinkedQueue<ScentNode> transientNodes = transientScentMap.get(pos);
                if (transientNodes != null) transientNodes.forEach(consumer);
            }
        }
    }

    public long revision() {
        return revision.get();
    }

    public boolean containsNodeIdentity(ScentNode node) {
        if (node == null || level.isClientSide || !level.hasChunkAt(node.getBlockPos())) return false;
        ChunkPos chunkPos = new ChunkPos(node.getBlockPos());
        ConcurrentLinkedQueue<ScentNode> persistent = scentMap.get(chunkPos);
        if (persistent != null && persistent.contains(node)) return true;
        ConcurrentLinkedQueue<ScentNode> transientNodes = transientScentMap.get(chunkPos);
        return transientNodes != null && transientNodes.contains(node);
    }

    private void publishDirectorClue(ScentNode node) {
        if (!(level instanceof ServerLevel serverLevel) || node.getOwnerUUID() == null) return;
        if (node.getSourceType() != ScentSourceType.PLAYER_WALK
                && node.getSourceType() != ScentSourceType.PLAYER_WIND) return;
        com.example.soundattract.ai.ClueDirector.onScentAccepted(serverLevel, node.getBlockPos(),
                node.getTimestamp(), SoundAttractConfig.COMMON.scentNodeDurationTicks.get(),
                SoundAttractConfig.COMMON.scentDetectionRadius.get(), node.getStrength(), node.getOwnerUUID());
    }


    public void cleanUpChunk(ChunkPos chunkPos, long currentTime, long maxDuration) {
        if (chunkPos == null) {
            return;
        }
        cleanQueue(scentMap, chunkPos, currentTime, maxDuration);
        cleanQueue(transientScentMap, chunkPos, currentTime, maxDuration);
    }

    public void cleanupExpired(long currentTime, long maxDuration) {
        scentCleanupCursor = cleanupMap(scentMap, scentCleanupCursor, currentTime, maxDuration);
        transientCleanupCursor = cleanupMap(transientScentMap, transientCleanupCursor, currentTime, maxDuration);
        revision.incrementAndGet();
    }

    private int cleanupMap(Map<ChunkPos, ConcurrentLinkedQueue<ScentNode>> map,
                           int cursor, long currentTime, long maxDuration) {
        List<ChunkPos> keys = new ArrayList<>(map.keySet());
        if (keys.isEmpty()) {
            return 0;
        }
        int start = Math.floorMod(cursor, keys.size());
        int count = Math.min(CLEANUP_CHUNKS_PER_PASS, keys.size());
        for (int i = 0; i < count; i++) {
            ChunkPos chunkPos = keys.get((start + i) % keys.size());
            cleanQueue(map, chunkPos, currentTime, maxDuration);
        }
        return (start + count) % Math.max(1, keys.size());
    }

    private static void cleanQueue(Map<ChunkPos, ConcurrentLinkedQueue<ScentNode>> map,
                                   ChunkPos chunkPos, long currentTime, long maxDuration) {
        ConcurrentLinkedQueue<ScentNode> nodes = map.get(chunkPos);
        if (nodes == null) return;
        nodes.removeIf(node -> node == null || currentTime - node.getTimestamp() > maxDuration);
        if (nodes.isEmpty()) {
            map.remove(chunkPos, nodes);
        }
    }

    private static boolean isUsableNode(ScentNode node) {
        if (node == null || node.getPosition() == null || !Float.isFinite(node.getStrength())) {
            return false;
        }
        Vec3 position = node.getPosition();
        return Double.isFinite(position.x) && Double.isFinite(position.y) && Double.isFinite(position.z);
    }

    public synchronized void clear() {
        scentMap.clear();
        transientScentMap.clear();
        windChunksByOwner.invalidateAll();
        revision.incrementAndGet();
        scentCleanupCursor = 0;
        transientCleanupCursor = 0;
    }


    public List<ScentNode> getAllNodes() {
        List<ScentNode> result = new ArrayList<>();

        for (ConcurrentLinkedQueue<ScentNode> queue : new ArrayList<>(scentMap.values())) {
            result.addAll(queue);
        }
        return result;
    }

    public List<ScentNode> getNodesNearPlayers(List<ServerPlayer> players, double renderDistance) {
        if (players == null || players.isEmpty()) {
            return new ArrayList<>();
        }
        double safeDistance = Double.isFinite(renderDistance) ? Math.max(0.0, renderDistance) : 0.0;
        int chunkRadius = Math.max(0, (int) Math.ceil(safeDistance / 16.0));
        Set<ChunkPos> visitedChunks = new HashSet<>();
        List<ScentNode> result = new ArrayList<>();
        for (ServerPlayer player : players) {
            if (player == null || player.level() != level) {
                continue;
            }
            ChunkPos center = new ChunkPos(player.blockPosition());
            for (int dx = -chunkRadius; dx <= chunkRadius; dx++) {
                for (int dz = -chunkRadius; dz <= chunkRadius; dz++) {
                    ChunkPos chunk = new ChunkPos(center.x + dx, center.z + dz);
                    if (!visitedChunks.add(chunk)) {
                        continue;
                    }
                    ConcurrentLinkedQueue<ScentNode> nodes = scentMap.get(chunk);
                    if (nodes != null) {
                        result.addAll(nodes);
                    }
                    ConcurrentLinkedQueue<ScentNode> transientNodes = transientScentMap.get(chunk);
                    if (transientNodes != null) {
                        result.addAll(transientNodes);
                    }
                }
            }
        }
        return result;
    }


    public synchronized CompoundTag serializeNBT() {
        CompoundTag tag = new CompoundTag();
        ListTag chunksList = new ListTag();
        long currentTime = level.getGameTime();
        long maxDuration = SoundAttractConfig.COMMON.scentNodeDurationTicks.get();

        for (Map.Entry<ChunkPos, ConcurrentLinkedQueue<ScentNode>> entry : scentMap.entrySet()) {
            ChunkPos pos = entry.getKey();
            ConcurrentLinkedQueue<ScentNode> queue = entry.getValue();

            if (queue.isEmpty()) continue;

            CompoundTag chunkTag = new CompoundTag();
            chunkTag.putLong("ChunkKey", pos.toLong());

            ListTag nodesTag = new ListTag();
            for (ScentNode node : queue) {

                if ((currentTime - node.getTimestamp()) <= maxDuration) {
                    nodesTag.add(node.save());
                }
            }

            if (!nodesTag.isEmpty()) {
                chunkTag.put("Nodes", nodesTag);
                chunksList.add(chunkTag);
            }
        }
        tag.put("ScentChunks", chunksList);
        return tag;
    }

    public synchronized void deserializeNBT(CompoundTag tag) {
        scentMap.clear();
        transientScentMap.clear();
        windChunksByOwner.invalidateAll();
        revision.incrementAndGet();
        if (tag == null) {
            return;
        }
        ListTag chunksList = tag.getList("ScentChunks", 10);

        int chunkLimit = Math.min(chunksList.size(), MAX_PERSISTED_CHUNKS);
        for (int i = 0; i < chunkLimit; i++) {
            CompoundTag chunkTag = chunksList.getCompound(i);
            long chunkKey = chunkTag.getLong("ChunkKey");
            ChunkPos pos = new ChunkPos(chunkKey);

            ListTag nodesTag = chunkTag.getList("Nodes", 10);
            ConcurrentLinkedQueue<ScentNode> queue = new ConcurrentLinkedQueue<>();

            int limit = Math.min(nodesTag.size(), MAX_NODES_PER_CHUNK);
            for (int j = 0; j < limit; j++) {
                ScentNode node = ScentNode.load(nodesTag.getCompound(j));
                if (isUsableNode(node)) {
                    queue.add(node);
                }
            }

            if (!queue.isEmpty()) {
                scentMap.put(pos, queue);
            }
        }
    }

    public static class Provider implements ICapabilitySerializable<CompoundTag> {
        private final ScentManager backend;
        private final LazyOptional<ScentManager> optional;

        public Provider(Level level) {
            this.backend = new ScentManager(level);
            this.optional = LazyOptional.of(() -> backend);
        }

        @NotNull
        @Override
        public <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable net.minecraft.core.Direction side) {
            return INSTANCE.orEmpty(cap, optional);
        }

        @Override
        public CompoundTag serializeNBT() {
            return backend.serializeNBT();
        }

        @Override
        public void deserializeNBT(CompoundTag nbt) {
            backend.deserializeNBT(nbt);
        }
    }
}
