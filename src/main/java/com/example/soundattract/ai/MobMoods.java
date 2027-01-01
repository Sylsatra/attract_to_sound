package com.example.soundattract.ai;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.network.MobMoodMessage;
import com.example.soundattract.network.MobMoodMessage.Mood;
import com.example.soundattract.network.MobMoodMessage.Reaction;
import com.example.soundattract.network.SoundAttractNetwork;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import com.example.soundattract.platform.eventbus.api.SubscribeEvent;
import com.example.soundattract.platform.fml.common.Mod;
import com.example.soundattract.platform.event.entity.living.LivingChangeTargetEvent;
import com.example.soundattract.platform.event.entity.player.PlayerEvent;
import com.example.soundattract.platform.event.server.ServerStoppedEvent;
import com.example.soundattract.platform.event.TickEvent;
import com.example.soundattract.platform.network.PacketDistributor;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Mod.EventBusSubscriber(modid = SoundAttractMod.MOD_ID)
public final class MobMoods {
    private static final int CALM_DOWN_TICKS = 15;
    private static final int HEARS_AGAIN_TICKS = 200;
    private static final int SPOTS_AGAIN_TICKS = 100;
    private static final int CHECK_TARGET_TICKS = 10;

    private static final class State {
        final Mob mob;
        boolean investigating, rushing, breaking, chasing, checkTarget;
        boolean heard;
        Mood shown = Mood.NONE;
        long busyAt = Long.MIN_VALUE / 2, investigatedAt = Long.MIN_VALUE / 2, chasedAt = Long.MIN_VALUE / 2;

        State(Mob mob) {
            this.mob = mob;
        }

        Mood mood() {
            return breaking ? Mood.BREAK : chasing || rushing ? Mood.CHASE : investigating ? Mood.INVESTIGATE : Mood.NONE;
        }
    }

    private static final Map<UUID, State> STATES = new ConcurrentHashMap<>();

    private MobMoods() {}

    public static void investigates(Mob mob, boolean heardIt) {
        State state = stateOf(mob);
        if (state == null) return;
        state.investigating = true;
        state.heard |= heardIt;
    }

    public static void stopsInvestigating(Mob mob) {
        State state = STATES.get(mob.getUUID());
        if (state == null) return;
        state.investigating = false;
        state.rushing = false;
    }

    public static void rushes(Mob mob, boolean rushing) {
        State state = rushing ? stateOf(mob) : STATES.get(mob.getUUID());
        if (state != null) state.rushing = rushing;
    }

    static boolean isRushing(Mob mob) {
        State state = STATES.get(mob.getUUID());
        return state != null && state.rushing;
    }

    public static void breaksBlocks(Mob mob, boolean breaking) {
        State state = breaking ? stateOf(mob) : STATES.get(mob.getUUID());
        if (state != null) state.breaking = breaking;
    }

    static Mood shown(Mob mob) {
        State state = STATES.get(mob.getUUID());
        return state == null ? Mood.NONE : state.shown;
    }

    private static State stateOf(Mob mob) {
        if (mob.level().isClientSide) return null;
        return STATES.compute(mob.getUUID(), (id, state) -> state == null || state.mob != mob ? new State(mob) : state);
    }

    /** Read at the end of the tick: a later listener can still cancel the change. */
    @SubscribeEvent
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        if (!(event.getEntity() instanceof Mob mob)) return;
        State state = event.getNewTarget() == null ? STATES.get(mob.getUUID()) : stateOf(mob);
        if (state != null) state.checkTarget = true;
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        for (Iterator<State> states = STATES.values().iterator(); states.hasNext(); ) {
            State state = states.next();
            if (state.mob.isRemoved() || !state.mob.isAlive() || !update(state, state.mob.level().getGameTime())) states.remove();
        }
    }

    private static boolean update(State state, long now) {
        Reaction reaction = Reaction.NONE;
        if (state.checkTarget || (now + state.mob.getId()) % CHECK_TARGET_TICKS == 0) {
            state.checkTarget = false;
            LivingEntity target = state.mob.getTarget();
            boolean chases = target != null && target.isAlive();
            if (chases && !state.chasing && target instanceof Player && now - state.chasedAt > SPOTS_AGAIN_TICKS) reaction = Reaction.SPOT;
            state.chasing = chases;
        }
        if (state.heard) {
            state.heard = false;
            if (!state.chasing && now - state.investigatedAt > HEARS_AGAIN_TICKS) reaction = Reaction.HEAR;
        }
        if (state.chasing) state.chasedAt = now;
        if (state.investigating) state.investigatedAt = now;
        Mood mood = state.mood();
        if (mood != Mood.NONE) state.busyAt = now;
        boolean calm = mood != Mood.NONE || now - state.busyAt >= CALM_DOWN_TICKS;
        if (reaction != Reaction.NONE || calm && mood != state.shown) {
            state.shown = mood;
            MobMoodMessage message = new MobMoodMessage(state.mob.getId(), mood, reaction);
            SoundAttractNetwork.INSTANCE.send(PacketDistributor.TRACKING_ENTITY.with(() -> state.mob), message);
        }
        return mood != Mood.NONE || now - state.busyAt <= HEARS_AGAIN_TICKS;
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        State state = STATES.get(event.getTarget().getUUID());
        if (state == null || state.shown == Mood.NONE || !(event.getEntity() instanceof ServerPlayer player)) return;
        MobMoodMessage message = new MobMoodMessage(event.getTarget().getId(), state.shown, Reaction.NONE);
        SoundAttractNetwork.INSTANCE.send(PacketDistributor.PLAYER.with(() -> player), message);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        STATES.clear();
    }
}
