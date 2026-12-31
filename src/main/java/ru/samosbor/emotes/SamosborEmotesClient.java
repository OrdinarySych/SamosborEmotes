package ru.samosbor.emotes;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.nio.file.Path;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

public final class SamosborEmotesClient implements ClientModInitializer {
    public static final String MOD_ID = "samosbor_emotes";

    private KeyMapping wheelKey;
    private EmoteConfig config;
    private final PlayerRigPool rigPool = new PlayerRigPool();
    private final WheelAtlasRenderer wheelRenderer = new WheelAtlasRenderer();
    private final ServerCommandScanner scanner = new ServerCommandScanner();

    private boolean openNextTick;
    private int pendingAutoScanTicks = -1;

    @Override
    public void onInitializeClient() {
        wheelKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.samosbor_emotes.wheel",
                InputConstants.Type.KEYBOARD,
                InputConstants.KEY_G,
                KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "emotes"))
        ));

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registry) -> {
            registerRoot(dispatcher, "emotewheel");
            registerRoot(dispatcher, "колесо");
        });

        ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> {
            ensureConfig(mc);
            scanner.reset();
            if (config.autoScanOnJoin) {
                pendingAutoScanTicks = 40;
            }
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> {
            scanner.reset();
            pendingAutoScanTicks = -1;
        });

        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);
    }

    private void registerRoot(CommandDispatcher<FabricClientCommandSource> dispatcher, String name) {
        dispatcher.register(literal(name)
                .executes(ctx -> {
                    openNextTick = true;
                    return 1;
                })
                .then(literal("scan")
                        .executes(ctx -> {
                            Minecraft mc = ctx.getSource().getClient();
                            ensureConfig(mc);
                            scanner.startFullScan(mc, config, true);
                            return 1;
                        })
                        .then(argument("command", StringArgumentType.word())
                                .executes(ctx -> {
                                    Minecraft mc = ctx.getSource().getClient();
                                    ensureConfig(mc);
                                    String cmd = StringArgumentType.getString(ctx, "command");
                                    scanner.startSingleScan(mc, cmd, config);
                                    return 1;
                                })))
                .then(literal("add")
                        .then(argument("command", StringArgumentType.word())
                                .executes(ctx -> {
                                    Minecraft mc = ctx.getSource().getClient();
                                    return handleAdd(mc, StringArgumentType.getString(ctx, "command"), "");
                                })
                                .then(argument("label", StringArgumentType.greedyString())
                                        .executes(ctx -> {
                                            Minecraft mc = ctx.getSource().getClient();
                                            return handleAdd(mc,
                                                    StringArgumentType.getString(ctx, "command"),
                                                    StringArgumentType.getString(ctx, "label"));
                                        }))))
                .then(literal("reload")
                        .executes(ctx -> {
                            Minecraft mc = ctx.getSource().getClient();
                            config = EmoteConfig.load(configPath(mc));
                            say(mc, "§e[Эмоции] §fКонфиг перезагружен (" + config.entries.size() + " сект.).");
                            return 1;
                        }))
                .then(literal("reset")
                        .executes(ctx -> {
                            Minecraft mc = ctx.getSource().getClient();
                            config = EmoteConfig.createDefault();
                            saveConfig(mc);
                            say(mc, "§e[Эмоции] §fНастройки сброшены к стандартным.");
                            return 1;
                        })));
    }

    private int handleAdd(Minecraft mc, String command, String label) {
        ensureConfig(mc);
        boolean added = config.addCustomEntry(command, label);
        if (added) {
            saveConfig(mc);
            say(mc, "§e[Эмоции] §fДобавлено: §a/" + EmoteEntry.normalizeCommand(command));
            return 1;
        }
        say(mc, "§c[Эмоции] §fТакая команда уже есть или задана неверно.");
        return 0;
    }

    private void onClientTick(Minecraft mc) {
        if (mc.player == null || mc.level == null) return;
        ensureConfig(mc);

        if (pendingAutoScanTicks >= 0) {
            pendingAutoScanTicks--;
            if (pendingAutoScanTicks < 0 && mc.getConnection() != null && !scanner.isRunning()) {
                scanner.startFullScan(mc, config, false);
            }
        }

        if (scanner.isRunning()) {
            scanner.tick(mc, config, configPath(mc), scanDumpPath(mc));
        }

        if (openNextTick) {
            openNextTick = false;
            if (mc.gui.screen() == null) {
                mc.gui.setScreen(new EmoteWheelScreen(this));
            }
            return;
        }

        boolean pressed = false;
        while (wheelKey.consumeClick()) {
            pressed = true;
        }
        if (pressed && mc.gui.screen() == null) {
            mc.gui.setScreen(new EmoteWheelScreen(this));
        }
    }

    public KeyMapping wheelKey() {
        return wheelKey;
    }

    public EmoteConfig config() {
        if (config == null) {
            config = EmoteConfig.createDefault();
        }
        return config;
    }

    public PlayerRigPool rigPool() {
        return rigPool;
    }

    public WheelAtlasRenderer wheelRenderer() {
        return wheelRenderer;
    }

    public ServerCommandScanner scanner() {
        return scanner;
    }

    public void startFullScan(boolean verbose) {
        Minecraft mc = Minecraft.getInstance();
        ensureConfig(mc);
        scanner.startFullScan(mc, config, verbose);
    }

    private void ensureConfig(Minecraft mc) {
        if (config == null) {
            config = EmoteConfig.load(configPath(mc));
        }
    }

    private void saveConfig(Minecraft mc) {
        try {
            config.save(configPath(mc));
        } catch (Exception ignored) {
        }
    }

    private static Path configPath(Minecraft mc) {
        return mc.gameDirectory.toPath().resolve("config/samosbor-emotes/emotes.json");
    }

    private static Path scanDumpPath(Minecraft mc) {
        return mc.gameDirectory.toPath().resolve("config/samosbor-emotes/server-scan.json");
    }

    private static void say(Minecraft mc, String msg) {
        if (mc.player != null) {
            mc.player.sendSystemMessage(Component.literal(msg));
        }
    }
}
