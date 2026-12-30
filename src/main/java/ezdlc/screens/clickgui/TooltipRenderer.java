package ezdlc.screens.clickgui;

import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;
import net.minecraft.client.gui.DrawContext;

import java.util.ArrayList;
import java.util.List;

public final class TooltipRenderer {

    public enum TooltipSide {
        LEFT,
        RIGHT,
        TOP,
        BOTTOM
    }

    private static final long HOVER_DELAY_MS = 650L;

    private final AnimationTimeline anim = new AnimationTimeline();
    private boolean hovered;
    private long hoverStartTime;
    private String title;
    private String description;
    private float boxWidth;
    private float boxHeight;
    private float lastAnchorX;
    private float lastAnchorY;
    private float lastAnchorW;
    private float lastAnchorH;
    private final List<String> lines = new ArrayList<>();

    public void update(String title, String description) {
        anim.update();
        boolean hasContent = description != null && !description.trim().isEmpty();

        if (this.hovered && hasContent) {
            if (!titleEquals(this.title, title) || !titleEquals(this.description, description)) {
                this.title = title;
                this.description = description;
                this.hoverStartTime = System.currentTimeMillis();
                this.anim.setValue(0.0);
                recalculate();
            }

            if (System.currentTimeMillis() - this.hoverStartTime >= HOVER_DELAY_MS) {
                anim.animate(1.0, 0.15, EasingFunctions.quadOut);
            } else {
                anim.animate(0.0, 0.12, EasingFunctions.quadIn);
            }
        } else {
            this.hoverStartTime = System.currentTimeMillis();
            anim.animate(0.0, 0.12, EasingFunctions.quadIn);
        }

        this.hovered = false;
    }

    public void setHovered() {
        this.hovered = true;
    }

    public void setHovered(float anchorX, float anchorY, float anchorW, float anchorH) {
        this.hovered = true;
        this.lastAnchorX = anchorX;
        this.lastAnchorY = anchorY;
        this.lastAnchorW = anchorW;
        this.lastAnchorH = anchorH;
    }

    private boolean titleEquals(String a, String b) {
        if (a == null && b == null) return true;
        if (a == null || b == null) return false;
        return a.equals(b);
    }

    private void recalculate() {
        lines.clear();
        float maxLineW = 0.0F;

        if (title != null && !title.isEmpty()) {
            float tw = Fonts.INTER_BOLD.getWidth(title, 6.2F);
            maxLineW = Math.max(maxLineW, tw);
        }

        if (description != null && !description.isEmpty()) {
            float maxWrapW = 155.0F;
            String[] words = description.split(" ");
            StringBuilder sb = new StringBuilder();

            for (String word : words) {
                String candidate = sb.isEmpty() ? word : sb + " " + word;
                if (Fonts.INTER_REGULAR.getWidth(candidate, 5.2F) > maxWrapW && !sb.isEmpty()) {
                    lines.add(sb.toString());
                    maxLineW = Math.max(maxLineW, Fonts.INTER_REGULAR.getWidth(sb.toString(), 5.2F));
                    sb = new StringBuilder(word);
                } else {
                    sb = new StringBuilder(candidate);
                }
            }
            if (!sb.isEmpty()) {
                lines.add(sb.toString());
                maxLineW = Math.max(maxLineW, Fonts.INTER_REGULAR.getWidth(sb.toString(), 5.2F));
            }
        }

        this.boxWidth = Math.max(60.0F, maxLineW + 14.0F);
        float h = 6.5F;
        if (title != null && !title.isEmpty()) {
            h += 6.5F + 3.5F;
        }
        h += lines.size() * 7.0F;
        h += 4.5F;
        this.boxHeight = h;
    }

    public void render(DrawContext context, TooltipSide side, float alpha) {
        render(context, lastAnchorX, lastAnchorY, lastAnchorW, lastAnchorH, side, alpha);
    }

    public void render(DrawContext context, float anchorX, float anchorY, float anchorW, float anchorH, TooltipSide side, float alpha) {
        float animAlpha = anim.getValue() * alpha;
        if (animAlpha <= 0.001F || (title == null && lines.isEmpty())) {
            return;
        }

        float screenW = Render2D.getFixedScaledWidth();
        float screenH = Render2D.getFixedScaledHeight();
        float targetX;
        float targetY;

        if (side == TooltipSide.RIGHT) {
            targetX = anchorX + anchorW + 6.0F;
            if (targetX + this.boxWidth > screenW - 4.0F) {
                targetX = anchorX - this.boxWidth - 6.0F;
            }
            targetY = anchorY + (anchorH - this.boxHeight) / 2.0F;
        } else if (side == TooltipSide.LEFT) {
            targetX = anchorX - this.boxWidth - 6.0F;
            if (targetX < 4.0F) {
                targetX = anchorX + anchorW + 6.0F;
            }
            targetY = anchorY + (anchorH - this.boxHeight) / 2.0F;
        } else if (side == TooltipSide.TOP) {
            targetX = anchorX + (anchorW - this.boxWidth) / 2.0F;
            targetY = anchorY - this.boxHeight - 4.0F;
            if (targetY < 4.0F) {
                targetY = anchorY + anchorH + 4.0F;
            }
        } else {
            targetX = anchorX + (anchorW - this.boxWidth) / 2.0F;
            targetY = anchorY + anchorH + 4.0F;
            if (targetY + this.boxHeight > screenH - 4.0F) {
                targetY = anchorY - this.boxHeight - 4.0F;
            }
        }

        targetX = GuiRenderUtils.clampScreenX(targetX, this.boxWidth);
        targetY = GuiRenderUtils.clampScreenY(targetY, this.boxHeight);

        int shadow = ColorMath.rgba(0, 0, 0, Math.round(100 * animAlpha));
        Render2D.shadow(targetX, targetY, this.boxWidth, this.boxHeight, 5.0F, 12.0F, shadow);

        if (animAlpha > 0.05F) {
            Render2D.blur(targetX, targetY, this.boxWidth, this.boxHeight, 26.0F * animAlpha, 5.0F, ColorMath.rgba(0, 0, 0, 0));
        }

        int bg = ColorMath.withAlpha(ColorMath.rgba(10, 13, 20, 180), animAlpha);
        Render2D.rect(targetX, targetY, this.boxWidth, this.boxHeight, bg, 5.0F);

        int border = ColorMath.withAlpha(ColorMath.rgba(45, 55, 75, 170), animAlpha);
        Render2D.outline(targetX, targetY, this.boxWidth, this.boxHeight, 0.75F, border, 5.0F);

        float curY = targetY + 6.5F;
        if (title != null && !title.isEmpty()) {
            int titleCol = ColorMath.withAlpha(ColorMath.WHITE, animAlpha);
            Fonts.INTER_BOLD.draw(title, targetX + 7.0F, curY, 6.2F, titleCol);
            curY += 6.5F + 3.5F;
        }

        int descCol = ColorMath.withAlpha(UiColorUtils.getTextSoft(), animAlpha);
        for (String line : lines) {
            Fonts.INTER_REGULAR.draw(line, targetX + 7.0F, curY, 5.2F, descCol);
            curY += 7.0F;
        }
    }
}
