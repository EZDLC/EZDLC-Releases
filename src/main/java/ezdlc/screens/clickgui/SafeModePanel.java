package ezdlc.screens.clickgui;

import ezdlc.modules.impl.misc.Settings;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.UiScaleManager;
import ezdlc.util.render.font.Fonts;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.input.KeyInput;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

public final class SafeModePanel {

    public static final float PANEL_WIDTH = 144.0F;
    private static final float HEADER_HEIGHT = 22.0F;
    private static final float SAFE_ROW_HEIGHT = 18.0F;
    private static final float BASE_PANEL_HEIGHT = 79.0F;
    private static final float PREVIEW_EXTRA_HEIGHT = 12.0F;
    private static final String[] SCALE_PRESETS = {"75%", "100%", "125%", "150%"};

    private final AnimationTimeline openAnim = new AnimationTimeline();

    private float x;
    private float y;
    private float width = PANEL_WIDTH;
    private float height = BASE_PANEL_HEIGHT;

    private float switchAnim = 0.0F;
    private float switchHoverAnim = 0.0F;
    private float closeHoverAnim = 0.0F;
    private final float[] scaleBtnHover = new float[4];
    private final float[] scaleBtnActive = new float[4];

    private float getTargetPanelHeight() {
        return UiScaleManager.isPreviewActive()
                ? (BASE_PANEL_HEIGHT + PREVIEW_EXTRA_HEIGHT)
                : BASE_PANEL_HEIGHT;
    }

    public void open(float anchorX, float anchorY, float anchorW) {
        this.height = getTargetPanelHeight();
        reanchor(anchorX, anchorY, anchorW);

        BooleanSetting safeMod = Settings.getInstance().getSafeMod();
        this.switchAnim = safeMod.isValue() ? 1.0F : 0.0F;
        this.switchHoverAnim = 0.0F;
        this.closeHoverAnim = 0.0F;
        String currentScale = UiScaleManager.getActivePreset();
        for (int i = 0; i < SCALE_PRESETS.length; i++) {
            this.scaleBtnHover[i] = 0.0F;
            this.scaleBtnActive[i] = SCALE_PRESETS[i].equals(currentScale) ? 1.0F : 0.0F;
        }

        this.openAnim.setValue(0.0);
        this.openAnim.animate(1.0, 0.25, EasingFunctions.expoInOut);
    }

    public void reanchor(float anchorX, float anchorY, float anchorW) {
        this.height = getTargetPanelHeight();
        float screenW = Render2D.getFixedScaledWidth();
        float targetX = anchorX + anchorW + 6.0F;
        if (targetX + PANEL_WIDTH > screenW - 4.0F) {
            targetX = anchorX - PANEL_WIDTH - 6.0F;
        }
        this.x = GuiRenderUtils.clampScreenX(targetX, PANEL_WIDTH);
        this.y = GuiRenderUtils.clampScreenY(anchorY - this.height + 24.0F, this.height);
    }

    public void close() {
        this.openAnim.animate(0.0, 0.18, EasingFunctions.quadIn);
    }

    public boolean isOpen() {
        return this.openAnim.isRunning() || this.openAnim.getValue() > 0.001F;
    }

    public boolean isClosing() {
        return this.openAnim.isRunning() && this.openAnim.getTargetValue() <= 0.001;
    }

    public boolean isMouseOver(double mouseX, double mouseY) {
        return isOpen() && mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
    }

    public void render(DrawContext context, float mouseX, float mouseY, float delta, float alpha) {
        openAnim.update();
        float animProgress = openAnim.getValue();
        float animAlpha = animProgress * alpha;
        if (animAlpha <= 0.001F) {
            return;
        }

        float targetH = getTargetPanelHeight();
        if (Math.abs(this.height - targetH) > 0.1F) {
            this.height = targetH;
        }

        BooleanSetting safeMod = Settings.getInstance().getSafeMod();
        float targetSwitch = safeMod.isValue() ? 1.0F : 0.0F;
        switchAnim = MathHelper.lerp(0.22F, switchAnim, targetSwitch);
        if (Math.abs(switchAnim - targetSwitch) < 0.001F) {
            switchAnim = targetSwitch;
        }

        float dt = Math.min(0.05F, delta);
        float contentX = x + 8.0F;
        float contentY = y + HEADER_HEIGHT + 3.0F;
        float contentW = width - 16.0F;
        float safeRowH = SAFE_ROW_HEIGHT;
        float boxX = contentX - 3.5F;
        float boxW = contentW + 7.0F;
        float boxY = contentY - 1.0F;
        float boxH = safeRowH + 2.0F;

        boolean hoveredSwitch = mouseX >= boxX && mouseX <= boxX + boxW && mouseY >= boxY && mouseY <= boxY + boxH;
        switchHoverAnim = MathHelper.lerp(14.0F * dt, switchHoverAnim, hoveredSwitch ? 1.0F : 0.0F);
        if (Math.abs(switchHoverAnim - (hoveredSwitch ? 1.0F : 0.0F)) < 0.001F) {
            switchHoverAnim = hoveredSwitch ? 1.0F : 0.0F;
        }

        boolean closeHovered = mouseX >= x + width - 18.0F && mouseX <= x + width - 4.0F && mouseY >= y && mouseY <= y + HEADER_HEIGHT;
        closeHoverAnim = MathHelper.lerp(14.0F * dt, closeHoverAnim, closeHovered ? 1.0F : 0.0F);

        float cx = x + width / 2.0F;
        float cy = y + height / 2.0F;
        float scale = 0.88F + 0.12F * animProgress;

        context.getMatrices().pushMatrix();
        context.getMatrices().translate(cx, cy);
        context.getMatrices().scale(scale, scale);
        context.getMatrices().translate(-cx, -cy);

        int shadow = ColorMath.rgba(0, 0, 0, Math.round(90 * animAlpha));
        Render2D.shadow(x, y, width, height, 8.0F, 16.0F, shadow);

        if (animAlpha > 0.05F) {
            Render2D.blur(x, y, width, height, 34.0F * animAlpha, 8.0F, ColorMath.rgba(0, 0, 0, 0));
        }

        int bg = ColorMath.withAlpha(ColorMath.rgba(8, 10, 15, 174), animAlpha);
        Render2D.rect(x, y, width, height, bg, 8.0F);

        int border = ColorMath.withAlpha(ColorMath.rgba(35, 45, 65, 140), animAlpha);
        Render2D.outline(x, y, width, height, 0.75F, border, 8.0F);
        GuiRenderUtils.drawTopInnerHighlight(x, y, width, animAlpha, 8.0F);

        int titleCol = ColorMath.withAlpha(ColorMath.WHITE, animAlpha);
        Fonts.INTER_BOLD.draw("Profile & Menu", x + 8.0F, y + 6.0F, 7.2F, titleCol);

        int closeCol = ColorMath.interpolate(UiColorUtils.getTextMuted(), ColorMath.WHITE, closeHoverAnim);
        Fonts.INTER_MEDIUM.draw("x", x + width - 14.0F, y + 5.5F, 7.0F, ColorMath.withAlpha(closeCol, animAlpha));

        GuiRenderUtils.drawSeparator(context, x + 6.0F, y + HEADER_HEIGHT, width - 12.0F, animAlpha);

        if (switchHoverAnim > 0.01F) {
            int accent = UiColorUtils.getAccent();
            int hovBg = ColorMath.withAlpha(accent, 0.06F * switchHoverAnim * animAlpha);
            Render2D.rect(boxX, boxY, boxW, boxH, hovBg, 4.0F);
            int hovBorder = ColorMath.withAlpha(accent, 0.16F * switchHoverAnim * animAlpha);
            Render2D.outline(boxX, boxY, boxW, boxH, 0.75F, hovBorder, 4.0F);
        }

        int labelCol = ColorMath.interpolate(UiColorUtils.getTextSoft(), ColorMath.WHITE, Math.max(switchAnim, switchHoverAnim));
        Fonts.INTER_MEDIUM.draw(safeMod.getName(), contentX, contentY + 1.5F, 6.5F, ColorMath.withAlpha(labelCol, animAlpha));

        int descCol = ColorMath.withAlpha(UiColorUtils.getTextMuted(), animAlpha);
        Fonts.INTER_REGULAR.draw("Bypasses & safety checks", contentX, contentY + 10.5F, 5.0F, descCol);

        float switchW = SettingControlRenderer.SWITCH_WIDTH;
        float switchH = SettingControlRenderer.SWITCH_HEIGHT;
        float switchX = contentX + contentW - switchW;
        float switchY = boxY + (boxH - switchH) / 2.0F;
        SettingControlRenderer.renderSwitch(context, switchX, switchY, switchAnim, switchHoverAnim, animAlpha);

        float sep2Y = contentY + safeRowH + 3.0F;
        GuiRenderUtils.drawSeparator(context, x + 6.0F, sep2Y, width - 12.0F, animAlpha);

        float scaleLabelY = sep2Y + 4.5F;
        Fonts.INTER_MEDIUM.draw("UI Size", contentX, scaleLabelY, 5.8F, ColorMath.withAlpha(UiColorUtils.getTextSoft(), animAlpha));

        float btnY = scaleLabelY + 9.5F;
        float btnH = 14.0F;
        float gap = 3.0F;
        float btnW = (contentW - gap * 3.0F) / 4.0F;
        String currentScale = UiScaleManager.getActivePreset();
        int accent = UiColorUtils.getAccent();

        for (int i = 0; i < SCALE_PRESETS.length; i++) {
            float bx = contentX + i * (btnW + gap);
            boolean hov = mouseX >= bx && mouseX <= bx + btnW && mouseY >= btnY && mouseY <= btnY + btnH;
            boolean active = SCALE_PRESETS[i].equals(currentScale);
            scaleBtnHover[i] = MathHelper.lerp(14.0F * dt, scaleBtnHover[i], hov ? 1.0F : 0.0F);
            scaleBtnActive[i] = MathHelper.lerp(14.0F * dt, scaleBtnActive[i], active ? 1.0F : 0.0F);

            int btnBg = ColorMath.withAlpha(ColorMath.interpolate(
                    ColorMath.interpolate(ColorMath.rgba(16, 21, 32, 220), ColorMath.rgba(26, 33, 48, 240), scaleBtnHover[i]),
                    ColorMath.withAlpha(accent, 0.28F), scaleBtnActive[i]), animAlpha);
            Render2D.rect(bx, btnY, btnW, btnH, btnBg, 3.5F);

            int btnBorder = ColorMath.withAlpha(ColorMath.interpolate(
                    ColorMath.interpolate(UiColorUtils.getCardBorder(), accent, scaleBtnHover[i] * 0.45F),
                    accent, scaleBtnActive[i] * 0.85F), animAlpha);
            Render2D.outline(bx, btnY, btnW, btnH, 0.7F, btnBorder, 3.5F);

            int btnTextCol = ColorMath.withAlpha(ColorMath.interpolate(UiColorUtils.getTextSoft(), ColorMath.WHITE, Math.max(scaleBtnActive[i], scaleBtnHover[i] * 0.7F)), animAlpha);
            float tw = Fonts.INTER_MEDIUM.getWidth(SCALE_PRESETS[i], 5.2F);
            Fonts.INTER_MEDIUM.draw(SCALE_PRESETS[i], bx + (btnW - tw) / 2.0F, btnY + (btnH - 5.2F) / 2.0F - 0.3F, 5.2F, btnTextCol);
        }

        if (UiScaleManager.isPreviewActive()) {
            String hint = "Enter: keep (" + UiScaleManager.getRemainingSeconds() + "s) · Esc: revert";
            float hintSize = 4.8F;
            float hw = Fonts.INTER_MEDIUM.getWidth(hint, hintSize);
            Fonts.INTER_MEDIUM.draw(hint, x + (width - hw) / 2.0F, btnY + btnH + 4.5F, hintSize, ColorMath.withAlpha(accent, animAlpha));
        }

        context.getMatrices().popMatrix();
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!isOpen()) {
            return false;
        }

        if (!isMouseOver(mouseX, mouseY)) {
            close();
            return false;
        }

        if (mouseY <= y + HEADER_HEIGHT) {
            if (mouseX >= x + width - 18.0F && mouseX <= x + width - 4.0F) {
                close();
                return true;
            }
            return true;
        }

        float contentX = x + 8.0F;
        float contentY = y + HEADER_HEIGHT + 3.0F;
        float contentW = width - 16.0F;
        float safeRowH = SAFE_ROW_HEIGHT;
        float boxX = contentX - 3.5F;
        float boxW = contentW + 7.0F;
        float boxY = contentY - 1.0F;
        float boxH = safeRowH + 2.0F;

        if (mouseX >= boxX && mouseX <= boxX + boxW && mouseY >= boxY && mouseY <= boxY + boxH) {
            BooleanSetting safeMod = Settings.getInstance().getSafeMod();
            boolean nextVal = !safeMod.isValue();
            safeMod.setValue(nextVal);
            Settings.getInstance().onSafeModeChanged(nextVal);
            return true;
        }

        float sep2Y = contentY + safeRowH + 3.0F;
        float btnY = sep2Y + 14.0F;
        float btnH = 14.0F;
        float gap = 3.0F;
        float btnW = (contentW - gap * 3.0F) / 4.0F;
        for (int i = 0; i < SCALE_PRESETS.length; i++) {
            float bx = contentX + i * (btnW + gap);
            if (mouseX >= bx && mouseX <= bx + btnW && mouseY >= btnY && mouseY <= btnY + btnH) {
                UiScaleManager.startPreview(SCALE_PRESETS[i]);
                return true;
            }
        }

        return true;
    }

    public boolean keyPressed(KeyInput input) {
        if (!isOpen()) {
            return false;
        }
        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        return false;
    }
}
