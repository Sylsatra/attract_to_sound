package com.example.soundattract.client.acting;

import com.example.soundattract.ai.pile.ClingerPose;
import com.example.soundattract.config.ClientConfig;
import com.example.soundattract.integration.aeronautics.AeronauticsCompat;
import com.example.soundattract.integration.aeronautics.CraftGripEntity;
import com.example.soundattract.network.MobMoodMessage.Mood;
import com.example.soundattract.network.MobMoodMessage.Reaction;
import com.example.soundattract.network.MobMoodMessage;
import com.example.soundattract.network.PilePoseMessage.Role;
import com.example.soundattract.network.PilePoseMessage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** Render thread only. */
public final class MobActing {
    private static final float BLEND_TICKS = 5;
    private static final int GRAB_TICKS = 9;
    private static final double CLIMB_SPEED = 0.02;
    private static final double FALL_SPEED = 0.12;
    private static final int KEEP_CLIMBING_TICKS = 6;
    private static final int FORGET_TICKS = 100;
    private static final int LONGEST_FALL_TICKS = 200;
    private static final int CLEANUP_INTERVAL_TICKS = 200;
    private static final double PILLAR_SWAY = 0.2;
    private static final double SPAN_SWAY = 0.12;
    private static final float WAIST = 12F / 16F;
    private static final double STEP_SHAKE = 0.6;
    private static final int STEP_INTERVAL = 8;

    private static final float STEEP = 50, FLAT = 38;
    private static final double MOVING = 0.015;
    private static final double STROKE = 1.1;
    private static final float FASTEST = 1.7F, SLOWEST = 0.12F;
    private static final float STRIKE_RAISED_TICKS = 4, STRIKE_RAISE = 1.2F, STRIKE_STOOP = 0.6F, STRIKE_LEAN = 0.35F;
    private static final double AHEAD = 1.0;
    private static final double DEEP = 2.5;

    private static final double FIST_REACH = 0.42;
    private static final int REACTION_SPREAD_TICKS = 6;
    private static final float VANILLA_CYCLE = (float) (2 * Math.PI / 0.6662);
    private static final float SHORT_STEPS = 1.5F;
    private static final float SEARCHING_PACE = 0.12F, CHASING_PACE = 0.3F;
    private static final int HEAD_AT = PoseClip.HEAD * PoseClip.VALUES;
    private static final int[] ARMS = {PoseClip.RIGHT_ARM * PoseClip.VALUES, PoseClip.LEFT_ARM * PoseClip.VALUES};
    private static final int[] LEGS = {PoseClip.RIGHT_LEG * PoseClip.VALUES, PoseClip.LEFT_LEG * PoseClip.VALUES};
    private static final float[] PLAYED = new float[PoseClip.SIZE], STANDING = new float[PoseClip.SIZE];

    private enum Act {
        NONE(""), CLIMB("climb"), REACH("reach"), BRACE("brace"), SPAN("span"), CROSS("crawl"), GRAB("grab"), HANG("hang"),
        HANG_BY_ONE_HAND("hang_one_hand"), HAMMER("hammer"), HAMMER_LOW("hammer_low"), CARRY("carry", "lift"), THROW("throw"), CARRIED("carried"),
        STRIKE("hang_one_hand"), STRIKE_DOWN("hammer_low"),
        FLY("flail"), FALL("flail", "slip"),
        HEAR("hear"), SPOT("spot"), BREAK("break"), INVESTIGATE("investigate"), CHASE("chase");

        final String clip;
        final String intro;

        Act(String clip) {
            this(clip, null);
        }

        Act(String clip, String intro) {
            this.clip = clip;
            this.intro = intro;
        }

        boolean isHanging() {
            return this == HANG || this == HANG_BY_ONE_HAND || this == STRIKE;
        }

        boolean isBody() {
            return this == CLIMB || this == REACH || this == BRACE || this == SPAN || this == CROSS;
        }

        boolean isMood() {
            return this == HEAR || this == SPOT || this == BREAK || isWalk();
        }

        boolean playsOnce() {
            return this == GRAB || this == THROW;
        }

        boolean isWalk() {
            return this == INVESTIGATE || this == CHASE;
        }

        boolean isClimbing() {
            return this == CLIMB || this == CROSS;
        }
    }

    private static final class Actor {
        Act act = Act.NONE;
        int since;
        int lastTick = -1;
        int lastSeen;
        int climbedAt = -KEEP_CLIMBING_TICKS;
        boolean blocked = true;
        final float[] from = new float[PoseClip.SIZE];
        final float[] now = new float[PoseClip.SIZE];
        float room, roomBefore;
        double strength, strengthBefore;
        Vec3 motion = Vec3.ZERO;
        float stroke, strokeBefore;
        float arms = 1, armsBefore = 1;
        float back, backBefore;
        float heading, headingBefore, slope, slopeBefore;
        boolean headed, steep, clearAhead, onBlocks;
    }

    private static final Map<Integer, Actor> ACTORS = new HashMap<>();
    private static Level level;
    private static long cleanedAt;
    /** The model is shared by all mobs of a type, and vanilla does not reset every rotation. */
    private static final float[] BORROWED = new float[PoseClip.SIZE];
    private static HumanoidModel<?> borrowed;

    private MobActing() {}

    public static void pose(LivingEntity mob, HumanoidModel<?> model, PoseStack poseStack, float partialTick) {
        if (level != mob.level()) {
            level = mob.level();
            ACTORS.clear();
            Wobble.clear();
        }
        Actor actor = ACTORS.get(mob.getId());
        // Re-tracked entities keep their id but restart tickCount at 0.
        if (actor != null && mob.tickCount < actor.lastTick) actor = null;
        if (actor == null) {
            if (!(mob instanceof Mob) || !mob.isAlive() || actOf((Mob) mob, null) == Act.NONE) {
                if (ACTORS.remove(mob.getId()) != null) ModelAnimationMods.resume(mob);
                return;
            }
            actor = new Actor();
            read(model, actor.now);
            ACTORS.put(mob.getId(), actor);
            ModelAnimationMods.pause(mob);
        }
        if (actor.lastTick != mob.tickCount) tick(actor, (Mob) mob);
        float age = mob.tickCount + partialTick;
        float blend = Mth.clamp((age - actor.since) / BLEND_TICKS, 0, 1);
        if (actor.act == Act.NONE && blend >= 1) {
            ACTORS.remove(mob.getId());
            ModelAnimationMods.resume(mob);
            return;
        }
        float[] pose = actor.now;
        borrow(model);
        read(model, pose);
        play(actor, mob, age, pose);
        blend = blend * blend * (3 - 2 * blend);
        for (int i = 0; i < pose.length; i++) pose[i] = Mth.lerp(blend, actor.from[i], pose[i]);
        write(model, pose);
        moveWhole(actor, mob, pose, poseStack, partialTick);
    }

    static void borrow(HumanoidModel<?> model) {
        read(model, BORROWED);
        borrowed = model;
    }

    public static void giveBack(EntityModel<?> model) {
        if (borrowed == null || borrowed != model) return;
        write(borrowed, BORROWED);
        borrowed = null;
    }

    private static void tick(Actor actor, Mob mob) {
        boolean first = actor.lastTick < 0;
        actor.lastTick = mob.tickCount;
        actor.lastSeen = (int) mob.level().getGameTime();
        double time = mob.level().getGameTime();
        if (mob.getY() - mob.yo > CLIMB_SPEED) actor.climbedAt = mob.tickCount;
        if (actor.act.isMood() && PilePoseMessage.roleOf(mob) == Role.NONE) {
            if (actor.act == Act.BREAK) {
                mob.swinging = false;
                mob.attackAnim = mob.oAttackAnim = 0;
            }
            actor.armsBefore = actor.arms;
            actor.backBefore = actor.back;
            actor.back = Mth.approach(actor.back, actor.act == Act.BREAK ? tooCloseBy(mob) : 0, 0.1F);
            actor.arms = Mth.approach(actor.arms, mob.swinging || mob.attackAnim > 0 ? 0 : 1, 0.34F);
        } else {
            follow(actor, mob, first);
        }
        Act act = actOf(mob, actor);
        if (act != actor.act) {
            if (actor.act.isBody() && (act == Act.FALL || act == Act.NONE && !mob.isAlive())) Wobble.shake(mob.position(), 1, time);
            actor.act = act;
            actor.since = mob.tickCount;
            System.arraycopy(actor.now, 0, actor.from, 0, actor.now.length);
        }
        if (act == Act.CROSS && (mob.tickCount + mob.getId()) % STEP_INTERVAL == 0) Wobble.shake(mob.position(), STEP_SHAKE, time);
        actor.roomBefore = actor.room;
        actor.strengthBefore = actor.strength;
        if (first || (mob.tickCount + mob.getId()) % 5 == 0) actor.blocked = !act.isBody() || !Wobble.hasRoom(mob);
        actor.room = Mth.approach(actor.room, actor.blocked ? 0 : 1, 0.2F);
        actor.strength = Mth.lerp(0.25, actor.strength, Wobble.strengthAt(mob.position(), time));
        if (time - cleanedAt > CLEANUP_INTERVAL_TICKS || time < cleanedAt) {
            cleanedAt = (long) time;
            ACTORS.values().removeIf(each -> time - each.lastSeen > FORGET_TICKS);
        }
    }

    private static void follow(Actor actor, Mob mob, boolean first) {
        Vec3 step = mob.position().subtract(mob.xo, mob.yo, mob.zo);
        actor.motion = first ? step : actor.motion.lerp(step, 0.4);
        actor.strokeBefore = actor.stroke;
        float pace = mob.getVehicle() instanceof CraftGripEntity grip && !grip.isInPile() ? 1
                : (float) (step.length() / STROKE) * clipOf(actor.act, mob, actor.since).length();
        actor.stroke += Mth.clamp(pace, SLOWEST, FASTEST);

        double across = actor.motion.horizontalDistance();
        actor.headingBefore = actor.heading;
        actor.slopeBefore = actor.slope;
        if (across > MOVING) {
            float wanted = (float) Math.toDegrees(Mth.atan2(-actor.motion.x, actor.motion.z));
            actor.heading = actor.headed ? Mth.rotLerp(0.3F, actor.heading, wanted) : wanted;
            if (!actor.headed) actor.headingBefore = actor.heading;
            actor.headed = true;
        }
        if (actor.motion.length() > MOVING) {
            actor.slope = Mth.lerp(0.5F, actor.slope, (float) Math.toDegrees(Math.atan2(actor.motion.y, across)));
        }
        actor.steep = actor.slope > (actor.steep ? FLAT : STEEP);
        if (first || (mob.tickCount + mob.getId()) % 5 == 0) {
            Vec3 ahead = Vec3.directionFromRotation(0, actor.headed ? actor.heading : mob.yBodyRot).scale(AHEAD);
            AABB box = mob.getBoundingBox().contract(0, 1, 0).move(0, 0.3, 0);
            actor.clearAhead = mob.level().noBlockCollision(null, box.expandTowards(ahead));
            AABB feet = mob.getBoundingBox();
            actor.onBlocks = !mob.level().noBlockCollision(null, new AABB(feet.minX, feet.minY - 0.1, feet.minZ, feet.maxX, feet.minY, feet.maxZ));
        }
    }

    private static Act actOf(Mob mob, Actor actor) {
        if (!mob.isAlive() || !ClientConfig.MOB_ANIMATIONS.get()) return Act.NONE;
        boolean climbs = actor != null && mob.tickCount - actor.climbedAt < KEEP_CLIMBING_TICKS;
        boolean braces = Math.floorMod(mob.getId(), 3) == 0;
        if (mob.getVehicle() instanceof CraftGripEntity grip) {
            if (grip.isFlying()) return Act.FLY;
            if (grip.isLeaping()) return Act.GRAB;
            if (grip.isThrowing()) return Act.THROW;
            if (grip.victim() >= 0) return grip.isOnRoof() ? Act.STRIKE_DOWN : Act.STRIKE;
            if (grip.isOnRoof()) return grip.isAtWall() ? Act.HAMMER : Act.HAMMER_LOW;
            if (grip.isClimbing()) return Act.CLIMB;
            if (grip.isInPile()) return climbs ? Act.CLIMB : braces ? Act.BRACE : Act.REACH;
            if (grip.tickCount < GRAB_TICKS) return Act.GRAB;
            return ClingerPose.isOneHanded(mob.getId(), grip.drop()) ? Act.HANG_BY_ONE_HAND : Act.HANG;
        }
        if (mob.getVehicle() != null) return PilePoseMessage.roleOf(mob.getVehicle()) == Role.THROWER ? Act.CARRIED : Act.NONE;
        switch (PilePoseMessage.roleOf(mob)) {
            case MOUND:
                return climbs ? Act.CLIMB : braces ? Act.BRACE : Act.REACH;
            case PILLAR:
                return climbs ? Act.CLIMB : Act.BRACE;
            case SPAN:
                return Act.SPAN;
            case CROSSER:
                if (actor == null || actor.steep) return Act.CLIMB;
                return actor.onBlocks ? Act.NONE : actor.clearAhead ? Act.CROSS : Act.CLIMB;
            case HAMMERER:
                return Act.HAMMER;
            case THROWER:
                if (mob.isVehicle()) return Act.CARRY;
                break;
            default:
        }
        if (actor == null) return moodOf(mob);
        if (actor.act == Act.CARRY) return Act.THROW;
        if (actor.act == Act.THROW && mob.tickCount - actor.since < clipOf(Act.THROW, mob, actor.since).length()) return Act.THROW;
        boolean falls = actor.act == Act.FLY || actor.act == Act.FALL;
        if (!mob.onGround() && !mob.isInWater()) {
            if (falls && mob.tickCount - actor.since < LONGEST_FALL_TICKS) return actor.act;
            if (actor.act == Act.CARRIED) return Act.FLY;
            if (!falls && !actor.act.isMood() && actor.act != Act.NONE && actor.act != Act.THROW && mob.getY() - mob.yo < -FALL_SPEED && fallsDeep(mob)) return Act.FALL;
        }
        return moodOf(mob);
    }

    private static Act moodOf(Mob mob) {
        Reaction reaction = MobMoodMessage.reactionOf(mob);
        Mood mood = MobMoodMessage.moodOf(mob);
        if (reaction == Reaction.NONE && mood == Mood.NONE || mob instanceof EnderMan || mob.isNoGravity() || mob.isInWater() || mob.isSleeping()) return Act.NONE;
        if (ClientConfig.REACTION_ANIMATIONS.get()) {
            if (mood == Mood.BREAK) return hasFreeArms(mob) ? Act.BREAK : Act.NONE;
            Act act = reaction == Reaction.HEAR ? Act.HEAR : Act.SPOT;
            int played = mob.tickCount - MobMoodMessage.reactedAt(mob) - Math.floorMod(mob.getId(), REACTION_SPREAD_TICKS);
            if (reaction != Reaction.NONE && played >= 0 && played < clipOf(act, mob, 0).length()) return act;
        }
        if (!walksOwnWay() || !hasFreeArms(mob)) return Act.NONE;
        return switch (mood) {
            case INVESTIGATE -> Act.INVESTIGATE;
            case CHASE -> Act.CHASE;
            default -> Act.NONE;
        };
    }

    private static float tooCloseBy(Mob mob) {
        Vec3 chest = mob.position().add(0, 0.7 * mob.getBbHeight(), 0);
        Vec3 reach = Vec3.directionFromRotation(0, mob.yBodyRot).scale(FIST_REACH * mob.getBbHeight());
        HitResult hit = mob.level().clip(new ClipContext(chest, chest.add(reach), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob));
        return hit.getType() == HitResult.Type.MISS ? 0 : (float) (reach.length() - hit.getLocation().distanceTo(chest)) / (mob.isBaby() ? 0.5F : 1);
    }

    private static boolean walksOwnWay() {
        return switch (ClientConfig.WALK_ANIMATIONS.get()) {
            case ON -> true;
            case OFF -> false;
            case AUTO -> !PoseClips.hasOtherAnimations();
        };
    }

    private static boolean hasFreeArms(Mob mob) {
        return !mob.isUsingItem() && (mob.getMainHandItem().isEmpty() || mob.getMainHandItem().getItem() instanceof TieredItem);
    }

    private static PoseClip clipOf(Act act, LivingEntity mob, int since) {
        return PoseClips.get(act.clip, seed(mob, act == Act.HEAR || act == Act.SPOT ? MobMoodMessage.reactedAt(mob) : act.playsOnce() ? since : 0));
    }

    private static int seed(LivingEntity mob, int time) {
        return mob.getId() * 31 + time;
    }

    private static int offset(LivingEntity mob) {
        return Math.floorMod(mob.getId() * 37, 100);
    }

    static boolean landsAFist(Mob mob) {
        Act act = actOf(mob, null);
        return (act == Act.HAMMER || act == Act.HAMMER_LOW) && clipOf(act, mob, 0).soundsAt(mob.tickCount + offset(mob));
    }

    private static boolean fallsDeep(Mob mob) {
        return mob.level().noBlockCollision(null, mob.getBoundingBox().expandTowards(0, -DEEP, 0));
    }

    private static void play(Actor actor, LivingEntity mob, float age, float[] pose) {
        Act act = actor.act;
        if (act == Act.NONE) return;
        if (act.isMood()) {
            playMood(actor, mob, age, pose);
            return;
        }
        PoseClip clip = clipOf(act, mob, actor.since);
        float played = age - actor.since;
        PoseClip intro = act.intro == null ? null : PoseClips.get(act.intro, seed(mob, actor.since));
        if (intro != null && played < intro.length()) {
            intro.sample(played, pose);
        } else {
            float time = act.isClimbing() ? Mth.lerp(age - mob.tickCount, actor.strokeBefore, actor.stroke) : age;
            clip.sample(clip.loops() ? time + offset(mob) : played, pose);
        }
        if (act == Act.HAMMER_LOW && mob.getId() % 2 == 0) PoseClip.mirror(pose);
        if (act.isClimbing() && PilePoseMessage.roleOf(mob) == Role.CROSSER) {
            float slope = Mth.lerp(age - mob.tickCount, actor.slopeBefore, actor.slope);
            float lean = act == Act.CROSS ? Mth.clamp(-slope * 0.8F, -40, 25) : actor.clearAhead ? Mth.clamp((80 - slope) * 0.7F, 0, 28) : 0;
            pose[PoseClip.ROOT] += lean * Mth.DEG_TO_RAD;
            pose[PoseClip.HEAD * PoseClip.VALUES] -= 0.7F * lean * Mth.DEG_TO_RAD;
            if (actor.headed) {
                pose[PoseClip.ROOT + 1] += Mth.wrapDegrees(Mth.rotLerp(age - mob.tickCount, actor.headingBefore, actor.heading)
                        - Mth.rotLerp(age - mob.tickCount, mob.yBodyRotO, mob.yBodyRot)) * Mth.DEG_TO_RAD;
            }
        }
        if (act.isHanging() && mob.getVehicle() instanceof CraftGripEntity grip) {
            float bend = ClingerPose.armBend(grip.drop());
            pose[PoseClip.RIGHT_ARM * PoseClip.VALUES] += bend;
            if (act == Act.HANG) pose[PoseClip.LEFT_ARM * PoseClip.VALUES] += bend;
            pose[PoseClip.HEAD * PoseClip.VALUES] += 0.3F * bend;
            float trail = ClingerPose.legTrail(Mth.wrapDegrees(mob.yBodyRot - mob.yBodyRotO));
            pose[PoseClip.RIGHT_LEG * PoseClip.VALUES] += trail;
            pose[PoseClip.LEFT_LEG * PoseClip.VALUES] += trail;
        }
        if ((act == Act.STRIKE || act == Act.STRIKE_DOWN) && mob.getVehicle() instanceof CraftGripEntity grip) strike(act, mob, grip, played, age - mob.tickCount, pose);
    }

    private static void strike(Act act, LivingEntity mob, CraftGripEntity grip, float played, float partialTick, float[] pose) {
        Entity victim = mob.level().getEntity(grip.victim());
        if (victim == null) return;
        Vec3 way = AeronauticsCompat.toWorld(mob.level(), victim.getEyePosition(partialTick)).subtract(AeronauticsCompat.toWorld(mob.level(), mob.getEyePosition(partialTick)));
        float up = (float) Mth.atan2(way.y, way.horizontalDistance());
        float aside = Mth.wrapDegrees((float) Math.toDegrees(Mth.atan2(-way.x, way.z)) - Mth.rotLerp(partialTick, mob.yBodyRotO, mob.yBodyRot)) * Mth.DEG_TO_RAD;
        float swing = Mth.clamp((played - STRIKE_RAISED_TICKS) / (CraftGripEntity.STRIKE_LANDS_TICKS - STRIKE_RAISED_TICKS), 0, 1);
        float raised = 1 - swing * swing;
        if (act == Act.STRIKE_DOWN) {
            Arrays.fill(pose, 0);
            pose[PoseClip.ROOT + 1] = aside;
            pose[PoseClip.ROOT] = Mth.lerp(swing, 0.15F, STRIKE_STOOP);
            aside = 0;
            for (int leg : LEGS) pose[leg] = -pose[PoseClip.ROOT];
            pose[ARMS[0]] = -0.6F;
        } else {
            float lean = STRIKE_LEAN * swing;
            pose[PoseClip.ROOT] += lean;
            pose[ARMS[0]] -= lean;
            for (int leg : LEGS) pose[leg] -= lean;
        }
        float stoop = pose[PoseClip.ROOT];
        pose[ARMS[1]] = -Mth.HALF_PI - up - stoop - STRIKE_RAISE * raised;
        pose[ARMS[1] + 1] = Mth.clamp(aside, -1.9F, 0.9F);
        pose[ARMS[1] + 2] = 0;
        pose[HEAD_AT] = Mth.clamp(-up - stoop, -1.2F, 1.2F);
        pose[HEAD_AT + 1] = Mth.clamp(aside, -1.3F, 1.3F);
        pose[HEAD_AT + 2] = 0;
    }

    private static void playMood(Actor actor, LivingEntity mob, float age, float[] pose) {
        Act act = actor.act;
        float partialTick = age - mob.tickCount;
        float pace = Math.min(1, mob.walkAnimation.speed(partialTick));
        float weight = 1, armWeight = 1, legWeight = 1;
        float[] played = PLAYED;
        System.arraycopy(pose, 0, played, 0, pose.length);
        Arrays.fill(played, HEAD_AT, HEAD_AT + 3, 0);
        PoseClip clip = clipOf(act, mob, actor.since);
        if (act.isWalk()) {
            boolean searches = act == Act.INVESTIGATE;
            float steps = mob.walkAnimation.position(partialTick) * (mob.isBaby() ? 3 : 1) / VANILLA_CYCLE * (searches ? SHORT_STEPS : 1);
            clip.sample((steps + offset(mob)) * clip.length(), played);
            if (searches) {
                System.arraycopy(pose, 0, STANDING, 0, pose.length);
                PoseClips.get("investigate_idle", seed(mob, 0)).sample(age + offset(mob), STANDING);
                float walks = Math.min(1, pace / SEARCHING_PACE);
                for (int i = 0; i < played.length; i++) {
                    played[i] = i >= HEAD_AT && i < HEAD_AT + 3 ? played[i] * walks + STANDING[i] : Mth.lerp(walks, STANDING[i], played[i]);
                }
            } else {
                weight = Math.min(1, pace / CHASING_PACE);
            }
            armWeight = weight * Mth.lerp(partialTick, actor.armsBefore, actor.arms);
            legWeight = weight;
            if (mob.getId() % 2 == 0) PoseClip.mirror(played);
        } else {
            clip.sample(clip.loops() ? age + offset(mob) : age - actor.since, played);
            if (act == Act.BREAK) {
                played[PoseClip.ROOT + 5] += 16 * Mth.lerp(partialTick, actor.backBefore, actor.back);
                float up = Mth.clamp(pose[HEAD_AT], -0.9F, 0.9F);
                played[PoseClip.RIGHT_ARM * PoseClip.VALUES] += 0.7F * up;
                played[PoseClip.LEFT_ARM * PoseClip.VALUES] += 0.7F * up;
                legWeight = 1 - Math.min(1, pace / SEARCHING_PACE);
                if (mob.getId() % 2 == 0) PoseClip.mirror(played);
            } else {
                if (mob.getId() % 2 == 0) {
                    PoseClip.mirror(played);
                    legWeight = 0;
                }
                if (!hasFreeArms((Mob) mob)) armWeight = 0;
            }
        }
        for (int i = 0; i < PoseClip.VALUES; i++) {
            pose[i] = weight * played[i];
            int body = PoseClip.BODY * PoseClip.VALUES + i;
            if (clip.moves(PoseClip.BODY)) pose[body] = Mth.lerp(weight, pose[body], played[body]);
            for (int arm : ARMS) pose[arm + i] = Mth.lerp(armWeight, pose[arm + i], played[arm + i]);
            for (int leg : LEGS) pose[leg + i] = Mth.lerp(legWeight, pose[leg + i], played[leg + i]);
        }
        for (int i = 0; i < 3; i++) pose[HEAD_AT + i] += weight * played[HEAD_AT + i];
        if (!clip.moves(PoseClip.RIGHT_LEG)) for (int leg : LEGS) pose[leg] -= pose[PoseClip.ROOT];
    }

    private static void moveWhole(Actor actor, LivingEntity mob, float[] pose, PoseStack poseStack, float partialTick) {
        float room = Mth.lerp(partialTick, actor.roomBefore, actor.room);
        if (room > 0) {
            Vec3 at = mob.getPosition(partialTick);
            Vec3 offset = Wobble.offset(at, mob.level().getGameTime() + partialTick, Mth.lerp(partialTick, actor.strengthBefore, actor.strength));
            double sway = actor.act == Act.SPAN ? SPAN_SWAY : actor.act == Act.BRACE ? PILLAR_SWAY : 0;
            if (sway > 0 && !(mob.getVehicle() instanceof CraftGripEntity)) {
                double angle = mob.getId() * 2.4;
                offset = offset.add(Math.cos(angle) * sway, 0, Math.sin(angle) * sway);
            }
            offset = offset.scale(room).yRot((float) Math.toRadians(Mth.rotLerp(partialTick, mob.yBodyRotO, mob.yBodyRot) - 180));
            poseStack.translate(-offset.x, -offset.y, offset.z);
        }
        int root = PoseClip.ROOT;
        if (pose[root] == 0 && pose[root + 1] == 0 && pose[root + 2] == 0 && pose[root + 4] == 0) return;
        poseStack.translate(pose[root + 3] / 16, WAIST + pose[root + 4] / 16, pose[root + 5] / 16);
        poseStack.mulPose(Axis.YP.rotation(pose[root + 1]));
        poseStack.mulPose(Axis.ZP.rotation(pose[root + 2]));
        poseStack.mulPose(Axis.XP.rotation(pose[root]));
        poseStack.translate(0, -WAIST, 0);
    }

    private static ModelPart part(HumanoidModel<?> model, int bone) {
        return switch (bone) {
            case PoseClip.HEAD -> model.head;
            case PoseClip.BODY -> model.body;
            case PoseClip.RIGHT_ARM -> model.rightArm;
            case PoseClip.LEFT_ARM -> model.leftArm;
            case PoseClip.RIGHT_LEG -> model.rightLeg;
            default -> model.leftLeg;
        };
    }

    private static void read(HumanoidModel<?> model, float[] pose) {
        Arrays.fill(pose, 0, PoseClip.VALUES, 0);
        for (int bone = 1; bone < PoseClip.BONES.length; bone++) {
            ModelPart part = part(model, bone);
            int at = bone * PoseClip.VALUES;
            pose[at] = part.xRot;
            pose[at + 1] = part.yRot;
            pose[at + 2] = part.zRot;
        }
    }

    static void write(HumanoidModel<?> model, float[] pose) {
        for (int bone = 1; bone < PoseClip.BONES.length; bone++) {
            ModelPart part = part(model, bone);
            int at = bone * PoseClip.VALUES;
            part.xRot = pose[at];
            part.yRot = pose[at + 1];
            part.zRot = pose[at + 2];
        }
        model.hat.copyFrom(model.head);
    }
}
