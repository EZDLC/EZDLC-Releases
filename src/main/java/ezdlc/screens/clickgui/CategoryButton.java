package ezdlc.screens.clickgui;

import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.screens.clickgui.GuiTextures;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

public class CategoryButton {

    private final ModuleCategory category;
    private final AnimationTimeline activeAnim = new AnimationTimeline();
    private final AnimationTimeline hoverAnim = new AnimationTimeline();

    private float x;
    private float y;
    private float width;
    private float height = 18.0F;

    public CategoryButton(ModuleCategory category) {
        this.category = category;
    }

    public ModuleCategory getCategory() {
        return category;
    }

    public void setBounds(float x, float y, float width, float height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }

    public void render(DrawContext context, float mouseX, float mouseY, boolean active, float alpha) {
        activeAnim.update();
        hoverAnim.update();

        boolean hovered = isMouseOver(mouseX, mouseY);
        activeAnim.animate(active ? 1.0 : 0.0, 0.4, active ? EasingFunctions.quartOut : EasingFunctions.quadIn);
        hoverAnim.animate(hovered ? 1.0 : 0.0, 0.15, EasingFunctions.quadOut);

        float activeProg = activeAnim.getValue();
        float hoverProg = hoverAnim.getValue();

        if (hoverProg > 0.001F && activeProg < 0.999F) {
            int hoverBg = ColorMath.withAlpha(ColorMath.rgba(255, 255, 255, 14), hoverProg * (1.0F - activeProg) * alpha);
            Render2D.rect(x, y, width, height, hoverBg, 5.0F);
        }

        if (activeProg > 0.001F) {
            float bgAlpha = (0.10F + 0.18F * activeProg) * activeProg * alpha;
            if (UiColorUtils.isGradient()) {
                Render2D.gradientRect(x, y, width, height, UiColorUtils.getGradient(bgAlpha, x, y, width, height), 5.0F);
                Render2D.gradientRect(x + 1.5F, y + 3.0F, 1.5F, height - 6.0F, UiColorUtils.getGradientV(activeProg * alpha, x, y, 1.5F, height), 1.0F);
            } else {
                int activeBg = ColorMath.withAlpha(UiColorUtils.getAccent(), bgAlpha);
                Render2D.rect(x, y, width, height, activeBg, 5.0F);
                int lineCol = ColorMath.withAlpha(UiColorUtils.getAccent(), activeProg * alpha);
                Render2D.rect(x + 1.5F, y + 3.0F, 1.5F, height - 6.0F, lineCol, 1.0F);
            }
        }

        Identifier catIcon = GuiTextures.categoryTex(category);
        int iconInactive = ColorMath.withAlpha(UiColorUtils.getTextSoft(), alpha);
        int iconActive = ColorMath.withAlpha(ColorMath.WHITE, alpha);
        int iconCol = ColorMath.interpolate(iconInactive, iconActive, activeProg);

        float iconW = 9.0F;
        float iconH = 9.0F;
        float iconX = x + 7.0F;
        if (category == ModuleCategory.WEAPONS) {
            iconW = 10.5F;
            iconH = 7.5F;
            iconX = x + 6.25F;
            float iconY = y + (height - iconH) / 2.0F;
            Render2D.textureLinear(catIcon, iconX, iconY, iconW, iconH, iconCol);
        } else if (category == ModuleCategory.MOVEMENT) {
            iconW = 12.0F;
            iconH = 12.0F;
            iconX = x + 5.5F;
            float iconY = y + (height - iconH) / 2.0F;
            Render2D.textureLinear(catIcon, iconX, iconY, iconW, iconH, iconCol);
        } else {
            float iconY = y + (height - iconH) / 2.0F;
            Render2D.textureLinear(catIcon, iconX, iconY, iconW, iconH, iconCol);
        }

        int textInactive = ColorMath.withAlpha(UiColorUtils.getTextSoft(), alpha);
        int textActive = ColorMath.withAlpha(ColorMath.WHITE, alpha);
        int textCol = ColorMath.interpolate(textInactive, textActive, activeProg);

        float textX = x + 20.0F;
        float textY = y + (height - 6.5F) / 2.0F;
        Fonts.INTER_MEDIUM.draw(category.getReadableName(), textX, textY, 6.5F, textCol);
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return button == 0 && isMouseOver(mouseX, mouseY);
    }

    public boolean isMouseOver(double mouseX, double mouseY) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
    }
}
