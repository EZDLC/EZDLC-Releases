package ezdlc.screens.clickgui.newgui;

import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.setting.SettingComponentAdder;
import ezdlc.screens.clickgui.debug.ClickGuiClickDebug;
import ezdlc.screens.clickgui.impl.settingsrender.CheckboxComponent;
import ezdlc.screens.clickgui.impl.settingsrender.ColorComponent;
import ezdlc.screens.clickgui.impl.settingsrender.MultiSelectComponent;
import ezdlc.screens.clickgui.impl.settingsrender.SelectComponent;
import ezdlc.screens.clickgui.impl.settingsrender.SliderComponent;
import ezdlc.util.interfaces.AbstractSettingComponent;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.shader.Scissor;
import ezdlc.util.render.font.Fonts;
import net.minecraft.client.gui.DrawContext;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class SettingsPanel {

    private static final float ROW_H = 16f;
    private static final float ROW_GAP = 3f;
    private static final float HEADER_H = 28f;
    private static final float CONTENT_PAD_TOP = 6f;
    private static final float CLIP_BOTTOM_TRIM = 4f;
    private static final float SCROLLBAR_WIDTH = 4f;
    private static final float SCROLLBAR_PADDING = 2f;

    private ModuleStructure selected = null;
    private List<AbstractSettingComponent> components = new ArrayList<>();

    private final Map<AbstractSettingComponent, Float> entry = new HashMap<>();
    private final Map<AbstractSettingComponent, Float> visAnim = new HashMap<>();

    private double scroll = 0.0;
    private double scrollTarget = 0.0;
    private float topFade = 0f;
    private float bottomFade = 0f;

    private boolean draggingScrollbar = false;
    private float dragStartY = 0f;
    private double dragStartScroll = 0.0;

    public void select(ModuleStructure m) {
        if (m == selected) return;
        selected = m;
        components.clear();
        entry.clear();
        visAnim.clear();
        scroll = 0;
        scrollTarget = 0;
        if (m != null) {
            new SettingComponentAdder().addSettingComponent(m.settings(), components);
        }
    }

    public ModuleStructure getSelected() { return selected; }
    public List<AbstractSettingComponent> getComponents() { return components; }

    public void tick(float dt, float panelH) {
        for (AbstractSettingComponent c : components) {
            float tgt = c.getSetting().isVisible() ? 1f : 0f;
            float currentVis = visAnim.getOrDefault(c, tgt);
            float speed = tgt > currentVis ? 4.5f : 9f;
            entry.put(c, Theme.approach(entry.getOrDefault(c, tgt), tgt, dt, speed));
            visAnim.put(c, Theme.approach(currentVis, tgt, dt, speed));
        }

        scroll = scroll + (scrollTarget - scroll) * Math.min(1f, dt * 15f);

        float visibleH = panelH - HEADER_H - CLIP_BOTTOM_TRIM;
        float totalH = totalHeight();
        float maxScroll = Math.max(0, totalH + CONTENT_PAD_TOP - visibleH);

        if (scrollTarget < -maxScroll) scrollTarget = -maxScroll;
        if (scrollTarget > 0) scrollTarget = 0;

        topFade = (float) Math.min(1.0, -scroll / 15.0);
        bottomFade = (float) Math.min(1.0, Math.max(0.0, (maxScroll + scroll) / 15.0));
    }

    public void render(DrawContext ctx, float x, float y, float w, float h,
                       float mouseX, float mouseY, float delta, int guiScale, float alpha) {

        Render2D.rect(x, y, w, h, Theme.withAlpha(Theme.SURFACE_INNER, alpha * 0.55f), 10f);
        Render2D.outline(x, y, w, h, 0.6f, Theme.withAlpha(Theme.OUTLINE_SOFT, alpha), 10f);

        Fonts.BOLD.draw("SETTINGS", x + 8f, y - 11f, 5f, Theme.withAlpha(Theme.TEXT_MUTED, alpha));

        if (selected == null) {
            String msg = "Выберите модуль";
            float mw = Fonts.BOLD.getWidth(msg, 7f);
            Fonts.BOLD.draw(msg, x + (w - mw) / 2f, y + (h - 7f) / 2f, 7f, Theme.withAlpha(Theme.TEXT_MUTED, alpha));
            return;
        }

        Fonts.BOLD.draw(selected.getName(), x + 12f, y + 8f, 8f, Theme.withAlpha(Theme.TEXT_PRIMARY, alpha));

        String desc = selected.getDescription();
        if (desc != null && !desc.isEmpty()) {
            float nameW = Fonts.BOLD.getWidth(selected.getName(), 8f);
            float descX = x + 12f + nameW + 6f;
            float availW = (x + w - 24f) - descX;
            String d = desc;
            while (d.length() > 0 && Fonts.BOLD.getWidth(d, 5f) > availW) {
                d = d.substring(0, d.length() - 1);
            }
            if (d.length() < desc.length()) {
                while (d.length() > 0 && Fonts.BOLD.getWidth(d + "…", 5f) > availW) {
                    d = d.substring(0, d.length() - 1);
                }
                d = d + "…";
            }
            Fonts.BOLD.draw(d, descX, y + 10f, 5f, Theme.withAlpha(Theme.TEXT_SECONDARY, alpha));
        }

        int toggleColor = selected.isState() ? Theme.ACCENT : Theme.TEXT_MUTED;
        float dotX = x + w - 18f;
        float dotY = y + 8f;
        Render2D.rect(dotX, dotY, 8f, 8f, Theme.withAlpha(toggleColor, alpha), 4f);
        if (selected.isState()) {
            Render2D.rect(dotX - 2f, dotY - 2f, 12f, 12f, Theme.withAlpha(Theme.ACCENT_GLOW, alpha * 0.7f), 6f);
            Render2D.rect(dotX, dotY, 8f, 8f, Theme.withAlpha(Theme.ACCENT, alpha), 4f);
        }

        Render2D.rect(x + 10f, y + HEADER_H - 4f, w - 20f, 0.5f, Theme.withAlpha(Theme.OUTLINE_SOFT, alpha), 0);

        float clipX = x + 4f;
        float clipY = y + HEADER_H - 2f;
        float clipW = w - 8f;
        float clipH = h - HEADER_H - CLIP_BOTTOM_TRIM;

        Scissor.enable(clipX, clipY, clipW, clipH, guiScale);

        float posY = clipY + CONTENT_PAD_TOP + (float) scroll;
        float visibleTop = clipY;
        float visibleBottom = clipY + clipH;

        boolean any = false;
        for (AbstractSettingComponent c : components) {
            float heightAnim = visAnim.getOrDefault(c, c.getSetting().isVisible() ? 1f : 0f);
            if (heightAnim <= 0.001f) continue;
            any = true;

            float baseH = componentHeight(c);
            float animH = baseH * heightAnim;

            if (posY + animH >= visibleTop && posY <= visibleBottom) {
                float ea = entry.getOrDefault(c, 1f);
                float calpha = alpha * heightAnim * ea;

                c.position(x + 12f, posY);
                c.size(w - 24f, ROW_H);
                c.setAlphaMultiplier(calpha);

                float itemTop = Math.max(posY, visibleTop);
                float itemBottom = Math.min(posY + animH, visibleBottom);
                float itemH = itemBottom - itemTop;
                if (itemH > 0.5f && calpha > 0.01f) {
                    Scissor.enable(clipX, itemTop, clipW, itemH, guiScale);
                    ctx.getMatrices().pushMatrix();
                    c.render(ctx, (int) mouseX, (int) mouseY, delta);
                    ctx.getMatrices().popMatrix();
                    Scissor.disable();
                }
            }

            posY += animH + ROW_GAP * heightAnim;
        }

        Scissor.disable();

        if (!any) {
            String msg = "This module has no settings";
            float mw = Fonts.BOLD.getWidth(msg, 6f);
            Fonts.BOLD.draw(msg, x + (w - mw) / 2f, y + HEADER_H + (h - HEADER_H) / 2f - 20f, 6f, Theme.withAlpha(Theme.TEXT_MUTED, alpha));
        }

        renderScrollFade(clipX, clipY, clipW, clipH, topFade * alpha, bottomFade * alpha);

        renderScrollbar(x, y, w, h, alpha);
    }

    private void renderScrollFade(float x, float y, float w, float h, float topA, float bottomA) {
        int size = 14;
        if (topA > 0.01f) {
            for (int i = 0; i < size; i++) {
                float a = 40f * topA * (1f - i / (float) size);
                Render2D.rect(x + 1, y + i, w - 2, 1, Theme.withAlpha(Theme.PANEL_BOT, a / 255f), 0);
            }
        }
        if (bottomA > 0.01f) {
            for (int i = 0; i < size; i++) {
                float a = 40f * bottomA * (i / (float) size);
                Render2D.rect(x + 1, y + h - size + i, w - 2, 1, Theme.withAlpha(Theme.PANEL_BOT, a / 255f), 0);
            }
        }
    }

    public float totalHeight() {
        float total = 0;
        int visibleCount = 0;
        for (AbstractSettingComponent c : components) {
            float heightAnim = visAnim.getOrDefault(c, c.getSetting().isVisible() ? 1f : 0f);
            if (heightAnim <= 0.001f) continue;
            total += (componentHeight(c) + ROW_GAP) * heightAnim;
            visibleCount++;
        }

        if (visibleCount > 0) total -= ROW_GAP;
        return total;
    }

    private float componentHeight(AbstractSettingComponent c) {
        if (c instanceof SelectComponent sc) return sc.getTotalHeight();
        if (c instanceof MultiSelectComponent mc) return mc.getTotalHeight();
        if (c instanceof ColorComponent cc) return cc.getTotalHeight();
        if (c instanceof SliderComponent) {
            return SliderComponent.TRACK_Y_OFFSET + SliderComponent.TRACK_HEIGHT;
        }
        return ROW_H;
    }

    public void handleScroll(double vertical) {
        scrollTarget += vertical * 22.0;
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button, float panelX, float panelY, float panelW, float panelH) {
        if (button != 0) return false;

        float visibleH = panelH - HEADER_H - CLIP_BOTTOM_TRIM;
        float totalH = totalHeight();
        float maxScroll = Math.max(0, totalH + CONTENT_PAD_TOP - visibleH);

        if (maxScroll <= 0) return false;

        float scrollbarX = panelX + panelW - SCROLLBAR_WIDTH - SCROLLBAR_PADDING;
        float scrollbarY = panelY + HEADER_H;
        float scrollbarH = visibleH;

        float thumbH = Math.max(20f, scrollbarH * (visibleH / (totalH + CONTENT_PAD_TOP)));
        float thumbY = scrollbarY + (float) ((-scroll / maxScroll) * (scrollbarH - thumbH));

        if (mouseX >= scrollbarX && mouseX <= scrollbarX + SCROLLBAR_WIDTH &&
                mouseY >= thumbY && mouseY <= thumbY + thumbH) {
            draggingScrollbar = true;
            dragStartY = (float) mouseY;
            dragStartScroll = scrollTarget;
            return true;
        }

        return false;
    }

    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && draggingScrollbar) {
            draggingScrollbar = false;
            return true;
        }
        return false;
    }

    public boolean mouseDragged(double mouseX, double mouseY, int button, float panelX, float panelY, float panelW, float panelH) {
        if (!draggingScrollbar || button != 0) return false;

        float visibleH = panelH - HEADER_H - CLIP_BOTTOM_TRIM;
        float totalH = totalHeight();
        float maxScroll = Math.max(0, totalH + CONTENT_PAD_TOP - visibleH);

        if (maxScroll <= 0) return false;

        float scrollbarH = visibleH;
        float thumbH = Math.max(20f, scrollbarH * (visibleH / (totalH + CONTENT_PAD_TOP)));
        float trackHeight = scrollbarH - thumbH;

        float deltaY = (float) (mouseY - dragStartY);
        double scrollDelta = (deltaY / trackHeight) * maxScroll;
        scrollTarget = dragStartScroll - scrollDelta;

        if (scrollTarget < -maxScroll) scrollTarget = -maxScroll;
        if (scrollTarget > 0) scrollTarget = 0;

        return true;
    }

    private void renderScrollbar(float x, float y, float w, float h, float alpha) {
        float visibleH = h - HEADER_H - CLIP_BOTTOM_TRIM;
        float totalH = totalHeight();
        float maxScroll = Math.max(0, totalH + CONTENT_PAD_TOP - visibleH);

        if (maxScroll <= 0 || selected == null) return;

        float scrollbarX = x + w - SCROLLBAR_WIDTH - SCROLLBAR_PADDING;
        float scrollbarY = y + HEADER_H;
        float scrollbarH = visibleH;

        float thumbH = Math.max(20f, scrollbarH * (visibleH / (totalH + CONTENT_PAD_TOP)));
        float thumbY = scrollbarY + (float) ((-scroll / maxScroll) * (scrollbarH - thumbH));

        Render2D.rect(scrollbarX, scrollbarY, SCROLLBAR_WIDTH, scrollbarH, Theme.withAlpha(Theme.SURFACE_1, alpha * 0.5f), 2f);

        int thumbColor = draggingScrollbar ? Theme.ACCENT : Theme.OUTLINE_SOFT;
        float thumbAlpha = draggingScrollbar ? alpha : alpha * 0.6f;
        Render2D.rect(scrollbarX, thumbY, SCROLLBAR_WIDTH, thumbH, Theme.withAlpha(thumbColor, thumbAlpha), 2f);
    }

    public float headerHeight() { return HEADER_H; }

    public boolean routeComponentClicks(double mouseX, double mouseY, int button) {
        for (AbstractSettingComponent c : components) {
            if (!c.getSetting().isVisible()) continue;

            if (c instanceof SelectComponent sc) {
                if (sc.handlePointerClick(mouseX, mouseY, button)) return true;
                continue;
            }
            if (c instanceof CheckboxComponent cc) {
                if (cc.handlePointerClick(mouseX, mouseY, button)) return true;
                continue;
            }
            if (c instanceof SliderComponent sl) {
                if (sl.handlePointerClick(mouseX, mouseY, button)) return true;
                continue;
            }
            if (c.mouseClicked(mouseX, mouseY, button)) return true;
        }
        return false;
    }

    public boolean routeComponentRelease(double mouseX, double mouseY, int button) {
        for (AbstractSettingComponent c : components) {
            if (!c.getSetting().isVisible()) continue;
            if (c instanceof SliderComponent sl && sl.handlePointerRelease(mouseX, mouseY, button)) {
                return true;
            }
            if (c.mouseReleased(mouseX, mouseY, button)) return true;
        }
        return false;
    }

    public boolean routeComponentDrag(double mouseX, double mouseY, int button) {
        for (AbstractSettingComponent c : components) {
            if (!c.getSetting().isVisible()) continue;
            if (c instanceof SliderComponent sl && sl.handlePointerDrag(mouseX, mouseY, button)) {
                return true;
            }
            if (c.mouseDragged(mouseX, mouseY, button, 0, 0)) return true;
        }
        return false;
    }

    public void layoutComponentsForHitTest(float panelX, float panelY, float panelW, float panelH) {
        if (selected == null) return;

        float clipY = panelY + HEADER_H - 2f;
        float posY = clipY + CONTENT_PAD_TOP + (float) scroll;

        for (AbstractSettingComponent c : components) {
            float heightAnim = visAnim.getOrDefault(c, c.getSetting().isVisible() ? 1f : 0f);
            if (heightAnim <= 0.001f) continue;

            float baseH = componentHeight(c);
            float animH = baseH * heightAnim;

            c.position(panelX + 12f, posY);
            c.size(panelW - 24f, ROW_H);
            posY += animH + ROW_GAP * heightAnim;
        }
    }

    public void traceClick(double mouseX, double mouseY, float panelX, float panelY, float panelW, float panelH) {
        if (!ClickGuiClickDebug.ENABLED) return;

        ClickGuiClickDebug.log(String.format(
                "settings trace: mouse=(%.1f,%.1f) panel=(%.1f,%.1f,%.1f,%.1f) scroll=%.1f scrollTarget=%.1f selected=%s",
                mouseX, mouseY, panelX, panelY, panelW, panelH, scroll, scrollTarget,
                selected == null ? "null" : selected.getName()));

        float clipY = panelY + HEADER_H - 2f;
        float clipH = panelH - HEADER_H - CLIP_BOTTOM_TRIM;
        float visibleTop = clipY;
        float visibleBottom = clipY + clipH;
        float posY = clipY + CONTENT_PAD_TOP + (float) scroll;

        for (AbstractSettingComponent c : components) {
            float heightAnim = visAnim.getOrDefault(c, c.getSetting().isVisible() ? 1f : 0f);
            if (heightAnim <= 0.001f) continue;

            float baseH = componentHeight(c);
            float animH = baseH * heightAnim;
            float layoutY = posY;
            boolean inClip = posY + animH >= visibleTop && posY <= visibleBottom;
            boolean rowHover = c.isHover(mouseX, mouseY);

            ClickGuiClickDebug.log(String.format(
                    "  setting=%s visible=%s inClip=%s layoutY=%.1f animH=%.1f stored=(%.1f,%.1f,%.1f,%.1f) yDrift=%.1f rowHover=%s",
                    c.getSetting().getName(), c.getSetting().isVisible(), inClip, layoutY, animH,
                    c.x, c.y, c.width, c.height, c.y - layoutY, rowHover));

            if (c instanceof SelectComponent) {
                float boxX = c.x + c.width - 65f - 2f;
                float boxY = c.y + c.height / 2f - 5f;
                boolean mainHover = mouseX >= boxX && mouseX <= boxX + 65f
                        && mouseY >= boxY && mouseY <= boxY + 10f;
                ClickGuiClickDebug.log(String.format(
                        "    select box=(%.1f,%.1f) mainHover=%s rowHover=%s",
                        boxX, boxY, mainHover, rowHover));
            }
            if (c instanceof SliderComponent sl) {
                ClickGuiClickDebug.log(String.format(
                        "    slider trackHover=%s",
                        sl.isTrackHover(mouseX, mouseY)));
            }

            posY += animH + ROW_GAP * heightAnim;
        }
    }
}