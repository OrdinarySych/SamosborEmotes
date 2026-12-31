package ru.samosbor.emotes;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

/**
 * Zero-mixin sequential Brigadier + server tab-completion scanner.
 * Discovers real server emote commands and sub-command variants while filtering out player names.
 */
public final class ServerCommandScanner {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final long PER_COMMAND_TIMEOUT_MS = 1500L;
    private static final Pattern CYRILLIC = Pattern.compile(".*[а-яА-ЯёЁ].*");
    private static final Set<String> PLACEHOLDERS = Set.of(
            "<player>", "<игрок>", "[player]", "[игрок]", "<nick>", "<ник>", "[nick]", "[ник]",
            "<name>", "<имя>", "<target>", "<цель>", "player", "игрок"
    );

    public static final class ScanReport {
        public List<String> allServerRoots = new ArrayList<>();
        public List<String> cyrillicOtherRoots = new ArrayList<>();
        public List<String> emoteRootsScanned = new ArrayList<>();
        public Map<String, List<String>> variantsByCommand = new LinkedHashMap<>();
    }

    private final Deque<String> queue = new ArrayDeque<>();
    private final Set<String> allServerRoots = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
    private final Map<String, List<String>> collectedVariants = new LinkedHashMap<>();
    private final List<String> scannedRoots = new ArrayList<>();

    private boolean running;
    private boolean verbose;
    private boolean singleMode;
    private String activeCommand;
    private long activeStartMs;
    private CompletableFuture<Suggestions> activeFuture;
    private Set<String> onlinePlayersLower = Set.of();

    public boolean isRunning() {
        return running;
    }

    public String statusLabel() {
        if (!running) return "";
        if (activeCommand == null) return "Сканирование...";
        return "Скан: /" + activeCommand + " (" + queue.size() + " ост.)";
    }

    public void reset() {
        if (activeFuture != null) {
            activeFuture.cancel(false);
        }
        queue.clear();
        allServerRoots.clear();
        collectedVariants.clear();
        scannedRoots.clear();
        running = false;
        activeCommand = null;
        activeFuture = null;
        verbose = false;
        singleMode = false;
    }

    public boolean startFullScan(Minecraft mc, EmoteConfig config, boolean verbose) {
        if (mc == null || mc.getConnection() == null || mc.player == null) return false;
        reset();
        this.verbose = verbose;
        this.singleMode = false;

        ClientPacketListener conn = mc.getConnection();
        CommandDispatcher<ClientSuggestionProvider> dispatcher = conn.getCommands();
        for (CommandNode<ClientSuggestionProvider> node : dispatcher.getRoot().getChildren()) {
            allServerRoots.add(node.getName());
        }
        onlinePlayersLower = collectOnlinePlayers(conn);

        LinkedHashSet<String> candidates = new LinkedHashSet<>();
        for (EmoteEntry e : config.entries) {
            String root = EmoteEntry.rootCommand(e.command);
            if (!root.isEmpty()) candidates.add(root);
        }
        for (String r : allServerRoots) {
            if (EmoteConfig.KNOWN_EMOTE_ROOTS.contains(r.toLowerCase(Locale.ROOT))) {
                candidates.add(r);
            }
        }
        // Only queue commands that actually exist on the server if the tree is populated.
        for (String cmd : candidates) {
            String resolved = findRootCaseInsensitive(allServerRoots, cmd);
            if (resolved != null) {
                queue.add(resolved);
            } else if (allServerRoots.isEmpty()) {
                queue.add(cmd);
            }
        }

        if (queue.isEmpty()) {
            finish(mc, config);
            return true;
        }
        running = true;
        if (verbose) {
            notify(mc, "§e[Эмоции] §fСканирование " + queue.size() + " команд сервера...");
        }
        pumpNext(mc);
        return true;
    }

    public boolean startSingleScan(Minecraft mc, String rawCmd, EmoteConfig config) {
        if (mc == null || mc.getConnection() == null || mc.player == null) return false;
        String cmd = EmoteEntry.rootCommand(rawCmd);
        if (cmd.isEmpty()) return false;
        reset();
        this.verbose = true;
        this.singleMode = true;

        ClientPacketListener conn = mc.getConnection();
        for (CommandNode<ClientSuggestionProvider> node : conn.getCommands().getRoot().getChildren()) {
            allServerRoots.add(node.getName());
        }
        onlinePlayersLower = collectOnlinePlayers(conn);
        String resolved = findRootCaseInsensitive(allServerRoots, cmd);
        queue.add(resolved != null ? resolved : cmd);
        running = true;
        notify(mc, "§e[Эмоции] §fПроверка вариантов для §a/" + queue.peekFirst() + "§f...");
        pumpNext(mc);
        return true;
    }

    public void tick(Minecraft mc, EmoteConfig config, Path configPath, Path scanDumpPath) {
        if (!running) return;
        if (mc == null || mc.getConnection() == null || mc.player == null) {
            reset();
            return;
        }

        if (activeCommand != null && activeFuture != null) {
            boolean done = activeFuture.isDone();
            boolean timedOut = (System.currentTimeMillis() - activeStartMs) >= PER_COMMAND_TIMEOUT_MS;
            if (!done && !timedOut) return;

            List<String> dynamic = new ArrayList<>();
            if (done && !activeFuture.isCancelled()) {
                try {
                    Suggestions suggestions = activeFuture.getNow(null);
                    if (suggestions != null) {
                        for (Suggestion s : suggestions.getList()) {
                            dynamic.add(s.getText());
                        }
                    }
                } catch (Exception ignored) {
                }
            }
            recordSuggestions(activeCommand, dynamic);
            activeCommand = null;
            activeFuture = null;
        }

        if (queue.isEmpty()) {
            finish(mc, config, configPath, scanDumpPath);
        } else {
            pumpNext(mc);
        }
    }

    private void pumpNext(Minecraft mc) {
        ClientPacketListener conn = mc.getConnection();
        if (conn == null || queue.isEmpty()) {
            activeCommand = null;
            activeFuture = null;
            return;
        }
        String cmd = queue.pollFirst();
        scannedRoots.add(cmd);

        CommandDispatcher<ClientSuggestionProvider> dispatcher = conn.getCommands();
        List<String> staticLiterals = new ArrayList<>();
        CommandNode<ClientSuggestionProvider> node = dispatcher.getRoot().getChild(cmd);
        if (node != null) {
            for (CommandNode<ClientSuggestionProvider> child : node.getChildren()) {
                if (child instanceof LiteralCommandNode<?>) {
                    staticLiterals.add(child.getName());
                }
            }
        }
        if (!staticLiterals.isEmpty()) {
            collectedVariants.put(cmd.toLowerCase(Locale.ROOT), staticLiterals);
        }

        try {
            String full = "/" + cmd + " ";
            StringReader reader = new StringReader(full);
            reader.skip();
            ParseResults<ClientSuggestionProvider> parse = dispatcher.parse(reader, conn.getSuggestionsProvider());
            activeFuture = dispatcher.getCompletionSuggestions(parse, full.length());
            activeCommand = cmd;
            activeStartMs = System.currentTimeMillis();
        } catch (Exception e) {
            activeCommand = null;
            activeFuture = null;
        }
    }

    private void recordSuggestions(String cmd, List<String> raw) {
        String key = cmd.toLowerCase(Locale.ROOT);
        List<String> filtered = filterNonPlayerVariants(raw, onlinePlayersLower);
        if (filtered.isEmpty()) return;

        LinkedHashMap<String, String> merged = new LinkedHashMap<>();
        List<String> existing = collectedVariants.get(key);
        if (existing != null) {
            for (String s : existing) merged.putIfAbsent(s.toLowerCase(Locale.ROOT), s);
        }
        for (String s : filtered) {
            merged.putIfAbsent(s.toLowerCase(Locale.ROOT), s);
        }
        if (!merged.isEmpty()) {
            collectedVariants.put(key, new ArrayList<>(merged.values()));
        }
    }

    private void finish(Minecraft mc, EmoteConfig config) {
        Path baseDir = mc.gameDirectory.toPath().resolve("config/samosbor-emotes");
        finish(mc, config, baseDir.resolve("emotes.json"), baseDir.resolve("server-scan.json"));
    }

    private void finish(Minecraft mc, EmoteConfig config, Path configPath, Path scanDumpPath) {
        running = false;
        activeCommand = null;
        activeFuture = null;

        ScanReport report = new ScanReport();
        report.allServerRoots.addAll(allServerRoots);
        report.emoteRootsScanned.addAll(scannedRoots);
        report.variantsByCommand.putAll(collectedVariants);
        for (String root : allServerRoots) {
            String low = root.toLowerCase(Locale.ROOT);
            if (!EmoteConfig.KNOWN_EMOTE_ROOTS.contains(low) && CYRILLIC.matcher(root).matches()) {
                report.cyrillicOtherRoots.add(root);
            }
        }

        try {
            if (scanDumpPath.getParent() != null) {
                Files.createDirectories(scanDumpPath.getParent());
            }
            Files.writeString(scanDumpPath, GSON.toJson(report), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }

        Set<String> mergeRoots = singleMode ? new LinkedHashSet<>(scannedRoots) : allServerRoots;
        EmoteConfig.MergeResult result = config.mergeScannedCommands(mergeRoots, collectedVariants);
        if (result.aliasesUpdated() > 0 || result.variantsUpdated() > 0 || result.commandsAdded() > 0) {
            try {
                config.save(configPath);
            } catch (Exception ignored) {
            }
        }

        if (verbose) {
            if (singleMode && !scannedRoots.isEmpty()) {
                String cmd = scannedRoots.getFirst();
                List<String> vars = collectedVariants.getOrDefault(cmd.toLowerCase(Locale.ROOT), List.of());
                if (vars.isEmpty()) {
                    notify(mc, "§e[Эмоции] §fВарианты для §a/" + cmd + "§f не найдены (одиночная команда или нацелена на игрока).");
                } else {
                    notify(mc, "§e[Эмоции] §a/" + cmd + " §f→ " + vars.size() + " вар.: §7" + String.join(", ", vars));
                }
            } else {
                StringBuilder msg = new StringBuilder("§e[Эмоции] §fСкан готов: команд §a")
                        .append(scannedRoots.size())
                        .append("§f, с вариантами §a")
                        .append(collectedVariants.size());
                if (!result.changedCommands().isEmpty()) {
                    msg.append("§f. Обновлено: §e").append(String.join(", ", result.changedCommands()));
                }
                notify(mc, msg.toString());
                if (!report.cyrillicOtherRoots.isEmpty()) {
                    int lim = Math.min(report.cyrillicOtherRoots.size(), 18);
                    String sample = String.join(", ", report.cyrillicOtherRoots.subList(0, lim));
                    if (report.cyrillicOtherRoots.size() > lim) sample += "…";
                    notify(mc, "§7[Эмоции] Прочие кириллические команды (/emotewheel add <cmd>): " + sample);
                }
                notify(mc, "§7[Эмоции] Дамп сохранён: config/samosbor-emotes/server-scan.json");
            }
        }
    }

    /** Filters out online player names and placeholder tokens so /обнять won't become a list of players. */
    public static List<String> filterNonPlayerVariants(List<String> raw, Set<String> onlinePlayersLower) {
        if (raw == null || raw.isEmpty()) return List.of();
        List<String> cleaned = new ArrayList<>();
        int playerMatches = 0;
        int totalNonPlaceholder = 0;
        for (String s : raw) {
            if (s == null) continue;
            String t = s.trim();
            if (t.isEmpty()) continue;
            String low = t.toLowerCase(Locale.ROOT);
            if (PLACEHOLDERS.contains(low)) continue;
            totalNonPlaceholder++;
            if (onlinePlayersLower != null && onlinePlayersLower.contains(low)) {
                playerMatches++;
                continue;
            }
            cleaned.add(t);
        }
        if (totalNonPlaceholder > 0 && playerMatches * 2 >= totalNonPlaceholder) {
            return List.of();
        }
        return cleaned;
    }

    private static Set<String> collectOnlinePlayers(ClientPacketListener conn) {
        Set<String> players = new HashSet<>();
        for (PlayerInfo info : conn.getOnlinePlayers()) {
            if (info != null && info.getProfile() != null && info.getProfile().name() != null) {
                players.add(info.getProfile().name().toLowerCase(Locale.ROOT));
            }
        }
        return players;
    }

    private static String findRootCaseInsensitive(Collection<String> roots, String target) {
        for (String r : roots) {
            if (r.equalsIgnoreCase(target)) return r;
        }
        return null;
    }

    private static void notify(Minecraft mc, String text) {
        if (mc.player != null) {
            mc.player.sendSystemMessage(Component.literal(text));
        }
    }
}
