package com.example.soundattract.ai;

import com.example.soundattract.SoundAttractMod;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.core.HolderLookup;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.saveddata.SavedData;
import com.example.soundattract.platform.event.entity.EntityJoinLevelEvent;
import com.example.soundattract.platform.event.entity.EntityLeaveLevelEvent;
import com.example.soundattract.platform.event.entity.living.LivingDeathEvent;
import com.example.soundattract.platform.eventbus.api.SubscribeEvent;
import com.example.soundattract.platform.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = "soundattract", bus = EventBusSubscriber.Bus.GAME)
final class LivingBridgeRouteData extends SavedData {
    static final String DATA_ID = "living_bridge_routes";
    static final int CURRENT_SCHEMA = 2;
    private static final int MAX_TRANSITION_JOURNAL_ENTRIES = 512;

    private final Map<UUID, LivingBridgeRouteSnapshot> reservations = new HashMap<>();
    private final Map<UUID, CompoundTag> transitionJournal = new HashMap<>();
    private final List<CompoundTag> quarantineLedger = new ArrayList<>();
    private final List<String> dimensionBarriers = new ArrayList<>();
    private CompoundTag preservedRoot = new CompoundTag();
    private boolean opaqueFutureSchema;

    enum CopyAgreement {
        EXACT,
        JOURNALED_ADJACENT,
        MISSING_SAVED_COPY,
        DIVERGENCE
    }

    static LivingBridgeRouteData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(LivingBridgeRouteData::new,
                LivingBridgeRouteData::load, DataFixTypes.LEVEL), DATA_ID);
    }

    static LivingBridgeRouteData load(CompoundTag root, HolderLookup.Provider registries) {
        LivingBridgeRouteData data = new LivingBridgeRouteData();
        if (root.isEmpty()) return data;
        if (!root.contains("schema", Tag.TAG_INT)) {
            data.quarantineRoot("OPAQUE_AMBIGUOUS_ROOT", root);
            return data;
        }
        int schema = root.getInt("schema");
        if (schema > CURRENT_SCHEMA) {
            data.opaqueFutureSchema = true;
            data.preservedRoot = root.copy();
            data.dimensionBarriers.add("*");
            return data;
        }
        if (schema == 0 && root.size() == 1) return data;
        if (schema == 1) {
            data.quarantineRoot("OPAQUE_V1_SAVED_DATA", root);
            return data;
        }
        if (schema != CURRENT_SCHEMA) {
            data.quarantineRoot("OPAQUE_AMBIGUOUS_ROOT", root);
            return data;
        }
        data.preservedRoot = root.copy();
        ListTag rows = root.getList("reservations", Tag.TAG_COMPOUND);
        for (int index = 0; index < rows.size(); index++) {
            CompoundTag raw = rows.getCompound(index);
            try {
                LivingBridgeRouteSnapshot snapshot = LivingBridgeRouteSnapshot.fromTag(raw);
                if (data.reservations.putIfAbsent(snapshot.reservationId(), snapshot) != null) {
                    data.quarantineLedger.add(rawQuarantine("duplicate_reservation_id", raw));
                    data.dimensionBarriers.add("*");
                }
            } catch (RuntimeException malformed) {
                data.quarantineLedger.add(rawQuarantine("malformed_saved_snapshot", raw));
                data.dimensionBarriers.add("*");
            }
        }
        ListTag quarantined = root.getList("quarantineLedger", Tag.TAG_COMPOUND);
        for (int index = 0; index < quarantined.size(); index++) {
            data.quarantineLedger.add(quarantined.getCompound(index).copy());
        }
        ListTag journal = root.getList("transitionJournal", Tag.TAG_COMPOUND);
        for (int index = 0; index < journal.size(); index++) {
            CompoundTag row = journal.getCompound(index);
            if (!row.hasUUID("reservationId") || data.transitionJournal.size() >= MAX_TRANSITION_JOURNAL_ENTRIES) {
                data.quarantineLedger.add(rawQuarantine("malformed_transition_journal", row));
                data.dimensionBarriers.add("*");
                continue;
            }
            data.transitionJournal.putIfAbsent(row.getUUID("reservationId"), row.copy());
        }
        ListTag barriers = root.getList("dimensionBarriers", Tag.TAG_COMPOUND);
        for (int index = 0; index < barriers.size(); index++) {
            String dimension = barriers.getCompound(index).getString("dimension");
            if (!dimension.isBlank() && !data.dimensionBarriers.contains(dimension)) data.dimensionBarriers.add(dimension);
        }
        ListTag globalBarriers = root.getList("globalQuarantine", Tag.TAG_COMPOUND);
        for (int index = 0; index < globalBarriers.size(); index++) {
            String dimension = globalBarriers.getCompound(index).getString("dimension");
            if (!dimension.isBlank() && !data.dimensionBarriers.contains(dimension)) data.dimensionBarriers.add(dimension);
        }
        return data;
    }

    private void quarantineRoot(String classification, CompoundTag root) {
        preservedRoot = new CompoundTag();
        CompoundTag entry = rawQuarantine(classification, root);
        quarantineLedger.add(entry);
        dimensionBarriers.clear();
        dimensionBarriers.add("*");
        setDirty();
        SoundAttractMod.LOGGER.warn("[LivingBridgeRouteData] persistence_quarantine classification={} conflictId={} scope=global resolution=operator_review_or_verified_safe_recovery",
                classification, entry.getString("conflictId"));
    }

    LivingBridgeRouteSnapshot snapshot(UUID reservationId) {
        return reservations.get(reservationId);
    }

    static LivingBridgeRouteSnapshot dockedSnapshot(LivingBridgeRouteSnapshot current,
                                                      LivingBridgeRouteSnapshot.Point safeEndpoint,
                                                      int lastChunkX, int lastChunkZ) {
        if (current == null || safeEndpoint == null) {
            throw new IllegalArgumentException("a terminal dock requires a verified safe endpoint");
        }
        long generation = Math.addExact(current.commitGeneration(), 1L);
        UUID transactionId = UUID.nameUUIDFromBytes((current.reservationId() + ":docked:" + generation)
                .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return new LivingBridgeRouteSnapshot(current.reservationId(), current.ownerId(), current.formationId(),
                current.dimension(), generation, transactionId, current.routeRevision(), "DOCKED", "DOCKED",
                current.originalNoPhysics(), current.originalNoGravity(), false, current.corridor(),
                current.halfWidth(), current.recoveryRoute(), current.recoveryIndex(), safeEndpoint,
                lastChunkX, lastChunkZ);
    }

    static LivingBridgeRouteSnapshot safeRecoverySnapshot(LivingBridgeRouteSnapshot current,
                                                           int lastChunkX, int lastChunkZ) {
        return safeRecoverySnapshot(current, current == null ? null : current.safeEndpoint(),
                lastChunkX, lastChunkZ);
    }

    static LivingBridgeRouteSnapshot safeRecoverySnapshot(LivingBridgeRouteSnapshot current,
                                                           LivingBridgeRouteSnapshot.Point safeEndpoint,
                                                           int lastChunkX, int lastChunkZ) {
        if (current == null || safeEndpoint == null) {
            throw new IllegalArgumentException("safe recovery requires a persisted endpoint");
        }
        long generation = Math.addExact(current.commitGeneration(), 1L);
        UUID transactionId = UUID.nameUUIDFromBytes((current.reservationId() + ":safe-recovery:" + generation)
                .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return new LivingBridgeRouteSnapshot(current.reservationId(), current.ownerId(), current.formationId(),
                current.dimension(), generation, transactionId, current.routeRevision(),
                "SAFE_RECOVERY_COMPLETE", "SAFE_RECOVERY_COMPLETE", current.originalNoPhysics(),
                current.originalNoGravity(), false, current.corridor(), current.halfWidth(),
                current.recoveryRoute(), current.recoveryIndex(), safeEndpoint, lastChunkX, lastChunkZ);
    }

    static LivingBridgeRouteSnapshot deadSnapshot(LivingBridgeRouteSnapshot current,
                                                   int lastChunkX, int lastChunkZ) {
        if (current == null) throw new IllegalArgumentException("death receipt requires an owned route snapshot");
        long generation = Math.addExact(current.commitGeneration(), 1L);
        UUID transactionId = UUID.nameUUIDFromBytes((current.reservationId() + ":dead:" + generation)
                .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return new LivingBridgeRouteSnapshot(current.reservationId(), current.ownerId(), current.formationId(),
                current.dimension(), generation, transactionId, current.routeRevision(), "DEAD", "DEAD",
                current.originalNoPhysics(), current.originalNoGravity(), false, current.corridor(),
                current.halfWidth(), current.recoveryRoute(), current.recoveryIndex(), current.safeEndpoint(),
                lastChunkX, lastChunkZ);
    }

    static LivingBridgeRouteSnapshot removedSnapshot(LivingBridgeRouteSnapshot current,
                                                      int lastChunkX, int lastChunkZ) {
        if (current == null) throw new IllegalArgumentException("removal receipt requires an owned route snapshot");
        long generation = Math.addExact(current.commitGeneration(), 1L);
        UUID transactionId = UUID.nameUUIDFromBytes((current.reservationId() + ":removed:" + generation)
                .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return new LivingBridgeRouteSnapshot(current.reservationId(), current.ownerId(), current.formationId(),
                current.dimension(), generation, transactionId, current.routeRevision(), "REMOVED", "REMOVED",
                current.originalNoPhysics(), current.originalNoGravity(), false, current.corridor(),
                current.halfWidth(), current.recoveryRoute(), current.recoveryIndex(), current.safeEndpoint(),
                lastChunkX, lastChunkZ);
    }

    static LivingBridgeRouteSnapshot recoveringSnapshot(LivingBridgeRouteSnapshot current,
                                                         List<LivingBridgeRouteSnapshot.Point> route,
                                                         int nextIndex, int lastChunkX, int lastChunkZ) {
        return recoveringSnapshot(current, route, nextIndex,
                current == null ? null : current.safeEndpoint(), lastChunkX, lastChunkZ,
                current != null && "ORPHAN_RECOVERY_TO_SAFE_ENDPOINT".equals(current.movementMode())
                        ? "ORPHAN_RECOVERY_TO_SAFE_ENDPOINT" : "RECOVERING_TO_SAFE_ENDPOINT");
    }

    static LivingBridgeRouteSnapshot recoveringSnapshot(LivingBridgeRouteSnapshot current,
                                                         List<LivingBridgeRouteSnapshot.Point> route,
                                                         int nextIndex, LivingBridgeRouteSnapshot.Point safeEndpoint,
                                                         int lastChunkX, int lastChunkZ) {
        return recoveringSnapshot(current, route, nextIndex, safeEndpoint, lastChunkX, lastChunkZ,
                "RECOVERING_TO_SAFE_ENDPOINT");
    }

    static LivingBridgeRouteSnapshot orphanRecoveringSnapshot(LivingBridgeRouteSnapshot current,
                                                               List<LivingBridgeRouteSnapshot.Point> route,
                                                               int nextIndex, LivingBridgeRouteSnapshot.Point safeEndpoint,
                                                               int lastChunkX, int lastChunkZ) {
        return recoveringSnapshot(current, route, nextIndex, safeEndpoint, lastChunkX, lastChunkZ,
                "ORPHAN_RECOVERY_TO_SAFE_ENDPOINT");
    }

    private static LivingBridgeRouteSnapshot recoveringSnapshot(LivingBridgeRouteSnapshot current,
                                                                  List<LivingBridgeRouteSnapshot.Point> route,
                                                                  int nextIndex, LivingBridgeRouteSnapshot.Point safeEndpoint,
                                                                  int lastChunkX, int lastChunkZ, String movementMode) {
        if (current == null || safeEndpoint == null || route == null || route.size() < 2
                || route.size() > LivingBridgeRouteSnapshot.MAX_ROUTE_POINTS
                || nextIndex < 1 || nextIndex > route.size()) {
            throw new IllegalArgumentException("recovery route is absent or exceeds its bounded contract");
        }
        long generation = Math.addExact(current.commitGeneration(), 1L);
        UUID transactionId = UUID.nameUUIDFromBytes((current.reservationId() + ":recovering:" + generation)
                .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return new LivingBridgeRouteSnapshot(current.reservationId(), current.ownerId(), current.formationId(),
                current.dimension(), generation, transactionId, current.routeRevision(), movementMode,
                "RECOVERING_TO_SAFE_ENDPOINT", current.originalNoPhysics(),
                current.originalNoGravity(), true, route, current.halfWidth(), route, nextIndex,
                safeEndpoint, lastChunkX, lastChunkZ);
    }

    boolean hasConflictingLane(String dimension, UUID ownerId, UUID reservationId,
                               List<net.minecraft.core.BlockPos> corridor,
                               double bodyWidth, double spacing) {
        if (dimension == null || dimension.isBlank() || ownerId == null || reservationId == null || corridor == null
                || corridor.isEmpty() || !Double.isFinite(bodyWidth) || bodyWidth <= 0.0D
                || !Double.isFinite(spacing) || spacing < 0.0D || opaqueFutureSchema
                || admissionBlocked(dimension)) return true;
        return hasConflictingKnownReservation(dimension, ownerId, reservationId, corridor, bodyWidth, spacing);
    }


    boolean hasConflictingRecoveryLane(LivingBridgeRouteSnapshot owner,
                                       List<net.minecraft.core.BlockPos> corridor,
                                       double bodyWidth, double spacing) {
        if (!canRecoverOwner(owner) || corridor == null
                || corridor.isEmpty() || !Double.isFinite(bodyWidth) || bodyWidth <= 0.0D
                || !Double.isFinite(spacing) || spacing < 0.0D) return true;
        return hasConflictingKnownReservation(owner.dimension(), owner.ownerId(), owner.reservationId(),
                corridor, bodyWidth, spacing);
    }

    boolean canRecoverOwner(LivingBridgeRouteSnapshot owner) {
        if (owner == null || opaqueFutureSchema || dimensionBarriers.contains("*")) return false;
        LivingBridgeRouteSnapshot saved = reservations.get(owner.reservationId());
        return saved != null && saved.exactlyEquals(owner) && saved.ownerId().equals(owner.ownerId())
                && saved.dimension().equals(owner.dimension()) && !isTerminalLaneState(saved.lifecycleState());
    }

    private boolean hasConflictingKnownReservation(String dimension, UUID ownerId, UUID reservationId,
                                                    List<net.minecraft.core.BlockPos> corridor,
                                                    double bodyWidth, double spacing) {
        for (LivingBridgeRouteSnapshot reservation : reservations.values()) {
            if (!dimension.equalsIgnoreCase(reservation.dimension())
                    || reservationId.equals(reservation.reservationId())
                    || isTerminalLaneState(reservation.lifecycleState())) continue;
            List<net.minecraft.core.BlockPos> durableCorridor = reservation.corridor().stream()
                    .map(point -> net.minecraft.core.BlockPos.containing(
                            point.x() / 4096.0D, point.y() / 4096.0D, point.z() / 4096.0D))
                    .toList();
            double durableBodyWidth = reservation.halfWidth() * 2.0D / 4096.0D;
            if (LivingBridgeSafeBaseRoute.laneCorridorsConflict(corridor, bodyWidth,
                    durableCorridor, durableBodyWidth, spacing)) return true;
        }
        return false;
    }

    static boolean isTerminalLaneState(String lifecycleState) {
        return switch (lifecycleState) {
            case "DOCKED", "SAFE_RECOVERY_COMPLETE", "CANCELLED", "DEAD", "REMOVED",
                    "FORMATION_CLEANUP" -> true;
            default -> false;
        };
    }

    void putSnapshot(LivingBridgeRouteSnapshot snapshot) {
        if (opaqueFutureSchema) throw new IllegalStateException("future SavedData is read-only");
        reservations.put(snapshot.reservationId(), snapshot);
        setDirty();
    }

    boolean beginInitialClaim(LivingBridgeRouteSnapshot snapshot, Mob mob) {
        if (opaqueFutureSchema || admissionBlocked(snapshot.dimension())) return false;
        LivingBridgeRouteSnapshot existing = reservations.get(snapshot.reservationId());
        if (existing != null) {
            CompoundTag existingCapsule = com.example.soundattract.component.LivingBridgeEntityData.get(mob).getCompound("livingBridgeControl");
            try {
                LivingBridgeRouteSnapshot capsuleSnapshot = LivingBridgeRouteSnapshot.fromTag(
                        existingCapsule.getCompound("snapshot"));
                return existing.exactlyEquals(snapshot) && capsuleSnapshot.exactlyEquals(snapshot);
            } catch (RuntimeException malformed) {
                quarantine("REUSED_RESERVATION_CONFLICT", existing.toTag(),
                        existingCapsule, snapshot.dimension());
                return false;
            }
        }
        if (transitionJournal.containsKey(snapshot.reservationId())) return false;
        return commitTransition(null, snapshot, mob);
    }


    boolean commitTransition(LivingBridgeRouteSnapshot from, LivingBridgeRouteSnapshot to, Mob mob) {
        return commitTransition(from, to, mob, false);
    }

    boolean commitDockedTransition(LivingBridgeRouteSnapshot from, LivingBridgeRouteSnapshot to, Mob mob) {
        if (from == null || to == null || !"DOCKED".equals(to.lifecycleState())
                || !"DOCKED".equals(to.movementMode()) || to.recoveryRequired() || to.safeEndpoint() == null
                || mob == null || !com.example.soundattract.component.LivingBridgeEntityData.get(mob).contains("livingBridgeControl", Tag.TAG_COMPOUND)) {
            return false;
        }
        CompoundTag capsule = com.example.soundattract.component.LivingBridgeEntityData.get(mob).getCompound("livingBridgeControl");
        try {
            LivingBridgeRouteSnapshot entity = LivingBridgeRouteSnapshot.fromTag(capsule.getCompound("snapshot"));
            if (capsule.getInt("schema") != CURRENT_SCHEMA || !from.exactlyEquals(entity)
                    || !entity.digest().equals(capsule.getString("snapshotDigest"))) return false;
        } catch (RuntimeException malformed) {
            return false;
        }
        return commitTransition(from, to, mob, true);
    }

    boolean commitSafeRecoveryTransition(LivingBridgeRouteSnapshot from, LivingBridgeRouteSnapshot to, Mob mob) {
        if (from == null || to == null || !"SAFE_RECOVERY_COMPLETE".equals(to.lifecycleState())
                || !"SAFE_RECOVERY_COMPLETE".equals(to.movementMode()) || to.recoveryRequired()
                || to.safeEndpoint() == null || mob == null
                || !com.example.soundattract.component.LivingBridgeEntityData.get(mob).contains("livingBridgeControl", Tag.TAG_COMPOUND)) return false;
        CompoundTag capsule = com.example.soundattract.component.LivingBridgeEntityData.get(mob).getCompound("livingBridgeControl");
        try {
            LivingBridgeRouteSnapshot entity = LivingBridgeRouteSnapshot.fromTag(capsule.getCompound("snapshot"));
            if (capsule.getInt("schema") != CURRENT_SCHEMA || !from.exactlyEquals(entity)
                    || !entity.digest().equals(capsule.getString("snapshotDigest"))) return false;
        } catch (RuntimeException malformed) {
            return false;
        }
        return commitTransition(from, to, mob, true);
    }

    boolean commitDeathTransition(LivingBridgeRouteSnapshot from, LivingBridgeRouteSnapshot to, Mob mob) {
        if (from == null || to == null || !"DEAD".equals(to.lifecycleState())
                || !"DEAD".equals(to.movementMode()) || to.recoveryRequired() || mob == null
                || !com.example.soundattract.component.LivingBridgeEntityData.get(mob).contains("livingBridgeControl", Tag.TAG_COMPOUND)) return false;
        CompoundTag capsule = com.example.soundattract.component.LivingBridgeEntityData.get(mob).getCompound("livingBridgeControl");
        try {
            LivingBridgeRouteSnapshot entity = LivingBridgeRouteSnapshot.fromTag(capsule.getCompound("snapshot"));
            if (!capsule.contains("schema", Tag.TAG_INT) || capsule.getInt("schema") != CURRENT_SCHEMA
                    || !from.exactlyEquals(entity) || !entity.digest().equals(capsule.getString("snapshotDigest"))) {
                return false;
            }
        } catch (RuntimeException malformed) {
            return false;
        }
        return commitTransition(from, to, mob, true);
    }

    boolean commitRemovedTransition(LivingBridgeRouteSnapshot from, LivingBridgeRouteSnapshot to, Mob mob) {
        if (from == null || to == null || !"REMOVED".equals(to.lifecycleState())
                || !"REMOVED".equals(to.movementMode()) || to.recoveryRequired() || mob == null
                || mob.getRemovalReason() != Entity.RemovalReason.DISCARDED
                || !com.example.soundattract.component.LivingBridgeEntityData.get(mob).contains("livingBridgeControl", Tag.TAG_COMPOUND)) return false;
        CompoundTag capsule = com.example.soundattract.component.LivingBridgeEntityData.get(mob).getCompound("livingBridgeControl");
        try {
            LivingBridgeRouteSnapshot entity = LivingBridgeRouteSnapshot.fromTag(capsule.getCompound("snapshot"));
            if (!capsule.contains("schema", Tag.TAG_INT) || capsule.getInt("schema") != CURRENT_SCHEMA
                    || !from.exactlyEquals(entity) || !entity.digest().equals(capsule.getString("snapshotDigest"))) {
                return false;
            }
        } catch (RuntimeException malformed) {
            return false;
        }
        return commitTransition(from, to, mob, true);
    }

    boolean retireDeadOwner(Mob mob) {
        if (mob == null || !(mob.level() instanceof ServerLevel level) || level.getServer() == null
                || !level.getServer().isSameThread() || opaqueFutureSchema) return false;
        CompoundTag entityData = com.example.soundattract.component.LivingBridgeEntityData.get(mob);
        if (!entityData.contains("livingBridgeControl", Tag.TAG_COMPOUND)) return false;
        CompoundTag capsule = entityData.getCompound("livingBridgeControl");
        if (!capsule.contains("schema", Tag.TAG_INT) || capsule.getInt("schema") != CURRENT_SCHEMA) return false;
        try {
            LivingBridgeRouteSnapshot current = LivingBridgeRouteSnapshot.fromTag(capsule.getCompound("snapshot"));
            LivingBridgeRouteSnapshot saved = reservations.get(current.reservationId());
            if (saved == null || !saved.exactlyEquals(current) || !current.ownerId().equals(mob.getUUID())
                    || !current.dimension().equals(level.dimension().location().toString())) return false;
            if (isTerminalLaneState(current.lifecycleState())) return true;
            LivingBridgeRouteSnapshot terminal = deadSnapshot(current, mob.chunkPosition().x, mob.chunkPosition().z);
            return commitDeathTransition(current, terminal, mob);
        } catch (RuntimeException malformed) {
            return false;
        }
    }

    boolean retireRemovedOwner(Mob mob) {
        if (mob == null || mob.getRemovalReason() != Entity.RemovalReason.DISCARDED
                || !(mob.level() instanceof ServerLevel level) || level.getServer() == null
                || !level.getServer().isSameThread() || opaqueFutureSchema) return false;
        CompoundTag entityData = com.example.soundattract.component.LivingBridgeEntityData.get(mob);
        if (!entityData.contains("livingBridgeControl", Tag.TAG_COMPOUND)) return false;
        CompoundTag capsule = entityData.getCompound("livingBridgeControl");
        if (!capsule.contains("schema", Tag.TAG_INT) || capsule.getInt("schema") != CURRENT_SCHEMA) return false;
        try {
            LivingBridgeRouteSnapshot current = LivingBridgeRouteSnapshot.fromTag(capsule.getCompound("snapshot"));
            LivingBridgeRouteSnapshot saved = reservations.get(current.reservationId());
            if (saved == null || !saved.exactlyEquals(current) || !current.ownerId().equals(mob.getUUID())
                    || !current.dimension().equals(level.dimension().location().toString())) return false;
            if (isTerminalLaneState(current.lifecycleState())) return true;
            LivingBridgeRouteSnapshot terminal = removedSnapshot(current, mob.chunkPosition().x, mob.chunkPosition().z);
            return commitRemovedTransition(current, terminal, mob);
        } catch (RuntimeException malformed) {
            return false;
        }
    }

    boolean commitRecoveryTransition(LivingBridgeRouteSnapshot from, LivingBridgeRouteSnapshot to, Mob mob) {
        if (from == null || to == null || !"RECOVERING_TO_SAFE_ENDPOINT".equals(to.lifecycleState())
                || !("RECOVERING_TO_SAFE_ENDPOINT".equals(to.movementMode())
                || "ORPHAN_RECOVERY_TO_SAFE_ENDPOINT".equals(to.movementMode())) || !to.recoveryRequired()
                || to.safeEndpoint() == null || to.recoveryRoute().size() < 2
                || mob == null || !com.example.soundattract.component.LivingBridgeEntityData.get(mob).contains("livingBridgeControl", Tag.TAG_COMPOUND)) {
            return false;
        }
        CompoundTag capsule = com.example.soundattract.component.LivingBridgeEntityData.get(mob).getCompound("livingBridgeControl");
        try {
            LivingBridgeRouteSnapshot entity = LivingBridgeRouteSnapshot.fromTag(capsule.getCompound("snapshot"));
            if (capsule.getInt("schema") != CURRENT_SCHEMA || !from.exactlyEquals(entity)
                    || !entity.digest().equals(capsule.getString("snapshotDigest"))) return false;
        } catch (RuntimeException malformed) {
            return false;
        }
        return commitTransition(from, to, mob, true);
    }

    private boolean commitTransition(LivingBridgeRouteSnapshot from, LivingBridgeRouteSnapshot to, Mob mob,
                                     boolean safeDockTerminal) {
        if (opaqueFutureSchema || to == null || mob == null
                || !(mob.level() instanceof ServerLevel level) || level.getServer() == null
                || !level.getServer().isSameThread()
                || (!safeDockTerminal && admissionBlocked(to.dimension())) || !canWriteJournalRow(to.reservationId())
                || !to.ownerId().equals(mob.getUUID())
                || !to.dimension().equalsIgnoreCase(level.dimension().location().toString())
                || from != null && !from.dimension().equalsIgnoreCase(level.dimension().location().toString())
                || (from == null ? reservations.containsKey(to.reservationId())
                : reservations.get(to.reservationId()) == null
                || !reservations.get(to.reservationId()).exactlyEquals(from)
                || !from.reservationId().equals(to.reservationId())
                || !from.ownerId().equals(to.ownerId())
                || to.commitGeneration() <= from.commitGeneration())) return false;
        CompoundTag journal = new CompoundTag();
        journal.putUUID("reservationId", to.reservationId());
        journal.putUUID("transactionId", to.transactionId());
        journal.putLong("commitGeneration", to.commitGeneration());
        journal.putBoolean("hasFrom", from != null);
        if (from != null) {
            journal.put("from", from.toTag());
            journal.putString("fromDigest", from.digest());
        }
        journal.put("to", to.toTag());
        journal.putString("toDigest", to.digest());
        transitionJournal.put(to.reservationId(), journal);
        setDirty();

        CompoundTag capsule = new CompoundTag();
        capsule.putInt("schema", CURRENT_SCHEMA);
        capsule.put("snapshot", to.toTag());
        capsule.putString("snapshotDigest", to.digest());
        com.example.soundattract.component.LivingBridgeEntityData.get(mob).put("livingBridgeControl", capsule);
        reservations.put(to.reservationId(), to);
        setDirty();
        return true;
    }

    static CopyAgreement compareCopies(LivingBridgeRouteSnapshot saved,
                                       LivingBridgeRouteSnapshot entity, CompoundTag journal) {
        if (saved != null && saved.exactlyEquals(entity)) return CopyAgreement.EXACT;
        if (saved == null || entity == null || journal == null || !journal.hasUUID("reservationId")
                || !journal.getUUID("reservationId").equals(saved == null
                ? entity.reservationId() : saved.reservationId()) || !journal.hasUUID("transactionId")) {
            return saved == null ? CopyAgreement.MISSING_SAVED_COPY : CopyAgreement.DIVERGENCE;
        }
        try {
            LivingBridgeRouteSnapshot from = journal.getBoolean("hasFrom")
                    ? LivingBridgeRouteSnapshot.fromTag(journal.getCompound("from")) : null;
            LivingBridgeRouteSnapshot to = LivingBridgeRouteSnapshot.fromTag(journal.getCompound("to"));
            if (!to.transactionId().equals(journal.getUUID("transactionId"))
                    || to.commitGeneration() != journal.getLong("commitGeneration")
                    || !to.digest().equals(journal.getString("toDigest"))
                    || (from != null && !from.digest().equals(journal.getString("fromDigest")))) {
                return CopyAgreement.DIVERGENCE;
            }
            boolean adjacent = from != null && ((saved.exactlyEquals(from) && entity.exactlyEquals(to))
                    || (entity.exactlyEquals(from) && saved.exactlyEquals(to)));
            return adjacent ? CopyAgreement.JOURNALED_ADJACENT : CopyAgreement.DIVERGENCE;
        } catch (RuntimeException malformed) {
            return CopyAgreement.DIVERGENCE;
        }
    }

    void quarantine(String classification, CompoundTag firstRaw, CompoundTag secondRaw,
                    String dimension) {
        if (opaqueFutureSchema) {
            if (!dimensionBarriers.contains("*")) dimensionBarriers.add("*");
            return;
        }
        CompoundTag entry = new CompoundTag();
        entry.putString("classification", classification);
        if (firstRaw != null) entry.put("firstRaw", firstRaw.copy());
        if (secondRaw != null) entry.put("secondRaw", secondRaw.copy());
        entry.putString("conflictId", conflictId(classification, firstRaw, secondRaw));
        if (quarantineLedger.stream().noneMatch(existing -> existing.getString("conflictId")
                .equals(entry.getString("conflictId")))) {
            quarantineLedger.add(entry);
            SoundAttractMod.LOGGER.warn("[LivingBridgeRouteData] persistence_quarantine classification={} conflictId={} scope={} resolution=verified_safe_recovery_or_operator_review",
                    classification, entry.getString("conflictId"), dimension == null || dimension.isBlank()
                            ? "global" : dimension);
        }
        if (dimension == null || dimension.isBlank()) {
            if (!dimensionBarriers.contains("*")) dimensionBarriers.add("*");
        } else if (!dimensionBarriers.contains(dimension)) {
            dimensionBarriers.add(dimension);
        }
        setDirty();
    }

    boolean admissionBlocked(String dimension) {
        return dimensionBarriers.contains("*") || dimensionBarriers.contains(dimension);
    }

    boolean opaqueFutureSchema() {
        return opaqueFutureSchema;
    }

    int reservationCount() {
        return reservations.size();
    }

    boolean canWriteJournalRow(UUID reservationId) {
        return reservationId != null && (transitionJournal.containsKey(reservationId)
                || transitionJournal.size() < MAX_TRANSITION_JOURNAL_ENTRIES);
    }

    int quarantineCount() {
        return quarantineLedger.size();
    }

    static CopyAgreement compareCopies(LivingBridgeRouteSnapshot saved,
                                       LivingBridgeRouteSnapshot entity) {
        if (saved == null) return CopyAgreement.MISSING_SAVED_COPY;
        return saved.exactlyEquals(entity) ? CopyAgreement.EXACT : CopyAgreement.DIVERGENCE;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        if (opaqueFutureSchema) return preservedRoot.copy();
        CompoundTag root = preservedRoot.copy();
        root.remove("schema");
        root.remove("reservations");
        root.remove("quarantineLedger");
        root.remove("dimensionBarriers");
        root.remove("globalQuarantine");
        root.remove("transitionJournal");
        root.putInt("schema", CURRENT_SCHEMA);
        ListTag rows = new ListTag();
        reservations.values().stream()
                .sorted(Comparator.comparing(LivingBridgeRouteSnapshot::reservationId)
                        .thenComparing(LivingBridgeRouteSnapshot::ownerId))
                .forEach(snapshot -> rows.add(snapshot.toTag()));
        root.put("reservations", rows);
        ListTag journal = new ListTag();
        transitionJournal.values().stream()
                .sorted(Comparator.comparing(row -> row.getUUID("reservationId")))
                .forEach(row -> journal.add(row.copy()));
        root.put("transitionJournal", journal);
        ListTag quarantined = new ListTag();
        quarantineLedger.stream().sorted(Comparator.comparing(row -> row.getString("conflictId")))
                .forEach(raw -> quarantined.add(raw.copy()));
        root.put("quarantineLedger", quarantined);
        ListTag barriers = new ListTag();
        dimensionBarriers.stream().distinct().sorted().forEach(dimension -> {
            CompoundTag barrier = new CompoundTag();
            barrier.putString("dimension", dimension);
            barriers.add(barrier);
        });
        root.put("globalQuarantine", barriers);
        return root;
    }

    private static CompoundTag rawQuarantine(String classification, CompoundTag raw) {
        CompoundTag entry = new CompoundTag();
        entry.putString("classification", classification);
        entry.put("raw", raw.copy());
        entry.putString("conflictId", conflictId(classification, raw, null));
        return entry;
    }

    static String conflictId(String classification, CompoundTag firstRaw, CompoundTag secondRaw) {
        String first = rawDigest(firstRaw);
        String second = rawDigest(secondRaw);
        if (first.compareTo(second) > 0) {
            String swap = first;
            first = second;
            second = swap;
        }
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(
                    (first + "\n" + second + "\n" + classification)
                            .getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return java.util.HexFormat.of().withUpperCase().formatHex(digest);
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static String rawDigest(CompoundTag raw) {
        if (raw == null) return "";
        try {
            return LivingBridgeRouteSnapshot.fromTag(raw).digest();
        } catch (RuntimeException notCanonicalSnapshot) {
            return java.util.HexFormat.of().withUpperCase().formatHex(
                    canonicalTag(raw).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
    }

    private static String canonicalTag(Tag tag) {
        String type = Byte.toString(tag.getId()) + ":";
        if (tag instanceof CompoundTag compound) {
            StringBuilder canonical = new StringBuilder(type).append('{');
            compound.getAllKeys().stream().sorted().forEach(key -> {
                canonical.append(key.length()).append(':').append(key);
                canonical.append(canonicalTag(compound.get(key)));
            });
            return canonical.append('}').toString();
        }
        if (tag instanceof ListTag list) {
            StringBuilder canonical = new StringBuilder(type).append('[');
            for (Tag child : list) canonical.append(canonicalTag(child));
            return canonical.append(']').toString();
        }
        String value = tag.getAsString();
        return type + value.length() + ':' + value;
    }

    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (!event.loadedFromDisk() || !(event.getEntity() instanceof Mob mob)
                || !(event.getLevel() instanceof ServerLevel level) || level.getServer() == null
                || !level.getServer().isSameThread()) return;
        CompoundTag entityData = com.example.soundattract.component.LivingBridgeEntityData.get(mob);
        if (!entityData.contains("livingBridgeControl")) return;
        if (!entityData.contains("livingBridgeControl", Tag.TAG_COMPOUND)) {
            CompoundTag raw = new CompoundTag();
            raw.put("rawCapsule", entityData.get("livingBridgeControl").copy());
            get(level).quarantine("MALFORMED_ENTITY_CAPSULE", raw, null,
                    level.dimension().location().toString());
            protectBeforeJoinTick(mob);
            return;
        }
        CompoundTag capsule = entityData.getCompound("livingBridgeControl");
        LivingBridgeRouteData data = get(level);
        if (!capsule.contains("schema", Tag.TAG_INT)) {
            data.quarantine("MALFORMED_ENTITY_CAPSULE", capsule, null,
                    level.dimension().location().toString());
            protectBeforeJoinTick(mob);
            return;
        }
        int schema = capsule.getInt("schema");
        if (schema > CURRENT_SCHEMA) {
            data.quarantine("UNKNOWN_FUTURE_ENTITY_SCHEMA", capsule, null,
                    level.dimension().location().toString());
            protectBeforeJoinTick(mob);
            return;
        }
        if (schema != CURRENT_SCHEMA) {
            quarantineEntityCapsule(data, capsule, level.dimension().location().toString(), schema == 1);
            protectBeforeJoinTick(mob);
            return;
        }
        try {
            LivingBridgeRouteSnapshot entitySnapshot = LivingBridgeRouteSnapshot.fromTag(
                    capsule.getCompound("snapshot"));
            if (!entitySnapshot.digest().equals(capsule.getString("snapshotDigest"))) {
                throw new IllegalArgumentException("entity capsule digest mismatch");
            }
            LivingBridgeRouteSnapshot savedSnapshot = data.snapshot(entitySnapshot.reservationId());
            CompoundTag journal = data.transitionJournal.get(entitySnapshot.reservationId());
            CopyAgreement agreement = compareCopies(savedSnapshot, entitySnapshot, journal);
            if (agreement != CopyAgreement.EXACT) {
                CompoundTag savedRaw = savedSnapshot == null ? new CompoundTag() : savedSnapshot.toTag();
                data.quarantine(agreement == CopyAgreement.JOURNALED_ADJACENT
                                ? "JOURNALED_ADJACENT_UNION_LANE" : "VALID_DIVERGENCE",
                        savedRaw, capsule,
                        entitySnapshot.dimension());
                protectBeforeJoinTick(mob);
                return;
            }
            if (!isTerminalLaneState(entitySnapshot.lifecycleState())) {
                protectBeforeJoinTick(mob);
            }
        } catch (RuntimeException malformed) {
            data.quarantine("MALFORMED_ENTITY_CAPSULE", capsule, null,
                    level.dimension().location().toString());
            protectBeforeJoinTick(mob);
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event == null || !(event.getEntity() instanceof Mob mob)
                || !(mob.level() instanceof ServerLevel level) || level.getServer() == null
                || !level.getServer().isSameThread()) return;
        get(level).retireDeadOwner(mob);
    }

    @SubscribeEvent
    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (event == null || !(event.getEntity() instanceof Mob mob)
                || mob.getRemovalReason() != Entity.RemovalReason.DISCARDED
                || !(event.getLevel() instanceof ServerLevel level) || level.getServer() == null
                || !level.getServer().isSameThread()) return;
        get(level).retireRemovedOwner(mob);
    }

    static void quarantineEntityCapsule(LivingBridgeRouteData data, CompoundTag capsule,
                                        String dimension, boolean schemaOne) {
        data.quarantine(schemaOne ? "OPAQUE_V1_ENTITY" : "MALFORMED_ENTITY_CAPSULE",
                capsule, null, dimension);
    }

    private static void protectBeforeJoinTick(Mob mob) {
        mob.setNoGravity(true);
        mob.noPhysics = true;
        mob.getNavigation().stop();
        mob.getMoveControl().setWantedPosition(mob.getX(), mob.getY(), mob.getZ(), 0.0D);
        net.minecraft.world.phys.Vec3 velocity = mob.getDeltaMovement();
        mob.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
    }
}
