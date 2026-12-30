package ezdlc.util.render;

public record ChamsData(
        int visibleColor,
        int notVisibleColor,
        float alpha,
        boolean isTarget,
        int glowColor,
        int glowNotVisibleColor
) {
    public int glowVisibleColor() {
        return glowColor;
    }
}
