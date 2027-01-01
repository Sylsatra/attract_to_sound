package com.example.soundattract.ai.pile;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.network.PilePoseMessage;
import com.example.soundattract.network.PilePoseMessage.Role;
import com.example.soundattract.network.SoundAttractNetwork;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import com.example.soundattract.platform.eventbus.api.SubscribeEvent;
import com.example.soundattract.platform.fml.common.Mod;
import com.example.soundattract.platform.event.entity.EntityLeaveLevelEvent;
import com.example.soundattract.platform.event.entity.player.PlayerEvent;
import com.example.soundattract.platform.network.PacketDistributor;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Mod.EventBusSubscriber(modid = SoundAttractMod.MOD_ID)
public final class MobRoles {
    private static final Map<UUID, Role> ROLES = new ConcurrentHashMap<>();
    private static final Map<UUID, BlockState> HAMMERED = new ConcurrentHashMap<>();

    private MobRoles() {}

    public static void set(Entity mob, UUID id, Role role) {
        if (role != Role.HAMMERER) HAMMERED.remove(id);
        Role before = role == Role.NONE ? ROLES.remove(id) : ROLES.put(id, role);
        if (mob != null && !mob.isRemoved() && before != role && (before != null || role != Role.NONE)) {
            SoundAttractNetwork.INSTANCE.send(PacketDistributor.TRACKING_ENTITY.with(() -> mob), new PilePoseMessage(mob.getId(), role, blockOf(id)));
        }
    }

    public static void set(Entity mob, Role role) {
        set(mob, mob.getUUID(), role);
    }

    public static void setIfFree(Entity mob, Role role) {
        if (!ROLES.containsKey(mob.getUUID())) set(mob, role);
    }

    public static void hammer(Entity mob, BlockState block) {
        if (ROLES.containsKey(mob.getUUID())) return;
        HAMMERED.put(mob.getUUID(), block);
        set(mob, Role.HAMMERER);
    }

    private static int blockOf(UUID id) {
        return Block.getId(HAMMERED.get(id));
    }

    public static void end(Entity mob, UUID id, Role role) {
        if (ROLES.get(id) == role) set(mob, id, Role.NONE);
    }

    public static boolean has(UUID id) {
        return ROLES.containsKey(id);
    }

    static boolean isBody(Entity entity) {
        if (ROLES.isEmpty()) return false;
        Role role = ROLES.get(entity.getUUID());
        return role == Role.MOUND || role == Role.PILLAR || role == Role.SPAN;
    }

    static void clear() {
        ROLES.clear();
        HAMMERED.clear();
    }

    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        UUID id = event.getEntity().getUUID();
        ROLES.remove(id);
        HAMMERED.remove(id);
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        Role role = ROLES.get(event.getTarget().getUUID());
        if (role != null && event.getEntity() instanceof ServerPlayer player) {
            SoundAttractNetwork.INSTANCE.send(PacketDistributor.PLAYER.with(() -> player), new PilePoseMessage(event.getTarget().getId(), role, blockOf(event.getTarget().getUUID())));
        }
    }
}
