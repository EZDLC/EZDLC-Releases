package ezdlc.screens.hud;

import ezdlc.client.draggables.AbstractHudElement;
import ezdlc.screens.clickgui.ColorMath;
import ezdlc.screens.clickgui.UiColorUtils;
import ezdlc.screens.clickgui.newgui.Theme;
import ezdlc.util.animations.Animation;
import ezdlc.util.animations.Direction;
import ezdlc.util.animations.OutBack;
import ezdlc.util.render.font.Fonts;
import lombok.Getter;
import net.minecraft.client.gui.DrawContext;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public class DebugInfo extends AbstractHudElement {

    @Getter
    private static DebugInfo instance;

    private static final float TOAST_H = 13.0f;
    private static final float TOAST_GAP = 3.0f;
    private static final float PAD_X = 6.0f;

    private final List<Toast> list = new CopyOnWriteArrayList<>();

    public DebugInfo() {
        super("DebugInfo", 60, 60, 160, (int) TOAST_H, true);
        instance = this;
    }

    @Override
    public boolean visible() {
        return !list.isEmpty();
    }

    @Override
    public void tick() {
        long now = System.currentTimeMillis();

        List<Toast> copy = new ArrayList<>(list);
        for (Toast t : copy) {
            if (now > t.removeTime ||
                    (t.text.contains("Example debug message") && !isChat(mc.currentScreen))) {
                t.anim.setDirection(Direction.BACKWARDS);
            }
        }
        list.removeIf(t -> t.anim.isFinished(Direction.BACKWARDS));

        if (isChat(mc.currentScreen)) {
            boolean has = list.stream().anyMatch(n -> n.text.contains("Example debug message"));
            if (!has) addNotification("[I] Example debug message", 99_999_999L);
        }

        updateTargetPositions();
    }

    public void addNotification(String text, long duration) {
        Animation anim = new OutBack().setMs(500).setValue(1);
        anim.setDirection(Direction.FORWARDS);

        Toast t = new Toast(text, anim, System.currentTimeMillis() + duration);
        list.add(t);
        if (list.size() > 10) list.remove(0);
        list.sort(Comparator.comparingDouble(n -> -n.removeTime));
        updateTargetPositions();
    }

    private void updateTargetPositions() {
        float offsetY = 0.0f;
        for (Toast t : list) {
            float a = t.anim.getOutput().floatValue();
            t.targetY = offsetY;
            offsetY += (TOAST_H + TOAST_GAP) * a;
        }
    }

    @Override
    public void drawDraggable(DrawContext context, int alphaInt) {
        synchronized (list) {
            if (alphaInt <= 0) return;
            float alpha = alphaInt / 255.0f;

            updateTargetPositions();

            float k = 180.0f, c = 12.0f, dt = 0.016f;
            for (Toast t : list) {
                float diff = t.targetY - t.currentY;
                float spring = diff * k;
                float damp = t.velocityY * c;
                t.velocityY += (spring - damp) * dt;
                t.currentY += t.velocityY * dt;
                if (Math.abs(diff) < 0.01f && Math.abs(t.velocityY) < 0.01f) {
                    t.currentY = t.targetY;
                    t.velocityY = 0.0f;
                }
            }

            float maxToastW = 60.0f;
            float totalH = 0.0f;
            for (Toast t : list) {
                float a = t.anim.getOutput().floatValue();
                if (a < 0.01f) continue;
                String label;
                if (t.text.startsWith("[E]")) {
                    label = "ERROR";
                } else if (t.text.startsWith("[W]")) {
                    label = "WARN";
                } else if (t.text.startsWith("[S]")) {
                    label = "OK";
                } else {
                    label = "INFO";
                }
                String body = stripTag(t.text);
                float thisLabelW = Fonts.INTER_SEMIBOLD.getWidth(label, 6.0f);
                float thisBodyW = Fonts.INTER_MEDIUM.getWidth(body, 6.0f);
                float toastW = PAD_X + thisLabelW + 3.5f + HudStyle.DIVIDER_WIDTH + 3.5f + thisBodyW + PAD_X;
                if (toastW > maxToastW) maxToastW = toastW;
                totalH = Math.max(totalH, t.currentY + TOAST_H);
            }
            if (totalH < TOAST_H) totalH = TOAST_H;
            setWidth((int) Math.ceil(maxToastW));
            setHeight((int) Math.ceil(totalH));

            float baseX = getX();
            float baseY = getY();

            for (Toast t : list) {
                float a = t.anim.getOutput().floatValue();
                if (a < 0.01f) continue;

                float ty = baseY + t.currentY;

                int accent;
                String label;
                if (t.text.startsWith("[E]")) {
                    accent = ColorMath.rgba(255, 69, 58, 255);
                    label = "ERROR";
                } else if (t.text.startsWith("[W]")) {
                    accent = ColorMath.rgba(255, 204, 0, 255);
                    label = "WARN";
                } else if (t.text.startsWith("[S]")) {
                    accent = ColorMath.rgba(52, 199, 89, 255);
                    label = "OK";
                } else {
                    accent = Theme.HUD_INFO;
                    label = "INFO";
                }

                String body = stripTag(t.text);
                float thisLabelW = Fonts.INTER_SEMIBOLD.getWidth(label, 6.0f);
                float thisBodyW = Fonts.INTER_MEDIUM.getWidth(body, 6.0f);
                float toastW = PAD_X + thisLabelW + 3.5f + HudStyle.DIVIDER_WIDTH + 3.5f + thisBodyW + PAD_X;

                float toastAlpha = alpha * Math.max(0.0f, Math.min(1.0f, a));

                HudStyle.drawPill(context, baseX, ty, toastW, TOAST_H, toastAlpha, HudStyle.PILL_RADIUS);

                float cx = baseX + PAD_X;
                Fonts.INTER_SEMIBOLD.draw(label, cx, ty + 3.5f, 6.0f,
                        ColorMath.withAlpha(accent, (int) (255 * toastAlpha)));
                cx += thisLabelW + 3.5f;

                HudStyle.drawDivider(cx, ty + TOAST_H / 2.0f, toastAlpha);
                cx += HudStyle.DIVIDER_WIDTH + 3.5f;

                Fonts.INTER_MEDIUM.draw(body, cx, ty + 3.5f, 6.0f,
                        UiColorUtils.withAlpha(UiColorUtils.getText(), toastAlpha));
            }
        }
    }

    private static String stripTag(String s) {
        if (s.length() >= 4 && s.charAt(0) == '[' && s.charAt(2) == ']' && s.charAt(3) == ' ') {
            return s.substring(4);
        }
        return s;
    }

    public void info(String message, long duration) {
        addNotification("[I] " + message, duration);
    }

    public void success(String message, long duration) {
        addNotification("[S] " + message, duration);
    }

    public void warning(String message, long duration) {
        addNotification("[W] " + message, duration);
    }

    public void error(String message, long duration) {
        addNotification("[E] " + message, duration);
    }

    private static class Toast {
        final String text;
        final Animation anim;
        final long removeTime;
        float currentY = 0.0f, targetY = 0.0f, velocityY = 0.0f;

        Toast(String text, Animation anim, long removeTime) {
            this.text = text;
            this.anim = anim;
            this.removeTime = removeTime;
        }
    }
}
