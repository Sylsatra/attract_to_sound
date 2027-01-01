package com.example.soundattract.client.acting;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Arrays;
import java.util.Map;
import java.util.TreeMap;

/** Bedrock animation clip. Molang expressions are not supported. */
public final class PoseClip {
    static final String[] BONES = {"root", "head", "body", "rightArm", "leftArm", "rightLeg", "leftLeg"};
    static final int ROOT = 0, HEAD = 1, BODY = 2, RIGHT_ARM = 3, LEFT_ARM = 4, RIGHT_LEG = 5, LEFT_LEG = 6;
    static final int VALUES = 6;
    static final int SIZE = BONES.length * VALUES;
    private static final float TICKS_PER_SECOND = 20;

    private record Channel(float[] times, float[][] values, boolean smooth) {
        void sample(float time, float[] out, int at) {
            int found = Arrays.binarySearch(times, time);
            int next = found < 0 ? -found - 1 : found + 1;
            if (next == 0 || next == times.length) {
                System.arraycopy(values[next == 0 ? 0 : next - 1], 0, out, at, 3);
                return;
            }
            float[] from = values[next - 1], to = values[next];
            float[] before = values[Math.max(0, next - 2)], after = values[Math.min(values.length - 1, next + 1)];
            float progress = (time - times[next - 1]) / (times[next] - times[next - 1]);
            for (int i = 0; i < 3; i++) {
                out[at + i] = smooth ? smooth(progress, before[i], from[i], to[i], after[i]) : from[i] + (to[i] - from[i]) * progress;
            }
        }

        private static float smooth(float t, float a, float b, float c, float d) {
            return 0.5F * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t * t * t);
        }
    }

    private final float length;
    private final boolean loop;
    private float[] sounds = {};
    private final Channel[] channels = new Channel[BONES.length * 2];

    private PoseClip(float length, boolean loop) {
        this.length = length;
        this.loop = loop;
    }

    public static PoseClip parse(JsonObject json) {
        JsonElement loop = json.get("loop");
        boolean loops = loop != null && loop.getAsJsonPrimitive().isBoolean() && loop.getAsBoolean();
        PoseClip clip = new PoseClip(json.get("animation_length").getAsFloat() * TICKS_PER_SECOND, loops);
        JsonObject bones = json.has("bones") ? json.getAsJsonObject("bones") : new JsonObject();
        for (int bone = 0; bone < BONES.length; bone++) {
            if (!bones.has(BONES[bone])) continue;
            JsonObject parts = bones.getAsJsonObject(BONES[bone]);
            float radians = (float) Math.PI / 180;
            if (parts.has("rotation")) clip.channels[bone * 2] = channel(parts.get("rotation"), radians, radians, radians);
            if (bone == ROOT && parts.has("position")) clip.channels[bone * 2 + 1] = channel(parts.get("position"), 1, -1, 1);
        }
        if (json.has("sound_effects")) {
            var times = json.getAsJsonObject("sound_effects").keySet();
            clip.sounds = new float[times.size()];
            int i = 0;
            for (String time : times) clip.sounds[i++] = Float.parseFloat(time) * TICKS_PER_SECOND;
        }
        return clip;
    }

    private static Channel channel(JsonElement json, float x, float y, float z) {
        TreeMap<Float, float[]> keys = new TreeMap<>();
        boolean smooth = false;
        if (json.isJsonObject() && !json.getAsJsonObject().has("post") && !json.getAsJsonObject().has("vector")) {
            for (Map.Entry<String, JsonElement> key : json.getAsJsonObject().entrySet()) {
                keys.put(Float.parseFloat(key.getKey()) * TICKS_PER_SECOND, vector(key.getValue(), x, y, z));
                smooth |= key.getValue().isJsonObject() && key.getValue().getAsJsonObject().has("lerp_mode")
                        && key.getValue().getAsJsonObject().get("lerp_mode").getAsString().equals("catmullrom");
            }
        } else {
            keys.put(0F, vector(json, x, y, z));
        }
        float[] times = new float[keys.size()];
        float[][] values = new float[keys.size()][];
        int i = 0;
        for (Map.Entry<Float, float[]> key : keys.entrySet()) {
            times[i] = key.getKey();
            values[i++] = key.getValue();
        }
        return new Channel(times, values, smooth);
    }

    private static float[] vector(JsonElement json, float x, float y, float z) {
        if (json.isJsonObject()) {
            JsonObject key = json.getAsJsonObject();
            return vector(key.has("post") ? key.get("post") : key.get("vector"), x, y, z);
        }
        if (json.isJsonArray()) {
            JsonArray all = json.getAsJsonArray();
            return new float[]{all.get(0).getAsFloat() * x, all.get(1).getAsFloat() * y, all.get(2).getAsFloat() * z};
        }
        float value = json.getAsFloat();
        return new float[]{value * x, value * y, value * z};
    }

    public float length() {
        return length;
    }

    public boolean loops() {
        return loop;
    }

    public boolean soundsAt(float ticks) {
        for (float sound : sounds) {
            if (Math.floor((ticks - sound) / length) != Math.floor((ticks - 1 - sound) / length)) return true;
        }
        return false;
    }

    public void sample(float ticks, float[] pose) {
        float time = loop && length > 0 ? ticks % length : Math.min(ticks, length);
        for (int i = 0; i < channels.length; i++) {
            if (channels[i] != null) channels[i].sample(time, pose, i * 3);
        }
    }

    static void mirror(float[] pose) {
        for (int i = 0; i < VALUES; i++) {
            swap(pose, RIGHT_ARM * VALUES + i, LEFT_ARM * VALUES + i);
            swap(pose, RIGHT_LEG * VALUES + i, LEFT_LEG * VALUES + i);
        }
        for (int bone = 0; bone < BONES.length; bone++) {
            pose[bone * VALUES + 1] *= -1;
            pose[bone * VALUES + 2] *= -1;
            pose[bone * VALUES + 3] *= -1;
        }
    }

    private static void swap(float[] pose, int a, int b) {
        float kept = pose[a];
        pose[a] = pose[b];
        pose[b] = kept;
    }

    public boolean moves(int bone) {
        return channels[bone * 2] != null;
    }

    @Override
    public String toString() {
        return "PoseClip[" + length + ", " + loop + ", " + Arrays.stream(channels).filter(channel -> channel != null).count() + "]";
    }
}
