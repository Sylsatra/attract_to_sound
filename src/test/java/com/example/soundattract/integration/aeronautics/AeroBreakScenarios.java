package com.example.soundattract.integration.aeronautics;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.config.separate.IntegrationConfig;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

import static com.example.soundattract.integration.aeronautics.AeroPlaneScenarios.*;
import static com.example.soundattract.integration.aeronautics.AeroSwarmScenarios.*;

final class AeroBreakScenarios {
    private AeroBreakScenarios() {}

    static void hangingMobsTearTheHullApart(GameTestHelper helper) {
        ready(helper, () -> {
            IntegrationConfig.SWARM_BREAK_CRAFT.set(true);
            IntegrationConfig.SWARM_CLINGER_MASS.set(0.0);
            ServerSubLevel craft = platform(helper);
            Runnable stop = lift(craft, height(craft), 1.4);
            List<Zombie> mobs = cling(helper, SwarmManager.swarmFor(craft, below(craft)), 6);
            int before = blocks(craft);
            later(900, () -> {
                int left = craft.isRemoved() ? 0 : blocks(craft);
                SoundAttractMod.LOGGER.info("AEROSWARM hanging mobs broke {} of {} blocks", before - left, before);
                helper.assertTrue(left < before, "no block was broken");
                helper.assertTrue(mobs.stream().allMatch(mob -> mob.getY() > GROUND - 2), "a mob fell out of the world");
                stop.run();
                done(helper, craft, mobs);
            });
        });
    }

    static void parkedPlaneIsBrokenForThePilotAboard(GameTestHelper helper) {
        ready(helper, () -> parked(helper, true, true, true));
    }

    static void mobGriefingOffProtectsCraft(GameTestHelper helper) {
        ready(helper, () -> {
            helper.getLevel().getGameRules().getRule(GameRules.RULE_MOBGRIEFING).set(false, helper.getLevel().getServer());
            parked(helper, true, true, false);
        });
    }

    static void breakingIsOffByDefault(GameTestHelper helper) {
        ready(helper, () -> parked(helper, false, true, false));
    }

    static void quietParkedPlaneIsLeftAlone(GameTestHelper helper) {
        ready(helper, () -> parked(helper, true, false, false));
    }

    static void aSoundAtAParkedPlaneGetsItHit(GameTestHelper helper) {
        ready(helper, () -> {
            everyTick(() -> {
                if (tick % 40 == 0) com.example.soundattract.tracking.SoundTracker.addSound(null, ARENA,
                        helper.getLevel().dimension().location().toString(), 32, 10, 60, "minecraft:block.bell.use");
            });
            parked(helper, true, false, true);
        });
    }

    private static void parked(GameTestHelper helper, boolean enabled, boolean pilot, boolean broken) {
        IntegrationConfig.SWARM_BREAK_CRAFT.set(enabled);
        ServerSubLevel craft = craft(helper, 0, 0, 0, set -> BlockPos.betweenClosed(-2, 0, -2, 2, 0, 2)
                .forEach(pos -> set.block(pos, Blocks.OAK_PLANKS.defaultBlockState())));
        later(5, () -> beside(helper, craft, enabled, pilot, broken));
    }

    private static void beside(GameTestHelper helper, ServerSubLevel craft, boolean enabled, boolean pilot, boolean broken) {
        ServerLevel level = helper.getLevel();
        level.setDayTime(18000);
        com.example.soundattract.config.SoundAttractConfig.COMMON.enableStealthMechanics.set(false);
        var villager = pilot ? EntityType.VILLAGER.create(level) : null;
        if (pilot) {
            villager.moveTo(center(craft).x, craft.boundingBox().maxY() + 0.1, center(craft).z, 0, 0);
            villager.setNoAi(true);
            villager.setInvulnerable(true);
            level.addFreshEntity(villager);
        }
        List<Zombie> mobs = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            Zombie mob = EntityType.ZOMBIE.create(level);
            double angle = i * Math.PI / 4;
            mob.moveTo(center(craft).x + Math.cos(angle) * 4.5, GROUND, center(craft).z + Math.sin(angle) * 4.5, 0, 0);
            mob.setBaby(false);
            mob.setPersistenceRequired();
            level.addFreshEntity(mob);
            if (pilot) mob.setTarget(villager);
            mobs.add(mob);
        }
        int before = blocks(craft);
        everyTick(() -> {
            if (pilot && !craft.isRemoved()) mobs.forEach(mob -> mob.setTarget(villager));
            if (tick % 200 == 0) SoundAttractMod.LOGGER.info("AEROSWARM parked t={}: {} have a target, nearest {}", tick,
                    mobs.stream().filter(mob -> mob.getTarget() != null).count(),
                    mobs.stream().mapToDouble(mob -> mob.position().distanceTo(center(craft))).min().orElse(-1));
        });
        later(800, () -> {
            int left = craft.isRemoved() ? 0 : blocks(craft);
            SoundAttractMod.LOGGER.info("AEROSWARM parked: enabled {}, pilot {}: {} of {} blocks broken", enabled, pilot, before - left, before);
            if (pilot && !broken) helper.assertTrue(mobs.stream().anyMatch(mob -> mob.position().distanceTo(center(craft)) < 6), "no mob is beside the craft");
            if (villager != null) villager.discard();
            int items = helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    net.minecraft.world.phys.AABB.ofSize(Vec3.atCenterOf(ARENA), 60, 30, 60)).stream().mapToInt(item -> item.getItem().getCount()).sum();
            SoundAttractMod.LOGGER.info("AEROSWARM {} items dropped beside the craft", items);
            helper.assertTrue(!broken || items > 0, "the broken blocks dropped nothing in the world");
            helper.assertTrue(broken == left < before, (before - left) + " blocks were broken");
            done(helper, craft, mobs);
        });
    }

    static void mobsSurviveACraftComingApart(GameTestHelper helper) {
        ready(helper, () -> {
            IntegrationConfig.SWARM_CLINGER_MASS.set(0.0);
            ServerSubLevel craft = craft(helper, 0, 0, 12, set -> {
                for (BlockPos pos : BlockPos.betweenClosed(-6, 0, -1, 6, 1, 1)) {
                    if (Math.abs(pos.getX()) > 1 || pos.getY() == 0 && pos.getZ() == 0) set.block(pos, Blocks.OAK_PLANKS.defaultBlockState());
                }
            });
            Runnable stop = lift(craft, height(craft), 1.4);
            List<Zombie> mobs = cling(helper, SwarmManager.swarmFor(craft, below(craft)), 12);
            later(20, () -> {
                BlockPos middle = craft.getPlot().getCenterBlock();
                for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-1, -2, -2), middle.offset(1, 2, 2))) helper.getLevel().destroyBlock(pos, false);
            });
            later(200, () -> {
                int pieces = SubLevelContainer.getContainer(helper.getLevel()).getAllSubLevels().size();
                long riding = mobs.stream().filter(Zombie::isPassenger).count();
                SoundAttractMod.LOGGER.info("AEROSWARM split into {} pieces, {} of 12 mobs still hang on", pieces, riding);
                helper.assertTrue(pieces >= 2, "the craft did not come apart, so this proves nothing");
                for (Zombie mob : mobs) {
                    helper.assertTrue(!mob.isRemoved() && mob.getY() > GROUND - 2 && mob.position().distanceTo(Vec3.atCenterOf(ARENA)) < 60,
                            "a mob is lost at " + mob.position());
                }
                stop.run();
                for (var piece : List.copyOf(SubLevelContainer.getContainer(helper.getLevel()).getAllSubLevels())) remove((ServerSubLevel) piece);
                done(helper, craft, mobs);
            });
        });
    }
}
