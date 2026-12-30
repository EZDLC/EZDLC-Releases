package ezdlc.screens.clickgui.newgui;

import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

public class CategoryBar {

    public static final Object THEMES = "THEMES";

    private static final LinkedHashMap<Object, String> TABS = new LinkedHashMap<>();
    static {
        TABS.put(ModuleCategory.RAGE, "Rage");
        TABS.put(ModuleCategory.LEGIT, "Legit");
        TABS.put(ModuleCategory.MOVEMENT, "Movement");
        TABS.put(ModuleCategory.PLAYER, "Player");
        TABS.put(ModuleCategory.RENDER, "Render");
        TABS.put(ModuleCategory.MISC, "Misc");
        TABS.put(THEMES, "Themes");
    }

    private static final float TAB_H = 22f;
    private static final float TAB_SPACING = 4f;
    private static final float TAB_PAD_X = 11f;
    private static final float FONT_SIZE = 6.5f;

    private final Map<Object, Float> hover = new HashMap<>();
    private float selectedX = -1f;
    private float selectedW = -1f;
    private float targetX = -1f;
    private float targetW = -1f;

    public void update(float dt, Object selected, float mouseX, float mouseY, float startX, float startY) {
        float cursor = startX;
        for (Map.Entry<Object, String> e : TABS.entrySet()) {
            float w = tabWidth(e.getValue());
            boolean isHover = mouseX >= cursor && mouseX <= cursor + w
                    && mouseY >= startY && mouseY <= startY + TAB_H;
            float cur = hover.getOrDefault(e.getKey(), 0f);
            float target = isHover ? 1f : 0f;
            hover.put(e.getKey(), Theme.approach(cur, target, dt, 10f));

            if (e.getKey() == selected) {
                targetX = cursor;
                targetW = w;
            }
            cursor += w + TAB_SPACING;
        }

        if (selectedX < 0) {
            selectedX = targetX;
            selectedW = targetW;
        } else {
            selectedX = Theme.approach(selectedX, targetX, dt, 14f);
            selectedW = Theme.approach(selectedW, targetW, dt, 14f);
        }
    }

    public void render(float startX, float startY, Object selected, float alpha) {
        float cursor = startX;

        for (Map.Entry<Object, String> e : TABS.entrySet()) {
            String name = e.getValue();
            float w = tabWidth(name);
            float h = hover.getOrDefault(e.getKey(), 0f);
            boolean isSelected = e.getKey() == selected;

            int bgColor;
            if (isSelected) {
                bgColor = Theme.withAlpha(Theme.ACCENT_FAINT, alpha);
            } else {
                bgColor = Theme.withAlpha(Theme.SURFACE_2, alpha * 0.5f);
            }
            Render2D.rect(cursor, startY, w, TAB_H, bgColor, Theme.CARD_CORNER);

            int outlineColor;
            if (isSelected) {
                outlineColor = Theme.withAlpha(Theme.ACCENT_SOFT, alpha);
            } else {
                outlineColor = Theme.withAlpha(Theme.OUTLINE_SOFT, alpha * 0.8f);
            }
            Render2D.outline(cursor, startY, w, TAB_H, 0.7f, outlineColor, Theme.CARD_CORNER);

            int textColor;
            if (isSelected) {
                textColor = Theme.withAlpha(Theme.TEXT_PRIMARY, alpha);
            } else {
                textColor = Theme.withAlpha(Theme.mix(Theme.TEXT_MUTED, Theme.TEXT_SECONDARY, h), alpha);
            }

            float textW = Fonts.BOLD.getWidth(name, FONT_SIZE);
            float tx = cursor + (w - textW) / 2f;
            float ty = startY + (TAB_H - Fonts.BOLD.getHeight(FONT_SIZE)) / 2f;
            Fonts.BOLD.draw(name, tx, ty, FONT_SIZE, textColor);

            cursor += w + TAB_SPACING;
        }

        if (selectedX >= 0 && selectedW > 0.5f) {
            float underlineY = startY + TAB_H - 1.5f;
            Render2D.rect(selectedX + 6f, underlineY, selectedW - 12f, 1.2f, Theme.withAlpha(Theme.ACCENT, alpha), 1f);
        }
    }

    public Object hit(float mouseX, float mouseY, float startX, float startY) {
        if (mouseY < startY || mouseY > startY + TAB_H) return null;
        float cursor = startX;
        for (Map.Entry<Object, String> e : TABS.entrySet()) {
            float w = tabWidth(e.getValue());
            if (mouseX >= cursor && mouseX <= cursor + w) {
                return e.getKey();
            }
            cursor += w + TAB_SPACING;
        }
        return null;
    }

    public float totalWidth() {
        float total = 0;
        int i = 0;
        for (String name : TABS.values()) {
            total += tabWidth(name);
            if (i++ < TABS.size() - 1) total += TAB_SPACING;
        }
        return total;
    }

    public float height() {
        return TAB_H;
    }

    private float tabWidth(String name) {
        return Math.max(42f, Fonts.BOLD.getWidth(name, FONT_SIZE) + TAB_PAD_X * 2f);
    }
}
