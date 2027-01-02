package ru.samosbor.emotes;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Persistent JSON config, Samosbor defaults, and smart server-scan merging. */
public final class EmoteConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public static final Set<String> KNOWN_EMOTE_ROOTS = Set.of(
            "помахать", "танцевать", "танец", "поза", "хлопать",
            "смех", "смеяться", "обнять", "секс", "сесть", "сидеть",
            "лечь", "лежать", "ползти", "поклониться", "поклон",
            "салют", "честь", "отдать_честь", "рыгнуть", "зевнуть",
            "кашлять", "плюнуть", "пописать", "курить", "выпить",
            "тост", "плакать", "думать", "указать", "сдаться",
            "руки", "молиться", "эмоция", "эмоции",
            "emote", "dance", "wave", "pose", "clap",
            "sit", "lay", "crawl", "hug", "laugh", "salute", "bow"
    );

    private static final List<List<String>> ALIAS_GROUPS = List.of(
            List.of("танцевать", "танец", "dance"),
            List.of("помахать", "wave"),
            List.of("поза", "pose"),
            List.of("хлопать", "clap"),
            List.of("смех", "смеяться", "laugh"),
            List.of("обнять", "hug"),
            List.of("сесть", "сидеть", "sit"),
            List.of("лечь", "лежать", "lay"),
            List.of("ползти", "crawl"),
            List.of("поклон", "поклониться", "bow"),
            List.of("салют", "честь", "отдать_честь", "salute"),
            List.of("эмоция", "эмоции", "emote")
    );

    public static final int CURRENT_VERSION = 4;

    /** Commands that must stay direct single-click leaves even if server tab-complete returns tokens. */
    public static final Set<String> LEAF_ONLY_ROOTS = Set.of(
            "помахать", "смеяться", "обнять", "секс", "плюнуть", "пописать"
    );

    public int configVersion = 1;
    public boolean autoScanOnJoin = true;
    public boolean showCommandInHub = true;
    public float wheelScale = 1.0f;
    public List<EmoteEntry> entries = new ArrayList<>();

    public static EmoteConfig createDefault() {
        EmoteConfig cfg = new EmoteConfig();
        cfg.configVersion = CURRENT_VERSION;
        cfg.autoScanOnJoin = true;
        cfg.showCommandInHub = true;
        cfg.wheelScale = 1.0f;
        cfg.entries = new ArrayList<>(List.of(
                EmoteEntry.leaf("wave", "Помахать", "помахать", "rec_wave"),
                EmoteEntry.group("dance", "Танцевать", "танцевать", "rec_kokovin93", List.of(
                        EmoteEntry.leaf("dance_1", "kokovin93", "танцевать kokovin93", "rec_kokovin93"),
                        EmoteEntry.leaf("dance_2", "za_dengi", "танцевать za_dengi", "rec_za_dengi")
                )),
                EmoteEntry.group("pose", "Поза", "поза", "rec_sun", List.of(
                        EmoteEntry.leaf("pose_1", "Притвориться мёртвым", "поза притвориться_мертвым", "rec_dead"),
                        EmoteEntry.leaf("pose_2", "Славить солнце", "поза славить_солнце", "rec_sun"),
                        EmoteEntry.leaf("pose_3", "Четвереньки", "поза четвереньки", "rec_fours")
                )),
                EmoteEntry.group("clap", "Хлопать", "хлопать", "rec_clap", List.of(
                        EmoteEntry.leaf("clap_1", "Искренне", "хлопать искренне", "rec_clap"),
                        EmoteEntry.leaf("clap_2", "Саркастично", "хлопать саркастично", "rec_clap_sarcastic")
                )),
                EmoteEntry.leaf("laugh", "Смеяться", "смеяться", "laugh"),
                EmoteEntry.duoLeaf("hug", "Обнять", "обнять", "hug"),
                EmoteEntry.duoLeaf("sex", "Секс", "секс", "flirt"),
                EmoteEntry.group("other", "Другие", "", "spit", List.of(
                        EmoteEntry.leaf("srv_плюнуть", "Плюнуть", "плюнуть", "spit"),
                        EmoteEntry.leaf("srv_пописать", "Пописать", "пописать", "pee")
                ))
        ));
        return cfg;
    }

    public static EmoteConfig load(Path path) {
        if (Files.isRegularFile(path)) {
            try {
                String json = Files.readString(path, StandardCharsets.UTF_8);
                EmoteConfig loaded = GSON.fromJson(json, EmoteConfig.class);
                if (loaded != null) {
                    if (loaded.configVersion < CURRENT_VERSION) {
                        EmoteConfig migrated = migrateToCurrent(loaded);
                        try {
                            migrated.save(path);
                        } catch (IOException ignored) {
                        }
                        return migrated;
                    }
                    loaded.sanitize();
                    return loaded;
                }
            } catch (Exception ignored) {
                // Fall back to default config below.
            }
        }
        EmoteConfig def = createDefault();
        try {
            def.save(path);
        } catch (IOException ignored) {
        }
        return def;
    }

    /** Migrates older configs to CURRENT_VERSION while keeping user settings and custom entries. */
    public static EmoteConfig migrateToCurrent(EmoteConfig old) {
        EmoteConfig next = createDefault();
        if (old == null) return next;
        next.autoScanOnJoin = old.autoScanOnJoin;
        next.showCommandInHub = old.showCommandInHub;
        next.wheelScale = old.wheelScale;
        if (old.entries != null) {
            for (EmoteEntry e : old.entries) {
                if (e != null && e.id != null && e.id.startsWith("custom_")) {
                    next.entries.add(e.copy());
                }
            }
        }
        next.sanitize();
        return next;
    }

    public void save(Path path) throws IOException {
        sanitize();
        if (path.getParent() != null) {
            Files.createDirectories(path.getParent());
        }
        Files.writeString(path, GSON.toJson(this), StandardCharsets.UTF_8);
    }

    public String toJson() {
        sanitize();
        return GSON.toJson(this);
    }

    public static EmoteConfig fromJson(String json) {
        EmoteConfig cfg = GSON.fromJson(json, EmoteConfig.class);
        if (cfg == null) cfg = createDefault();
        cfg.sanitize();
        return cfg;
    }

    public void sanitize() {
        configVersion = Math.max(configVersion, CURRENT_VERSION);
        if (!Float.isFinite(wheelScale)) wheelScale = 1.0f;
        wheelScale = Math.clamp(wheelScale, 0.7f, 1.4f);
        if (entries == null || entries.isEmpty()) {
            entries = createDefault().entries;
        }
        List<EmoteEntry> clean = new ArrayList<>();
        for (EmoteEntry e : entries) {
            if (e != null) clean.add(e.copy());
        }
        entries = clean;
    }

    public record MergeResult(int aliasesUpdated, int variantsUpdated, int commandsAdded, List<String> changedCommands) {}

    /**
     * Merges discovered server root commands and their filtered tab-completion arguments into this config.
     * Preserves custom user entries and avoids duplicating aliases (e.g., танец vs танцевать).
     */
    public MergeResult mergeScannedCommands(Set<String> serverRoots, Map<String, List<String>> scannedArgs) {
        sanitize();
        Map<String, String> rootsLower = new LinkedHashMap<>();
        for (String r : serverRoots) {
            if (r != null && !r.isBlank()) {
                rootsLower.putIfAbsent(r.trim().toLowerCase(Locale.ROOT), r.trim());
            }
        }

        int aliasesUpdated = 0;
        int variantsUpdated = 0;
        int commandsAdded = 0;
        List<String> changed = new ArrayList<>();

        // 1. Update known aliases on existing top-level entries if their exact root isn't present.
        for (EmoteEntry entry : entries) {
            String curRoot = EmoteEntry.rootCommand(entry.command).toLowerCase(Locale.ROOT);
            if (curRoot.isEmpty() || rootsLower.containsKey(curRoot)) continue;
            String replacement = findAliasInServer(curRoot, rootsLower);
            if (replacement != null) {
                entry.command = replacement;
                if (entry.isGroup()) {
                    for (EmoteEntry child : entry.children) {
                        String childCmd = EmoteEntry.normalizeCommand(child.command);
                        String childRoot = EmoteEntry.rootCommand(childCmd).toLowerCase(Locale.ROOT);
                        if (childRoot.equals(curRoot)) {
                            String rest = childCmd.length() > curRoot.length() ? childCmd.substring(curRoot.length()).trim() : "";
                            child.command = rest.isEmpty() ? replacement : (replacement + " " + rest);
                        }
                    }
                }
                aliasesUpdated++;
                changed.add(curRoot + "→" + replacement);
            }
        }

        // Index existing top-level commands (plus children of virtual groups like "other").
        Map<String, EmoteEntry> byRoot = new LinkedHashMap<>();
        Set<Integer> presentAliasGroups = new HashSet<>();
        for (EmoteEntry entry : entries) {
            String root = EmoteEntry.rootCommand(entry.command).toLowerCase(Locale.ROOT);
            if (!root.isEmpty()) {
                byRoot.putIfAbsent(root, entry);
                int ag = aliasGroupIndex(root);
                if (ag >= 0) presentAliasGroups.add(ag);
            } else if (entry.isGroup()) {
                for (EmoteEntry child : entry.children) {
                    String cr = EmoteEntry.rootCommand(child.command).toLowerCase(Locale.ROOT);
                    if (!cr.isEmpty()) {
                        byRoot.putIfAbsent(cr, child);
                        int ag = aliasGroupIndex(cr);
                        if (ag >= 0) presentAliasGroups.add(ag);
                    }
                }
            }
        }

        // 2. Apply discovered variant lists to existing entries (skipping known leaf-only roots).
        for (Map.Entry<String, List<String>> scan : scannedArgs.entrySet()) {
            String cmdKey = scan.getKey().trim().toLowerCase(Locale.ROOT);
            if (LEAF_ONLY_ROOTS.contains(cmdKey)) continue;
            List<String> args = cleanVariantList(scan.getValue());
            if (args.isEmpty()) continue;

            EmoteEntry target = byRoot.get(cmdKey);
            if (target == null) continue;

            List<EmoteEntry> nextChildren = new ArrayList<>();
            Map<String, EmoteEntry> existingByArg = new HashMap<>();
            if (target.children != null) {
                for (EmoteEntry ch : target.children) {
                    String norm = EmoteEntry.normalizeCommand(ch.command);
                    String root = EmoteEntry.rootCommand(norm);
                    if (norm.length() > root.length()) {
                        String argPart = norm.substring(root.length()).trim().toLowerCase(Locale.ROOT);
                        existingByArg.put(argPart, ch);
                    }
                }
            }

            String actualRoot = EmoteEntry.rootCommand(target.command);
            boolean differs = target.children == null || target.children.size() != args.size();
            for (int i = 0; i < args.size(); i++) {
                String arg = args.get(i);
                String argLower = arg.toLowerCase(Locale.ROOT);
                EmoteEntry prev = existingByArg.get(argLower);
                String label = (prev != null && !prev.label.isBlank()) ? prev.label : formatLabel(arg);
                String anim = (prev != null && !prev.animation.isBlank() && !"idle".equals(prev.animation))
                        ? prev.animation
                        : EmoteAnimations.guessAnimation(actualRoot, arg, i);
                String childCmd = actualRoot + " " + arg;
                if (!differs && i < target.children.size()) {
                    EmoteEntry old = target.children.get(i);
                    if (!EmoteEntry.normalizeCommand(old.command).equalsIgnoreCase(childCmd)) {
                        differs = true;
                    }
                }
                nextChildren.add(EmoteEntry.leaf(target.id + "_" + (i + 1), label, childCmd, anim));
            }

            if (differs) {
                target.children = nextChildren;
                if ("idle".equals(target.animation)) {
                    target.animation = nextChildren.getFirst().animation;
                }
                variantsUpdated++;
                changed.add("/" + actualRoot + " (" + nextChildren.size() + ")");
            }
        }

        // 3. Add newly discovered known emote roots from serverRoots.
        List<EmoteEntry> extrasToAdd = new ArrayList<>();
        for (String knownRoot : KNOWN_EMOTE_ROOTS) {
            if (!rootsLower.containsKey(knownRoot)) continue;
            if (byRoot.containsKey(knownRoot)) continue;
            int ag = aliasGroupIndex(knownRoot);
            if (ag >= 0 && presentAliasGroups.contains(ag)) continue;

            String realCmd = rootsLower.get(knownRoot);
            List<String> args = LEAF_ONLY_ROOTS.contains(knownRoot)
                    ? List.of()
                    : cleanVariantList(scannedArgs.getOrDefault(knownRoot,
                            scannedArgs.getOrDefault(realCmd, List.of())));
            String label = formatLabel(realCmd);
            if (!args.isEmpty()) {
                List<EmoteEntry> children = new ArrayList<>();
                for (int i = 0; i < args.size(); i++) {
                    String arg = args.get(i);
                    children.add(EmoteEntry.leaf(
                            "srv_" + realCmd + "_" + (i + 1),
                            formatLabel(arg),
                            realCmd + " " + arg,
                            EmoteAnimations.guessAnimation(realCmd, arg, i)
                    ));
                }
                extrasToAdd.add(EmoteEntry.group("srv_" + realCmd, label, realCmd, children.getFirst().animation, children));
            } else {
                extrasToAdd.add(EmoteEntry.leaf("srv_" + realCmd, label, realCmd, EmoteAnimations.guessAnimation(realCmd, "", 0)));
            }
            if (ag >= 0) presentAliasGroups.add(ag);
            byRoot.put(knownRoot, extrasToAdd.getLast());
            commandsAdded++;
            changed.add("+" + realCmd);
        }

        if (!extrasToAdd.isEmpty()) {
            EmoteEntry otherGroup = findGroupById("other");
            if (entries.size() + extrasToAdd.size() <= WheelGeometry.MAX_PER_PAGE && otherGroup == null) {
                entries.addAll(extrasToAdd);
            } else {
                if (otherGroup == null) {
                    otherGroup = EmoteEntry.group("other", "Другие", "", "shrug", new ArrayList<>());
                    entries.add(otherGroup);
                }
                for (EmoteEntry extra : extrasToAdd) {
                    String er = EmoteEntry.rootCommand(extra.command).toLowerCase(Locale.ROOT);
                    boolean exists = otherGroup.children.stream()
                            .anyMatch(c -> EmoteEntry.rootCommand(c.command).toLowerCase(Locale.ROOT).equals(er));
                    if (!exists) {
                        otherGroup.children.add(extra);
                    }
                }
            }
        }

        return new MergeResult(aliasesUpdated, variantsUpdated, commandsAdded, changed);
    }

    public boolean addCustomEntry(String command, String label) {
        String norm = EmoteEntry.normalizeCommand(command);
        if (norm.isEmpty()) return false;
        String finalLabel = (label == null || label.isBlank()) ? formatLabel(norm) : label.trim();
        for (EmoteEntry e : entries) {
            if (EmoteEntry.normalizeCommand(e.command).equalsIgnoreCase(norm) && !e.isGroup()) {
                return false;
            }
        }
        String root = EmoteEntry.rootCommand(norm);
        String arg = norm.length() > root.length() ? norm.substring(root.length()).trim() : "";
        String anim = EmoteAnimations.guessAnimation(root, arg, entries.size());
        String id = "custom_" + Integer.toHexString(norm.toLowerCase(Locale.ROOT).hashCode());
        entries.add(EmoteEntry.leaf(id, finalLabel, norm, anim));
        return true;
    }

    private EmoteEntry findGroupById(String id) {
        for (EmoteEntry e : entries) {
            if (id.equals(e.id)) return e;
        }
        return null;
    }

    private static int aliasGroupIndex(String rootLower) {
        for (int i = 0; i < ALIAS_GROUPS.size(); i++) {
            if (ALIAS_GROUPS.get(i).contains(rootLower)) return i;
        }
        return -1;
    }

    private static String findAliasInServer(String curRootLower, Map<String, String> rootsLower) {
        int ag = aliasGroupIndex(curRootLower);
        if (ag < 0) return null;
        for (String candidate : ALIAS_GROUPS.get(ag)) {
            if (rootsLower.containsKey(candidate)) {
                return rootsLower.get(candidate);
            }
        }
        return null;
    }

    private static List<String> cleanVariantList(List<String> raw) {
        if (raw == null || raw.isEmpty()) return List.of();
        LinkedHashMap<String, String> unique = new LinkedHashMap<>();
        for (String s : raw) {
            if (s == null) continue;
            String trimmed = s.trim();
            if (trimmed.isEmpty()) continue;
            unique.putIfAbsent(trimmed.toLowerCase(Locale.ROOT), trimmed);
        }
        return new ArrayList<>(unique.values());
    }

    public static String formatLabel(String raw) {
        if (raw == null || raw.isBlank()) return "";
        String s = raw.trim().replace('_', ' ');
        // Keep hyphenated tokens like "za-dengi" intact if all latin, otherwise capitalize nicely.
        if (s.matches("[a-zA-Z0-9\\-]+") && s.contains("-")) {
            return s;
        }
        return s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1);
    }
}
