package org.realisticworldgen.client;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import org.realisticworldgen.client.GreySealRenderState.Pose;
import org.realisticworldgen.fabric.fauna.GreySeal;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Pixel Studio keyposes in rig order. Each bone has three absolute Euler degrees and three offset texels. */
final class SealClips {
    static final int TORSO = 0, HIND = 6, HEAD = 12, FF_L = 18, FF_R = 24, HF_L = 30, HF_R = 36, SIZE = 42;
    private static final String[] BONES = {"torso", "hind", "head", "ff_l", "ff_r", "hf_l", "hf_r"};
    private static final String PATH = "/assets/realistic_worldgen/animations/grey_seal.clips.json";

    private SealClips() {}

    static int length(Pose pose) {
        return Builtin.CLIPS[pose.ordinal()].length;
    }

    static String bone(int index) {
        return BONES[index];
    }

    static void sample(Pose pose, float phase, float[] out) {
        Builtin.CLIPS[pose.ordinal()].sample(phase, out);
    }

    private static final class Builtin {
        static final Clip[] CLIPS = load();

        private static Clip[] load() {
            try (var stream = SealClips.class.getResourceAsStream(PATH)) {
                if (stream == null) throw new IOException("Missing resource");
                var clips = read(new InputStreamReader(stream, StandardCharsets.UTF_8));
                var poses = Pose.values();
                var result = new Clip[poses.length];
                for (Pose pose : poses) {
                    String name = pose.name().toLowerCase(Locale.ROOT);
                    Clip clip = clips.get(name);
                    if (clip == null) throw new IllegalArgumentException("Missing clip " + name);
                    if (pose == Pose.CATCH ? clip.loop || clip.length != GreySeal.CATCH_SHOWN : !clip.loop)
                        throw new IllegalArgumentException("Wrong playback for " + name);
                    result[pose.ordinal()] = clip;
                }
                return result;
            } catch (IOException | RuntimeException e) {
                throw new IllegalStateException("Cannot load " + PATH + " (" + e.getMessage() + ")", e);
            }
        }
    }

    private record Sheet(Map<String, Map<String, Bone>> poses, Map<String, Track> clips, JsonElement flipbooks) {}
    private record Bone(float[] rotation, float[] offset, JsonElement scale) {}
    private record Track(int length, String loop, Point[] keyposes, JsonElement channels, JsonElement texture, JsonElement events) {}
    private record Point(Integer t, String pose, String i) {}

    static Map<String, Clip> read(Reader reader) {
        var sheet = new Gson().fromJson(reader, Sheet.class);
        if (sheet == null || sheet.poses == null || sheet.clips == null || sheet.clips.isEmpty() || sheet.flipbooks != null)
            throw new IllegalArgumentException("Expected seal poses and clips without flipbooks");
        var poses = new HashMap<String, float[]>();
        sheet.poses.forEach((name, parts) -> {
            if (parts == null || parts.size() != BONES.length)
                throw new IllegalArgumentException(name + " needs all seven seal bones");
            float[] values = new float[SIZE];
            for (int b = 0; b < BONES.length; b++) {
                Bone bone = parts.get(BONES[b]);
                String path = name + "." + BONES[b];
                if (bone == null || bone.scale != null) throw new IllegalArgumentException("Missing or scaled bone " + path);
                vector(bone.rotation, values, b * 6, path + ".rotation");
                if (bone.offset != null) vector(bone.offset, values, b * 6 + 3, path + ".offset");
            }
            poses.put(name, values);
        });
        var clips = new HashMap<String, Clip>();
        sheet.clips.forEach((name, track) -> clips.put(name, new Clip(name, track, poses)));
        return clips;
    }

    private static void vector(float[] xyz, float[] values, int start, String path) {
        if (xyz == null || xyz.length != 3 || !Float.isFinite(xyz[0]) || !Float.isFinite(xyz[1]) || !Float.isFinite(xyz[2]))
            throw new IllegalArgumentException(path + " needs three finite numbers");
        System.arraycopy(xyz, 0, values, start, 3);
    }

    private enum Mode { STEP, LINEAR, SMOOTH }
    private record Key(float phase, Mode mode, float[] value, float[] tangent) {}

    static final class Clip {
        private final int length;
        private final boolean loop;
        private final Key[] keys;

        private Clip(String name, Track track, Map<String, float[]> poses) {
            if (track == null || track.length <= 0 || track.keyposes == null || track.keyposes.length < 2
                    || track.channels != null || track.texture != null || track.events != null)
                throw new IllegalArgumentException(name + " needs a positive length and keyposes only");
            length = track.length;
            loop = "loop".equals(track.loop);
            if (!loop && !"once".equals(track.loop)) throw new IllegalArgumentException(name + " must loop or play once");
            keys = new Key[track.keyposes.length];
            int last = keys.length - 1;
            for (int k = 0; k <= last; k++) {
                Point point = track.keyposes[k];
                if (point == null || point.t == null || (k == 0 && point.t != 0) || (k == last && point.t != track.length)
                        || (k > 0 && point.t <= track.keyposes[k - 1].t))
                    throw new IllegalArgumentException(name + " key " + k + " must increase from frame 0 to " + track.length);
                float[] value = poses.get(point.pose);
                if (value == null) throw new IllegalArgumentException(name + " references unknown pose " + point.pose);
                Mode mode = switch (point.i == null ? "linear" : point.i) {
                    case "linear" -> Mode.LINEAR;
                    case "step" -> Mode.STEP;
                    case "smooth" -> Mode.SMOOTH;
                    default -> throw new IllegalArgumentException(name + " unknown interpolation " + point.i);
                };
                keys[k] = new Key((float) point.t / track.length, mode, value, new float[SIZE]);
            }
            if (loop && !Arrays.equals(keys[0].value, keys[last].value))
                throw new IllegalArgumentException(name + " loop endpoints differ");

            // Central differences in normalized time. A loop shares both endpoints, a one-shot has flat ends.
            for (int k = 0; k <= last; k++) {
                boolean end = k == 0 || k == last;
                if (end && !loop) continue;
                Key before = keys[end ? last - 1 : k - 1], after = keys[end ? 1 : k + 1];
                float span = after.phase - before.phase + (end ? 1 : 0);
                for (int j = 0; j < SIZE; j++)
                    keys[k].tangent[j] = (after.value[j] - before.value[j]) / span;
            }
        }

        void sample(float phase, float[] out) {
            phase = loop ? phase - (float) Math.floor(phase) : Math.clamp(phase, 0F, 1F);
            int k = 0;
            while (k + 1 < keys.length && keys[k + 1].phase <= phase) k++;
            Key a = keys[k];
            if (k == keys.length - 1 || phase == a.phase || a.mode == Mode.STEP) {
                System.arraycopy(a.value, 0, out, 0, SIZE);
                return;
            }
            Key b = keys[k + 1];
            float span = b.phase - a.phase, u = (phase - a.phase) / span;
            if (a.mode == Mode.LINEAR) {
                for (int j = 0; j < SIZE; j++) out[j] = a.value[j] + u * (b.value[j] - a.value[j]);
                return;
            }
            // Cubic Hermite basis with each tangent scaled by this segment's duration.
            float v = 1 - u, blend = u * u * (3 - 2 * u), left = span * u * v * v, right = -span * u * u * v;
            for (int j = 0; j < SIZE; j++)
                out[j] = a.value[j] + blend * (b.value[j] - a.value[j]) + left * a.tangent[j] + right * b.tangent[j];
        }
    }
}
