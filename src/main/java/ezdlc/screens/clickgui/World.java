package ezdlc.screens.clickgui;

import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;
import net.minecraft.client.gui.DrawContext;

import java.util.ArrayList;
import java.util.List;

public final class World {

    public enum WorldMode {
        PLAYER("Player"),
        WORLD("World");

        private final String label;

        WorldMode(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    private final ClickGui gui;
    private final List<CategoryButton> categoryButtons = new ArrayList<>();
    private ModuleCategory currentCategory = ModuleCategory.RAGE;
    private WorldMode worldMode = WorldMode.PLAYER;

    private final AnimationTimeline visualExpandAnim = new AnimationTimeline();
    private final AnimationTimeline modeToggleAnim = new AnimationTimeline();
    private final UiAnimationState scrollState = new UiAnimationState().setAutoHide(true);

    private float submodeX;
    private float submodeY;
    private float submodeW;
    private float submodeH;
    private float lastListX;
    private float lastListY;
    private float lastListW;
    private float lastListH;

    public World(ClickGui gui) {
        this.gui = gui;
        for (ModuleCategory cat : ModuleCategory.values()) {
            this.categoryButtons.add(new CategoryButton(cat));
        }
    }

    public ModuleCategory getCategory() {
        return currentCategory;
    }

    public void setCategory(ModuleCategory category) {
        if (category != null && category != this.currentCategory) {
            ModuleCategory old = this.currentCategory;
            this.currentCategory = category;
            this.gui.onCategoryChanged(old, category);
        }
    }

    public WorldMode getWorldMode() {
        return worldMode;
    }

    public void setWorldMode(WorldMode mode) {
        if (mode != null && mode != this.worldMode) {
            this.worldMode = mode;
            this.modeToggleAnim.animate(mode == WorldMode.PLAYER ? 0.0 : 1.0, 0.25, EasingFunctions.quadOut);
            this.gui.onWorldModeChanged(mode);
        }
    }

    public void render(DrawContext context, float mouseX, float mouseY, float delta,
                       float x, float y, float width, float height, float alpha) {
        visualExpandAnim.update();
        modeToggleAnim.update();

        boolean isVisuals = (currentCategory == ModuleCategory.RENDER);
        visualExpandAnim.animate(isVisuals ? 1.0 : 0.0, 0.3, isVisuals ? EasingFunctions.quartOut : EasingFunctions.quadIn);

        int titleCol = ColorMath.withAlpha(UiColorUtils.getTextMuted(), 0.65F * alpha);
        Fonts.INTER_SEMIBOLD.draw("Categories", x + 3.0F, y + 2.0F, 6.5F, titleCol);

        float listY = y + 12.0F;
        float listH = Math.max(20.0F, height - 12.0F);
        this.lastListX = x;
        this.lastListY = listY;
        this.lastListW = width;
        this.lastListH = listH;

        float expandProgress = visualExpandAnim.getValue();
        int count = categoryButtons.size();
        float sepTotal = 14.0F;
        float defaultBtnH = 16.5F;
        float defaultGap = 2.0F;
        float neededNormal = count * defaultBtnH + (count - 1) * defaultGap + sepTotal + (14.0F + defaultGap) * expandProgress;
        float scale = neededNormal > listH ? Math.max(0.76F, listH / neededNormal) : 1.0F;
        float btnH = defaultBtnH * scale;
        float gap = defaultGap * scale;
        float sepPadTop = 2.0F * scale;
        float sepPadBot = 5.0F * scale;
        float subModeH = 14.0F * scale;

        float totalContentH = count * btnH + (count - 1) * gap + (sepPadTop + sepPadBot) * 2.0F + (subModeH + gap) * expandProgress;
        scrollState.update(totalContentH, listH);
        float scrollOffset = scrollState.getScroll();

        boolean scissored = ScissorStackUtils.push(context, x - 2.0F, listY - 1.0F, width + 4.0F, listH + 2.0F);
        float curY = listY + scrollOffset;

        for (CategoryButton btn : categoryButtons) {
            if (btn.getCategory() == ModuleCategory.WEAPONS || btn.getCategory() == ModuleCategory.SKINCHANGER) {
                curY += sepPadTop;
                GuiRenderUtils.drawSeparator(context, x, curY, width, 0.45F * alpha);
                curY += sepPadBot;
            }

            float clampedMouseX = (mouseY >= listY && mouseY <= listY + listH) ? mouseX : -9999.0F;
            float clampedMouseY = (mouseY >= listY && mouseY <= listY + listH) ? mouseY : -9999.0F;
            btn.setBounds(x, curY, width, btnH);
            btn.render(context, clampedMouseX, clampedMouseY, btn.getCategory() == currentCategory, alpha);
            curY += btnH + gap;

            if (btn.getCategory() == ModuleCategory.RENDER && expandProgress > 0.001F) {
                float subW = width - 6.0F;
                float subH = subModeH * expandProgress;
                float subX = x + 3.0F;
                float submodeCurY = curY;

                this.submodeX = subX;
                this.submodeY = submodeCurY;
                this.submodeW = subW;
                this.submodeH = subModeH;

                if (subH > 1.0F && ScissorStackUtils.push(context, subX, submodeCurY, subW, subH)) {
                    renderSubmodeSelector(context, clampedMouseX, clampedMouseY, subX, submodeCurY, subW, subModeH, alpha * expandProgress);
                    ScissorStackUtils.pop(context);
                }
                curY += (subModeH + gap) * expandProgress;
            }
        }

        if (scissored) {
            GuiRenderUtils.drawScrollFade(x - 2.0F, listY - 1.0F, width + 4.0F, listH + 2.0F,
                    scrollOffset, scrollState.getMinScroll(), alpha, UiColorUtils.getWindowBackground());
            ScissorStackUtils.pop(context);
        }
    }

    private void renderSubmodeSelector(DrawContext context, float mouseX, float mouseY,
                                       float x, float y, float width, float height, float alpha) {
        int trackBg = ColorMath.withAlpha(ColorMath.rgba(20, 24, 34, 255), alpha);
        Render2D.rect(x, y, width, height, trackBg, 4.0F);

        float halfW = (width - 2.0F) / 2.0F;
        float pillX = x + 1.0F + (float) modeToggleAnim.getValue() * halfW;
        float pillY = y + 1.0F;
        float pillH = height - 2.0F;

        if (UiColorUtils.isGradient()) {
            Render2D.gradientRect(pillX, pillY, halfW, pillH, UiColorUtils.getGradient(0.28F * alpha, pillX, pillY, halfW, pillH), 3.0F);
            int[] outlineGrad = UiColorUtils.getGradient(alpha, pillX, pillY, halfW, pillH);
            int c1 = outlineGrad[0];
            int c2 = outlineGrad[1];
            int cMid = ColorMath.interpolate(c1, c2, 0.5F);
            int[] outline8 = {c1, c1, c1, cMid, c2, c2, c2, cMid};
            Render2D.gradientOutline(pillX, pillY, halfW, pillH, 0.6F, outline8, 3.0F);
        } else {
            int pillBg = ColorMath.withAlpha(UiColorUtils.getAccent(), 0.28F * alpha);
            Render2D.rect(pillX, pillY, halfW, pillH, pillBg, 3.0F);
            Render2D.outline(pillX, pillY, halfW, pillH, 0.6F, ColorMath.withAlpha(UiColorUtils.getAccent(), alpha), 3.0F);
        }

        float fontS = 6.0F;
        float modeProg = (float) modeToggleAnim.getValue();
        int pTextCol = ColorMath.interpolate(UiColorUtils.getTextMuted(), ColorMath.WHITE, 1.0F - modeProg);
        int wTextCol = ColorMath.interpolate(UiColorUtils.getTextMuted(), ColorMath.WHITE, modeProg);
        int pCol = ColorMath.withAlpha(pTextCol, alpha);
        int wCol = ColorMath.withAlpha(wTextCol, alpha);

        float pW = Fonts.INTER_MEDIUM.getWidth("Player", fontS);
        float wW = Fonts.INTER_MEDIUM.getWidth("World", fontS);

        Fonts.INTER_MEDIUM.draw("Player", x + 1.0F + (halfW - pW) / 2.0F, y + (height - fontS) / 2.0F - 0.5F, fontS, pCol);
        Fonts.INTER_MEDIUM.draw("World", x + 1.0F + halfW + (halfW - wW) / 2.0F, y + (height - fontS) / 2.0F - 0.5F, fontS, wCol);
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        if (mouseX >= lastListX - 2.0F && mouseX <= lastListX + lastListW + 2.0F
                && mouseY >= lastListY - 1.0F && mouseY <= lastListY + lastListH + 1.0F) {
            scrollState.scroll(amount);
            return true;
        }
        return false;
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return false;
        }
        if (mouseY < lastListY || mouseY > lastListY + lastListH) {
            return false;
        }

        if (currentCategory == ModuleCategory.RENDER && visualExpandAnim.getValue() > 0.5F) {
            if (mouseX >= submodeX && mouseX <= submodeX + submodeW && mouseY >= submodeY && mouseY <= submodeY + submodeH) {
                float halfW = submodeW / 2.0F;
                if (mouseX < submodeX + halfW) {
                    setWorldMode(WorldMode.PLAYER);
                } else {
                    setWorldMode(WorldMode.WORLD);
                }
                return true;
            }
        }

        for (CategoryButton btn : categoryButtons) {
            if (btn.mouseClicked(mouseX, mouseY, button)) {
                setCategory(btn.getCategory());
                return true;
            }
        }
        return false;
    }
}
