package ru.samosbor.emotes;

import com.mojang.blaze3d.platform.InputConstants;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public final class EmoteWheelTest {
    public static void main(String[] args) throws IOException {
        testWheelGeometry();
        testWheelState();
        testConfigV2AndMigration();
        testConfigRoundTripAndMerge();
        testPlayerFilter();
        testRecordedClips();
        testAnimations();
        testWheelAtlasRenderer(args.length > 0 ? Path.of(args[0]) : null);
        System.out.println("ALL EMOTE WHEEL TESTS PASSED");
    }

    private static void testWheelGeometry() {
        double cx = 200, cy = 150, rIn = 40, rOut = 120;
        assert WheelGeometry.hitTest(200, 150, cx, cy, rIn, rOut, 7) == WheelGeometry.HIT_HUB;
        assert WheelGeometry.hitTest(230, 150, cx, cy, rIn, rOut, 7) == WheelGeometry.HIT_HUB;
        assert WheelGeometry.hitTest(200, 60, cx, cy, rIn, rOut, 7) == 0;
        assert WheelGeometry.hitTest(200, 10, cx, cy, rIn, rOut, 7) == 0;
        assert WheelGeometry.hitTest(200, -10, cx, cy, rIn, rOut, 7) == WheelGeometry.HIT_NONE;

        assert WheelGeometry.hitTest(280, 150, cx, cy, rIn, rOut, 4) == 1;
        assert WheelGeometry.hitTest(200, 230, cx, cy, rIn, rOut, 4) == 2;
        assert WheelGeometry.hitTest(120, 150, cx, cy, rIn, rOut, 4) == 3;

        List<Integer> list = List.of(1, 2, 3, 4, 5, 6, 7, 8, 9, 10);
        assert WheelGeometry.pageCount(list.size()) == 2;
        assert WheelGeometry.pageSlice(list, 0).size() == 8;
        assert WheelGeometry.pageSlice(list, 1).equals(List.of(9, 10));
        assert WheelGeometry.pageCount(0) == 1;

        double[] top = WheelGeometry.sectorCenter(100, 100, 50, 0, 8);
        assert Math.abs(top[0] - 100) < 1e-6;
        assert Math.abs(top[1] - 50) < 1e-6;

        // Circle chord width & sector label bounds.
        assert Math.abs(WheelGeometry.circleChordWidth(50, -3, 3) - 2.0 * Math.sqrt(50 * 50 - 9)) < 1e-6;
        assert WheelGeometry.circleChordWidth(50, -50, -40) == 0.0;
        double wCenter = WheelGeometry.circleChordWidth(50, -4, 4);
        double wTop = WheelGeometry.circleChordWidth(50, -32, -25);
        assert wTop < wCenter && wTop > 0.0;
        assert WheelGeometry.sectorLabelMaxWidth(98, 8, 90) < 90.0;
        assert WheelGeometry.sectorLabelMaxWidth(98, 8, 90) >= 36.0;
    }

    private static void testWheelState() {
        assert InputConstants.MOUSE_BUTTON_LEFT == 1 : "Expected MC 26.3 SDL MOUSE_BUTTON_LEFT=1";
        assert InputConstants.MOUSE_BUTTON_RIGHT == 3 : "Expected MC 26.3 SDL MOUSE_BUTTON_RIGHT=3";

        EmoteEntry wave = EmoteEntry.leaf("wave", "Помахать", "помахать", "rec_wave");
        EmoteEntry subLeaf = EmoteEntry.leaf("d1", "kokovin93", "танцевать kokovin93", "rec_kokovin93");
        EmoteEntry dance = EmoteEntry.group("dance", "Танцевать", "танцевать", "rec_kokovin93", List.of(subLeaf));

        WheelGeometry.WheelState st = new WheelGeometry.WheelState();
        // LMB on direct leaf -> execute & close.
        assert st.onPrimaryClick(wave, false) == WheelGeometry.WheelState.Action.EXECUTE_AND_CLOSE;
        // LMB on group -> enter sub-wheel.
        assert st.onPrimaryClick(dance, false) == WheelGeometry.WheelState.Action.ENTER_SUBWHEEL;
        assert st.isSubWheel();
        assert st.currentParent() == dance;
        // LMB on sub-wheel leaf -> execute & close.
        assert st.onPrimaryClick(subLeaf, false) == WheelGeometry.WheelState.Action.EXECUTE_AND_CLOSE;
        // Hub click in sub-wheel -> pop back to main.
        assert st.onPrimaryClick(null, true) == WheelGeometry.WheelState.Action.POP_SUBWHEEL;
        assert !st.isSubWheel();
        // Hub click in main wheel -> close.
        assert st.onPrimaryClick(null, true) == WheelGeometry.WheelState.Action.CLOSE;
        // Secondary click pops sub-wheel then closes.
        st.enterSubWheel(dance);
        assert st.onSecondaryClick() == WheelGeometry.WheelState.Action.POP_SUBWHEEL;
        assert st.onSecondaryClick() == WheelGeometry.WheelState.Action.CLOSE;
        // Trigger press while open closes.
        assert st.onTriggerPressWhileOpen() == WheelGeometry.WheelState.Action.CLOSE;
    }

    private static void testConfigV2AndMigration() throws IOException {
        EmoteConfig def = EmoteConfig.createDefault();
        assert def.configVersion == 4;
        assert def.entries.size() == 8;
        EmoteEntry wave = def.entries.getFirst();
        assert "помахать".equals(wave.command);
        assert !wave.isGroup() : "Wave must be a direct leaf";
        assert "rec_wave".equals(wave.animation);

        EmoteEntry clap = def.entries.stream().filter(e -> "clap".equals(e.id)).findFirst().orElseThrow();
        assert clap.isGroup() : "Clap must be a sub-wheel group";
        assert clap.children.size() == 2 : "Clap must have 2 variants";
        assert "хлопать искренне".equals(clap.children.get(0).command);
        assert "rec_clap".equals(clap.children.get(0).animation);
        assert "хлопать саркастично".equals(clap.children.get(1).command);
        assert "rec_clap_sarcastic".equals(clap.children.get(1).animation);

        EmoteEntry hug = def.entries.stream().filter(e -> "hug".equals(e.id)).findFirst().orElseThrow();
        EmoteEntry sex = def.entries.stream().filter(e -> "sex".equals(e.id)).findFirst().orElseThrow();
        assert hug.duo : "Hug must be marked as duo";
        assert sex.duo : "Sex must be marked as duo";

        // Ensure scanner merge still protects leaf-only /помахать while allowing /хлопать variants.
        EmoteConfig scanCfg = EmoteConfig.createDefault();
        scanCfg.mergeScannedCommands(
                Set.of("хлопать", "помахать", "обнять", "секс"),
                Map.of(
                        "помахать", List.of("1", "2"),
                        "хлопать", List.of("искренне", "саркастично", "медленно")
                )
        );
        EmoteEntry waveAfter = scanCfg.entries.stream().filter(e -> "wave".equals(e.id)).findFirst().orElseThrow();
        assert !waveAfter.isGroup() : "Leaf-only /помахать must not gain children from scan";
        EmoteEntry clapAfter = scanCfg.entries.stream().filter(e -> "clap".equals(e.id)).findFirst().orElseThrow();
        assert clapAfter.isGroup() && clapAfter.children.size() == 3 : "Expected /хлопать to accept scanned variants";

        // Simulate v3 config on disk with leaf clap and a custom entry.
        String v3Json = """
                {
                  "configVersion": 3,
                  "autoScanOnJoin": false,
                  "showCommandInHub": true,
                  "wheelScale": 1.15,
                  "entries": [
                    { "id": "clap", "label": "Хлопать", "command": "хлопать", "animation": "rec_clap", "children": [] },
                    { "id": "custom_abc", "label": "Моя команда", "command": "я", "animation": "idle", "children": [] }
                  ]
                }
                """;
        Path tmp = Files.createTempFile("emotes_v3_", ".json");
        try {
            Files.writeString(tmp, v3Json);
            EmoteConfig migrated = EmoteConfig.load(tmp);
            assert migrated.configVersion == 4;
            assert !migrated.autoScanOnJoin;
            assert Math.abs(migrated.wheelScale - 1.15f) < 1e-4;
            assert migrated.entries.stream().anyMatch(e -> "custom_abc".equals(e.id));
            assert migrated.entries.stream().anyMatch(e -> "clap".equals(e.id) && e.isGroup() && e.children.size() == 2);
            assert migrated.entries.stream().anyMatch(e -> "hug".equals(e.id) && e.duo);
            assert migrated.entries.stream().anyMatch(e -> "sex".equals(e.id) && e.duo);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    private static void testConfigRoundTripAndMerge() {
        EmoteConfig cfg = EmoteConfig.createDefault();
        assert cfg.addCustomEntry("/присесть", "Присесть");
        assert !cfg.addCustomEntry("присесть", "Дубликат");

        String json = cfg.toJson();
        EmoteConfig parsed = EmoteConfig.fromJson(json);
        assert parsed.entries.size() == 9;

        Set<String> serverRoots = Set.of("помахать", "танец", "поза", "хлопать", "смеяться", "обнять", "секс", "поклон", "салют");
        Map<String, List<String>> scanned = Map.of(
                "танец", List.of("kokovin93", "za_dengi", "гамаз"),
                "поза", List.of("притвориться_мертвым", "славить_солнце", "четвереньки")
        );
        EmoteConfig mergeCfg = EmoteConfig.createDefault();
        EmoteConfig.MergeResult res = mergeCfg.mergeScannedCommands(serverRoots, scanned);
        assert res.aliasesUpdated() == 1 : "Expected 1 alias update (танцевать->танец), got " + res.aliasesUpdated();
        assert res.variantsUpdated() == 1 : "Expected 1 variant update (танец), got " + res.variantsUpdated();
        assert res.commandsAdded() == 2 : "Expected 2 added commands, got " + res.commandsAdded();

        EmoteEntry dance = mergeCfg.entries.stream().filter(e -> "dance".equals(e.id)).findFirst().orElseThrow();
        assert "танец".equals(dance.command);
        assert dance.children.size() == 3;
        assert "rec_kokovin93".equals(dance.children.get(0).animation);
        assert "rec_za_dengi".equals(dance.children.get(1).animation);

        // Idempotent second merge.
        EmoteConfig.MergeResult res2 = mergeCfg.mergeScannedCommands(serverRoots, scanned);
        assert res2.aliasesUpdated() == 0;
        assert res2.variantsUpdated() == 0;
        assert res2.commandsAdded() == 0;
    }

    private static void testPlayerFilter() {
        Set<String> players = Set.of("sych", "ivan", "boris", "petr");
        assert ServerCommandScanner.filterNonPlayerVariants(List.of("Sych", "ivan", "Boris"), players).isEmpty();
        assert ServerCommandScanner.filterNonPlayerVariants(List.of("<player>", "Sych"), players).isEmpty();
        assert ServerCommandScanner.filterNonPlayerVariants(List.of("kokovin93", "za_dengi"), players)
                .equals(List.of("kokovin93", "za_dengi"));
    }

    private static void testRecordedClips() {
        List<String> expected = List.of("rec_wave", "rec_dead", "rec_sun", "rec_fours", "rec_kokovin93", "rec_za_dengi", "rec_clap");
        for (String id : expected) {
            assert RecordedClipLibrary.hasClip(id) : "Missing recorded clip: " + id;
            assert RecordedClipLibrary.frameCount(id) >= 1 : "Empty clip: " + id;
            EmoteAnimations.Pose p0 = RecordedClipLibrary.sample(id, 0.0f, false);
            EmoteAnimations.Pose p1 = RecordedClipLibrary.sample(id, 0.15f, false);
            assert p0.isFinite() && p1.isFinite() : "Non-finite recorded pose: " + id;
            if (RecordedClipLibrary.frameCount(id) > 1) {
                float diff = Math.abs(p0.rightArm().z() - p1.rightArm().z())
                        + Math.abs(p0.leftArm().x() - p1.leftArm().x())
                        + Math.abs(p0.rightArm().y() - p1.rightArm().y())
                        + Math.abs(p0.head().x() - p1.head().x())
                        + Math.abs(p0.body().x() - p1.body().x());
                assert diff > 0.02f : "Expected motion over time for " + id + ", diff=" + diff;
            }
        }
        // Check rec_dead is horizontal (body.x ~ PI/2) and rec_clap raises both arms forward (arm.x < -0.5).
        EmoteAnimations.Pose dead = RecordedClipLibrary.sample("rec_dead", 0.0f, false);
        assert Math.abs(dead.body().x()) > 1.2f : "rec_dead body should be lying flat, got " + dead.body().x();
        EmoteAnimations.Pose clap = RecordedClipLibrary.sample("rec_clap", 0.25f, false);
        assert clap.leftArm().x() < -0.5f && clap.rightArm().x() < -0.5f : "rec_clap arms should be forward";
    }

    private static void testAnimations() {
        for (String id : EmoteAnimations.ALL_IDS) {
            EmoteAnimations.Pose p0 = EmoteAnimations.sample(id, 0.0f, false);
            EmoteAnimations.Pose p1 = EmoteAnimations.sample(id, 0.75f, true);
            assert p0.isFinite() : "Non-finite pose at t=0 for " + id;
            assert p1.isFinite() : "Non-finite pose at t=0.75 for " + id;
        }
        assert "rec_wave".equals(EmoteAnimations.guessAnimation("помахать", "", 0));
        assert "rec_kokovin93".equals(EmoteAnimations.guessAnimation("танцевать", "kokovin93", 0));
        assert "rec_za_dengi".equals(EmoteAnimations.guessAnimation("танцевать", "za_dengi", 1));
        assert "rec_dead".equals(EmoteAnimations.guessAnimation("поза", "притвориться_мертвым", 0));
        assert "rec_sun".equals(EmoteAnimations.guessAnimation("поза", "славить_солнце", 1));
        assert "rec_fours".equals(EmoteAnimations.guessAnimation("поза", "четвереньки", 2));
        assert "rec_clap".equals(EmoteAnimations.guessAnimation("хлопать", "искренне", 0));
        assert "rec_clap_sarcastic".equals(EmoteAnimations.guessAnimation("хлопать", "саркастично", 1));
        assert "spit".equals(EmoteAnimations.guessAnimation("плюнуть", "", 0));
        assert "pee".equals(EmoteAnimations.guessAnimation("пописать", "", 0));
    }

    private static void testWheelAtlasRenderer(Path previewOut) throws IOException {
        int size = 320;
        int[] mainIdle = WheelAtlasRenderer.renderWheelPixels(size, 8, -1, false, false);
        int[] mainHov = WheelAtlasRenderer.renderWheelPixels(size, 8, 1, false, false);
        int[] subHov = WheelAtlasRenderer.renderWheelPixels(size, 3, 0, true, true);

        assert mainIdle.length == size * size;
        assert hasNonTransparent(mainIdle);
        assert !Arrays.equals(mainIdle, mainHov);
        assert !Arrays.equals(mainHov, subHov);

        assert ((mainIdle[0] >>> 24) & 0xFF) == 0;
        int center = mainIdle[(size / 2) * size + (size / 2)];
        assert ((center >>> 24) & 0xFF) > 200;

        if (previewOut != null) {
            int pSize = 448;
            int[] p1 = WheelAtlasRenderer.renderWheelPixels(pSize, 8, 1, false, false);
            int[] p2 = WheelAtlasRenderer.renderWheelPixels(pSize, 3, 0, true, true);
            BufferedImage sheet = new BufferedImage(pSize * 2 + 24, pSize + 24, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < sheet.getHeight(); y++) {
                for (int x = 0; x < sheet.getWidth(); x++) {
                    sheet.setRGB(x, y, 0xFF1E221D);
                }
            }
            blit(sheet, p1, pSize, 8, 12);
            blit(sheet, p2, pSize, pSize + 16, 12);
            ImageIO.write(sheet, "PNG", previewOut.toFile());
        }
    }

    private static void blit(BufferedImage dst, int[] src, int size, int ox, int oy) {
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int s = src[y * size + x];
                int sa = (s >>> 24) & 0xFF;
                if (sa == 0) continue;
                int d = dst.getRGB(ox + x, oy + y);
                double a = sa / 255.0;
                int r = (int) Math.round(((s >>> 16) & 0xFF) * a + ((d >>> 16) & 0xFF) * (1 - a));
                int g = (int) Math.round(((s >>> 8) & 0xFF) * a + ((d >>> 8) & 0xFF) * (1 - a));
                int b = (int) Math.round((s & 0xFF) * a + (d & 0xFF) * (1 - a));
                dst.setRGB(ox + x, oy + y, 0xFF000000 | (r << 16) | (g << 8) | b);
            }
        }
    }

    private static boolean hasNonTransparent(int[] px) {
        for (int p : px) {
            if (((p >>> 24) & 0xFF) > 0) return true;
        }
        return false;
    }
}
