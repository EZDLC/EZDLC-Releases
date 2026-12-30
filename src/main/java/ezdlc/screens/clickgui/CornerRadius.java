package ezdlc.screens.clickgui;

import java.util.Map;
import java.util.WeakHashMap;

public final class CornerRadius {

    private static final Map<String, CornerRadius> CACHE = new WeakHashMap<>();
    private static final CornerRadius ZERO = of(0.0F);

    private final float topLeft;
    private final float topRight;
    private final float bottomRight;
    private final float bottomLeft;
    private final boolean relative;

    private CornerRadius(float topLeft, float topRight, float bottomRight, float bottomLeft, boolean relative) {
        this.topLeft = topLeft;
        this.topRight = topRight;
        this.bottomRight = bottomRight;
        this.bottomLeft = bottomLeft;
        this.relative = relative;
    }

    public static CornerRadius zero() {
        return ZERO;
    }

    public static CornerRadius of(float topLeft, float topRight, float bottomRight, float bottomLeft, boolean relative) {
        String key = topLeft + "_" + topRight + "_" + bottomRight + "_" + bottomLeft + "_" + relative;
        return CACHE.computeIfAbsent(key, k -> new CornerRadius(topLeft, topRight, bottomRight, bottomLeft, relative));
    }

    public static CornerRadius of(float topLeft, float topRight, float bottomRight, float bottomLeft) {
        return of(topLeft, topRight, bottomRight, bottomLeft, false);
    }

    public static CornerRadius of(float radius) {
        return of(radius, radius, radius, radius, false);
    }

    public static CornerRadius of(CornerRadius other) {
        return of(other.topLeft, other.topRight, other.bottomRight, other.bottomLeft, other.relative);
    }

    public static CornerRadius relative(float radius) {
        return of(radius, radius, radius, radius, true);
    }

    public static CornerRadius relative(float topLeft, float topRight, float bottomRight, float bottomLeft) {
        return of(topLeft, topRight, bottomRight, bottomLeft, true);
    }

    public CornerRadius doubleRadius() {
        return of(this.topLeft * 2.0F, this.topRight * 2.0F, this.bottomRight * 2.0F, this.bottomLeft * 2.0F, true);
    }

    public CornerRadius grow(float value) {
        return of(this.topLeft + value, this.topRight + value, this.bottomRight + value, this.bottomLeft + value, this.relative);
    }

    public CornerRadius shrink(float value) {
        return of(this.topLeft - value, this.topRight - value, this.bottomRight - value, this.bottomLeft - value, this.relative);
    }

    public float max() {
        return Math.max(Math.max(this.topLeft, this.topRight), Math.max(this.bottomRight, this.bottomLeft));
    }

    public float getTopLeft() {
        return topLeft;
    }

    public float getTopRight() {
        return topRight;
    }

    public float getBottomRight() {
        return bottomRight;
    }

    public float getBottomLeft() {
        return bottomLeft;
    }

    public boolean isRelative() {
        return relative;
    }

    public float[] asArray() {
        return new float[]{topLeft, topRight, bottomRight, bottomLeft};
    }
}
