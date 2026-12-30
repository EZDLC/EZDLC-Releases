package ezdlc.screens.clickgui;

import ezdlc.util.render.Render2D;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

public final class GuiRenderUtils {

    private GuiRenderUtils() {}

    public static void drawWindow(DrawContext context, float x, float y, float width, float height, float alpha, CornerRadius radius) {
        if (alpha <= 0.001F || width <= 0.0F || height <= 0.0F) {
            return;
        }

        int shadowColor = ColorMath.rgba(0, 0, 0, Math.round(100 * alpha));
        Render2D.shadow(x, y, width, height,
                radius.getTopLeft(), radius.getTopRight(), radius.getBottomRight(), radius.getBottomLeft(),
                24.0F, shadowColor);

        if (alpha > 0.05F) {
            Render2D.blur(x, y, width, height, 34.0F * alpha,
                    radius.getTopLeft(), radius.getTopRight(), radius.getBottomRight(), radius.getBottomLeft(),
                    ColorMath.rgba(0, 0, 0, 0));
        }

        int bgColor = ColorMath.withAlpha(UiColorUtils.getWindowBackground(), alpha);
        Render2D.rect(x, y, width, height, bgColor,
                radius.getTopLeft(), radius.getTopRight(), radius.getBottomRight(), radius.getBottomLeft());

        int borderColor = ColorMath.withAlpha(UiColorUtils.getCardBorder(), alpha);
        Render2D.outline(x, y, width, height, 1.0F, borderColor,
                radius.getTopLeft(), radius.getTopRight(), radius.getBottomRight(), radius.getBottomLeft());

        drawTopInnerHighlight(x, y, width, alpha, Math.max(radius.getTopLeft(), radius.getTopRight()));
    }

    public static void drawTopInnerHighlight(float x, float y, float width, float alpha, float radius) {
        if (alpha <= 0.01F || width <= 16.0F) {
            return;
        }
        float inset = Math.max(6.0F, radius * 0.75F);
        float lineW = width - inset * 2.0F;
        if (lineW <= 4.0F) {
            return;
        }
        int edge = ColorMath.rgba(255, 255, 255, 0);
        int mid = ColorMath.rgba(220, 235, 255, Math.round(38.0F * alpha));
        Render2D.gradientRect9(x + inset, y + 0.75F, lineW, 0.75F,
                edge, mid, edge,
                edge, mid, edge,
                edge, mid, edge,
                0.0F);
    }

    public static void drawScrollFade(float x, float y, float width, float height, float scrollOffset, float minScroll, float alpha, int baseBgColor) {
        if (alpha <= 0.01F || minScroll >= -0.5F || width <= 0.0F || height <= 24.0F) {
            return;
        }
        float fadeH = Math.min(8.0F, height * 0.14F);
        float topFactor = Math.max(0.0F, Math.min(1.0F, -scrollOffset / 20.0F));
        float botFactor = Math.max(0.0F, Math.min(1.0F, (scrollOffset - minScroll) / 20.0F));
        float baseA = ((baseBgColor >>> 24) & 0xFF) / 255.0F;
        float maxFadeA = Math.min(0.42F, baseA * 0.65F) * alpha;
        int clear = ColorMath.withAlpha(baseBgColor, 0.0F);
        if (topFactor > 0.01F) {
            int topCol = ColorMath.withAlpha(baseBgColor, maxFadeA * topFactor);
            Render2D.gradientRect(x, y, width, fadeH, new int[]{topCol, topCol, clear, clear}, 0.0F);
        }
        if (botFactor > 0.01F) {
            int botCol = ColorMath.withAlpha(baseBgColor, maxFadeA * botFactor);
            Render2D.gradientRect(x, y + height - fadeH, width, fadeH, new int[]{clear, clear, botCol, botCol}, 0.0F);
        }
    }

    public static void drawCard(DrawContext context, float x, float y, float width, float height, float alpha, CornerRadius radius) {
        if (alpha <= 0.001F || width <= 0.0F || height <= 0.0F) {
            return;
        }

        int bgColor = ColorMath.withAlpha(UiColorUtils.getCardBackground(), alpha);
        Render2D.rect(x, y, width, height, bgColor,
                radius.getTopLeft(), radius.getTopRight(), radius.getBottomRight(), radius.getBottomLeft());

        int borderColor = ColorMath.withAlpha(UiColorUtils.getCardBorder(), alpha);
        Render2D.outline(x, y, width, height, 0.75F, borderColor,
                radius.getTopLeft(), radius.getTopRight(), radius.getBottomRight(), radius.getBottomLeft());
    }

    public static void drawCardHover(DrawContext context, float x, float y, float width, float height, float alpha, CornerRadius radius, float hover) {
        if (alpha <= 0.001F || width <= 0.0F || height <= 0.0F) {
            return;
        }

        int baseBg = ColorMath.withAlpha(UiColorUtils.getCardBackground(), alpha);
        int hovBg = ColorMath.withAlpha(UiColorUtils.getCardHover(), alpha);
        int bg = ColorMath.interpolate(baseBg, hovBg, hover);

        Render2D.rect(x, y, width, height, bg,
                radius.getTopLeft(), radius.getTopRight(), radius.getBottomRight(), radius.getBottomLeft());

        int baseBorder = ColorMath.withAlpha(UiColorUtils.getCardBorder(), alpha);
        int hovBorder = ColorMath.withAlpha(UiColorUtils.getAccent(), alpha * 0.5F);
        int border = ColorMath.interpolate(baseBorder, hovBorder, hover);

        Render2D.outline(x, y, width, height, 0.75F, border,
                radius.getTopLeft(), radius.getTopRight(), radius.getBottomRight(), radius.getBottomLeft());
    }

    public static void drawSeparator(DrawContext context, float x, float y, float width, float alpha) {
        if (alpha <= 0.001F || width <= 0.0F) {
            return;
        }
        int color = ColorMath.withAlpha(UiColorUtils.getSeparator(), alpha);
        Render2D.rect(x, y, width, 0.6F, color);
    }

    public static void drawVerticalSeparator(DrawContext context, float x, float y, float height, float alpha) {
        if (alpha <= 0.001F || height <= 0.0F) {
            return;
        }
        int color = ColorMath.withAlpha(UiColorUtils.getSeparator(), alpha);
        Render2D.rect(x, y, 0.6F, height, color);
    }

    public static void drawRoundedRect(DrawContext context, float x, float y, float width, float height, float radius, int color) {
        if ((color >>> 24) == 0 || width <= 0.0F || height <= 0.0F) {
            return;
        }
        Render2D.rect(x, y, width, height, color, radius);
    }

    public static float clampScreenX(float x, float width) {
        float screenW = Render2D.getFixedScaledWidth();
        float margin = 4.0F;
        if (x + width > screenW - margin) {
            x = screenW - margin - width;
        }
        if (x < margin) {
            x = margin;
        }
        return x;
    }

    public static float clampScreenY(float y, float height) {
        float screenH = Render2D.getFixedScaledHeight();
        float margin = 4.0F;
        if (y + height > screenH - margin) {
            y = screenH - margin - height;
        }
        if (y < margin) {
            y = margin;
        }
        return y;
    }
}
