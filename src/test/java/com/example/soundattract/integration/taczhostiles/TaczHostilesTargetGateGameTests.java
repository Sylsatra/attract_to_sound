package com.example.soundattract.integration.taczhostiles;

import com.example.soundattract.config.SoundAttractConfig;
import com.example.soundattract.camo.CamoLayer;
import com.example.soundattract.camo.CamouflageCapability;
import com.example.soundattract.event.FovEvents;
import com.example.soundattract.event.StealthDetectionEvents;
import com.example.soundattract.mixin.TaczMixinBootstrapStatus;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.GameType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.tslat.smartbrainlib.api.core.BrainActivityGroup;
import net.tslat.smartbrainlib.api.core.behaviour.GroupBehaviour;
import net.tslat.smartbrainlib.api.core.behaviour.custom.target.SetPlayerLookTarget;

@GameTestHolder("soundattract_taczhostiles")
@PrefixGameTestTemplate(false)
public final class TaczHostilesTargetGateGameTests {
    @GameTest(template = "empty", batch = "hostiles_invisibility", timeoutTicks = 40)
    public void scavengerReleasesInvisiblePlayerAndCanReacquireAfterVisibilityReturns(GameTestHelper helper)
            throws ReflectiveOperationException {
        EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(
                ResourceLocation.fromNamespaceAndPath("tacz_hostiles", "scavenger"));
        require(type != null, "the real TaCZ Hostiles Scavenger must be registered");
        prepareLane(helper, Blocks.STONE, 10);
        Mob scavenger = helper.spawn(asMobType(type), 3, 81, 3);
        scavenger.setNoAi(true);
        FakePlayer player = new FakePlayer(helper.getLevel(),
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "invisible-test"));
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 81, 8))));
        boolean oldStealth = SoundAttractConfig.COMMON.enableStealthMechanics.get();
        try {
            SoundAttractConfig.COMMON.enableStealthMechanics.set(true);
            Class<?> scavengerBase = scavenger.getClass().getSuperclass();
            var acquire = scavengerBase.getDeclaredMethod("acquireTarget", LivingEntity.class);
            acquire.setAccessible(true);
            var face = scavengerBase.getMethod("forceLockRotationOnTarget");
            var refresh = scavengerBase.getMethod("checkForCloserTarget");
            var brain = scavenger.getBrain();
            scavenger.setYRot(0.0F);
            scavenger.setYHeadRot(0.0F);
            scavenger.setYBodyRot(0.0F);
            scavenger.setXRot(0.0F);
            require(!TaczHostilesTargetGate.shouldSuppress(scavenger, player),
                    "the visible fixture player must pass Sound Attract's detection check at " + player.position()
                            + " from Scavenger at " + scavenger.position() + sightDetails(scavenger, player));
            acquire.invoke(scavenger, player);
            require(brain.getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null) == player,
                    "the native NPC must acquire a visible player as its brain target");
            brain.setMemory(MemoryModuleType.LOOK_TARGET, new EntityTracker(player, true));
            brain.setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(new EntityTracker(player, false), 1.0F, 0));
            require(brain.hasMemoryValue(MemoryModuleType.LOOK_TARGET) && brain.hasMemoryValue(MemoryModuleType.WALK_TARGET),
                    "the fixture must seed registered look and walk memories");

            player.setInvisible(true);
            player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(8, 81, 5))));
            var sight = scavengerBase.getMethod("hasLineOfSight", LivingEntity.class);
            require(!(boolean) sight.invoke(scavenger, player),
                    "the Scavenger's native visibility check must reject the invisible player");
            float beforeYaw = scavenger.getYRot();
            refresh.invoke(scavenger);
            face.invoke(scavenger);
            require(!brain.hasMemoryValue(MemoryModuleType.ATTACK_TARGET) && scavenger.getTarget() != player,
                    "an invisible player must leave both target slots before tracking continues: brain="
                            + brain.getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null) + ", mob=" + scavenger.getTarget());
            require(!brain.hasMemoryValue(MemoryModuleType.LOOK_TARGET)
                            && !brain.hasMemoryValue(MemoryModuleType.WALK_TARGET),
                    "entity-bound look and walk memories for the invisible player must clear");
            require(scavenger.getYRot() == beforeYaw,
                    "the Scavenger must not turn toward the invisible player's new position");
            acquire.invoke(scavenger, player);
            require(!brain.hasMemoryValue(MemoryModuleType.ATTACK_TARGET),
                    "the native acquisition path must reject the still-invisible player");

            Vec3 relocated = player.position();
            player.setPos(scavenger.position().add(0.0D, 0.0D, 1.5D));
            brain.setMemory(MemoryModuleType.NEAREST_PLAYERS, java.util.List.of(player));
            var idleLook = getIdlePlayerLook(scavengerBase, scavenger);
            long now = helper.getLevel().getGameTime();
            require(!idleLook.tryStart(helper.getLevel(), scavenger, now),
                    "idle looking must ignore an invisible player even within two blocks");
            player.setInvisible(false);
            require(idleLook.tryStart(helper.getLevel(), scavenger, now),
                    "idle looking must still accept a visible player");
            require(brain.getMemory(MemoryModuleType.LOOK_TARGET).orElse(null) instanceof EntityTracker tracker
                            && tracker.getEntity() == player,
                    "the native idle behavior must remember the visible player");
            idleLook.doStop(helper.getLevel(), scavenger, now);

            player.setPos(relocated);
            acquire.invoke(scavenger, player);
            require(brain.getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null) == player,
                    "the same player must be eligible for acquisition after invisibility ends");
            face.invoke(scavenger);
            require(scavenger.getYRot() != beforeYaw, "native facing must resume for a visible target");
            helper.succeed();
        } finally {
            SoundAttractConfig.COMMON.enableStealthMechanics.set(oldStealth);
            player.discard();
            scavenger.discard();
        }
    }

    /** A crawling player (vanilla, or ParCool's crawl) is hard to detect, but must never be aimed at without being shot at. */
    @GameTest(template = "empty", batch = "hostiles_prone", timeoutTicks = 420)
    public void scavengerNeverAimsAtPronePlayerItMayNotShoot(GameTestHelper helper) {
        proneScenario(helper, ResourceLocation.fromNamespaceAndPath("tacz_hostiles", "scavenger"));
    }

    /** The separate TaCZ NPCs mod, which has a shooting behavior of its own. */
    @GameTest(template = "empty", batch = "npcs_prone", timeoutTicks = 420)
    public void banditNeverAimsAtPronePlayerItMayNotShoot(GameTestHelper helper) {
        if (!net.minecraftforge.fml.ModList.get().isLoaded("tacz_npc")) {
            helper.succeed();
            return;
        }
        proneScenario(helper, ResourceLocation.fromNamespaceAndPath("tacz_npc", "bandit"));
    }

    private static void proneScenario(GameTestHelper helper, ResourceLocation shooterId) {
        prepareLane(helper, Blocks.STONE, 20);
        for (int y = 81; y <= 84; y++) {
            for (int z = 0; z <= 20; z++) { helper.setBlock(0, y, z, Blocks.STONE); helper.setBlock(9, y, z, Blocks.STONE); }
            for (int x = 0; x <= 9; x++) { helper.setBlock(x, y, 0, Blocks.STONE); helper.setBlock(x, y, 20, Blocks.STONE); }
        }
        EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(shooterId);
        require(type != null && type.toString().contains(shooterId.getPath()), shooterId + " must be registered");
        var level = helper.getLevel();
        Mob scavenger = helper.spawn(asMobType(type), 4, 81, 3);
        scavenger.finalizeSpawn(level, level.getCurrentDifficultyAt(scavenger.blockPosition()),
                net.minecraft.world.entity.MobSpawnType.COMMAND, null, null);
        // Both mods roll a random gun, which may be a slow or empty one: use one with a full magazine for each.
        Mob owner = asMobType(ForgeRegistries.ENTITY_TYPES.getValue(
                ResourceLocation.fromNamespaceAndPath("tacz_hostiles", "scavenger"))).create(level);
        for (int i = 0; i < 200; i++) {
            owner.finalizeSpawn(level, level.getCurrentDifficultyAt(scavenger.blockPosition()),
                    net.minecraft.world.entity.MobSpawnType.COMMAND, null, null);
            var gunTag = owner.getMainHandItem().getTag();
            if (gunTag != null && gunTag.getInt("GunCurrentAmmoCount") >= 25) break;
        }
        scavenger.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, owner.getMainHandItem().copy());
        scavenger.setYRot(0.0F);
        FakePlayer player = new FakePlayer(level,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "prone-test"));
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(4, 81, 13))));
        level.addNewPlayer(player);
        int[] seen = {0}, shots = {0}, ammo = {-1}, blocked = {0}, worst = {0}, prone = {-1}, lost = {-1}, aimedAfterLoss = {0}, shotsAfterLoss = {0}, stood = {-1}, found = {-1};
        boolean[] noticed = {false};
        helper.onEachTick(() -> {
            int tick = (int) helper.getTick();
            var held = scavenger.getBrain().getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null);
            var tag = scavenger.getMainHandItem().getTag();
            int now = tag == null ? -1 : tag.getInt("GunCurrentAmmoCount");
            boolean fired = ammo[0] > now && now >= 0;
            if (fired) shots[0]++;
            ammo[0] = now;
            if (held == player) seen[0]++;
            if (prone[0] < 0 && (shots[0] > 0 || tick > 150)) {
                com.example.soundattract.SoundAttractMod.LOGGER.info("HOSTILE " + shooterId.getPath() + " prone at {} seen {} shots {}{}", tick, seen[0], shots[0], sightDetails(scavenger, player));
                prone[0] = tick; shots[0] = 0; player.setPose(net.minecraft.world.entity.Pose.SWIMMING);
            }
            if (prone[0] < 0) return;
            if (stood[0] >= 0) {
                if (held == player && found[0] < 0) found[0] = tick;
                if (found[0] < 0) scavenger.setYRot((float) Math.toDegrees(Math.atan2(-(player.getX() - scavenger.getX()), player.getZ() - scavenger.getZ())));
                return;
            }
            boolean stuck = held == player && TaczHostilesTargetGate.shouldSuppress(scavenger, player);
            blocked[0] = stuck ? blocked[0] + 1 : 0; worst[0] = Math.max(worst[0], blocked[0]);
            if (held != player && lost[0] < 0) lost[0] = tick;
            if (lost[0] >= 0 && StealthDetectionEvents.canMobSense(scavenger, player)) noticed[0] = true;
            if (lost[0] >= 0 && !noticed[0] && held == player) aimedAfterLoss[0]++;
            if (lost[0] >= 0 && !noticed[0] && fired) shotsAfterLoss[0]++;
            if ((tick - prone[0]) % 20 == 0) com.example.soundattract.SoundAttractMod.LOGGER.info("HOSTILE " + shooterId.getPath() + " +{} held {} mobTarget {} stuck {} shots {} ammo {} yaw {}{}", tick - prone[0], held == player, scavenger.getTarget() == player, stuck, shots[0], now, scavenger.getYRot(), sightDetails(scavenger, player));
        });
        helper.runAtTickTime(320, () -> {
            stood[0] = 320;
            player.setPose(net.minecraft.world.entity.Pose.STANDING);
        });
        helper.runAtTickTime(400, () -> {
            String facts = " [seen=" + seen[0] + ", prone at " + prone[0] + ", shots while prone=" + shots[0] + ", longest aim without permission to fire="
                    + worst[0] + ", target lost at " + lost[0] + ", aimed again for " + aimedAfterLoss[0] + ", shots after losing it=" + shotsAfterLoss[0] + ", found standing at " + found[0] + "]";
            com.example.soundattract.SoundAttractMod.LOGGER.info("HOSTILE " + shooterId.getPath() + " done{}", facts);
            level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
            scavenger.discard();
            require(seen[0] > 0, "the standing player must be targeted first" + facts);
            require(worst[0] <= 1, "the Scavenger must not keep aiming at a prone player while its shots are blocked" + facts);
            require(shots[0] > 0, "the Scavenger must keep firing until it has lost the prone player" + facts);
            require(lost[0] >= 0 && aimedAfterLoss[0] == 0 && shotsAfterLoss[0] == 0, "the Scavenger must lose a prone player it cannot detect" + facts);
            require(found[0] >= 0, "the Scavenger must find the player again once it stands up" + facts);
            helper.succeed();
        });
    }

    @SuppressWarnings("unchecked")
    private static BehaviorControl<Mob> getIdlePlayerLook(Class<?> scavengerBase, Mob scavenger)
            throws ReflectiveOperationException {
        var idle = (BrainActivityGroup<?>) scavengerBase.getMethod("getIdleTasks").invoke(scavenger);
        for (var behavior : idle.getBehaviours()) {
            if (!(behavior instanceof GroupBehaviour<?> group)) continue;
            var children = group.getBehaviours();
            while (children.hasNext()) {
                var child = children.next();
                if (child instanceof SetPlayerLookTarget<?>) return (BehaviorControl<Mob>) child;
            }
        }
        throw new AssertionError("the Scavenger must have its native idle player look behavior");
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public void loadedHostileUsesMixinGateAndMobCamoLayers(GameTestHelper helper) {
        require(net.minecraftforge.fml.ModList.get().isLoaded("tacz_hostiles"),
                "the real TaCZ Hostiles mod must be loaded in this GameTest run");
        require(TaczMixinBootstrapStatus.isHostilesPluginLoaded(),
                "the optional TaCZ Hostiles Mixin plugin must run");

        prepareLane(helper, Blocks.GRASS_BLOCK, 36);
        boolean oldStealth = SoundAttractConfig.COMMON.enableStealthMechanics.get();
        boolean oldFallback = SoundAttractConfig.COMMON.legacyStealthVanillaFallback.get();
        boolean oldSmartEdges = SoundAttractConfig.COMMON.edgeMobSmartBehavior.get();
        double oldRange = SoundAttractConfig.COMMON.maxStealthDetectionRange.get();
        boolean oldEnvironmentalCamo = SoundAttractConfig.COMMON.enableEnvironmentalCamouflage.get();
        boolean oldMismatchPenalty = SoundAttractConfig.COMMON.enableEnvironmentalMismatchPenalty.get();
        double oldCamoEffectiveness = SoundAttractConfig.COMMON.environmentalCamouflageMaxEffectiveness.get();
        int oldCamoThreshold = SoundAttractConfig.COMMON.environmentalCamouflageColorMatchThreshold.get();
        String oldSamplingMode = SoundAttractConfig.COMMON.environmentalCamouflageSamplingMode.get();

        EntityType<?> scavengerType = ForgeRegistries.ENTITY_TYPES.getValue(
                ResourceLocation.fromNamespaceAndPath("tacz_hostiles", "scavenger"));
        require(scavengerType != null, "TaCZ Hostiles must register its Scavenger entity type");
        Entity scavengerEntity = helper.spawn(asMobType(scavengerType), 3, 81, 3);
        require(scavengerEntity.getClass().getName().equals(
                        "com.corrinedev.tachostiles.common.entity.ScavengerEntity"),
                "the shooter fixture must be TaCZ Hostiles' actual Scavenger class");
        try {
            Class.forName("com.corrinedev.tachostiles.common.entity.behavior.TaczShootAttack", true,
                    TaczHostilesTargetGateGameTests.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            throw new AssertionError("TaCZ Hostiles' shooting behavior class must be present", e);
        }
        require(TaczMixinBootstrapStatus.isHostilesMixinApplied(),
                "the real TaCZ shooting behavior must receive Sound Attract's Mixin; last check: "
                        + TaczMixinBootstrapStatus.getHostilesLastMixinDecision());
        Mob shooter = (Mob) scavengerEntity;
        Mob target = helper.spawn(EntityType.ZOMBIE, 3, 81, 17);
        try {
            SoundAttractConfig.COMMON.enableStealthMechanics.set(true);
            SoundAttractConfig.COMMON.legacyStealthVanillaFallback.set(false);
            SoundAttractConfig.COMMON.edgeMobSmartBehavior.set(false);
            SoundAttractConfig.COMMON.maxStealthDetectionRange.set(64.0);
            SoundAttractConfig.COMMON.enableEnvironmentalCamouflage.set(true);
            SoundAttractConfig.COMMON.enableEnvironmentalMismatchPenalty.set(false);
            SoundAttractConfig.COMMON.environmentalCamouflageMaxEffectiveness.set(0.70);
            SoundAttractConfig.COMMON.environmentalCamouflageColorMatchThreshold.set(765);
            SoundAttractConfig.COMMON.environmentalCamouflageSamplingMode.set("average_area");
            shooter.setYRot(0.0F);
            shooter.setYHeadRot(0.0F);
            shooter.setXRot(0.0F);
            shooter.setNoAi(true);
            target.setNoAi(true);
            target.setYRot(0.0F);

            require(!TaczHostilesTargetGate.shouldSuppress(shooter, target),
                    "the real Scavenger must pass the shared gate for an in-range uncamoed mob" + sightDetails(shooter, target));

            int grassColor = helper.getLevel().getBlockState(target.blockPosition().below())
                    .getMapColor(helper.getLevel(), target.blockPosition().below()).col;
            var camouflageLayer = new CamoLayer(grassColor, "gametest", 5.0F, 5.0F,
                    false, helper.getLevel().getGameTime(), 1L, 0.0F, 0.0F, 0.0F);
            var capability = target.getCapability(CamouflageCapability.INSTANCE);
            require(capability.isPresent(), "the layered-camouflage capability must attach to a mob target");
            capability.ifPresent(camo -> camo.setLayers(java.util.List.of(camouflageLayer)));
            require(TaczHostilesTargetGate.shouldSuppress(shooter, target),
                    "a matching full-strength camo layer must shorten mob detection enough to suppress this shot");
            capability.ifPresent(camo -> camo.setLayers(java.util.List.of()));
            require(!TaczHostilesTargetGate.shouldSuppress(shooter, target),
                    "clearing the camo layer must restore detection at the same distance");

            var fartherTarget = helper.absolutePos(new BlockPos(3, 81, 31));
            target.setPos(fartherTarget.getX() + 0.5D, fartherTarget.getY(), fartherTarget.getZ() + 0.5D);
            // The jump there counts as movement on the first check, which lengthens the detection range.
            StealthDetectionEvents.canMobDetectLivingEntity(shooter, target);
            require(TaczHostilesTargetGate.shouldSuppress(shooter, target),
                    "the real Scavenger gate must reject a target beyond the configured detection range" + sightDetails(shooter, target));
            target.discard();
            require(TaczHostilesTargetGate.shouldSuppress(shooter, target),
                    "the shooting gate must reject a removed target");
            helper.succeed();
        } finally {
            SoundAttractConfig.COMMON.enableStealthMechanics.set(oldStealth);
            SoundAttractConfig.COMMON.legacyStealthVanillaFallback.set(oldFallback);
            SoundAttractConfig.COMMON.edgeMobSmartBehavior.set(oldSmartEdges);
            SoundAttractConfig.COMMON.maxStealthDetectionRange.set(oldRange);
            SoundAttractConfig.COMMON.enableEnvironmentalCamouflage.set(oldEnvironmentalCamo);
            SoundAttractConfig.COMMON.enableEnvironmentalMismatchPenalty.set(oldMismatchPenalty);
            SoundAttractConfig.COMMON.environmentalCamouflageMaxEffectiveness.set(oldCamoEffectiveness);
            SoundAttractConfig.COMMON.environmentalCamouflageColorMatchThreshold.set(oldCamoThreshold);
            SoundAttractConfig.COMMON.environmentalCamouflageSamplingMode.set(oldSamplingMode);
            shooter.discard();
        }
    }

    private static void prepareLane(GameTestHelper helper, net.minecraft.world.level.block.Block floor, int maxZ) {
        for (int x = 0; x <= 9; x++) {
            for (int z = 0; z <= maxZ; z++) {
                helper.setBlock(x, 80, z, floor);
                helper.setBlock(x, 81, z, Blocks.AIR);
                helper.setBlock(x, 82, z, Blocks.AIR);
            }
        }
    }

    private static String sightDetails(Mob observer, LivingEntity target) {
        double range = target instanceof net.minecraft.world.entity.player.Player player
                ? StealthDetectionEvents.getRealisticStealthDetectionRange(player, observer, observer.level())
                : StealthDetectionEvents.getRealisticStealthDetectionRange((Mob) target, observer, observer.level());
        return " [range=" + range + ", distance=" + observer.distanceTo(target)
                + ", fov=" + FovEvents.isTargetInFov(observer, target, false)
                + ", sight=" + FovEvents.hasSmartLineOfSight(observer, target) + "]";
    }

    @SuppressWarnings("unchecked")
    private static EntityType<? extends Mob> asMobType(EntityType<?> type) {
        return (EntityType<? extends Mob>) type;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
