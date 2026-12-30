package ezdlc.util.render;

import ezdlc.Initialization;
import ezdlc.client.draggables.HudElement;
import ezdlc.client.draggables.HudManager;
import ezdlc.modules.impl.misc.Settings;
import ezdlc.screens.clickgui.ClickGui;
import ezdlc.screens.clickgui.ColorMath;
import ezdlc.screens.clickgui.UiColorUtils;
import ezdlc.screens.hud.Notifications;
import ezdlc.util.config.impl.drag.DragConfig;
import ezdlc.util.render.font.Fonts;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.Map;

public final class UiScaleManager {

    private static final long PREVIEW_DURATION_MS = 15_000L;

    private static String committedPreset = "100%";
    private static String previewPreset = null;
    private static long previewStartTimeMs = 0L;

    private static final Map<HudElement, int[]> hudSnapshot = new HashMap<>();
    private static int snapshotFixedW = 0;
    private static int snapshotFixedH = 0;

    private static boolean hasWindowSnapshot = false;
    private static float savedWinX;
    private static float savedWinY;
    private static float savedWinW;
    private static float savedWinH;

    private UiScaleManager() {}

    public static String getActivePreset() {
        return previewPreset != null ? previewPreset : committedPreset;
    }

    public static String getCommittedPreset() {
        return committedPreset;
    }

    public static boolean isPreviewActive() {
        return previewPreset != null;
    }

    public static float getScaleMultiplier() {
        return parseMultiplier(getActivePreset());
    }

    public static float parseMultiplier(String preset) {
        if ("75%".equals(preset)) return 0.75F;
        if ("125%".equals(preset)) return 1.25F;
        if ("150%".equals(preset)) return 1.50F;
        return 1.00F;
    }

    public static String normalizePreset(String preset) {
        if ("75%".equals(preset) || "100%".equals(preset) || "125%".equals(preset) || "150%".equals(preset)) {
            return preset;
        }
        return "100%";
    }

    public static int getRemainingSeconds() {
        if (previewPreset == null) return 0;
        long elapsed = System.currentTimeMillis() - previewStartTimeMs;
        long remaining = Math.max(0L, PREVIEW_DURATION_MS - elapsed);
        return (int) Math.ceil(remaining / 1000.0);
    }

    public static float getRemainingProgress() {
        if (previewPreset == null) return 0.0F;
        long elapsed = System.currentTimeMillis() - previewStartTimeMs;
        return Math.max(0.0F, Math.min(1.0F, 1.0F - (float) elapsed / (float) PREVIEW_DURATION_MS));
    }

    public static void startPreview(String newPreset) {
        String normalized = normalizePreset(newPreset);
        if (previewPreset == null) {
            if (normalized.equals(committedPreset)) {
                return;
            }
            captureSnapshot();
        } else if (normalized.equals(committedPreset)) {
            cancelPreview(false);
            return;
        }

        int prevW = Math.max(1, Render2D.getFixedScaledWidth());
        int prevH = Math.max(1, Render2D.getFixedScaledHeight());

        previewPreset = normalized;
        previewStartTimeMs = System.currentTimeMillis();

        int newW = Math.max(1, Render2D.getFixedScaledWidth());
        int newH = Math.max(1, Render2D.getFixedScaledHeight());

        HudManager hudManager = getHudManager();
        if (hudManager != null) {
            hudManager.rescaleElements(prevW, prevH, newW, newH);
        }

        ClickGui.INSTANCE.onUiScaleChanged(true);
    }

    public static void confirmPreview() {
        if (previewPreset == null) {
            return;
        }
        committedPreset = previewPreset;
        previewPreset = null;
        previewStartTimeMs = 0L;
        clearSnapshots();

        Settings settings = Settings.getInstance();
        if (settings != null && settings.getGuiScale() != null) {
            settings.getGuiScale().setSelected(committedPreset);
        }

        HudManager hudManager = getHudManager();
        if (hudManager != null && hudManager.isInitialized()) {
            DragConfig.getInstance().save();
        }

        Notifications notifications = Notifications.getInstance();
        if (notifications != null) {
            notifications.addNotification("UI Size applied: " + committedPreset, 2000L, 0xFF50DC78);
        }
    }

    public static void cancelPreview() {
        cancelPreview(false);
    }

    private static void cancelPreview(boolean timedOut) {
        if (previewPreset == null) {
            return;
        }
        previewPreset = null;
        previewStartTimeMs = 0L;

        restoreSnapshot();
        clearSnapshots();

        ClickGui.INSTANCE.onUiScaleChanged(true);

        if (timedOut) {
            Notifications notifications = Notifications.getInstance();
            if (notifications != null) {
                notifications.addNotification("UI Size reverted to " + committedPreset, 2000L);
            }
        }
    }

    public static void syncFromSettings() {
        previewPreset = null;
        previewStartTimeMs = 0L;
        clearSnapshots();

        int prevW = Math.max(1, Render2D.getFixedScaledWidth());
        int prevH = Math.max(1, Render2D.getFixedScaledHeight());

        Settings settings = Settings.getInstance();
        String selected = (settings != null && settings.getGuiScale() != null)
                ? settings.getGuiScale().getSelected()
                : "100%";
        committedPreset = normalizePreset(selected);

        int newW = Math.max(1, Render2D.getFixedScaledWidth());
        int newH = Math.max(1, Render2D.getFixedScaledHeight());

        HudManager hudManager = getHudManager();
        if (hudManager != null && hudManager.isInitialized()) {
            if (hudManager.getLastScaledWidth() > 0 && hudManager.getLastScaledHeight() > 0) {
                if (prevW != newW || prevH != newH) {
                    hudManager.rescaleElements(prevW, prevH, newW, newH);
                }
            } else {
                hudManager.setLastFixedSize(newW, newH);
            }
        }

        ClickGui.INSTANCE.onUiScaleChanged(false);
    }

    public static void tick() {
        if (previewPreset != null && System.currentTimeMillis() - previewStartTimeMs >= PREVIEW_DURATION_MS) {
            cancelPreview(true);
        }
    }

    public static boolean handleKey(int key, int action) {
        if (previewPreset == null || action != GLFW.GLFW_PRESS) {
            return false;
        }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            confirmPreview();
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            cancelPreview(false);
            return true;
        }
        return false;
    }

    public static void renderPreviewBanner() {
        if (previewPreset == null) {
            return;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.getWindow() == null) {
            return;
        }

        float screenW = Render2D.getFixedScaledWidth();
        int remaining = getRemainingSeconds();
        float progress = getRemainingProgress();

        String text = "UI Size: " + previewPreset + "   ·   Enter to keep (" + remaining + "s)   ·   Esc to cancel";
        float fontSize = 6.0F;
        float textW = Fonts.INTER_MEDIUM.getWidth(text, fontSize);
        float textH = Fonts.INTER_MEDIUM.getHeight(fontSize);

        float padX = 10.0F;
        float padY = 5.0F;
        float boxW = textW + padX * 2.0F;
        float boxH = textH + padY * 2.0F + 2.0F;
        float boxX = (screenW - boxW) / 2.0F;
        float boxY = 8.0F;
        float radius = 5.0F;

        int accent = UiColorUtils.getAccent();
        Render2D.shadow(boxX, boxY, boxW, boxH, radius, 8.0F, ColorMath.rgba(0, 0, 0, 120));
        Render2D.blur(boxX, boxY, boxW, boxH, 24.0F, radius, ColorMath.rgba(0, 0, 0, 0));
        Render2D.rect(boxX, boxY, boxW, boxH, ColorMath.rgba(10, 13, 20, 220), radius);
        Render2D.outline(boxX, boxY, boxW, boxH, 0.75F, ColorMath.withAlpha(accent, 0.55F), radius);

        Fonts.INTER_MEDIUM.draw(text, boxX + padX, boxY + padY, fontSize, 0xFFF4F7FC);

        float barMargin = 4.0F;
        float barW = Math.max(0.0F, (boxW - barMargin * 2.0F) * progress);
        float barX = boxX + barMargin;
        float barY = boxY + boxH - 2.5F;
        Render2D.rect(barX, barY, boxW - barMargin * 2.0F, 1.3F, ColorMath.rgba(255, 255, 255, 28), 0.65F);
        if (barW > 0.2F) {
            Render2D.rect(barX, barY, barW, 1.3F, accent, 0.65F);
        }
    }

    private static void captureSnapshot() {
        hudSnapshot.clear();
        snapshotFixedW = Render2D.getFixedScaledWidth();
        snapshotFixedH = Render2D.getFixedScaledHeight();

        HudManager hudManager = getHudManager();
        if (hudManager != null) {
            for (HudElement element : hudManager.getElements()) {
                hudSnapshot.put(element, new int[]{element.getX(), element.getY()});
            }
        }

        ClickGui gui = ClickGui.INSTANCE;
        savedWinX = gui.getWindowX();
        savedWinY = gui.getWindowY();
        savedWinW = gui.getWindowWidth();
        savedWinH = gui.getWindowHeight();
        hasWindowSnapshot = true;
    }

    private static void restoreSnapshot() {
        HudManager hudManager = getHudManager();
        if (hudManager != null) {
            for (Map.Entry<HudElement, int[]> entry : hudSnapshot.entrySet()) {
                HudElement el = entry.getKey();
                int[] pos = entry.getValue();
                el.setX(pos[0]);
                el.setY(pos[1]);
            }
            if (snapshotFixedW > 0 && snapshotFixedH > 0) {
                hudManager.setLastFixedSize(snapshotFixedW, snapshotFixedH);
            }
        }

        if (hasWindowSnapshot) {
            ClickGui.INSTANCE.restoreWindowGeometry(savedWinX, savedWinY, savedWinW, savedWinH);
        }
    }

    private static void clearSnapshots() {
        hudSnapshot.clear();
        snapshotFixedW = 0;
        snapshotFixedH = 0;
        hasWindowSnapshot = false;
    }

    private static HudManager getHudManager() {
        Initialization init = Initialization.getInstance();
        if (init == null || init.getManager() == null) {
            return null;
        }
        return init.getManager().getHudManager();
    }
}
