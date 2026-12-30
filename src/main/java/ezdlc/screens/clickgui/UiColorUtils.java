package ezdlc.screens.clickgui;

import net.minecraft.util.math.MathHelper;

public final class UiColorUtils {

    private static int accent = ColorMath.fromHex("005fe6");
    private static int accent2 = ColorMath.fromHex("00c3eb");
    private static boolean gradient = true;
    private static boolean lightMode = false;
    private static int customTextColor = 0;
    private static boolean customText = false;

    public static int getBaseAccent() {
        return accent;
    }

    public static int getBaseAccent2() {
        return accent2;
    }

    private static float getSpeed() {
        return ezdlc.screens.clickgui.newgui.ThemeManager.get().getGradientSpeed();
    }

    public static int getAccent() {
        if (!gradient) return accent;
        float t = (System.currentTimeMillis() % 3600000L) / 1000.0F * 2.2F * getSpeed();
        float p = (float) (0.5 + 0.5 * Math.sin(t));
        return ColorMath.interpolate(accent, accent2, p);
    }

    public static void setAccent(int color) {
        accent = ColorMath.withAlpha(color, 255);
    }

    public static int getAccent2() {
        if (!gradient) return accent;
        float t = (System.currentTimeMillis() % 3600000L) / 1000.0F * 2.2F * getSpeed();
        float p = (float) (0.5 + 0.5 * Math.sin(t + 1.25F));
        return ColorMath.interpolate(accent, accent2, p);
    }

    public static void setAccent2(int color) {
        accent2 = ColorMath.withAlpha(color, 255);
    }

    public static boolean isGradient() {
        return gradient;
    }

    public static void setGradient(boolean grad) {
        gradient = grad;
    }

    public static int getAccent(float factor) {
        return gradient ? ColorMath.interpolate(accent, accent2, factor) : accent;
    }

    public static int getFlowAccent(float offset) {
        if (!gradient) return accent;
        float t = (System.currentTimeMillis() % 3600000L) / 1000.0F * 2.2F * getSpeed();
        float p = (float) (0.5 + 0.5 * Math.sin(t + offset));
        return ColorMath.interpolate(accent, accent2, p);
    }

    public static int[] getGradient(float alpha) {
        return getGradient(alpha, 0.0F, 0.0F, 100.0F, 20.0F);
    }

    public static int[] getGradient(float alpha, float x, float y, float w, float h) {
        if (!gradient) {
            int a = ColorMath.withAlpha(accent, alpha);
            return new int[]{a, a, a, a};
        }
        float t = (System.currentTimeMillis() % 3600000L) / 1000.0F * 2.2F * getSpeed();
        float posOffset = (x + y) * 0.0035F;
        float span = Math.max(0.9F, w * 0.004F);
        float p1 = (float) (0.5 + 0.5 * Math.sin(t + posOffset));
        float p2 = (float) (0.5 + 0.5 * Math.sin(t + posOffset + span));
        int c1 = ColorMath.withAlpha(ColorMath.interpolate(accent, accent2, p1), alpha);
        int c2 = ColorMath.withAlpha(ColorMath.interpolate(accent, accent2, p2), alpha);
        return new int[]{c1, c2, c2, c1};
    }

    public static int[] getGradientV(float alpha) {
        return getGradientV(alpha, 0.0F, 0.0F, 20.0F, 100.0F);
    }

    public static int[] getGradientV(float alpha, float x, float y, float w, float h) {
        if (!gradient) {
            int a = ColorMath.withAlpha(accent, alpha);
            return new int[]{a, a, a, a};
        }
        float t = (System.currentTimeMillis() % 3600000L) / 1000.0F * 2.2F * getSpeed();
        float posOffset = (x + y) * 0.0035F;
        float span = Math.max(0.9F, h * 0.004F);
        float p1 = (float) (0.5 + 0.5 * Math.sin(t + posOffset));
        float p2 = (float) (0.5 + 0.5 * Math.sin(t + posOffset + span));
        int c1 = ColorMath.withAlpha(ColorMath.interpolate(accent, accent2, p1), alpha);
        int c2 = ColorMath.withAlpha(ColorMath.interpolate(accent, accent2, p2), alpha);
        return new int[]{c1, c1, c2, c2};
    }

    public static boolean isLightMode() {
        return lightMode;
    }

    public static void setLightMode(boolean light) {
        lightMode = light;
    }

    public static int getThemeBackground() {
        return lightMode ? ColorMath.WHITE : ColorMath.BLACK;
    }

    public static int getThemeForeground() {
        return lightMode ? ColorMath.BLACK : ColorMath.WHITE;
    }

    public static int getWindowBackground() {
        return lightMode ? ColorMath.rgba(240, 242, 248, 184) : ColorMath.rgba(7, 9, 13, 188);
    }

    public static int getCardBackground() {
        return lightMode ? ColorMath.rgba(255, 255, 255, 160) : ColorMath.rgba(11, 14, 20, 184);
    }

    public static int getCardBorder() {
        return lightMode ? ColorMath.rgba(200, 205, 220, 100) : ColorMath.rgba(255, 255, 255, 12);
    }

    public static int getCardHover() {
        return lightMode ? ColorMath.rgba(230, 235, 245, 144) : ColorMath.rgba(18, 22, 32, 160);
    }

    public static int getSeparator() {
        return lightMode ? ColorMath.rgba(0, 0, 0, 18) : ColorMath.rgba(255, 255, 255, 10);
    }

    public static int getSurface(float factor) {
        return ColorMath.interpolate(accent, getThemeBackground(), MathHelper.clamp(factor, 0.0F, 1.0F));
    }

    public static int getText(float factor) {
        return ColorMath.interpolate(accent, getThemeForeground(), MathHelper.clamp(factor, 0.0F, 1.0F));
    }

    public static int getText() {
        return customText ? customTextColor : getText(0.96F);
    }

    public static int getTextSoft() {
        return customText ? ColorMath.interpolate(customTextColor, getThemeBackground(), 0.25F) : getText(0.88F);
    }

    public static int getTextMuted() {
        return customText ? ColorMath.interpolate(customTextColor, getThemeBackground(), 0.45F) : getText(0.68F);
    }

    public static int getTextFaint() {
        return customText ? ColorMath.interpolate(customTextColor, getThemeBackground(), 0.65F) : getText(0.42F);
    }

    public static int withAlpha(int color, float alpha) {
        return ColorMath.withAlpha(color, alpha);
    }

    public static int getActiveColor() {
        return accent;
    }

    public static int getThumbColor(float anim) {
        return ColorMath.interpolate(ColorMath.rgba(160, 165, 180, 255), ColorMath.WHITE, anim);
    }

    private UiColorUtils() {}
}
