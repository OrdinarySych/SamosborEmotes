package ru.samosbor.emotes;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.List;

/**
 * Soviet GigaKhrushchevka radial emote wheel with authentic Flashback-extracted 3D skin animations
 * and simple click-to-toggle controls (press G -> click sector -> click sub-sector to play).
 */
public final class EmoteWheelScreen extends Screen {
    private static final int BACKDROP = 0x55070C09;
    private static final long OPEN_KEY_GUARD_MS = 180L;

    private final SamosborEmotesClient mod;
    private final WheelGeometry.WheelState state = new WheelGeometry.WheelState();
    private final long openTimeMs;
    private final float animStartSec;

    private int wheelSize = 280;
    private double centerX;
    private double centerY;
    private double rInner;
    private double rOuter;
    private int hoveredHit = WheelGeometry.HIT_NONE;

    private int scanBtnX, scanBtnY, scanBtnW, scanBtnH;
    private int baseBtnX, baseBtnY, baseBtnW, baseBtnH;
    private boolean baseBtnVisible;

    public EmoteWheelScreen(SamosborEmotesClient mod) {
        super(Component.literal("Колесо эмоций"));
        this.mod = mod;
        long now = System.currentTimeMillis();
        this.openTimeMs = now;
        this.animStartSec = now / 1000.0f;
    }

    @Override
    protected void init() {
        super.init();
        computeLayout();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, width, height, BACKDROP);
    }

    private List<EmoteEntry> currentList() {
        EmoteEntry parent = state.currentParent();
        if (parent != null && parent.isGroup()) {
            return parent.children;
        }
        return mod.config().entries;
    }

    private List<EmoteEntry> currentPageItems() {
        return WheelGeometry.pageSlice(currentList(), state.page());
    }

    private EmoteEntry hoveredEntry(List<EmoteEntry> pageItems) {
        if (hoveredHit >= 0 && hoveredHit < pageItems.size()) {
            return pageItems.get(hoveredHit);
        }
        return null;
    }

    private void computeLayout() {
        float cfgScale = mod.config().wheelScale;
        int maxByScreen = Math.min(width - 28, height - 48);
        wheelSize = Math.clamp(Math.round(Math.min(316, maxByScreen) * cfgScale), 188, Math.max(188, maxByScreen));
        centerX = width * 0.5;
        centerY = height * 0.5 - 6.0;
        double half = wheelSize * 0.5;
        rInner = half * WheelAtlasRenderer.R_HUB_OUTER;
        rOuter = half * WheelAtlasRenderer.R_SECTOR_OUTER;

        int footY = (int) Math.min(height - 24, centerY + half + 6);
        EmoteEntry parent = state.currentParent();
        baseBtnVisible = parent != null && parent.hasCommand();
        String scanText = mod.scanner().isRunning() ? "Сканирование..." : "Скан сервера";
        scanBtnW = Math.max(88, font.width(scanText) + 16);
        scanBtnH = 18;
        if (baseBtnVisible) {
            String baseText = "Случайная (" + parent.slashCommand() + ")";
            baseBtnW = Math.min(180, font.width(baseText) + 16);
            baseBtnH = 18;
            int totalW = baseBtnW + 6 + scanBtnW;
            baseBtnX = (width - totalW) / 2;
            baseBtnY = footY;
            scanBtnX = baseBtnX + baseBtnW + 6;
            scanBtnY = footY;
        } else {
            scanBtnX = (width - scanBtnW) / 2;
            scanBtnY = footY;
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        computeLayout();
        List<EmoteEntry> allItems = currentList();
        List<EmoteEntry> pageItems = currentPageItems();
        int count = pageItems.size();
        boolean isSub = state.isSubWheel();

        hoveredHit = WheelGeometry.hitTest(mouseX, mouseY, centerX, centerY, rInner, rOuter, count);
        int hoveredSector = hoveredHit >= 0 ? hoveredHit : -1;
        boolean hubHovered = hoveredHit == WheelGeometry.HIT_HUB;
        EmoteEntry hovered = hoveredEntry(pageItems);

        // Smooth ease-out open scale (first 110ms).
        float elapsedSec = System.currentTimeMillis() / 1000.0f - animStartSec;
        float openT = Math.clamp(elapsedSec / 0.11f, 0f, 1f);
        float ease = 1f - (1f - openT) * (1f - openT) * (1f - openT);
        int drawSize = Math.max(64, Math.round(wheelSize * (0.86f + 0.14f * ease)));
        int drawX = (int) Math.round(centerX - drawSize * 0.5);
        int drawY = (int) Math.round(centerY - drawSize * 0.5);

        // 1. Soviet radial wheel texture.
        Identifier wheelTex = mod.wheelRenderer().ensureTexture(
                minecraft, WheelAtlasRenderer.DEFAULT_SIZE, count, hoveredSector, hubHovered, isSub
        );
        g.blit(RenderPipelines.GUI_TEXTURED, wheelTex, drawX, drawY, 0f, 0f, drawSize, drawSize,
                drawSize, drawSize);

        // 2. Animated 3D player skin figurines in every visible sector.
        PlayerSkin skin = minecraft.player != null ? minecraft.player.getSkin() : null;
        if (skin != null && count > 0) {
            Identifier skinTex = skin.body().texturePath();
            boolean isSlim = skin.model() == PlayerModelType.SLIM;
            double halfDraw = drawSize * 0.5;
            double scaledRIcon = halfDraw * 0.625;
            int cellSize = Math.clamp(Math.round(drawSize * (count <= 4 ? 0.24f : count <= 6 ? 0.205f : 0.18f)), 34, 68);

            for (int i = 0; i < count; i++) {
                EmoteEntry entry = pageItems.get(i);
                double[] pos = WheelGeometry.sectorCenter(centerX, centerY, scaledRIcon, i, count);
                boolean isHov = (i == hoveredSector);

                int x0 = Math.clamp((int) Math.round(pos[0] - cellSize * 0.5), 0, width);
                int y0 = Math.clamp((int) Math.round(pos[1] - cellSize * 0.58), 0, height);
                int x1 = Math.clamp((int) Math.round(pos[0] + cellSize * 0.5), 0, width);
                int y1 = Math.clamp((int) Math.round(pos[1] + cellSize * 0.42), 0, height);
                if (x1 - x0 < 8 || y1 - y0 < 8) continue;

                float animTime = elapsedSec + i * 0.31f;
                PlayerRigPool.SlotRig rig = mod.rigPool().get(minecraft, i, isSlim);
                EmoteAnimations.applyToRig(rig, entry.animation, animTime, isHov);
                EmoteAnimations.Pose pose = EmoteAnimations.sample(entry.animation, animTime, isHov);

                float modelH = (y1 - y0);
                float modelScale = (isHov ? 1.06f : 0.97f) * pose.scaleMult() * modelH / 2.125f;
                float rotX = -6.0f + pose.cameraPitchOffset();
                float rotY = 18.0f + pose.cameraYawOffset();
                float pivotY = -1.0625f;
                g.skin(rig.model, skinTex, modelScale, rotX, rotY, pivotY, x0, y0, x1, y1);
            }
        }

        // 3. Move to next stratum so labels, badges, hub text, and buttons render cleanly over 3D skins.
        g.nextStratum();

        double halfDraw = drawSize * 0.5;
        double scaledRIcon = halfDraw * 0.625;
        int cellSize = Math.clamp(Math.round(drawSize * (count <= 4 ? 0.24f : count <= 6 ? 0.205f : 0.18f)), 34, 68);
        double maxPillW = WheelGeometry.sectorLabelMaxWidth(scaledRIcon, count, cellSize + 14.0);
        for (int i = 0; i < count; i++) {
            EmoteEntry entry = pageItems.get(i);
            double[] pos = WheelGeometry.sectorCenter(centerX, centerY, scaledRIcon, i, count);
            boolean isHov = (i == hoveredSector);

            double textBudget = Math.max(18.0, maxPillW - 6.0);
            int rawW = Math.max(1, font.width(entry.label));
            float lblScale = Math.clamp((float) (textBudget / rawW), 0.70f, 0.86f);
            String shortLabel = ellipsize(entry.label, (int) Math.floor(textBudget / lblScale));
            int tw = font.width(shortLabel);
            int pillW = (int) Math.ceil(tw * lblScale) + 6;
            int pillH = Math.max(9, Math.round(8 * lblScale) + 3);
            int lx = (int) Math.round(pos[0] - pillW * 0.5);
            int ly = (int) Math.round(pos[1] + cellSize * 0.37);
            g.fill(lx, ly, lx + pillW, ly + pillH, isHov ? 0xE62E2412 : 0xCC0D1610);
            g.outline(lx, ly, pillW, pillH, isHov ? WheelAtlasRenderer.AMBER : WheelAtlasRenderer.LINE);
            drawScaledCenteredText(g, shortLabel, lx + pillW * 0.5, ly + pillH * 0.5, lblScale,
                    isHov ? WheelAtlasRenderer.AMBER : WheelAtlasRenderer.PAPER);

            if (entry.isGroup()) {
                String badge = "▸" + entry.children.size();
                float bScale = 0.80f;
                int bw = (int) Math.ceil(font.width(badge) * bScale) + 5;
                int bh = 9;
                int bx = (int) Math.round(pos[0] + cellSize * 0.22);
                int by = (int) Math.round(pos[1] - cellSize * 0.54);
                g.fill(bx, by, bx + bw, by + bh, isHov ? WheelAtlasRenderer.AMBER : WheelAtlasRenderer.RED_BADGE);
                drawScaledCenteredText(g, badge, bx + bw * 0.5, by + bh * 0.5, bScale,
                        isHov ? WheelAtlasRenderer.INK : WheelAtlasRenderer.PAPER);
            } else if (entry.duo) {
                String badge = "×2";
                float bScale = 0.80f;
                int bw = (int) Math.ceil(font.width(badge) * bScale) + 5;
                int bh = 9;
                int bx = (int) Math.round(pos[0] + cellSize * 0.22);
                int by = (int) Math.round(pos[1] - cellSize * 0.54);
                g.fill(bx, by, bx + bw, by + bh, isHov ? WheelAtlasRenderer.AMBER : 0xFF284733);
                drawScaledCenteredText(g, badge, bx + bw * 0.5, by + bh * 0.5, bScale,
                        isHov ? WheelAtlasRenderer.INK : WheelAtlasRenderer.GREEN);
            }
        }

        // 4. Center hub typography (strictly fitted to inner CRT circle chords).
        double cx = centerX;
        double cy = centerY;
        double rHubCrt = halfDraw * (WheelAtlasRenderer.R_HUB_OUTER - 0.044);

        double tagDy = -rHubCrt * 0.42;
        double titleDy = -rHubCrt * 0.06;
        double subDy = rHubCrt * 0.24;
        double hintDy = rHubCrt * 0.52;

        String tag = isSub ? state.currentParent().label.toUpperCase() : "КПГХ · ЖЕСТЫ";
        drawFittedCenteredText(g, tag, cx, cy + tagDy, hubLineWidth(rHubCrt, tagDy, 3.2f), 0.72f, 0.56f, WheelAtlasRenderer.PAPER);

        String titleText;
        int titleColor;
        String subText = "";
        if (hubHovered) {
            titleText = isSub ? "← НАЗАД" : "ЗАКРЫТЬ";
            titleColor = WheelAtlasRenderer.AMBER;
            subText = isSub ? "К основным" : "Esc / ПКМ";
        } else if (hovered != null) {
            titleText = hovered.label;
            titleColor = WheelAtlasRenderer.AMBER;
            if (hovered.isGroup()) {
                subText = "Вариантов: " + hovered.children.size();
            } else if (hovered.duo) {
                subText = mod.config().showCommandInHub && hovered.hasCommand()
                        ? "Совместная · " + hovered.slashCommand()
                        : "Совместная";
            } else if (mod.config().showCommandInHub && hovered.hasCommand()) {
                subText = hovered.slashCommand();
            }
        } else {
            titleText = isSub ? "Выберите вариант" : "Выберите жест";
            titleColor = WheelAtlasRenderer.MUTED;
            subText = isSub ? "ЛКМ — запуск" : "ЛКМ — выбор";
        }

        drawFittedCenteredText(g, titleText, cx, cy + titleDy, hubLineWidth(rHubCrt, titleDy, 4.0f), 0.90f, 0.64f, titleColor);
        if (!subText.isEmpty()) {
            drawFittedCenteredText(g, subText, cx, cy + subDy, hubLineWidth(rHubCrt, subDy, 3.4f), 0.76f, 0.56f, WheelAtlasRenderer.GREEN);
        }

        int pages = WheelGeometry.pageCount(allItems.size());
        String hintText = pages > 1
                ? "Стр. " + (state.page() + 1) + "/" + pages
                : (isSub ? "ПКМ — назад" : "G / Esc");
        int hintColor = pages > 1 ? WheelAtlasRenderer.MUTED : 0xFF7B9374;
        drawFittedCenteredText(g, hintText, cx, cy + hintDy, hubLineWidth(rHubCrt, hintDy, 3.0f), 0.66f, 0.52f, hintColor);

        // 5. Soviet footer buttons.
        if (baseBtnVisible) {
            boolean hot = inside(mouseX, mouseY, baseBtnX, baseBtnY, baseBtnW, baseBtnH);
            String label = ellipsize("Случайная (" + state.currentParent().slashCommand() + ")", baseBtnW - 8);
            drawSovietButton(g, baseBtnX, baseBtnY, baseBtnW, baseBtnH, label, hot, true);
        }
        boolean scanHot = inside(mouseX, mouseY, scanBtnX, scanBtnY, scanBtnW, scanBtnH);
        String scanLabel = ellipsize(mod.scanner().isRunning() ? "Сканирование..." : "Скан сервера", scanBtnW - 8);
        drawSovietButton(g, scanBtnX, scanBtnY, scanBtnW, scanBtnH, scanLabel, scanHot, false);
    }

    private static double hubLineWidth(double rHubCrt, double dy, float lineHalfH) {
        return Math.max(24.0, WheelGeometry.circleChordWidth(rHubCrt, dy - lineHalfH, dy + lineHalfH) - 8.0);
    }

    private String ellipsize(String text, int maxPixelWidth) {
        if (text == null || text.isEmpty()) return "";
        if (maxPixelWidth <= 0) return "";
        if (font.width(text) <= maxPixelWidth) return text;
        String dots = "…";
        int dotsW = font.width(dots);
        if (maxPixelWidth <= dotsW) return dots;
        return font.plainSubstrByWidth(text, maxPixelWidth - dotsW) + dots;
    }

    private void drawFittedCenteredText(
            GuiGraphicsExtractor g, String text, double cx, double yCenter,
            double maxWidth, float maxScale, float minScale, int color
    ) {
        if (text == null || text.isEmpty()) return;
        int rawW = Math.max(1, font.width(text));
        float scale = Math.clamp((float) (maxWidth / rawW), minScale, maxScale);
        String fitted = ellipsize(text, Math.max(4, (int) Math.floor(maxWidth / scale)));
        drawScaledCenteredText(g, fitted, cx, yCenter, scale, color);
    }

    private void drawScaledCenteredText(GuiGraphicsExtractor g, String text, double cx, double yCenter, float scale, int color) {
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate((float) cx, (float) yCenter);
        pose.scale(scale);
        g.text(font, text, -font.width(text) / 2, -4, color, false);
        pose.popMatrix();
    }

    private void drawSovietButton(GuiGraphicsExtractor g, int x, int y, int w, int h, String text, boolean hot, boolean amber) {
        int face = amber
                ? (hot ? 0xFFFFCC70 : 0xFFE6A548)
                : (hot ? 0xFF79815F : 0xFF515941);
        int fg = amber ? WheelAtlasRenderer.INK : WheelAtlasRenderer.PAPER;
        g.fill(x, y, x + w, y + h, WheelAtlasRenderer.INK);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 2, face);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, 0x55FFFFFF);
        if (hot) g.outline(x, y, w, h, WheelAtlasRenderer.PAPER);
        g.text(font, text, x + (w - font.width(text)) / 2, y + (h - 8) / 2, fg, false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean isDoubleClick) {
        double mx = event.x();
        double my = event.y();
        int button = event.button();

        if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
            applyAction(state.onSecondaryClick(), null);
            return true;
        }
        if (button == InputConstants.MOUSE_BUTTON_LEFT) {
            if (baseBtnVisible && inside(mx, my, baseBtnX, baseBtnY, baseBtnW, baseBtnH)) {
                EmoteEntry parent = state.currentParent();
                if (parent != null && parent.hasCommand()) {
                    executeAndClose(parent.command);
                }
                return true;
            }
            if (inside(mx, my, scanBtnX, scanBtnY, scanBtnW, scanBtnH)) {
                playClick();
                mod.startFullScan(true);
                return true;
            }
            List<EmoteEntry> pageItems = currentPageItems();
            int hit = WheelGeometry.hitTest(mx, my, centerX, centerY, rInner, rOuter, pageItems.size());
            EmoteEntry target = (hit >= 0 && hit < pageItems.size()) ? pageItems.get(hit) : null;
            applyAction(state.onPrimaryClick(target, hit == WheelGeometry.HIT_HUB), target);
            return true;
        }
        return super.mouseClicked(event, isDoubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        List<EmoteEntry> all = currentList();
        if (WheelGeometry.pageCount(all.size()) > 1) {
            state.shiftPage(scrollY < 0 ? 1 : -1, all.size());
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (key == InputConstants.KEY_ESCAPE) {
            onClose();
            return true;
        }
        if (key == InputConstants.KEY_BACKSPACE) {
            applyAction(state.onSecondaryClick(), null);
            return true;
        }
        if (key == InputConstants.KEY_LEFT || key == InputConstants.KEY_Q) {
            state.shiftPage(-1, currentList().size());
            return true;
        }
        if (key == InputConstants.KEY_RIGHT || key == InputConstants.KEY_E) {
            state.shiftPage(1, currentList().size());
            return true;
        }
        if (key >= InputConstants.KEY_1 && key <= InputConstants.KEY_8) {
            int idx = key - InputConstants.KEY_1;
            List<EmoteEntry> pageItems = currentPageItems();
            if (idx < pageItems.size()) {
                EmoteEntry entry = pageItems.get(idx);
                applyAction(state.onPrimaryClick(entry, false), entry);
                return true;
            }
        }
        if (mod.wheelKey() != null && mod.wheelKey().matches(event)) {
            if (System.currentTimeMillis() - openTimeMs < OPEN_KEY_GUARD_MS) {
                return true;
            }
            if (state.onTriggerPressWhileOpen() == WheelGeometry.WheelState.Action.CLOSE) {
                onClose();
            }
            return true;
        }
        return super.keyPressed(event);
    }

    private void applyAction(WheelGeometry.WheelState.Action action, EmoteEntry target) {
        switch (action) {
            case EXECUTE_AND_CLOSE -> {
                if (target != null && target.hasCommand()) {
                    executeAndClose(target.command);
                } else {
                    onClose();
                }
            }
            case ENTER_SUBWHEEL, POP_SUBWHEEL -> playClick();
            case CLOSE -> onClose();
            default -> {
            }
        }
    }

    private void executeAndClose(String rawCommand) {
        String cmd = EmoteEntry.normalizeCommand(rawCommand);
        playClick();
        onClose();
        Minecraft mc = this.minecraft;
        if (mc != null && mc.getConnection() != null && !cmd.isEmpty()) {
            mc.getConnection().sendCommand(cmd);
        }
    }

    private void playClick() {
        if (minecraft != null && minecraft.getSoundManager() != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
        }
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}
