package com.example.soundattract.ai;

import com.example.soundattract.SoundAttractMod;
import com.example.soundattract.config.GoalArbitrationConfig;
import com.example.foreignmod.testgoal.ForeignProbeGoal;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.level.block.Blocks;
import com.example.soundattract.testing.GameTestHolder;
import com.example.soundattract.testing.PrefixGameTestTemplate;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.TimeUnit;

@GameTestHolder("soundattract_goaldiagnostics")
@PrefixGameTestTemplate(false)
public final class GoalDiagnosticsGameTests {
    @GameTest(template = "empty", timeoutTicks = 80)
    public void profilingReportAndBothYieldModesWork(GameTestHelper helper) {
        for (int x = 0; x <= 8; x++) {
            for (int z = 0; z <= 8; z++) helper.setBlock(x, 0, z, Blocks.STONE);
        }
        Mob mob = helper.spawn(EntityType.ZOMBIE, 3, 1, 3);
        Mob otherMob = helper.spawn(EntityType.ZOMBIE, 6, 1, 6);

        boolean previousYieldEnabled = GoalArbitrationConfig.ENABLE_YIELD_RULES.get();
        List<? extends String> previousRules = GoalArbitrationConfig.YIELD_RULES.get();
        boolean previousAdaptiveEnabled = GoalArbitrationConfig.ENABLE_ADAPTIVE_CAPTURE.get();
        require(GoalProfiler.start(null, mob.getUUID(), "minecraft:zombie", 1, 30, false),
                "a goal profile capture should start");

        helper.runAfterDelay(6, () -> {
            try {
                GoalProfiler.enterMob(mob);
                new WrappedGoal(1, new SoundAttractProbeGoal()).canUse();
                GoalProfiler.exitMob();
                GoalProfiler.ProfileReport timingReport = GoalProfiler.stop();
                require(timingReport != null && !timingReport.metrics().isEmpty(),
                        "a scoped capture should contain wrapped-goal timing rows; report=" + timingReport);
                require(timingReport.metrics().stream().allMatch(row -> row.entityType().equals("minecraft:zombie")),
                        "the exact-entity capture must not include other entity types");

                WrappedGoal soundCurrent = new WrappedGoal(1, new SoundAttractProbeGoal());
                WrappedGoal foreignCandidate = new WrappedGoal(2, new ForeignProbeGoal());
                String rule = "minecraft:zombie;" + SoundAttractProbeGoal.class.getName()
                        + ";" + ForeignProbeGoal.class.getName() + ";*";
                GoalArbitrationConfig.ENABLE_YIELD_RULES.set(true);
                GoalArbitrationConfig.YIELD_RULES.set(List.of(rule));
                GoalArbitrationConfig.refreshRules();
                GoalProfiler.enterMob(mob);
                require(soundCurrent.canBeReplacedBy(foreignCandidate),
                        "a matching rule must let the foreign goal replace Sound Attract");
                require(!foreignCandidate.canBeReplacedBy(soundCurrent),
                        "a matching rule must stop Sound Attract from displacing the foreign goal");
                GoalProfiler.exitMob();

                GoalArbitrationConfig.ENABLE_YIELD_RULES.set(false);
                GoalArbitrationConfig.refreshRules();
                GoalArbitrationConfig.ENABLE_ADAPTIVE_CAPTURE.set(true);
                require(GoalProfiler.start(null, mob.getUUID(), "minecraft:zombie", 1, 20, true),
                        "an adaptive capture should start after the previous capture stops");
                GoalProfiler.enterMob(mob);
                require(soundCurrent.canBeReplacedBy(foreignCandidate),
                        "adaptive capture should yield the selected mob's conflicting goal");
                GoalProfiler.exitMob();
                GoalProfiler.enterMob(otherMob);
                require(!soundCurrent.canBeReplacedBy(foreignCandidate),
                        "adaptive yielding must not affect unselected mobs");
                GoalProfiler.exitMob();

                GoalProfiler.ProfileReport adaptiveReport = GoalProfiler.stop();
                require(adaptiveReport != null && adaptiveReport.events().stream()
                                .anyMatch(event -> event.event().equals("adaptive_yield")),
                        "the profile must record adaptive-yield decisions");

                var files = GoalProfileReportWriter.write(adaptiveReport).get(10, TimeUnit.SECONDS);
                try {
                    String html = Files.readString(files.htmlPath(), StandardCharsets.UTF_8);
                    String json = Files.readString(files.jsonPath(), StandardCharsets.UTF_8);
                    require(html.contains("Goal profile") && html.contains("adaptive_yield"),
                            "the offline HTML report should embed the capture data");
                    require(json.contains("adaptiveYield") && json.contains("adaptive_yield"),
                            "the JSON report should include adaptive mode and its decisions");
                } finally {
                    Files.deleteIfExists(files.htmlPath());
                    Files.deleteIfExists(files.jsonPath());
                }
                helper.succeed();
            } catch (Throwable error) {
                GoalProfiler.stop();
                throw new AssertionError("goal diagnostics GameTest failed", error);
            } finally {
                GoalProfiler.exitMob();
                GoalProfiler.stop();
                GoalArbitrationConfig.ENABLE_YIELD_RULES.set(previousYieldEnabled);
                GoalArbitrationConfig.YIELD_RULES.set(previousRules);
                GoalArbitrationConfig.ENABLE_ADAPTIVE_CAPTURE.set(previousAdaptiveEnabled);
                GoalArbitrationConfig.refreshRules();
                mob.discard();
                otherMob.discard();
            }
        });
    }

    private static final class SoundAttractProbeGoal extends Goal {
        private SoundAttractProbeGoal() { setFlags(EnumSet.of(Flag.MOVE)); }
        @Override public boolean canUse() { return false; }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
