package ezdlc.screens.clickgui.newgui;

import java.awt.Color;

public final class Theme {

    public static final float PANEL_W = 560f;
    public static final float PANEL_H = 360f;
    public static final float CORNER = 12f;
    public static final float CARD_CORNER = 9f;
    public static final float HEADER_H = 56f;
    public static final float FOOTER_H = 24f;
    public static final float SIDE_PAD = 14f;
    public static final float COLUMN_GAP = 12f;
    public static final float MODULE_COL_W = 230f;

    public static int DIM_BG = 0x70000000;

    public static int PANEL_TOP = 0xCC262626;
    public static int PANEL_MID = 0xCC262626;
    public static int PANEL_BOT = 0xCC262626;

    public static int SURFACE_1 = 0x14FFFFFF;
    public static int SURFACE_2 = 0x1EFFFFFF;
    public static int SURFACE_3 = 0x2AFFFFFF;
    public static final int SURFACE_INNER = 0x50000000;

    public static int OUTLINE_SOFT = 0x14FFFFFF;
    public static int OUTLINE = 0x20FFFFFF;
    public static int OUTLINE_STRONG = 0x30FFFFFF;

    public static int ACCENT = new Color(0, 95, 230, 255).getRGB();
    public static int ACCENT_SOFT = new Color(0, 95, 230, 100).getRGB();
    public static int ACCENT_FAINT = new Color(0, 95, 230, 35).getRGB();
    public static int ACCENT_GLOW = new Color(0, 95, 230, 150).getRGB();
    public static int ACCENT_ALT = new Color(40, 130, 245, 255).getRGB();

    public static int ACCENT_2 = new Color(0, 195, 235, 255).getRGB();
    public static int ACCENT_2_SOFT = new Color(0, 195, 235, 100).getRGB();
    public static int ACCENT_2_FAINT = new Color(0, 195, 235, 35).getRGB();
    public static int ACCENT_2_GLOW = new Color(0, 195, 235, 150).getRGB();
    public static boolean IS_GRADIENT = true;

    public static int TEXT_PRIMARY = 0xFFF5F5F5;
    public static int TEXT_SECONDARY = 0xFFC8C8C8;
    public static int TEXT_MUTED = 0xFF888888;
    public static int TEXT_DISABLED = 0xFF555555;

    public static final int FAV_GOLD = new Color(255, 196, 90, 255).getRGB();
    public static final int DANGER = new Color(255, 80, 100, 255).getRGB();

    public static int HUD_BACKGROUND_1 = 0xEA0E1118;
    public static int HUD_BACKGROUND_2 = 0xEA0E1118;
    public static final int HUD_GLASS_TOP = 0xEA0E1118;
    public static final int HUD_GLASS_BOT = 0xEA0E1118;
    public static final int HUD_GLASS_TINT = 0xEA0E1118;
    public static final int HUD_INNER_HI = 0x10FFFFFF;
    public static final int HUD_OUTLINE_HUD = 0x22FFFFFF;
    public static final int HUD_OUTLINE_HOV = 0x35FFFFFF;

    public static int HUD_ACCENT = 0xFF005FE6;
    public static int HUD_ACCENT_DIM = 0x5A00D2FF;
    public static int HUD_ACCENT_FAINT = 0x2300D2FF;

    public static final int HUD_TEXT = 0xFFFFFFFF;
    public static final int HUD_TEXT_DIM = 0xFFD4D7DE;
    public static final int HUD_TEXT_MUTED = 0xFF9499A6;

    public static final int HUD_CHIP_TOP = 0x99303030;
    public static final int HUD_CHIP_BOT = 0x99303030;
    public static final int HUD_DIVIDER = 0x20FFFFFF;

    public static final int HUD_INFO = new Color(80, 170, 255, 255).getRGB();
    public static final int HUD_SUCCESS = new Color(90, 220, 130, 255).getRGB();
    public static final int HUD_WARN = new Color(255, 190, 70, 255).getRGB();
    public static final int HUD_DANGER = new Color(255, 100, 110, 255).getRGB();

    public static int withAlpha(int argb, float alphaMul) {
        int a = (argb >>> 24) & 0xFF;
        int na = clamp((int) (a * alphaMul), 0, 255);
        return (na << 24) | (argb & 0x00FFFFFF);
    }

    public static int withAlpha(int argb, int alpha) {
        return (clamp(alpha, 0, 255) << 24) | (argb & 0x00FFFFFF);
    }

    public static int mix(int a, int b, float t) {
        t = clamp(t, 0f, 1f);
        int aa = (a >>> 24) & 0xFF, ar = (a >>> 16) & 0xFF, ag = (a >>> 8) & 0xFF, ab = a & 0xFF;
        int ba = (b >>> 24) & 0xFF, br = (b >>> 16) & 0xFF, bg = (b >>> 8) & 0xFF, bb = b & 0xFF;
        int ra = (int) (aa + (ba - aa) * t);
        int rr = (int) (ar + (br - ar) * t);
        int rg = (int) (ag + (bg - ag) * t);
        int rb = (int) (ab + (bb - ab) * t);
        return (ra << 24) | (rr << 16) | (rg << 8) | rb;
    }

    public static int getAccent(float ratio) {
        if (!IS_GRADIENT) return ACCENT;
        return ThemeManager.get().accentAt(ratio);
    }

    public static int[] getAccentGradient() {
        return ezdlc.screens.clickgui.UiColorUtils.getGradient(1.0F);
    }

    public static int[] getAccentGradientWithAlpha(float alpha) {
        return ezdlc.screens.clickgui.UiColorUtils.getGradient(alpha);
    }

    public static int[] getAccentGradientV(float alpha) {
        return ezdlc.screens.clickgui.UiColorUtils.getGradientV(alpha);
    }

    public static float easeOutQuart(float t) {
        t = clamp(t, 0f, 1f);
        float u = 1f - t;
        return 1f - u * u * u * u;
    }

    public static float easeOutCubic(float t) {
        t = clamp(t, 0f, 1f);
        float u = 1f - t;
        return 1f - u * u * u;
    }

    public static float easeInOutQuad(float t) {
        t = clamp(t, 0f, 1f);
        return t < 0.5f ? 2f * t * t : 1f - (float) Math.pow(-2f * t + 2f, 2) / 2f;
    }

    public static float lerp(float a, float b, float t) {
        return a + (b - a) * clamp(t, 0f, 1f);
    }

    public static float approach(float current, float target, float dt, float speed) {
        float diff = target - current;
        if (Math.abs(diff) < 0.0005f) return target;
        float step = diff * clamp(speed * dt, 0f, 1f);
        return current + step;
    }

    public static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    public static int clamp(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
