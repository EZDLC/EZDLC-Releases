package ezdlc.screens.clickgui;

import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;
import net.minecraft.client.gui.DrawContext;

public final class SettingControlRenderer {

    public static final float SWITCH_WIDTH = 16.0F;
    public static final float SWITCH_HEIGHT = 9.0F;

    private SettingControlRenderer() {}

    public static void renderSwitch(DrawContext context, float x, float y, float anim, float hoverAnim, float alpha) {
        if (alpha <= 0.001F) {
            return;
        }

        float r = SWITCH_HEIGHT / 2.0F;
        int trackInactive = ColorMath.withAlpha(ColorMath.rgba(30, 36, 50, 255), alpha);
        int trackActive = ColorMath.withAlpha(UiColorUtils.getAccent(), alpha);
        int trackColor = ColorMath.interpolate(trackInactive, trackActive, anim);

        if (hoverAnim > 0.01F) {
            int glowColor = ColorMath.withAlpha(UiColorUtils.getAccent(), 0.25F * hoverAnim * alpha);
            Render2D.rect(x - 1.0F, y - 1.0F, SWITCH_WIDTH + 2.0F, SWITCH_HEIGHT + 2.0F, glowColor, r + 1.0F);
        }

        if (anim > 0.001F && UiColorUtils.isGradient()) {
            Render2D.gradientRect(x, y, SWITCH_WIDTH, SWITCH_HEIGHT, UiColorUtils.getGradient(alpha * anim, x, y, SWITCH_WIDTH, SWITCH_HEIGHT), r);
        } else {
            Render2D.rect(x, y, SWITCH_WIDTH, SWITCH_HEIGHT, trackColor, r);
        }

        float stretch = Math.max(0.0F, Math.min(1.0F, 4.0F * anim * (1.0F - anim)));
        float knobBaseH = SWITCH_HEIGHT - 2.0F;
        float knobW = knobBaseH * (1.0F + 0.35F * stretch);
        float knobH = knobBaseH * (1.0F - 0.25F * stretch);
        float knobX = x + 1.0F + anim * (SWITCH_WIDTH - 2.0F - knobW);
        float knobY = y + SWITCH_HEIGHT / 2.0F - knobH / 2.0F;

        int knobInactive = ColorMath.withAlpha(ColorMath.rgba(140, 148, 168, 255), alpha);
        int knobActive = ColorMath.withAlpha(ColorMath.WHITE, alpha);
        int knobColor = ColorMath.interpolate(knobInactive, knobActive, anim);

        Render2D.rect(knobX, knobY, knobW, knobH, knobColor, knobH / 2.0F);
    }

    public static void renderSwitch(DrawContext context, float x, float y, float anim, float alpha) {
        renderSwitch(context, x, y, anim, 0.0F, alpha);
    }

    public static void renderSlider(DrawContext context, float x, float y, float width, float height,
                                    float progress, float hoverAnim, float alpha) {
        if (alpha <= 0.001F || width <= 0.0F) {
            return;
        }

        float trackH = 3.0F;
        float trackY = y + (height - trackH) / 2.0F;
        float r = trackH / 2.0F;

        int trackBg = ColorMath.withAlpha(ColorMath.rgba(26, 32, 44, 255), alpha);
        Render2D.rect(x, trackY, width, trackH, trackBg, r);

        float fillW = Math.max(trackH, width * progress);
        if (UiColorUtils.isGradient()) {
            Render2D.gradientRect(x, trackY, fillW, trackH, UiColorUtils.getGradient(alpha, x, trackY, fillW, trackH), r);
        } else {
            int fillColor = ColorMath.withAlpha(UiColorUtils.getAccent(), alpha);
            Render2D.rect(x, trackY, fillW, trackH, fillColor, r);
        }

        if (hoverAnim > 0.01F) {
            int glowColor = ColorMath.withAlpha(UiColorUtils.getAccent(), 0.30F * hoverAnim * alpha);
            Render2D.rect(x, trackY - 0.5F, fillW, trackH + 1.0F, glowColor, r + 0.5F);
        }

        float knobX = x + (width - trackH) * progress + trackH / 2.0F;
        float knobRadius = 2.75F + 0.9F * hoverAnim;

        if (hoverAnim > 0.01F) {
            float haloR = knobRadius + 2.0F * hoverAnim;
            int haloCol = ColorMath.withAlpha(UiColorUtils.getAccent(), 0.35F * hoverAnim * alpha);
            Render2D.rect(knobX - haloR, y + height / 2.0F - haloR, haloR * 2.0F, haloR * 2.0F, haloCol, haloR);
        }

        int knobColor = ColorMath.withAlpha(ColorMath.WHITE, alpha);
        Render2D.rect(knobX - knobRadius, y + height / 2.0F - knobRadius, knobRadius * 2.0F, knobRadius * 2.0F, knobColor, knobRadius);
    }

    public static void renderSlider(DrawContext context, float x, float y, float width, float height,
                                    float progress, float alpha, boolean hovered) {
        renderSlider(context, x, y, width, height, progress, hovered ? 1.0F : 0.0F, alpha);
    }

    public static void renderRangeSlider(DrawContext context, float x, float y, float width, float height,
                                         float minProg, float maxProg, float hover1, float hover2, float alpha) {
        if (alpha <= 0.001F || width <= 0.0F) {
            return;
        }

        float trackH = 3.0F;
        float trackY = y + (height - trackH) / 2.0F;
        float r = trackH / 2.0F;

        int trackBg = ColorMath.withAlpha(ColorMath.rgba(26, 32, 44, 255), alpha);
        Render2D.rect(x, trackY, width, trackH, trackBg, r);

        float x1 = x + (width - trackH) * minProg + trackH / 2.0F;
        float x2 = x + (width - trackH) * maxProg + trackH / 2.0F;
        float spanStart = x1 - trackH / 2.0F;
        float spanW = Math.max(trackH, (x2 - x1) + trackH);
        float maxHover = Math.max(hover1, hover2);
        if (UiColorUtils.isGradient()) {
            Render2D.gradientRect(spanStart, trackY, spanW, trackH, UiColorUtils.getGradient(alpha, spanStart, trackY, spanW, trackH), r);
        } else {
            int fillColor = ColorMath.withAlpha(UiColorUtils.getAccent(), alpha);
            Render2D.rect(spanStart, trackY, spanW, trackH, fillColor, r);
        }
        if (maxHover > 0.01F) {
            int glowColor = ColorMath.withAlpha(UiColorUtils.getAccent(), 0.30F * maxHover * alpha);
            Render2D.rect(spanStart, trackY - 0.5F, spanW, trackH + 1.0F, glowColor, r + 0.5F);
        }

        float knobR1 = 2.75F + 0.9F * hover1;
        float knobR2 = 2.75F + 0.9F * hover2;
        int knobColor = ColorMath.withAlpha(ColorMath.WHITE, alpha);

        if (hover1 > 0.01F) {
            float halo = knobR1 + 2.0F * hover1;
            Render2D.rect(x1 - halo, y + height / 2.0F - halo, halo * 2.0F, halo * 2.0F,
                    ColorMath.withAlpha(UiColorUtils.getAccent(), 0.35F * hover1 * alpha), halo);
        }
        Render2D.rect(x1 - knobR1, y + height / 2.0F - knobR1, knobR1 * 2.0F, knobR1 * 2.0F, knobColor, knobR1);

        if (hover2 > 0.01F) {
            float halo = knobR2 + 2.0F * hover2;
            Render2D.rect(x2 - halo, y + height / 2.0F - halo, halo * 2.0F, halo * 2.0F,
                    ColorMath.withAlpha(UiColorUtils.getAccent(), 0.35F * hover2 * alpha), halo);
        }
        Render2D.rect(x2 - knobR2, y + height / 2.0F - knobR2, knobR2 * 2.0F, knobR2 * 2.0F, knobColor, knobR2);
    }

    public static void renderRangeSlider(DrawContext context, float x, float y, float width, float height,
                                         float minProg, float maxProg, float alpha) {
        renderRangeSlider(context, x, y, width, height, minProg, maxProg, 0.0F, 0.0F, alpha);
    }

    public static void renderCheckbox(DrawContext context, float x, float y, float size,
                                      float checkAnim, float hoverAnim, float alpha) {
        if (alpha <= 0.001F) return;

        int inactiveBg = ColorMath.rgba(28, 34, 46, 255);
        int activeBg = UiColorUtils.getAccent();
        int boxBg = ColorMath.interpolate(inactiveBg, activeBg, checkAnim);

        float r = 2.0F;
        if (UiColorUtils.isGradient() && checkAnim > 0.001F) {
            Render2D.gradientRect(x, y, size, size, UiColorUtils.getGradient(alpha * checkAnim, x, y, size, size), r);
        } else {
            Render2D.rect(x, y, size, size, ColorMath.withAlpha(boxBg, alpha), r);
        }

        int borderInactive = UiColorUtils.getCardBorder();
        int borderActive = UiColorUtils.getAccent();
        int borderCol = ColorMath.interpolate(borderInactive, borderActive, checkAnim);
        Render2D.outline(x, y, size, size, 0.6F, ColorMath.withAlpha(borderCol, alpha), r);

        if (hoverAnim > 0.01F) {
            Render2D.outline(x, y, size, size, 0.6F,
                    ColorMath.withAlpha(UiColorUtils.getAccent(), 0.4F * hoverAnim * alpha), r);
        }

        if (checkAnim > 0.01F) {
            float innerSize = (size - 3.5F) * (float) EasingFunctions.expoOut.ease(checkAnim);
            if (innerSize > 0.5F) {
                float ix = x + (size - innerSize) / 2.0F;
                float iy = y + (size - innerSize) / 2.0F;
                Render2D.rect(ix, iy, innerSize, innerSize, ColorMath.withAlpha(ColorMath.WHITE, alpha * checkAnim), 1.0F);
            }
        }
    }

    public static void renderChip(DrawContext context, float x, float y, float width, float height,
                                  String label, float alpha, boolean active, float hoverAnim, float clickAnim) {
        if (alpha <= 0.001F || width <= 0.0F) {
            return;
        }

        int inactiveBg = ColorMath.rgba(26, 32, 44, 255);
        int activeBg = ColorMath.withAlpha(UiColorUtils.getAccent(), 0.35F);
        int bg = active ? activeBg : inactiveBg;
        if (!active && hoverAnim > 0.01F) {
            bg = ColorMath.interpolate(bg, ColorMath.rgba(36, 44, 60, 255), hoverAnim);
        }
        if (clickAnim > 0.001F) {
            int clickBg = ColorMath.interpolate(bg, UiColorUtils.getAccent(), 0.35F);
            clickBg = ColorMath.interpolate(clickBg, ColorMath.WHITE, 0.12F);
            bg = ColorMath.interpolate(bg, clickBg, clickAnim);
        }
        if (active && UiColorUtils.isGradient()) {
            Render2D.gradientRect(x, y, width, height, UiColorUtils.getGradient(0.35F * alpha, x, y, width, height), 3.5F);
        } else {
            Render2D.rect(x, y, width, height, ColorMath.withAlpha(bg, alpha), 3.5F);
        }

        int border = active ? UiColorUtils.getAccent() : UiColorUtils.getCardBorder();
        if (!active && hoverAnim > 0.01F) {
            border = ColorMath.interpolate(border, UiColorUtils.getAccent(), hoverAnim * 0.5F);
        }
        if (clickAnim > 0.001F) {
            border = ColorMath.interpolate(border, UiColorUtils.getAccent(), clickAnim);
        }
        Render2D.outline(x, y, width, height, 0.7F, ColorMath.withAlpha(border, alpha), 3.5F);

        if (clickAnim > 0.01F) {
            Render2D.outline(x, y, width, height, 0.8F,
                    ColorMath.withAlpha(UiColorUtils.getAccent(), 0.45F * clickAnim * alpha), 3.5F);
        }

        int textCol = active ? ColorMath.WHITE : UiColorUtils.getTextSoft();
        if (!active && hoverAnim > 0.01F) {
            textCol = ColorMath.interpolate(textCol, ColorMath.WHITE, hoverAnim);
        }
        if (clickAnim > 0.001F) {
            textCol = ColorMath.interpolate(textCol, ColorMath.WHITE, clickAnim);
        }
        float tw = Fonts.INTER_MEDIUM.getWidth(label, 6.5F);
        float tx = x + (width - tw) / 2.0F;
        float ty = y + (height - 6.5F) / 2.0F;
        Fonts.INTER_MEDIUM.draw(label, tx, ty, 6.5F, ColorMath.withAlpha(textCol, alpha));
    }

    public static void renderChip(DrawContext context, float x, float y, float width, float height,
                                  String label, float alpha, boolean active, float hoverAnim) {
        renderChip(context, x, y, width, height, label, alpha, active, hoverAnim, 0.0F);
    }

    public static void renderChip(DrawContext context, float x, float y, float width, float height,
                                  String label, float alpha, boolean active) {
        renderChip(context, x, y, width, height, label, alpha, active, 0.0F, 0.0F);
    }
}
