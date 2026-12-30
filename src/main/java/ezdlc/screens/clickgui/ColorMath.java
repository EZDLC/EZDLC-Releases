package ezdlc.screens.clickgui;

import net.minecraft.util.math.MathHelper;
import java.awt.Color;

public final class ColorMath {

    public static final int RED = rgb(255, 0, 0);
    public static final int GREEN = rgb(0, 255, 0);
    public static final int BLUE = rgb(0, 0, 255);
    public static final int YELLOW = rgb(255, 255, 0);
    public static final int WHITE = rgb(255, 255, 255);
    public static final int BLACK = rgb(0, 0, 0);

    public static int getRed(int color) {
        return color >> 16 & 0xFF;
    }

    public static int getGreen(int color) {
        return color >> 8 & 0xFF;
    }

    public static int getBlue(int color) {
        return color & 0xFF;
    }

    public static int getAlpha(int color) {
        return color >> 24 & 0xFF;
    }

    public static float getRedFloat(int color) {
        return getRed(color) / 255.0F;
    }

    public static float getGreenFloat(int color) {
        return getGreen(color) / 255.0F;
    }

    public static float getBlueFloat(int color) {
        return getBlue(color) / 255.0F;
    }

    public static float getAlphaFloat(int color) {
        return getAlpha(color) / 255.0F;
    }

    public static int rgba(int r, int g, int b, int a) {
        return (MathHelper.clamp(a, 0, 255) << 24)
                | (MathHelper.clamp(r, 0, 255) << 16)
                | (MathHelper.clamp(g, 0, 255) << 8)
                | MathHelper.clamp(b, 0, 255);
    }

    public static int rgb(int r, int g, int b) {
        return rgba(r, g, b, 255);
    }

    public static int gray(int value) {
        return rgba(value, value, value, 255);
    }

    public static int gray(int value, int alpha) {
        return rgba(value, value, value, alpha);
    }

    public static int withAlpha(int color, float alpha) {
        int a = MathHelper.clamp(Math.round(getAlpha(color) * MathHelper.clamp(alpha, 0.0F, 1.0F)), 0, 255);
        return (color & 0x00FFFFFF) | (a << 24);
    }

    public static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (MathHelper.clamp(alpha, 0, 255) << 24);
    }

    public static int interpolate(int color1, int color2, float factor) {
        float f = MathHelper.clamp(factor, 0.0F, 1.0F);
        return rgba(
                Math.round(MathHelper.lerp(f, getRed(color1), getRed(color2))),
                Math.round(MathHelper.lerp(f, getGreen(color1), getGreen(color2))),
                Math.round(MathHelper.lerp(f, getBlue(color1), getBlue(color2))),
                Math.round(MathHelper.lerp(f, getAlpha(color1), getAlpha(color2)))
        );
    }

    public static int fromHex(String hex) {
        if (hex == null || hex.isEmpty()) {
            return WHITE;
        }
        if (hex.startsWith("#")) {
            hex = hex.substring(1);
        }
        try {
            if (hex.length() == 6) {
                return 0xFF000000 | Integer.parseInt(hex, 16);
            } else if (hex.length() == 8) {
                return (int) Long.parseLong(hex, 16);
            }
        } catch (NumberFormatException ignored) {}
        return WHITE;
    }

    public static int fromHsb(float hue, float saturation, float brightness) {
        int rgb = Color.HSBtoRGB(MathHelper.clamp(hue, 0.0F, 1.0F), MathHelper.clamp(saturation, 0.0F, 1.0F), MathHelper.clamp(brightness, 0.0F, 1.0F));
        return rgba(getRed(rgb), getGreen(rgb), getBlue(rgb), 255);
    }

    public static int fromHsb(float hue, float saturation, float brightness, float alpha) {
        int rgb = fromHsb(hue, saturation, brightness);
        return withAlpha(rgb, alpha);
    }

    public static float[] toHsb(int color) {
        return Color.RGBtoHSB(getRed(color), getGreen(color), getBlue(color), null);
    }

    private ColorMath() {}
}
