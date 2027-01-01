package com.example.soundattract.client.acting;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PoseClipTest {
    private static final List<String> USED = List.of("climb", "reach", "brace", "span", "crawl", "grab", "hang", "hang_one_hand",
            "hammer", "hammer_low", "lift", "carry", "throw", "carried", "slip", "flail",
            "hear", "spot", "break", "investigate", "investigate_idle", "chase");

    private static Map<String, PoseClip> bundled() throws Exception {
        try (var in = PoseClipTest.class.getResourceAsStream("/assets/soundattract/animations/soundattract.animation.json")) {
            return PoseClips.read(JsonParser.parseReader(new InputStreamReader(in)).getAsJsonObject());
        }
    }

    @Test
    void everyClipIsThereAndLoopsWithoutAJump() throws Exception {
        Map<String, PoseClip> clips = bundled();
        for (String name : USED) assertTrue(clips.containsKey(name), name);
        for (String name : clips.keySet()) {
            PoseClip clip = clips.get(name);
            assertTrue(clip != null && clip.length() > 0, name);
            if (!clip.loops()) continue;
            float[] first = new float[PoseClip.SIZE], last = new float[PoseClip.SIZE];
            clip.sample(0, first);
            clip.sample(clip.length() - 0.001F, last);
            assertArrayEquals(first, last, 0.01F, name);
        }
    }

    @Test
    void bodiesOfABridgeKeepTheirLegsStill() throws Exception {
        Map<String, PoseClip> clips = bundled();
        for (String name : clips.keySet()) {
            if (!name.matches("(brace|span|reach)(_\\d)?")) continue;
            float[] start = new float[PoseClip.SIZE], later = new float[PoseClip.SIZE];
            clips.get(name).sample(0, start);
            for (float time = 0; time < clips.get(name).length(); time++) {
                clips.get(name).sample(time, later);
                for (int bone : new int[]{PoseClip.RIGHT_LEG, PoseClip.LEFT_LEG}) {
                    for (int i = 0; i < 3; i++) assertEquals(start[bone * PoseClip.VALUES + i], later[bone * PoseClip.VALUES + i], 1e-6, name);
                }
            }
        }
    }

    @Test
    void eachFistOfTheHammeringSoundsOncePerLoop() throws Exception {
        Map<String, PoseClip> clips = bundled();
        assertEquals(2 * 10, sounds(clips.get("hammer"), 10));
        assertEquals(10, sounds(clips.get("hammer_low"), 10));
        assertEquals(10, sounds(clips.get("hammer_2"), 10));
        assertEquals(10, sounds(clips.get("hammer_3"), 10));
        assertEquals(2 * 10, sounds(clips.get("hammer_low_2"), 10));
        assertEquals(10, sounds(clips.get("hammer_low_3"), 10));
        assertEquals(0, sounds(clips.get("climb"), 10));
    }

    private static int sounds(PoseClip clip, int loops) {
        int count = 0;
        for (int tick = 100; tick < 100 + loops * clip.length(); tick++) if (clip.soundsAt(tick)) count++;
        return count;
    }

    @Test
    void everyClipHasVariationsAndMobsUseAllOfThem() throws Exception {
        Map<String, PoseClip> clips = bundled();
        Map<String, PoseClip[]> variations = PoseClips.variations(clips);
        for (String name : USED) {
            PoseClip[] all = variations.get(name);
            assertTrue(all.length >= 3, name);
            int[] picked = new int[all.length];
            for (int id = 0; id < 1000; id++) picked[PoseClips.pick(id * 31, all.length)]++;
            for (int count : picked) assertTrue(count > 700 / all.length, name + java.util.Arrays.toString(picked));
            for (PoseClip clip : all) assertEquals(all[0].loops(), clip.loops(), name);
        }
    }

    @Test
    void readsKeysAndPlainValues() {
        PoseClip clip = PoseClip.parse(JsonParser.parseString("""
                {"animation_length": 1, "bones": {"rightArm": {"rotation": {"0.0": [0, 0, 0], "1.0": [-180, 0, 0]}},
                "head": {"rotation": [90, 0, 0]}, "root": {"position": [0, 16, 0]}}}""").getAsJsonObject());
        float[] pose = new float[PoseClip.SIZE];
        clip.sample(10, pose);
        assertEquals(-Math.PI / 2, pose[PoseClip.RIGHT_ARM * PoseClip.VALUES], 1e-5);
        assertEquals(Math.PI / 2, pose[PoseClip.HEAD * PoseClip.VALUES], 1e-5);
        assertEquals(-16, pose[4], 1e-5);
        assertTrue(clip.moves(PoseClip.HEAD) && !clip.moves(PoseClip.BODY));
    }
}
