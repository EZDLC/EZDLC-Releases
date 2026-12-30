package ezdlc.screens.hud;

import ezdlc.client.draggables.AbstractHudElement;
import ezdlc.screens.clickgui.ColorMath;
import ezdlc.screens.clickgui.EasingFunctions;
import ezdlc.screens.clickgui.GuiTextures;
import ezdlc.screens.clickgui.UiColorUtils;
import ezdlc.screens.clickgui.newgui.ThemeManager;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;
import lombok.Getter;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;

public class Notifications extends AbstractHudElement {
    private static final float TOAST_H = 14.0f;
    private static final float TOAST_GAP = 3.0f;

    private static final Identifier IC_NOTIFY_SUCCESS = Identifier.of("ezdlc", "icons/notify/success.png");
    private static final Identifier IC_NOTIFY_ERROR = Identifier.of("ezdlc", "icons/notify/error.png");
    private static final Identifier IC_NOTIFY_WARNING = GuiTextures.IC_WARNING;
    private static final Identifier IC_NOTIFY_INFO = Identifier.of("ezdlc", "icons/notify/info.png");

    @Getter
    private static Notifications instance;

    private final List<Toast> list = new CopyOnWriteArrayList<>();
    private long lastFrameTime = 0L;

    public enum ToastType {
        TOGGLE_ON,
        TOGGLE_OFF,
        SUCCESS,
        ERROR,
        WARNING,
        INFO
    }

    public Notifications() {
        super("Notifications", 0, 100, 140, (int) TOAST_H, true);
        instance = this;
    }

    @Override
    public boolean visible() {
        return !list.isEmpty();
    }

    @Override
    public void tick() {
        long now = System.currentTimeMillis();
        for (Toast t : list) {
            if (now > t.removeTime || (t.text.contains("Example notification") && !isChat(mc.currentScreen))) {
                t.exiting = true;
            }
        }

        if (isChat(mc.currentScreen)) {
            boolean has = list.stream().anyMatch(n -> n.text.contains("Example notification"));
            if (!has) addNotification("Example notification", 99_999_999L);
        }

        updatePosition();
    }

    public void addNotification(String text, long duration) {
        addNotification(text, duration, -1);
    }

    public void addNotification(String text, long duration, int color) {
        ToastType type = detectType(text, color);
        Toast t = new Toast(text, System.currentTimeMillis() + duration, color, type);
        list.addFirst(t);
        if (list.size() > 8) {
            list.removeLast();
        }
    }

    public void addNotification(String text, long duration, int color, ToastType type) {
        Toast t = new Toast(text, System.currentTimeMillis() + duration, color, type);
        list.addFirst(t);
        if (list.size() > 8) {
            list.removeLast();
        }
    }
    private float getScaledWidth() {
        return Render2D.getFixedScaledWidth();
    }

    private float getScaledHeight() {
        return Render2D.getFixedScaledHeight();
    }

    private void updatePosition() {
        if (mc.getWindow() == null) return;
        float sw = getScaledWidth();
        setX((int) (sw / 2.0f - getWidth() / 2.0f));
    }

    private static ToastType detectType(String text, int color) {
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.contains(" enabled") || lower.contains(" enabled!") || lower.contains(" turned on")) {
            return ToastType.TOGGLE_ON;
        }
        if (lower.contains(" disabled") || lower.contains(" disabled!") || lower.contains(" turned off")) {
            return ToastType.TOGGLE_OFF;
        }
        if (lower.contains("error") || lower.contains("failed") || lower.contains("crash")) {
            return ToastType.ERROR;
        }
        if (lower.contains("warning") || lower.contains("safe mode") || lower.contains("impossible") || lower.contains("cancelled") || lower.contains("stopped") || lower.contains("f5 to work")) {
            return ToastType.WARNING;
        }
        if (lower.contains("success") || lower.contains("saved") || lower.contains("completed")) {
            return ToastType.SUCCESS;
        }
        return ToastType.INFO;
    }

    private void renderMiniSwitch(DrawContext context, float x, float y, float w, float h, float anim, float alpha) {
        float r = h / 2.0F;
        int trackInactive = ColorMath.withAlpha(ColorMath.rgba(30, 36, 50, 255), alpha);
        int trackActive = ColorMath.withAlpha(UiColorUtils.getAccent(), alpha);
        int trackColor = ColorMath.interpolate(trackInactive, trackActive, anim);
        Render2D.rect(x, y, w, h, trackColor, r);

        float knobH = h - 2.0F;
        float knobW = knobH;
        float knobX = x + 1.0F + anim * (w - 2.0F - knobW);
        float knobY = y + 1.0F;
        int knobInactive = ColorMath.withAlpha(ColorMath.rgba(140, 148, 168, 255), alpha);
        int knobActive = ColorMath.withAlpha(ColorMath.WHITE, alpha);
        int knobColor = ColorMath.interpolate(knobInactive, knobActive, anim);
        Render2D.rect(knobX, knobY, knobW, knobH, knobColor, knobH / 2.0F);
    }

    @Override
    public void drawDraggable(DrawContext context, int alphaInt) {
        if (alphaInt <= 0) return;
        float alpha = alphaInt / 255.0f;
        long now = System.currentTimeMillis();

        float dt = lastFrameTime <= 0L ? 0.016f : Math.min(0.1f, (now - lastFrameTime) / 1000.0f);
        lastFrameTime = now;

        float baseX = getScaledWidth() / 2.0f;
        float baseY = getY();

        float rate = dt / 0.22f;
        List<Toast> toRemove = new ArrayList<>();

        for (Toast t : list) {
            if (t.exiting) {
                t.fade = Math.max(0.0f, t.fade - rate);
                if (t.fade <= 0.005f) {
                    toRemove.add(t);
                }
            } else {
                t.fade = Math.min(1.0f, t.fade + rate);
            }
        }
        list.removeAll(toRemove);

        float curY = baseY;
        Matrix3x2fStack matrices = context.getMatrices();
        float maxTw = 100.0f;

        for (Toast t : list) {
            if (t.fade <= 0.005f) continue;
            float eased = (float) EasingFunctions.expoOut.ease(t.fade);
            if (eased <= 0.001f) continue;

            float textW = Fonts.INTER_MEDIUM.getWidth(t.text, 6.0f);
            float iconW = (t.type == ToastType.TOGGLE_ON || t.type == ToastType.TOGGLE_OFF) ? 13.0f : 8.0f;
            float tw = iconW + textW + 16.0f;
            if (tw > maxTw) {
                maxTw = tw;
            }
            float tx = baseX - tw / 2.0f;
            float ty = curY;
            float toastAlpha = alpha * t.fade;

            matrices.pushMatrix();
            matrices.translate(tx, ty + TOAST_H / 2.0f);
            matrices.scale(1.0f, eased);
            matrices.translate(-tx, -(ty + TOAST_H / 2.0f));

            HudStyle.drawPill(context, tx, ty, tw, TOAST_H, toastAlpha, HudStyle.PILL_RADIUS);

            float iconX = tx + 4.0f;
            if (t.type == ToastType.TOGGLE_ON) {
                float sw = 13.0f;
                float sh = 7.5f;
                renderMiniSwitch(context, iconX, ty + (TOAST_H - sh) / 2.0f, sw, sh, 1.0f, toastAlpha);
            } else if (t.type == ToastType.TOGGLE_OFF) {
                float sw = 13.0f;
                float sh = 7.5f;
                renderMiniSwitch(context, iconX, ty + (TOAST_H - sh) / 2.0f, sw, sh, 0.0f, toastAlpha);
            } else if (t.type == ToastType.WARNING) {
                float is = 8.0f;
                int col = ColorMath.withAlpha(ColorMath.rgba(255, 175, 45, 255), toastAlpha);
                Render2D.textureLinear(IC_NOTIFY_WARNING, iconX, ty + (TOAST_H - is) / 2.0f, is, is, col);
            } else if (t.type == ToastType.SUCCESS) {
                float is = 8.0f;
                int col = ColorMath.withAlpha(ColorMath.rgba(80, 225, 120, 255), toastAlpha);
                Render2D.textureLinear(IC_NOTIFY_SUCCESS, iconX, ty + (TOAST_H - is) / 2.0f, is, is, col);
            } else if (t.type == ToastType.ERROR) {
                float is = 8.0f;
                int col = ColorMath.withAlpha(ColorMath.rgba(255, 75, 75, 255), toastAlpha);
                Render2D.textureLinear(IC_NOTIFY_ERROR, iconX, ty + (TOAST_H - is) / 2.0f, is, is, col);
            } else {
                float is = 8.0f;
                int accent = (t.color != -1) ? t.color : ThemeManager.get().currentAccent();
                Render2D.textureLinear(IC_NOTIFY_INFO, iconX, ty + (TOAST_H - is) / 2.0f, is, is,
                        ColorMath.withAlpha(accent, (int) (255 * toastAlpha)));
            }

            HudStyle.drawDivider(tx + 4.0f + iconW + 3.0f, ty + TOAST_H / 2.0f, toastAlpha);

            Fonts.INTER_MEDIUM.draw(t.text, tx + 4.0f + iconW + 6.0f, ty + 4.0f, 6.0f,
                    UiColorUtils.withAlpha(UiColorUtils.getText(), toastAlpha));

            matrices.popMatrix();

            curY += (TOAST_H + TOAST_GAP) * eased;
        }

        setWidth((int) Math.ceil(maxTw));
        setHeight((int) Math.ceil(Math.max(TOAST_H, curY - baseY)));
    }

    public static class Toast {
        final String text;
        final long removeTime;
        final int color;
        final ToastType type;
        float fade = 0.0f;
        boolean exiting = false;

        Toast(String text, long removeTime, int color, ToastType type) {
            this.text = text;
            this.removeTime = removeTime;
            this.color = color;
            this.type = type;
        }
    }
}