package ezdlc.screens.clickgui;

import ezdlc.util.render.Render2D;
import net.minecraft.util.math.MathHelper;

public final class TextInputAnimator {

    private float focusAnim = 0.0F;
    private float hoverAnim = 0.0F;
    private float typeAnim = 0.0F;
    private float deleteAnim = 0.0F;
    private float blinkTime = 0.0F;
    private float cursorVisualX = 0.0F;
    private float lastDt = 0.016F;
    private boolean cursorInitialized = false;
    private String lastText = "";

    public void reset(String initialText) {
        this.focusAnim = 0.0F;
        this.hoverAnim = 0.0F;
        this.typeAnim = 0.0F;
        this.deleteAnim = 0.0F;
        this.blinkTime = 0.0F;
        this.cursorInitialized = false;
        this.lastText = initialText != null ? initialText : "";
    }

    public void update(float dt, boolean focused, boolean hovered, String text) {
        this.lastDt = Math.min(0.05F, Math.max(0.001F, dt));
        String safe = text != null ? text : "";

        focusAnim = MathHelper.lerp(Math.min(1.0F, 14.0F * lastDt), focusAnim, focused ? 1.0F : 0.0F);
        hoverAnim = MathHelper.lerp(Math.min(1.0F, 12.0F * lastDt), hoverAnim, hovered ? 1.0F : 0.0F);

        if (!safe.equals(lastText)) {
            if (safe.length() >= lastText.length()) {
                typeAnim = 1.0F;
            } else {
                deleteAnim = 1.0F;
            }
            blinkTime = 0.0F;
            lastText = safe;
        }

        typeAnim = MathHelper.lerp(Math.min(1.0F, 11.0F * lastDt), typeAnim, 0.0F);
        if (typeAnim < 0.002F) typeAnim = 0.0F;

        deleteAnim = MathHelper.lerp(Math.min(1.0F, 11.0F * lastDt), deleteAnim, 0.0F);
        if (deleteAnim < 0.002F) deleteAnim = 0.0F;

        if (focused) {
            blinkTime += lastDt * 1.1F;
            if (blinkTime > 1.0F) blinkTime -= 1.0F;
        } else {
            blinkTime = 0.0F;
            cursorInitialized = false;
        }
    }

    public float getFocusAnim() {
        return focusAnim;
    }

    public float getHoverAnim() {
        return hoverAnim;
    }

    public float getTypeAnim() {
        return typeAnim;
    }

    public float getDeleteAnim() {
        return deleteAnim;
    }

    public float getTextYOffset() {
        float up = (float) Math.sin(typeAnim * Math.PI) * -0.9F;
        float down = (float) Math.sin(deleteAnim * Math.PI) * 0.6F;
        return up + down;
    }

    public int getTextColor(int baseColor, float alpha) {
        int col = ColorMath.interpolate(baseColor, UiColorUtils.getAccent(), typeAnim * 0.45F);
        col = ColorMath.interpolate(col, ColorMath.rgba(255, 130, 130, 255), deleteAnim * 0.35F);
        return ColorMath.withAlpha(col, alpha);
    }

    public void drawCursor(float baseX, float cursorY, float cursorH, float targetWidth, float alpha) {
        if (focusAnim <= 0.01F) {
            return;
        }
        if (!cursorInitialized) {
            cursorVisualX = targetWidth;
            cursorInitialized = true;
        } else {
            cursorVisualX = MathHelper.lerp(Math.min(1.0F, 24.0F * lastDt), cursorVisualX, targetWidth);
        }

        float activity = Math.max(typeAnim, deleteAnim);
        float breathe = (float) (0.55 + 0.45 * Math.cos(blinkTime * Math.PI * 2.0));
        float cursorAlpha = Math.max(breathe, activity) * focusAnim * alpha;
        if (cursorAlpha <= 0.01F) {
            return;
        }

        float extraH = 1.6F * typeAnim - 0.8F * deleteAnim;
        float w = 0.9F + 0.35F * activity;
        int col = ColorMath.interpolate(ColorMath.WHITE, UiColorUtils.getAccent(), 0.70F + 0.30F * typeAnim);
        if (deleteAnim > 0.01F) {
            col = ColorMath.interpolate(col, ColorMath.rgba(255, 110, 110, 255), deleteAnim * 0.6F);
        }

        Render2D.rect(baseX + cursorVisualX, cursorY - extraH * 0.5F, w, cursorH + extraH, ColorMath.withAlpha(col, cursorAlpha), w * 0.5F);
    }
}
