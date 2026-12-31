package ru.samosbor.emotes;

import com.google.gson.Gson;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Loads authentic Samosbor server emote keyframe clips extracted from Flashback replay.
 * Uses quaternion SLERP between keyframes and exact ZYX Euler conversion for MC ModelPart,
 * completely avoiding gimbal flips and Euler wrap discontinuities.
 */
public final class RecordedClipLibrary {
    private static final String RESOURCE_PATH = "/assets/samosbor_emotes/animations/recorded_clips.json";
    private static final Gson GSON = new Gson();

    public static final class ClipFile {
        public Map<String, Clip> clips = Map.of();
    }

    public static final class Clip {
        public float fps = 20.0f;
        public float cameraPitch = 0.0f;
        public float cameraYaw = 0.0f;
        public float scaleMult = 1.0f;
        public List<Map<String, BoneData>> frames = List.of();
    }

    public static final class BoneData {
        public float[] q = new float[]{0f, 0f, 0f, 1f};
        public float[] d = new float[]{0f, 0f, 0f};
    }

    private static volatile Map<String, Clip> loadedClips;

    private RecordedClipLibrary() {}

    private static Map<String, Clip> ensureLoaded() {
        Map<String, Clip> existing = loadedClips;
        if (existing != null) return existing;
        synchronized (RecordedClipLibrary.class) {
            if (loadedClips != null) return loadedClips;
            try (InputStream is = RecordedClipLibrary.class.getResourceAsStream(RESOURCE_PATH)) {
                if (is == null) {
                    loadedClips = Map.of();
                    return loadedClips;
                }
                ClipFile file = GSON.fromJson(new InputStreamReader(is, StandardCharsets.UTF_8), ClipFile.class);
                loadedClips = (file != null && file.clips != null) ? file.clips : Map.of();
            } catch (Exception e) {
                loadedClips = Map.of();
            }
            return loadedClips;
        }
    }

    public static Set<String> clipIds() {
        return ensureLoaded().keySet();
    }

    public static boolean hasClip(String clipId) {
        if (clipId == null || clipId.isBlank()) return false;
        return ensureLoaded().containsKey(clipId);
    }

    public static int frameCount(String clipId) {
        Clip clip = ensureLoaded().get(clipId);
        return (clip == null || clip.frames == null) ? 0 : clip.frames.size();
    }

    public static EmoteAnimations.Pose sample(String clipId, float timeSec, boolean hovered) {
        Clip clip = ensureLoaded().get(clipId);
        if (clip == null || clip.frames == null || clip.frames.isEmpty()) {
            return EmoteAnimations.sample("idle", timeSec, hovered);
        }

        int n = clip.frames.size();
        float speed = hovered ? 1.2f : 1.0f;
        float sway = hovered ? (float) Math.sin(timeSec * 1.6f) * 8.0f : 0f;

        if (n == 1) {
            Map<String, BoneData> fr = clip.frames.getFirst();
            float breathe = (float) Math.sin(timeSec * 1.8f) * 0.02f;
            EmoteAnimations.PartRot head = boneToPart(fr.get("head"), breathe, 0f, 0f);
            EmoteAnimations.PartRot body = boneToPart(fr.get("body"), 0f, 0f, 0f);
            EmoteAnimations.PartRot rightArm = boneToPart(fr.get("rightArm"), 0f, 0f, 0f);
            EmoteAnimations.PartRot leftArm = boneToPart(fr.get("leftArm"), 0f, 0f, 0f);
            EmoteAnimations.PartRot rightLeg = boneToPart(fr.get("rightLeg"), 0f, 0f, 0f);
            EmoteAnimations.PartRot leftLeg = boneToPart(fr.get("leftLeg"), 0f, 0f, 0f);
            return new EmoteAnimations.Pose(
                    head, body, rightArm, leftArm, rightLeg, leftLeg,
                    clip.cameraPitch, clip.cameraYaw + sway, clip.scaleMult
            );
        }

        float pos = (timeSec * speed * Math.max(1f, clip.fps)) % n;
        if (pos < 0f) pos += n;
        int i0 = ((int) Math.floor(pos)) % n;
        int i1 = (i0 + 1) % n;
        float alpha = pos - (float) Math.floor(pos);

        Map<String, BoneData> f0 = clip.frames.get(i0);
        Map<String, BoneData> f1 = clip.frames.get(i1);

        return new EmoteAnimations.Pose(
                lerpBone(f0.get("head"), f1.get("head"), alpha),
                lerpBone(f0.get("body"), f1.get("body"), alpha),
                lerpBone(f0.get("rightArm"), f1.get("rightArm"), alpha),
                lerpBone(f0.get("leftArm"), f1.get("leftArm"), alpha),
                lerpBone(f0.get("rightLeg"), f1.get("rightLeg"), alpha),
                lerpBone(f0.get("leftLeg"), f1.get("leftLeg"), alpha),
                clip.cameraPitch,
                clip.cameraYaw + sway,
                clip.scaleMult
        );
    }

    private static EmoteAnimations.PartRot boneToPart(BoneData b, float addRx, float addRy, float addRz) {
        if (b == null) return EmoteAnimations.PartRot.ZERO;
        float[] e = quatToZyxRad(b.q);
        return EmoteAnimations.PartRot.of(e[0] + addRx, e[1] + addRy, e[2] + addRz, b.d[0], b.d[1], b.d[2]);
    }

    private static EmoteAnimations.PartRot lerpBone(BoneData a, BoneData b, float t) {
        if (a == null && b == null) return EmoteAnimations.PartRot.ZERO;
        if (a == null) return boneToPart(b, 0f, 0f, 0f);
        if (b == null) return boneToPart(a, 0f, 0f, 0f);
        float[] q = slerp(a.q, b.q, t);
        float[] e = quatToZyxRad(q);
        float dx = a.d[0] + (b.d[0] - a.d[0]) * t;
        float dy = a.d[1] + (b.d[1] - a.d[1]) * t;
        float dz = a.d[2] + (b.d[2] - a.d[2]) * t;
        return EmoteAnimations.PartRot.of(e[0], e[1], e[2], dx, dy, dz);
    }

    private static float[] slerp(float[] a, float[] b, float t) {
        float ax = a[0], ay = a[1], az = a[2], aw = a[3];
        float bx = b[0], by = b[1], bz = b[2], bw = b[3];
        float dot = ax * bx + ay * by + az * bz + aw * bw;
        if (dot < 0f) {
            bx = -bx;
            by = -by;
            bz = -bz;
            bw = -bw;
            dot = -dot;
        }
        float rx, ry, rz, rw;
        if (dot > 0.9995f) {
            rx = ax + (bx - ax) * t;
            ry = ay + (by - ay) * t;
            rz = az + (bz - az) * t;
            rw = aw + (bw - aw) * t;
        } else {
            double theta0 = Math.acos(Math.clamp(dot, -1.0f, 1.0f));
            double theta = theta0 * t;
            double sinTheta = Math.sin(theta);
            double sinTheta0 = Math.sin(theta0);
            float s0 = (float) (Math.cos(theta) - dot * sinTheta / sinTheta0);
            float s1 = (float) (sinTheta / sinTheta0);
            rx = s0 * ax + s1 * bx;
            ry = s0 * ay + s1 * by;
            rz = s0 * az + s1 * bz;
            rw = s0 * aw + s1 * bw;
        }
        float mag = (float) Math.sqrt(rx * rx + ry * ry + rz * rz + rw * rw);
        if (mag < 1e-6f) return new float[]{0f, 0f, 0f, 1f};
        float inv = 1.0f / mag;
        return new float[]{rx * inv, ry * inv, rz * inv, rw * inv};
    }

    /**
     * Converts quaternion (x, y, z, w) to intrinsic ZYX Euler angles (rx, ry, rz) in radians,
     * matching Minecraft's ModelPart.translateAndRotate order (Z -> Y -> X).
     */
    private static float[] quatToZyxRad(float[] q) {
        double x = q[0], y = q[1], z = q[2], w = q[3];
        double m00 = 1.0 - 2.0 * (y * y + z * z);
        double m10 = 2.0 * (x * y + z * w);
        double m20 = 2.0 * (x * z - y * w);
        double m21 = 2.0 * (y * z + x * w);
        double m22 = 1.0 - 2.0 * (x * x + y * y);
        double sy = Math.clamp(-m20, -1.0, 1.0);
        double ry = Math.asin(sy);
        double rx, rz;
        if (Math.abs(Math.abs(sy) - 1.0) < 1e-5) {
            rx = Math.atan2(-2.0 * (y * z - x * w), 1.0 - 2.0 * (x * x + z * z));
            rz = 0.0;
        } else {
            rx = Math.atan2(m21, m22);
            rz = Math.atan2(m10, m00);
        }
        return new float[]{(float) rx, (float) ry, (float) rz};
    }
}
