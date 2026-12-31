package ru.samosbor.emotes;

import net.minecraft.client.model.geom.ModelPart;

import java.util.List;
import java.util.Locale;

/**
 * Procedural humanoid animation engine for wheel sector figurines.
 * MC ModelPart coordinates: +Y is down, +Z is back, +X is left (leftArm at +X, rightArm at -X).
 * xRot < 0 raises arms forward/overhead; rightArm.zRot > 0 swings right arm outward;
 * leftArm.zRot < 0 swings left arm outward.
 */
public final class EmoteAnimations {
    public static final List<String> ALL_IDS = List.of(
            "idle",
            "rec_wave", "rec_dead", "rec_sun", "rec_fours",
            "rec_kokovin93", "rec_za_dengi", "rec_clap", "rec_clap_sarcastic",
            "wave_1", "wave_2",
            "dance_1", "dance_2", "dance_3",
            "pose_arms_crossed", "pose_salute", "pose_sit", "pose_lay",
            "pose_hands_up", "pose_think", "pose_lean", "pose_kneel",
            "pose_point", "pose_crouch", "pose_tpose", "pose_default",
            "clap", "laugh", "hug", "flirt",
            "bow", "shrug", "cough", "yawn", "spit", "pee",
            "cheers", "facepalm", "pray", "crawl"
    );

    public record PartRot(float x, float y, float z, float dx, float dy, float dz) {
        public static final PartRot ZERO = new PartRot(0f, 0f, 0f, 0f, 0f, 0f);
        public static PartRot rot(float x, float y, float z) {
            return new PartRot(x, y, z, 0f, 0f, 0f);
        }
        public static PartRot of(float x, float y, float z, float dx, float dy, float dz) {
            return new PartRot(x, y, z, dx, dy, dz);
        }
        public boolean isFinite() {
            return Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z)
                    && Float.isFinite(dx) && Float.isFinite(dy) && Float.isFinite(dz);
        }
    }

    public record Pose(
            PartRot head,
            PartRot body,
            PartRot rightArm,
            PartRot leftArm,
            PartRot rightLeg,
            PartRot leftLeg,
            float cameraPitchOffset,
            float cameraYawOffset,
            float scaleMult
    ) {
        public Pose(
                PartRot head,
                PartRot body,
                PartRot rightArm,
                PartRot leftArm,
                PartRot rightLeg,
                PartRot leftLeg,
                float cameraPitchOffset,
                float cameraYawOffset
        ) {
            this(head, body, rightArm, leftArm, rightLeg, leftLeg, cameraPitchOffset, cameraYawOffset, 1.0f);
        }

        public boolean isFinite() {
            return head.isFinite() && body.isFinite()
                    && rightArm.isFinite() && leftArm.isFinite()
                    && rightLeg.isFinite() && leftLeg.isFinite()
                    && Float.isFinite(cameraPitchOffset) && Float.isFinite(cameraYawOffset)
                    && Float.isFinite(scaleMult);
        }
    }

    private EmoteAnimations() {}

    public static Pose sample(String animId, float t, boolean hovered) {
        String id = animId == null ? "idle" : animId.trim().toLowerCase(Locale.ROOT);
        if ("rec_clap_sarcastic".equals(id)) {
            Pose p = RecordedClipLibrary.sample("rec_clap", t * 0.45f, hovered);
            PartRot h = p.head();
            return new Pose(
                    PartRot.of(h.x() + 0.06f, h.y(), h.z() + 0.18f, h.dx(), h.dy(), h.dz()),
                    p.body(), p.rightArm(), p.leftArm(), p.rightLeg(), p.leftLeg(),
                    p.cameraPitchOffset(), p.cameraYawOffset(), p.scaleMult()
            );
        }
        if (RecordedClipLibrary.hasClip(id)) {
            return RecordedClipLibrary.sample(id, t, hovered);
        }

        float speed = hovered ? 1.25f : 1.0f;
        float s = t * speed;
        float sway = hovered ? (float) Math.sin(t * 1.4f) * 8.0f : 0f;

        return switch (id) {
            case "wave_1" -> wave1(s, sway);
            case "wave_2" -> wave2(s, sway);
            case "dance_1" -> dance1(s, sway);
            case "dance_2" -> dance2(s, sway);
            case "dance_3" -> dance3(s, sway);
            case "pose_arms_crossed" -> poseArmsCrossed(s, sway);
            case "pose_salute" -> poseSalute(s, sway);
            case "pose_sit" -> poseSit(s, sway);
            case "pose_lay" -> poseLay(s, sway);
            case "pose_hands_up" -> poseHandsUp(s, sway);
            case "pose_think" -> poseThink(s, sway);
            case "pose_lean" -> poseLean(s, sway);
            case "pose_kneel" -> poseKneel(s, sway);
            case "pose_point" -> posePoint(s, sway);
            case "pose_crouch" -> poseCrouch(s, sway);
            case "pose_tpose" -> poseTPose(s, sway);
            case "pose_default" -> poseHeroic(s, sway);
            case "clap" -> clap(s, sway);
            case "laugh" -> laugh(s, sway);
            case "hug" -> hug(s, sway);
            case "flirt" -> flirt(s, sway);
            case "bow" -> bow(s, sway);
            case "shrug" -> shrug(s, sway);
            case "cough" -> cough(s, sway);
            case "yawn" -> yawn(s, sway);
            case "spit" -> spit(s, sway);
            case "pee" -> pee(s, sway);
            case "cheers" -> cheers(s, sway);
            case "facepalm" -> facepalm(s, sway);
            case "pray" -> pray(s, sway);
            case "crawl" -> crawl(s, sway);
            default -> idle(s, sway);
        };
    }

    public static void applyToRig(PlayerRigPool.SlotRig rig, String animId, float t, boolean hovered) {
        rig.resetPose();
        Pose p = sample(animId, t, hovered);
        applyPart(rig.head, p.head);
        applyPart(rig.body, p.body);
        applyPart(rig.rightArm, p.rightArm);
        applyPart(rig.leftArm, p.leftArm);
        applyPart(rig.rightLeg, p.rightLeg);
        applyPart(rig.leftLeg, p.leftLeg);
    }

    private static void applyPart(ModelPart part, PartRot r) {
        part.xRot += r.x;
        part.yRot += r.y;
        part.zRot += r.z;
        part.x += r.dx;
        part.y += r.dy;
        part.z += r.dz;
    }

    /** Heuristic mapper turning server command + arg names into expressive animations. */
    public static String guessAnimation(String rootCmd, String arg, int index) {
        String r = rootCmd == null ? "" : rootCmd.trim().toLowerCase(Locale.ROOT);
        String a = arg == null ? "" : arg.trim().toLowerCase(Locale.ROOT);
        String combo = a.isEmpty() ? r : (r + " " + a);

        if (containsAny(r, "помах", "wave", "привет", "hi", "hello")) {
            if (containsAny(a, "2", "two", "both", "обе", "двумя", "два", "широк", "второй")) return "wave_2";
            return "rec_wave";
        }
        if (containsAny(r, "танц", "танец", "dance")) {
            if (containsAny(a, "kokovin", "kokowin", "one")) return "rec_kokovin93";
            if (containsAny(a, "za_dengi", "za-dengi", "деньг", "dengi", "two", "twerk", "hip")) return "rec_za_dengi";
            if (containsAny(a, "three", "gamaz", "гамаз", "slav", "gop", "присяд", "казач")) return "dance_3";
            if (a.equals("1") || a.endsWith("_1") || a.endsWith(" 1")) return "rec_kokovin93";
            if (a.equals("2") || a.endsWith("_2") || a.endsWith(" 2")) return "rec_za_dengi";
            if (a.equals("3") || a.endsWith("_3") || a.endsWith(" 3")) return "dance_3";
            return switch (Math.floorMod(index, 3)) {
                case 0 -> "rec_kokovin93";
                case 1 -> "rec_za_dengi";
                default -> "dance_3";
            };
        }
        if (containsAny(combo, "мертв", "мёртв", "притворит", "dead", "corpse")) return "rec_dead";
        if (containsAny(combo, "солнц", "славит", "praise", "sun")) return "rec_sun";
        if (containsAny(combo, "четвер", "fours")) return "rec_fours";
        if (containsAny(combo, "скрест", "cross", "рук на груди", "груд", "cool", "крут", "пафос")) return "pose_arms_crossed";
        if (containsAny(combo, "салют", "честь", "salute", "воин")) return "pose_salute";
        if (containsAny(combo, "сид", "сесть", "sit", "корточ", "gop")) return "pose_sit";
        if (containsAny(combo, "леч", "леж", "lay", "lie", "сон", "спат", "sleep")) return "pose_lay";
        if (containsAny(combo, "полз", "crawl")) return "crawl";
        if (containsAny(combo, "руки вверх", "сдать", "hands_up", "handsup", "surrender", "сда")) return "pose_hands_up";
        if (containsAny(combo, "дум", "think", "задум", "мысл")) return "pose_think";
        if (containsAny(combo, "опер", "стен", "lean", "прислон")) return "pose_lean";
        if (containsAny(combo, "колен", "kneel")) return "pose_kneel";
        if (containsAny(combo, "указ", "point", "пальц", "показ")) return "pose_point";
        if (containsAny(combo, "присес", "crouch", "краст")) return "pose_crouch";
        if (containsAny(combo, "т-поз", "tpose", "t-pose", "t_pose", "крест")) return "pose_tpose";
        if (containsAny(combo, "фейспалм", "рукалитс", "facepalm")) return "facepalm";
        if (containsAny(combo, "пожал", "shrug", "плеч")) return "shrug";
        if (containsAny(combo, "поклон", "bow")) return "bow";
        if (containsAny(combo, "хлоп", "clap", "аплод")) {
            if (containsAny(combo, "саркаст", "sarcas")) return "rec_clap_sarcastic";
            return "rec_clap";
        }
        if (containsAny(combo, "смех", "смея", "laugh", "ржат", "хах")) return "laugh";
        if (containsAny(combo, "обня", "hug")) return "hug";
        if (containsAny(combo, "секс", "sex", "флирт", "kiss", "поцел")) return "flirt";
        if (containsAny(combo, "плюн", "плев", "spit")) return "spit";
        if (containsAny(combo, "попис", "пис", "pee", "piss")) return "pee";
        if (containsAny(combo, "кашл", "cough", "рыг", "burp")) return "cough";
        if (containsAny(combo, "зев", "yawn")) return "yawn";
        if (containsAny(combo, "тост", "выпи", "cheer", "пьет", "drink", "ура")) return "cheers";
        if (containsAny(combo, "молит", "моли", "pray")) return "pray";

        if (containsAny(r, "поз", "pose")) {
            return switch (Math.floorMod(index, 8)) {
                case 0 -> "pose_arms_crossed";
                case 1 -> "pose_salute";
                case 2 -> "pose_hands_up";
                case 3 -> "pose_think";
                case 4 -> "pose_lean";
                case 5 -> "pose_point";
                case 6 -> "pose_default";
                default -> "pose_tpose";
            };
        }
        return "idle";
    }

    private static boolean containsAny(String haystack, String... needles) {
        for (String n : needles) {
            if (haystack.contains(n)) return true;
        }
        return false;
    }

    private static Pose idle(float t, float sway) {
        float breath = (float) Math.sin(t * 2.1f);
        return new Pose(
                PartRot.rot(0.04f + breath * 0.03f, (float) Math.sin(t * 0.9f) * 0.08f, 0f),
                PartRot.rot(breath * 0.015f, 0f, 0f),
                PartRot.rot(breath * 0.04f, 0f, 0.06f + breath * 0.02f),
                PartRot.rot(-breath * 0.04f, 0f, -0.06f - breath * 0.02f),
                PartRot.ZERO,
                PartRot.ZERO,
                0f, sway
        );
    }

    /** Friendly single right-hand wave overhead. */
    private static Pose wave1(float t, float sway) {
        float wave = (float) Math.sin(t * 8.5f);
        float bob = (float) Math.sin(t * 4.25f) * 0.25f;
        return new Pose(
                PartRot.of(-0.08f, -0.14f, -0.08f + wave * 0.04f, 0f, bob, 0f),
                PartRot.of(0.03f, -0.08f, 0.04f, 0f, bob, 0f),
                PartRot.of(-0.22f, 0f, 2.52f + wave * 0.42f, 0f, bob, 0f),
                PartRot.of(0.08f, 0f, -0.16f - wave * 0.05f, 0f, bob, 0f),
                PartRot.rot(0.02f, 0f, 0.04f),
                PartRot.rot(-0.04f, 0f, -0.04f),
                0f, sway - 6f
        );
    }

    /** Enthusiastic two-hand double wave with gentle hop. */
    private static Pose wave2(float t, float sway) {
        float wave = (float) Math.sin(t * 10.0f);
        float hop = -Math.abs((float) Math.sin(t * 5.0f)) * 1.1f;
        return new Pose(
                PartRot.of(-0.14f + (float) Math.sin(t * 5.0f) * 0.05f, 0f, wave * 0.06f, 0f, hop, 0f),
                PartRot.of(-0.04f, wave * 0.08f, wave * 0.04f, 0f, hop, 0f),
                PartRot.of(-0.35f, 0f, 2.48f + wave * 0.46f, 0f, hop, 0f),
                PartRot.of(-0.35f, 0f, -2.48f + wave * 0.46f, 0f, hop, 0f),
                PartRot.of(0.08f * wave, 0f, 0.11f, 0f, hop, 0f),
                PartRot.of(-0.08f * wave, 0f, -0.11f, 0f, hop, 0f),
                0f, sway
        );
    }

    /** Energetic side-to-side disco / kokowin93-style groove. */
    private static Pose dance1(float t, float sway) {
        float beat = t * 6.5f;
        float s = (float) Math.sin(beat);
        float c = (float) Math.cos(beat);
        float bounce = Math.abs(c) * 1.35f;
        return new Pose(
                PartRot.of(0.08f + Math.abs(s) * 0.12f, s * 0.25f, s * 0.16f, s * 0.5f, bounce, 0f),
                PartRot.of(0.06f, s * 0.28f, -s * 0.12f, s * 0.4f, bounce, 0f),
                PartRot.of(-1.35f + s * 0.95f, -0.2f, 0.65f + c * 0.45f, s * 0.4f, bounce, 0f),
                PartRot.of(-1.35f - s * 0.95f, 0.2f, -0.65f + c * 0.45f, s * 0.4f, bounce, 0f),
                PartRot.of(s * 0.55f, 0f, 0.12f, 0f, bounce * 0.35f, 0f),
                PartRot.of(-s * 0.55f, 0f, -0.12f, 0f, bounce * 0.35f, 0f),
                0f, sway + s * 14f
        );
    }

    /** Hip-sway / za-dengi style rhythmic dance. */
    private static Pose dance2(float t, float sway) {
        float beat = t * 7.2f;
        float s = (float) Math.sin(beat);
        float c = (float) Math.cos(beat * 2f);
        float dip = (0.5f + 0.5f * c) * 1.6f;
        return new Pose(
                PartRot.of(0.14f + c * 0.08f, -s * 0.18f, s * 0.18f, s * 0.65f, dip, 0f),
                PartRot.of(0.18f + c * 0.12f, -s * 0.32f, s * 0.22f, s * 0.5f, dip, 0f),
                PartRot.of(-1.85f + s * 0.45f, 0.35f, 0.55f + Math.abs(s) * 0.5f, s * 0.45f, dip, 0f),
                PartRot.of(-0.55f - s * 0.55f, -0.35f, -0.95f - Math.abs(s) * 0.4f, s * 0.45f, dip, 0f),
                PartRot.of(-0.22f - s * 0.35f, 0f, 0.22f, 0f, dip * 0.2f, 0f),
                PartRot.of(-0.22f + s * 0.35f, 0f, -0.22f, 0f, dip * 0.2f, 0f),
                2f, sway + c * 10f
        );
    }

    /** Soviet hardbass / squat-kick dance. */
    private static Pose dance3(float t, float sway) {
        float beat = t * 8.0f;
        float s = (float) Math.sin(beat);
        float drop = 3.2f + (float) Math.abs(Math.cos(beat)) * 1.4f;
        float kickR = Math.max(0f, s) * -1.25f;
        float kickL = Math.max(0f, -s) * -1.25f;
        return new Pose(
                PartRot.of(-0.12f, s * 0.15f, -s * 0.1f, 0f, drop, 0f),
                PartRot.of(-0.15f, s * 0.2f, 0f, 0f, drop, 0f),
                PartRot.of(-1.25f, -0.58f, 0.18f, 0f, drop, 0f),
                PartRot.of(-1.25f, 0.58f, -0.18f, 0f, drop, 0f),
                PartRot.of(kickR - 0.55f, 0.12f, 0.22f, 0f, drop - 1.2f, -Math.max(0f, s) * 1.5f),
                PartRot.of(kickL - 0.55f, -0.12f, -0.22f, 0f, drop - 1.2f, -Math.max(0f, -s) * 1.5f),
                -3f, sway + s * 10f
        );
    }

    private static Pose poseArmsCrossed(float t, float sway) {
        float breath = (float) Math.sin(t * 2.0f) * 0.04f;
        return new Pose(
                PartRot.rot(-0.08f + breath, -0.16f, -0.04f),
                PartRot.rot(-0.06f, 0.08f, 0f),
                PartRot.rot(-1.05f + breath, -0.72f, 0.05f),
                PartRot.rot(-1.05f + breath, 0.72f, -0.05f),
                PartRot.rot(0.06f, 0.12f, 0.09f),
                PartRot.rot(-0.08f, -0.12f, -0.09f),
                -2f, sway - 12f
        );
    }

    private static Pose poseSalute(float t, float sway) {
        float breath = (float) Math.sin(t * 1.8f) * 0.025f;
        return new Pose(
                PartRot.rot(-0.08f + breath, 0f, 0f),
                PartRot.rot(-0.03f, 0f, 0f),
                PartRot.rot(-2.15f + breath, -0.52f, 0.35f),
                PartRot.rot(0.04f, 0f, -0.05f),
                PartRot.rot(0f, 0.06f, 0.03f),
                PartRot.rot(0f, -0.06f, -0.03f),
                0f, sway - 8f
        );
    }

    private static Pose poseSit(float t, float sway) {
        float swayHead = (float) Math.sin(t * 1.7f) * 0.08f;
        float drop = 5.5f;
        return new Pose(
                PartRot.of(0.06f, swayHead, 0f, 0f, drop, 0f),
                PartRot.of(0.08f, 0f, 0f, 0f, drop, 0f),
                PartRot.of(-0.78f, -0.12f, 0.12f, 0f, drop, 0f),
                PartRot.of(-0.78f, 0.12f, -0.12f, 0f, drop, 0f),
                PartRot.of(-1.45f, 0.22f, 0.08f, 0f, drop, 0f),
                PartRot.of(-1.45f, -0.22f, -0.08f, 0f, drop, 0f),
                4f, sway - 14f
        );
    }

    private static Pose poseLay(float t, float sway) {
        float breath = (float) Math.sin(t * 1.6f) * 0.03f;
        return new Pose(
                PartRot.of(-0.22f + breath, 0.22f, 0f, 0f, 4f, -2f),
                PartRot.of(0.0f, 0.0f, 0.0f, 0f, 4f, -2f),
                PartRot.of(-2.45f, 0.15f, 0.22f, 0f, 4f, -2f),
                PartRot.of(-0.2f, 0f, -0.35f + breath, 0f, 4f, -2f),
                PartRot.of(0.08f, 0.05f, 0.14f, 0f, 4f, -2f),
                PartRot.of(-0.18f, -0.05f, -0.1f, 0f, 4f, -2f),
                58f, sway + 25f
        );
    }

    private static Pose poseHandsUp(float t, float sway) {
        float tremble = (float) Math.sin(t * 5.0f) * 0.05f;
        return new Pose(
                PartRot.rot(-0.15f, 0f, tremble * 0.5f),
                PartRot.rot(-0.08f, 0f, 0f),
                PartRot.rot(-2.78f + tremble, 0f, 0.28f),
                PartRot.rot(-2.78f - tremble, 0f, -0.28f),
                PartRot.rot(0f, 0f, 0.06f),
                PartRot.rot(0f, 0f, -0.06f),
                0f, sway
        );
    }

    private static Pose poseThink(float t, float sway) {
        float nod = (float) Math.sin(t * 1.9f) * 0.05f;
        return new Pose(
                PartRot.rot(0.24f + nod, -0.18f, 0.1f),
                PartRot.rot(0.08f, 0.06f, 0f),
                PartRot.rot(-1.42f + nod * 0.6f, -0.45f, 0.08f),
                PartRot.rot(-0.55f, 0.55f, -0.12f),
                PartRot.rot(0.04f, 0f, 0.07f),
                PartRot.rot(-0.06f, 0f, -0.07f),
                0f, sway - 14f
        );
    }

    private static Pose poseLean(float t, float sway) {
        float bob = (float) Math.sin(t * 1.6f) * 0.03f;
        return new Pose(
                PartRot.rot(0.08f + bob, 0.2f, -0.14f),
                PartRot.rot(-0.08f, 0.12f, 0.18f),
                PartRot.rot(-0.35f, -0.35f, 0.35f),
                PartRot.rot(-0.42f, 0.22f, -0.82f),
                PartRot.rot(0.02f, 0f, 0.06f),
                PartRot.rot(-0.48f, -0.22f, -0.18f),
                0f, sway + 14f
        );
    }

    private static Pose poseKneel(float t, float sway) {
        float drop = 3.2f;
        float bob = (float) Math.sin(t * 1.8f) * 0.04f;
        return new Pose(
                PartRot.of(0.18f + bob, 0f, 0f, 0f, drop, 0f),
                PartRot.of(0.12f, 0f, 0f, 0f, drop, 0f),
                PartRot.of(-0.92f, -0.18f, 0.08f, 0f, drop, 0f),
                PartRot.of(-0.48f, 0.22f, -0.12f, 0f, drop, 0f),
                PartRot.of(-0.98f, 0f, 0.05f, 0f, drop - 1.2f, -1.5f),
                PartRot.of(1.1f, 0f, -0.05f, 0f, drop - 0.5f, 0.8f),
                2f, sway - 16f
        );
    }

    private static Pose posePoint(float t, float sway) {
        float pulse = (float) Math.sin(t * 4.5f) * 0.05f;
        return new Pose(
                PartRot.rot(-0.04f, -0.25f, 0f),
                PartRot.rot(0.04f, -0.18f, 0f),
                PartRot.rot(-1.55f + pulse, -0.18f, 0.08f),
                PartRot.rot(0.18f, 0f, -0.18f),
                PartRot.rot(-0.18f, 0f, 0.1f),
                PartRot.rot(0.18f, 0f, -0.1f),
                0f, sway - 24f
        );
    }

    private static Pose poseCrouch(float t, float sway) {
        float drop = 2.6f;
        float breath = (float) Math.sin(t * 2.5f) * 0.04f;
        return new Pose(
                PartRot.of(0.28f + breath, 0f, 0f, 0f, drop, 0f),
                PartRot.of(0.45f, 0f, 0f, 0f, drop, 0f),
                PartRot.of(-0.62f, 0f, 0.22f, 0f, drop, 0f),
                PartRot.of(-0.62f, 0f, -0.22f, 0f, drop, 0f),
                PartRot.of(-0.35f, 0f, 0.14f, 0f, drop - 0.4f, 2.5f),
                PartRot.of(-0.35f, 0f, -0.14f, 0f, drop - 0.4f, 2.5f),
                2f, sway - 16f
        );
    }

    private static Pose poseTPose(float t, float sway) {
        return new Pose(
                PartRot.ZERO,
                PartRot.ZERO,
                PartRot.rot(0f, 0f, 1.57f),
                PartRot.rot(0f, 0f, -1.57f),
                PartRot.ZERO,
                PartRot.ZERO,
                0f, sway
        );
    }

    private static Pose poseHeroic(float t, float sway) {
        float breath = (float) Math.sin(t * 2.0f) * 0.03f;
        return new Pose(
                PartRot.rot(-0.1f + breath, 0.18f, 0f),
                PartRot.rot(-0.08f, 0.1f, 0f),
                PartRot.rot(-0.35f, -0.45f, 0.65f),
                PartRot.rot(-0.35f, 0.45f, -0.65f),
                PartRot.rot(0.06f, 0.1f, 0.14f),
                PartRot.rot(-0.1f, -0.1f, -0.14f),
                -2f, sway + 12f
        );
    }

    private static Pose clap(float t, float sway) {
        float clap = 0.5f + 0.5f * (float) Math.sin(t * 11.5f);
        float spread = 0.05f + clap * 0.55f;
        return new Pose(
                PartRot.rot(0.05f + clap * 0.08f, 0f, 0f),
                PartRot.rot(0.04f, 0f, 0f),
                PartRot.rot(-1.45f, -0.35f + spread, 0.1f),
                PartRot.rot(-1.45f, 0.35f - spread, -0.1f),
                PartRot.rot(0f, 0f, 0.05f),
                PartRot.rot(0f, 0f, -0.05f),
                0f, sway
        );
    }

    private static Pose laugh(float t, float sway) {
        float shake = (float) Math.sin(t * 15.0f);
        float bounce = Math.abs(shake) * 0.65f;
        return new Pose(
                PartRot.of(-0.36f + shake * 0.12f, 0f, shake * 0.06f, 0f, bounce, 0f),
                PartRot.of(-0.18f + shake * 0.08f, 0f, 0f, 0f, bounce, 0f),
                PartRot.of(-0.92f + shake * 0.1f, -0.58f, 0.12f, 0f, bounce, 0f),
                PartRot.of(-0.92f - shake * 0.1f, 0.58f, -0.12f, 0f, bounce, 0f),
                PartRot.rot(0.08f, 0f, 0.08f),
                PartRot.rot(-0.08f, 0f, -0.08f),
                0f, sway
        );
    }

    private static Pose hug(float t, float sway) {
        float squeeze = (float) Math.sin(t * 3.8f);
        return new Pose(
                PartRot.rot(0.08f, 0f, 0.16f + squeeze * 0.06f),
                PartRot.rot(0.14f, 0f, squeeze * 0.04f),
                PartRot.rot(-1.45f, -0.18f + squeeze * 0.16f, 0.18f),
                PartRot.rot(-1.45f, 0.18f - squeeze * 0.16f, -0.18f),
                PartRot.rot(-0.08f, 0f, 0.06f),
                PartRot.rot(0.08f, 0f, -0.06f),
                0f, sway - 8f
        );
    }

    private static Pose flirt(float t, float sway) {
        float thrust = (float) Math.sin(t * 7.5f);
        return new Pose(
                PartRot.of(0.12f + thrust * 0.08f, 0.1f, 0.1f, 0f, Math.abs(thrust) * 0.6f, thrust * 0.45f),
                PartRot.of(0.22f + thrust * 0.22f, 0f, 0f, 0f, Math.abs(thrust) * 0.6f, thrust * 0.55f),
                PartRot.of(-0.45f - thrust * 0.2f, -0.35f, 0.48f, 0f, Math.abs(thrust) * 0.6f, 0f),
                PartRot.of(-0.45f - thrust * 0.2f, 0.35f, -0.48f, 0f, Math.abs(thrust) * 0.6f, 0f),
                PartRot.of(-0.2f - thrust * 0.15f, 0f, 0.18f, 0f, 0f, 0f),
                PartRot.of(-0.2f - thrust * 0.15f, 0f, -0.18f, 0f, 0f, 0f),
                2f, sway - 14f
        );
    }

    private static Pose bow(float t, float sway) {
        float dip = 0.5f + 0.5f * (float) Math.sin(t * 2.8f);
        float angle = 0.25f + dip * 0.65f;
        return new Pose(
                PartRot.of(angle + 0.15f, 0f, 0f, 0f, dip * 1.4f, 0f),
                PartRot.of(angle, 0f, 0f, 0f, dip * 1.4f, 0f),
                PartRot.of(-angle * 0.35f, -0.4f, 0.18f, 0f, dip * 1.4f, 0f),
                PartRot.of(-angle * 0.35f, 0.4f, -0.18f, 0f, dip * 1.4f, 0f),
                PartRot.rot(0f, 0f, 0.04f),
                PartRot.rot(0f, 0f, -0.04f),
                2f, sway - 22f
        );
    }

    private static Pose shrug(float t, float sway) {
        float lift = 0.5f + 0.5f * (float) Math.sin(t * 3.4f);
        float dy = -lift * 1.2f;
        return new Pose(
                PartRot.rot(0.05f, 0f, 0.16f * lift),
                PartRot.ZERO,
                PartRot.of(-0.65f * lift, 0f, 0.55f + lift * 0.35f, 0f, dy, 0f),
                PartRot.of(-0.65f * lift, 0f, -0.55f - lift * 0.35f, 0f, dy, 0f),
                PartRot.ZERO,
                PartRot.ZERO,
                0f, sway
        );
    }

    private static Pose cough(float t, float sway) {
        float spasm = Math.max(0f, (float) Math.sin(t * 8.0f));
        return new Pose(
                PartRot.of(0.45f + spasm * 0.25f, -0.12f, 0f, 0f, spasm * 0.8f, 0f),
                PartRot.of(0.28f + spasm * 0.2f, 0f, 0f, 0f, spasm * 0.8f, 0f),
                PartRot.of(-1.85f + spasm * 0.22f, -0.55f, 0.1f, 0f, spasm * 0.8f, 0f),
                PartRot.of(0.1f, 0f, -0.2f, 0f, spasm * 0.8f, 0f),
                PartRot.rot(-0.08f, 0f, 0.08f),
                PartRot.rot(0.06f, 0f, -0.08f),
                0f, sway - 12f
        );
    }

    private static Pose spit(float t, float sway) {
        float phase = (t * 1.4f) % 1.0f;
        float snap = phase < 0.35f ? (float) Math.sin(phase / 0.35f * Math.PI) : 0f;
        return new Pose(
                PartRot.rot(0.18f + snap * 0.42f, 0f, 0f),
                PartRot.rot(0.14f + snap * 0.22f, 0f, 0f),
                PartRot.rot(-0.15f + snap * 0.15f, 0f, 0.12f),
                PartRot.rot(-0.15f + snap * 0.15f, 0f, -0.12f),
                PartRot.rot(-0.08f, 0f, 0.06f),
                PartRot.rot(0.08f, 0f, -0.06f),
                0f, sway - 18f
        );
    }

    private static Pose pee(float t, float sway) {
        float drift = (float) Math.sin(t * 1.8f) * 0.06f;
        return new Pose(
                PartRot.rot(0.28f, drift, 0f),
                PartRot.rot(-0.06f, drift * 0.5f, 0f),
                PartRot.rot(-0.62f, -0.36f, 0.05f),
                PartRot.rot(-0.62f, 0.36f, -0.05f),
                PartRot.rot(0f, -0.12f, 0.14f),
                PartRot.rot(0f, 0.12f, -0.14f),
                0f, sway - 14f
        );
    }

    private static Pose yawn(float t, float sway) {
        float stretch = 0.5f + 0.5f * (float) Math.sin(t * 2.2f);
        return new Pose(
                PartRot.rot(-0.42f * stretch, 0f, 0.06f),
                PartRot.rot(-0.18f * stretch, 0f, 0f),
                PartRot.rot(-2.55f * stretch - 0.2f, 0f, 0.52f),
                PartRot.rot(-2.55f * stretch - 0.2f, 0f, -0.52f),
                PartRot.ZERO,
                PartRot.ZERO,
                0f, sway
        );
    }

    private static Pose cheers(float t, float sway) {
        float pump = (float) Math.sin(t * 5.2f);
        return new Pose(
                PartRot.rot(-0.15f, -0.1f, 0f),
                PartRot.rot(-0.05f, -0.08f, 0f),
                PartRot.rot(-2.2f + pump * 0.28f, -0.2f, 0.35f),
                PartRot.rot(0.1f, 0f, -0.18f),
                PartRot.rot(0.06f, 0f, 0.06f),
                PartRot.rot(-0.06f, 0f, -0.06f),
                0f, sway - 10f
        );
    }

    private static Pose facepalm(float t, float sway) {
        float shake = (float) Math.sin(t * 3.0f) * 0.1f;
        return new Pose(
                PartRot.rot(0.32f, shake, 0f),
                PartRot.rot(0.1f, 0f, 0f),
                PartRot.rot(-2.15f, -0.45f, 0.05f),
                PartRot.rot(0.05f, 0f, -0.12f),
                PartRot.ZERO,
                PartRot.ZERO,
                0f, sway - 10f
        );
    }

    private static Pose pray(float t, float sway) {
        float swayY = (float) Math.sin(t * 2.1f) * 0.05f;
        return new Pose(
                PartRot.rot(0.35f + swayY, 0f, 0f),
                PartRot.rot(0.12f, 0f, 0f),
                PartRot.rot(-1.42f, -0.52f, -0.12f),
                PartRot.rot(-1.42f, 0.52f, 0.12f),
                PartRot.ZERO,
                PartRot.ZERO,
                0f, sway - 12f
        );
    }

    private static Pose crawl(float t, float sway) {
        float swing = (float) Math.sin(t * 5.0f);
        return new Pose(
                PartRot.of(-0.55f, swing * 0.12f, 0f, 0f, 4f, -2f),
                PartRot.of(0f, 0f, swing * 0.06f, 0f, 4f, -2f),
                PartRot.of(-2.45f + swing * 0.55f, 0f, 0.25f, 0f, 4f, -2f),
                PartRot.of(-2.45f - swing * 0.55f, 0f, -0.25f, 0f, 4f, -2f),
                PartRot.of(-swing * 0.38f, 0f, 0.12f, 0f, 4f, -2f),
                PartRot.of(swing * 0.38f, 0f, -0.12f, 0f, 4f, -2f),
                62f, sway + 20f
        );
    }
}
