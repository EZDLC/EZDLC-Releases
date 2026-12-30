package ezdlc.screens.clickgui;

import ezdlc.modules.impl.misc.Settings;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.screens.hud.Notifications;
import ezdlc.util.string.KeyHelper;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;
import ezdlc.util.sounds.SoundManager;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.MathHelper;

public final class ModuleListEntry {

    public static final float ROW_HEIGHT = 22.0F;

    private final ModuleStructure module;
    private final ClickGui gui;

    private final AnimationTimeline toggleAnim = new AnimationTimeline();
    private final AnimationTimeline hoverAnim = new AnimationTimeline();
    private final AnimationTimeline gearHoverAnim = new AnimationTimeline();
    private final AnimationTimeline selectedAnim = new AnimationTimeline();
    private final AnimationTimeline safeBlockedAnim = new AnimationTimeline();
    private final AnimationTimeline warnHoverAnim = new AnimationTimeline();
    private final AnimationTimeline bindAnim = new AnimationTimeline();

    private float x;
    private float y;
    private float width;

    public ModuleListEntry(ModuleStructure module, ClickGui gui) {
        this.module = module;
        this.gui = gui;
        this.toggleAnim.setValue(module.isState() ? 1.0 : 0.0);
        boolean blocked = Settings.getInstance().getSafeMod().isValue() && !module.isWorkOnSafeMod();
        this.safeBlockedAnim.setValue(blocked ? 1.0 : 0.0);
        this.bindAnim.setValue(KeyHelper.hasBind(module.getKey(), module.getType()) ? 1.0 : 0.0);
    }

    public ModuleStructure getModule() {
        return module;
    }

    public float getX() {
        return x;
    }

    public float getY() {
        return y;
    }

    public float getWidth() {
        return width;
    }

    public boolean hasSettings() {
        return module.settings() != null && !module.settings().isEmpty();
    }

    public void render(DrawContext context, float x, float y, float width, float mouseX, float mouseY,
                       float alpha, CornerRadius radius, boolean isSelected) {
        this.x = x;
        this.y = y;
        this.width = width;

        boolean blockedBySafeMode = Settings.getInstance().getSafeMod().isValue() && !module.isWorkOnSafeMod();

        toggleAnim.update();
        hoverAnim.update();
        gearHoverAnim.update();
        selectedAnim.update();
        safeBlockedAnim.update();
        warnHoverAnim.update();

        boolean hovered = isMouseOver(mouseX, mouseY);
        boolean gearHovered = hasSettings() && isMouseOverGear(mouseX, mouseY);
        boolean warnHovered = blockedBySafeMode && isMouseOverWarn(mouseX, mouseY);

        toggleAnim.animate(module.isState() ? 1.0 : 0.0, 0.45, EasingFunctions.quartOut);
        hoverAnim.animate(hovered ? 1.0 : 0.0, 0.18, EasingFunctions.quadOut);
        gearHoverAnim.animate(gearHovered ? 1.0 : 0.0, 0.15, EasingFunctions.quadOut);
        selectedAnim.animate(isSelected ? 1.0 : 0.0, 0.25, EasingFunctions.expoOut);
        safeBlockedAnim.animate(blockedBySafeMode ? 1.0 : 0.0, 0.25, EasingFunctions.quadOut);
        warnHoverAnim.animate(warnHovered ? 1.0 : 0.0, 0.15, EasingFunctions.quadOut);

        float togProg = toggleAnim.getValue();
        float hovProg = hoverAnim.getValue();
        float gearHovProg = gearHoverAnim.getValue();
        float selProg = selectedAnim.getValue();
        float blockedProg = safeBlockedAnim.getValue();
        float warnHovProg = warnHoverAnim.getValue();

        if (selProg > 0.001F || hovProg > 0.001F) {
            float bgAlpha = (0.07F * hovProg * (1.0F - selProg) + (0.16F + 0.08F * togProg) * selProg) * alpha;
            if (UiColorUtils.isGradient()) {
                Render2D.gradientRect(x, y, width, ROW_HEIGHT,
                        UiColorUtils.getGradient(bgAlpha, x, y, width, ROW_HEIGHT),
                        radius.getTopLeft(), radius.getTopRight(), radius.getBottomRight(), radius.getBottomLeft());
            } else {
                int accent = UiColorUtils.getAccent();
                int bg = ColorMath.withAlpha(accent, bgAlpha);
                Render2D.rect(x, y, width, ROW_HEIGHT, bg,
                        radius.getTopLeft(), radius.getTopRight(), radius.getBottomRight(), radius.getBottomLeft());
            }

            int accent = UiColorUtils.getAccent();
            float borderAlpha = (0.14F * hovProg * (1.0F - selProg) + 0.32F * selProg) * alpha;
            int border = ColorMath.withAlpha(accent, borderAlpha);
            Render2D.outline(x, y, width, ROW_HEIGHT, 0.75F, border,
                    radius.getTopLeft(), radius.getTopRight(), radius.getBottomRight(), radius.getBottomLeft());
        }

        int textInactive = ColorMath.withAlpha(UiColorUtils.getTextSoft(), alpha);
        int textActive = ColorMath.withAlpha(ColorMath.WHITE, alpha);
        int textColor = ColorMath.interpolate(textInactive, textActive, Math.max(togProg, Math.max(hovProg * 0.7F, selProg)));

        float textX = x + 8.0F;
        float textY = y + (ROW_HEIGHT - 6.5F) / 2.0F - 0.5F;
        Fonts.INTER_MEDIUM.draw(module.getName(), textX, textY, 6.5F, textColor);

        boolean hasBind = KeyHelper.hasBind(module.getKey(), module.getType());
        bindAnim.animate(hasBind ? 1.0 : 0.0, 0.22, EasingFunctions.quadOut);
        bindAnim.update();
        float bindProg = bindAnim.getValue();

        if (bindProg > 0.001F) {
            float nameWidth = Fonts.INTER_MEDIUM.getWidth(module.getName(), 6.5F);
            String bindStr = KeyHelper.getBindName(module.getKey(), module.getType());
            float strW = Fonts.INTER_MEDIUM.getWidth(bindStr, 5.0F);

            float iconW = 6.0F;
            float iconH = 4.0F;
            float gap = 2.2F;
            float padLeft = 3.0F;
            float padRight = 3.5F;
            float badgeW = padLeft + iconW + gap + strW + padRight;
            float badgeH = 8.5F;

            float slideX = 3.0F * (1.0F - bindProg);
            float badgeX = textX + nameWidth + 5.0F + slideX;
            float badgeY = y + (ROW_HEIGHT - badgeH) / 2.0F;

            int bgCol = ColorMath.withAlpha(ColorMath.rgba(255, 255, 255, 8), alpha * bindProg);
            Render2D.rect(badgeX, badgeY, badgeW, badgeH, bgCol, 2.0F);

            int borderCol = ColorMath.withAlpha(ColorMath.rgba(255, 255, 255, 14), alpha * bindProg);
            Render2D.outline(badgeX, badgeY, badgeW, badgeH, 0.5F, borderCol, 2.0F);

            float iconX = badgeX + padLeft;
            float iconY = badgeY + (badgeH - iconH) / 2.0F;
            int iconCol = ColorMath.withAlpha(UiColorUtils.getTextMuted(), alpha * 0.60F * bindProg);

            Render2D.outline(iconX, iconY, iconW, iconH, 0.5F, iconCol, 1.2F);
            Render2D.rect(iconX + 1.3F, iconY + iconH - 1.2F, iconW - 2.6F, 0.5F, iconCol);
            Render2D.rect(iconX + 1.2F, iconY + 1.1F, 0.8F, 0.5F, iconCol);
            Render2D.rect(iconX + 2.6F, iconY + 1.1F, 0.8F, 0.5F, iconCol);
            Render2D.rect(iconX + 4.0F, iconY + 1.1F, 0.8F, 0.5F, iconCol);

            float strX = iconX + iconW + gap;
            float strY = badgeY + (badgeH - 5.0F) / 2.0F - 0.65F;
            int textCol = ColorMath.withAlpha(UiColorUtils.getTextMuted(), alpha * 0.70F * bindProg);
            Fonts.INTER_MEDIUM.draw(bindStr, strX, strY, 5.0F, textCol);
        }

        float switchW = SettingControlRenderer.SWITCH_WIDTH;
        float switchH = SettingControlRenderer.SWITCH_HEIGHT;
        float switchX = x + width - 8.0F - switchW;
        float switchY = y + (ROW_HEIGHT - switchH) / 2.0F;

        if (hasSettings()) {
            float gearSize = 13.0F;
            float gearX = switchX - gearSize - 5.0F;
            float gearY = y + (ROW_HEIGHT - gearSize) / 2.0F;

            float baseAlpha = 0.40F + 0.60F * gearHovProg;
            int normalGearCol = ColorMath.withAlpha(ColorMath.WHITE, baseAlpha * alpha);
            int hoverGearCol = ColorMath.interpolate(normalGearCol, ColorMath.withAlpha(UiColorUtils.getAccent(), alpha), 0.75F * gearHovProg);
            int activeGearCol = ColorMath.withAlpha(UiColorUtils.getAccent(), alpha);
            int gearCol = ColorMath.interpolate(hoverGearCol, activeGearCol, selProg);
            float iconSize = 8.5F;
            float iconX = gearX + (gearSize - Fonts.GUI_ICONS.getWidth("B", iconSize)) / 2.0F;
            float iconY = gearY + (gearSize - iconSize) / 2.0F + 0.15F;
            float gearAngle = selProg * 180.0F;
            Fonts.GUI_ICONS.draw("B", iconX, iconY, iconSize, gearCol, gearAngle);
        }

        if (blockedProg < 0.999F) {
            float switchAlpha = (1.0F - blockedProg) * alpha;
            SettingControlRenderer.renderSwitch(context, switchX, switchY, togProg, switchAlpha);
        }

        if (blockedProg > 0.001F) {
            float warnAlpha = blockedProg * alpha;
            float iconSize = 9.5F + 1.0F * warnHovProg;
            float iconX = switchX + (switchW - iconSize) / 2.0F;
            float iconY = switchY + (switchH - iconSize) / 2.0F;

            if (warnHovProg > 0.01F) {
                int glow = ColorMath.withAlpha(ColorMath.rgba(255, 190, 40, 255), 0.22F * warnHovProg * warnAlpha);
                Render2D.rect(switchX - 1.0F, switchY - 1.0F, switchW + 2.0F, switchH + 2.0F, glow, 3.5F);
            }

            int normalWarn = ColorMath.rgba(255, 185, 45, 255);
            int hoverWarn = ColorMath.rgba(255, 215, 80, 255);
            int warnCol = ColorMath.interpolate(normalWarn, hoverWarn, warnHovProg);
            Render2D.textureLinear(GuiTextures.IC_WARNING, iconX, iconY, iconSize, iconSize, ColorMath.withAlpha(warnCol, warnAlpha));
        }
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!isMouseOver(mouseX, mouseY)) {
            return false;
        }

        if (button == 0) {
            if (hasSettings() && isMouseOverGear(mouseX, mouseY)) {
                gui.openSettingsPanel(module, this);
                return true;
            }

            if (Settings.getInstance().getSafeMod().isValue() && !module.isWorkOnSafeMod()) {
                SoundManager.playSoundDirect(SoundManager.DENIED, 1, 1);
                Notifications.getInstance().addNotification("Turn off safe mode to turn on \"" + module.getName() + "\"", 2000);
                return true;
            }

            module.switchState();
            return true;
        } else if (button == 1) {
            if (hasSettings()) {
                gui.openSettingsPanel(module, this);
                return true;
            }
            return false;
        } else if (button == 2) {
            gui.openKeyPopup(module, mouseX, mouseY);
            return true;
        }

        return false;
    }

    public boolean isMouseOver(double mouseX, double mouseY) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + ROW_HEIGHT;
    }

    public boolean isMouseOverGear(double mouseX, double mouseY) {
        float switchW = SettingControlRenderer.SWITCH_WIDTH;
        float switchX = x + width - 8.0F - switchW;
        float gearSize = 13.0F;
        float gearX = switchX - gearSize - 5.0F;
        float gearY = y + (ROW_HEIGHT - gearSize) / 2.0F;
        return mouseX >= gearX - 1.5F && mouseX <= gearX + gearSize + 1.5F &&
               mouseY >= gearY - 1.5F && mouseY <= gearY + gearSize + 1.5F;
    }

    public boolean isMouseOverWarn(double mouseX, double mouseY) {
        float switchW = SettingControlRenderer.SWITCH_WIDTH;
        float switchH = SettingControlRenderer.SWITCH_HEIGHT;
        float switchX = x + width - 8.0F - switchW;
        float switchY = y + (ROW_HEIGHT - switchH) / 2.0F;
        return mouseX >= switchX - 2.0F && mouseX <= switchX + switchW + 2.0F &&
               mouseY >= switchY - 2.0F && mouseY <= switchY + switchH + 2.0F;
    }
}
