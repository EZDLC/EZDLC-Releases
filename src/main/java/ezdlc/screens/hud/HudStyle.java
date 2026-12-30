package ezdlc.screens.hud;

import ezdlc.screens.clickgui.ColorMath;
import ezdlc.screens.clickgui.UiColorUtils;
import ezdlc.screens.clickgui.newgui.ThemeManager;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Font;
import ezdlc.util.render.font.Fonts;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

public final class HudStyle {

    public static final float HEADER_HEIGHT = 13.0f;
    public static final float ROW_HEIGHT = 11.0f;
    public static final float CAPSULE_HEIGHT = 15.0f;
    public static final float ROW_GAP = 2.0f;
    public static final float ROW_STEP = 13.0f;
    public static final float PILL_RADIUS = 4.5f;
    public static final float CAPSULE_RADIUS = 6.75f;
    public static final float DIVIDER_WIDTH = 0.5f;
    public static final float DIVIDER_HEIGHT = 3.0f;
    public static final float TEXT_SIZE = 6.0f;

    public static final float HEADER_BG_ALPHA = 0.30f;
    public static final float ROW_BG_ALPHA = 0.70f;

    private HudStyle() {}

    public static void drawPill(DrawContext context, float x, float y, float w, float h, float alpha, float radius, float bgOpacity) {
        if (alpha <= 0.001f || w <= 0.001f || h <= 0.001f) return;
        if (alpha > 0.05f) {
            Render2D.blur(x, y, w, h, 16.0f * alpha, radius, ColorMath.rgba(0, 0, 0, 0));
        }
        int shadowColor = ColorMath.rgba(0, 0, 0, (int) (110 * alpha * bgOpacity));
        Render2D.shadow(x, y, w, h, radius, 3.5f, shadowColor);
        int bg = UiColorUtils.withAlpha(UiColorUtils.getWindowBackground(), alpha * bgOpacity);
        Render2D.rect(x, y, w, h, bg, radius);
        int border = UiColorUtils.withAlpha(UiColorUtils.getCardBorder(), alpha * 0.45f);
        Render2D.outline(x, y, w, h, 0.5f, border, radius);
    }

    public static void drawPill(DrawContext context, float x, float y, float w, float h, float alpha, float radius) {
        drawPill(context, x, y, w, h, alpha, radius, ROW_BG_ALPHA);
    }

    public static void drawPill(DrawContext context, float x, float y, float w, float h, float alpha) {
        drawPill(context, x, y, w, h, alpha, PILL_RADIUS, ROW_BG_ALPHA);
    }

    public static void drawCapsule(DrawContext context, float x, float y, float w, float h, float alpha, float radius, float bgOpacity) {
        if (alpha <= 0.001f || w <= 0.001f || h <= 0.001f) return;
        if (alpha > 0.05f) {
            Render2D.blur(x, y, w, h, 16.0f * alpha, radius, ColorMath.rgba(0, 0, 0, 0));
        }
        int shadowColor = ColorMath.rgba(0, 0, 0, (int) (125 * alpha * bgOpacity));
        Render2D.shadow(x, y, w, h, radius, 4.5f, shadowColor);
        int bg = UiColorUtils.withAlpha(UiColorUtils.getWindowBackground(), alpha * bgOpacity);
        Render2D.rect(x, y, w, h, bg, radius);
        int border = UiColorUtils.withAlpha(UiColorUtils.getCardBorder(), alpha * 0.5f);
        Render2D.outline(x, y, w, h, 0.5f, border, radius);
    }

    public static void drawCapsule(DrawContext context, float x, float y, float w, float h, float alpha, float radius) {
        drawCapsule(context, x, y, w, h, alpha, radius, HEADER_BG_ALPHA);
    }

    public static void drawCapsule(DrawContext context, float x, float y, float w, float h, float alpha) {
        drawCapsule(context, x, y, w, h, alpha, CAPSULE_RADIUS, HEADER_BG_ALPHA);
    }

    public static float drawHeaderPill(DrawContext context, float x, float y, String title, Identifier icon, float alpha, float bgOpacity) {
        float titleW = Fonts.INTER_SEMIBOLD.getWidth(title, 6.0f);
        float totalW = 16.0f + titleW + 4.0f;
        drawPill(context, x, y, totalW, HEADER_HEIGHT, alpha, PILL_RADIUS, bgOpacity);

        int accent = ThemeManager.get().currentAccent();
        if (icon != null) {
            Render2D.texture(icon, x + 4.0f, y + 2.5f, 8.0f, 8.0f, ColorMath.withAlpha(accent, (int) (255 * alpha)));
        } else {
            drawListIcon(x + 4.0f, y + 2.5f, 8.0f, ColorMath.withAlpha(accent, (int) (255 * alpha)));
        }

        drawDivider(x + 13.0f, y + HEADER_HEIGHT / 2.0f, alpha);
        Fonts.INTER_SEMIBOLD.draw(title, x + 16.0f, y + 3.5f, 6.0f, UiColorUtils.withAlpha(UiColorUtils.getText(), alpha));
        return totalW;
    }

    public static float drawHeaderPill(DrawContext context, float x, float y, String title, Identifier icon, float alpha) {
        return drawHeaderPill(context, x, y, title, icon, alpha, HEADER_BG_ALPHA);
    }

    public static void drawDivider(float x, float centerY, float alpha) {
        if (alpha <= 0.001f) return;
        int divCol = UiColorUtils.withAlpha(UiColorUtils.getSeparator(), alpha * 0.35f);
        Render2D.rect(x, centerY - DIVIDER_HEIGHT / 2.0f, DIVIDER_WIDTH, DIVIDER_HEIGHT, divCol, 0.25f);
    }

    public static void drawListIcon(float x, float y, float size, int color) {
        float u = size / 8.0f;
        float lw = 4.8f * u;
        float h = 1.0f * u;
        float r = 0.4f * u;
        float dotSize = 1.2f * u;

        int c1 = color;
        int c2 = UiColorUtils.isGradient() ? ColorMath.withAlpha(UiColorUtils.getAccent2(), ColorMath.getAlpha(color)) : color;
        int cmid = UiColorUtils.isGradient() ? ColorMath.interpolate(c1, c2, 0.5f) : color;

        Render2D.rect(x, y + 0.6f * u, dotSize, dotSize, c1, dotSize * 0.4f);
        Render2D.rect(x + 2.0f * u, y + 0.7f * u, lw, h, c1, r);

        Render2D.rect(x, y + 3.4f * u, dotSize, dotSize, cmid, dotSize * 0.4f);
        Render2D.rect(x + 2.0f * u, y + 3.5f * u, lw, h, cmid, r);

        Render2D.rect(x, y + 6.2f * u, dotSize, dotSize, c2, dotSize * 0.4f);
        Render2D.rect(x + 2.0f * u, y + 6.3f * u, lw, h, c2, r);
    }

    public static void dot(float cx, float cy, float radius, int color, float alpha) {
        Render2D.rect(cx - radius - 1.0f, cy - radius - 1.0f,
                (radius + 1.0f) * 2.0f, (radius + 1.0f) * 2.0f,
                ColorMath.withAlpha(color, (int) (60 * alpha)), radius + 1.0f);
        Render2D.rect(cx - radius, cy - radius, radius * 2.0f, radius * 2.0f,
                ColorMath.withAlpha(color, (int) (255 * alpha)), radius);
    }

    public static float drawFlipText(Font font, String newText, String oldText,
                                     float x, float y, float size,
                                     int color, float alpha, float progress) {
        if (oldText == null || oldText.isEmpty() || progress >= 1.0f) {
            font.draw(newText, x, y, size, ColorMath.withAlpha(color, (int) (255 * alpha)));
            return font.getWidth(newText, size);
        }

        float eased = 1.0f - (float) Math.pow(1.0 - progress, 3);
        float offset = 5.5f;
        float startX = font.snap(x, size);
        float baseY = font.snap(y, size);

        if (newText.length() == oldText.length()) {
            float ox = startX;
            int len = newText.length();
            for (int i = 0; i < len; i++) {
                char nc = newText.charAt(i);
                char oc = oldText.charAt(i);
                float cw = font.getWidth(String.valueOf(nc), size);
                if (nc == oc) {
                    font.drawUnsnapped(String.valueOf(nc), ox, baseY, size, ColorMath.withAlpha(color, (int) (255 * alpha)));
                } else {
                    float oa = (1.0f - eased) * alpha;
                    if (oa > 0.01f) {
                        font.drawUnsnapped(String.valueOf(oc), ox, baseY - eased * offset, size,
                                ColorMath.withAlpha(color, (int) (255 * oa)));
                    }
                    float na = eased * alpha;
                    if (na > 0.01f) {
                        int highlightCol = ColorMath.interpolate(color, ThemeManager.get().currentAccent(), (1.0f - eased) * 0.75f);
                        font.drawUnsnapped(String.valueOf(nc), ox, baseY + (1.0f - eased) * offset, size,
                                ColorMath.withAlpha(highlightCol, (int) (255 * na)));
                    }
                }
                ox += cw;
            }
            return ox - startX;
        } else {
            float oa = (1.0f - eased) * alpha;
            if (oa > 0.01f) {
                font.drawUnsnapped(oldText, startX, baseY - eased * offset, size,
                        ColorMath.withAlpha(color, (int) (255 * oa)));
            }
            float na = eased * alpha;
            if (na > 0.01f) {
                int highlightCol = ColorMath.interpolate(color, ThemeManager.get().currentAccent(), (1.0f - eased) * 0.75f);
                font.drawUnsnapped(newText, startX, baseY + (1.0f - eased) * offset, size,
                        ColorMath.withAlpha(highlightCol, (int) (255 * na)));
            }
            return font.getWidth(newText, size);
        }
    }
}