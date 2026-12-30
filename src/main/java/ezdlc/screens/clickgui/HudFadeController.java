package ezdlc.screens.clickgui;

public final class HudFadeController {

    private static boolean active;
    private static float topStart;
    private static float topEnd;
    private static float topAlpha;
    private static float bottomStart;
    private static float bottomEnd;
    private static float bottomAlpha;

    private HudFadeController() {}

    public static void setFade(float topStartVal, float topEndVal, float topAlphaVal,
                               float bottomStartVal, float bottomEndVal, float bottomAlphaVal) {
        active = true;
        topStart = topStartVal;
        topEnd = topEndVal;
        topAlpha = clamp(topAlphaVal);
        bottomStart = bottomStartVal;
        bottomEnd = bottomEndVal;
        bottomAlpha = clamp(bottomAlphaVal);
    }

    public static void clear() {
        active = false;
    }

    public static boolean isActive() {
        return active;
    }

    public static float getFade(float y) {
        if (!active) {
            return 1.0F;
        }

        float factor = 1.0F;
        if (topAlpha > 0.0F && y < topEnd && topEnd > topStart) {
            float progress = clamp((y - topStart) / (topEnd - topStart));
            factor *= 1.0F - topAlpha * (1.0F - progress);
        }

        if (bottomAlpha > 0.0F && y > bottomStart && bottomEnd > bottomStart) {
            float progress = clamp((bottomEnd - y) / (bottomEnd - bottomStart));
            factor *= 1.0F - bottomAlpha * (1.0F - progress);
        }

        return factor;
    }

    public static int applyFade(int color, float y) {
        float factor = getFade(y);
        if (factor >= 0.999F) {
            return color;
        }
        return ColorMath.withAlpha(color, factor);
    }

    private static float clamp(float v) {
        return Math.max(0.0F, Math.min(1.0F, v));
    }
}
