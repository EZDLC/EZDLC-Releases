package ezdlc.screens.clickgui.newgui;

import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;

import java.awt.Color;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ThemesPanel {

    private static final int COLS = 7;
    private static final float CARD_GAP = 8f;
    private static final float CARD_H = 44f;
    private static final float SLIDER_H = 5f;

    private static final int SL_SPEED = 0, SL_SAT = 1, SL_R = 2, SL_G = 3, SL_B = 4;
    private int draggingSlider = -1;

    private final Map<Integer, Float> cardHover = new HashMap<>();
    private float rainbowHover = 0f;

    // ==================== ГЕОМЕТРИЯ ====================

    private float[] cardRect(float x, float y, float w, int index) {
        float cardW = (w - CARD_GAP * (COLS - 1)) / COLS;
        int col = index % COLS;
        int row = index / COLS;
        float cx = x + col * (cardW + CARD_GAP);
        float cy = y + row * (CARD_H + CARD_GAP);
        return new float[]{cx, cy, cardW, CARD_H};
    }

    private float gridBottom(float y, int count) {
        int rows = (count + COLS - 1) / COLS;
        return y + rows * (CARD_H + CARD_GAP);
    }

    private float[] rainbowRect(float x, float gridBottom, float w) {
        float ry = gridBottom + 8f;
        return new float[]{x, ry, 150f, 34f};
    }

    private float[] sliderRect(float x, float y, float w, int count, int id) {
        float[] rb = rainbowRect(x, gridBottom(y, count), w);
        float ry = rb[1];
        float rightX = x + 150f + 14f;
        float rightW = w - 150f - 14f;

        switch (id) {
            case SL_SPEED: return new float[]{rightX, ry + 4f, rightW, SLIDER_H};
            case SL_SAT:   return new float[]{rightX, ry + 22f, rightW, SLIDER_H};
        }
        float baseY = ry + 34f + 22f;
        float rowH = 18f;
        int idx = id - SL_R;
        float swatch = 38f;
        float slW = w - swatch - 14f;
        return new float[]{x, baseY + idx * rowH, slW, SLIDER_H};
    }

    private float[] previewRect(float x, float y, float w, int count) {
        float[] rb = rainbowRect(x, gridBottom(y, count), w);
        float baseY = rb[1] + 34f + 22f;
        float swatch = 38f;
        return new float[]{x + w - swatch, baseY - 2f, swatch, 18f * 3 - 6f};
    }

    // ==================== ОБНОВЛЕНИЕ ====================

    public void update(float dt, float x, float y, float w, float mouseX, float mouseY) {
        ThemeManager tm = ThemeManager.get();
        List<ThemeManager.Preset> presets = tm.presets();
        for (int i = 0; i < presets.size(); i++) {
            float[] r = cardRect(x, y, w, i);
            boolean hov = inside(mouseX, mouseY, r);
            float cur = cardHover.getOrDefault(i, 0f);
            cardHover.put(i, Theme.approach(cur, hov ? 1f : 0f, dt, 12f));
        }
        float[] rb = rainbowRect(x, gridBottom(y, presets.size()), w);
        rainbowHover = Theme.approach(rainbowHover, inside(mouseX, mouseY, rb) ? 1f : 0f, dt, 12f);
    }

    // ==================== ОТРИСОВКА ====================

    public void render(float x, float y, float w, float h, float mouseX, float mouseY, float alpha) {
        ThemeManager tm = ThemeManager.get();
        List<ThemeManager.Preset> presets = tm.presets();

        Fonts.BOLD.draw("Themes", x, y - 13f, 7f, Theme.withAlpha(Theme.TEXT_PRIMARY, alpha));

        for (int i = 0; i < presets.size(); i++) {
            ThemeManager.Preset p = presets.get(i);
            float[] r = cardRect(x, y, w, i);
            boolean active = !tm.isRainbow() && tm.getSelected() == i;
            float hov = cardHover.getOrDefault(i, 0f);
            int c1 = p.getColor1();
            int c2 = p.getColor2();

            int bg = Theme.withAlpha(Theme.mix(Theme.SURFACE_1, Theme.SURFACE_2, hov), alpha);
            Render2D.rect(r[0], r[1], r[2], r[3], bg, Theme.CARD_CORNER);

            float pad = 5f;
            float chipH = r[3] - 18f;
            Render2D.gradientRect(r[0] + pad, r[1] + pad, r[2] - pad * 2f, chipH,
                    new int[]{Theme.withAlpha(c1, alpha), Theme.withAlpha(c2, alpha),
                            Theme.withAlpha(c2, alpha), Theme.withAlpha(c1, alpha)}, 5f);

            int ol = active ? Theme.withAlpha(Theme.ACCENT, alpha)
                    : Theme.withAlpha(Theme.mix(Theme.OUTLINE_SOFT, Theme.OUTLINE, hov), alpha);
            Render2D.outline(r[0], r[1], r[2], r[3], active ? 1.1f : 0.7f, ol, Theme.CARD_CORNER);
            if (active) {
                Render2D.outline(r[0] + pad, r[1] + pad, r[2] - pad * 2f, chipH, 1f,
                        Theme.withAlpha(0xFFFFFFFF, alpha * 0.85f), 5f);
            }

            float tw = Fonts.BOLD.getWidth(p.name, 5f);
            Fonts.BOLD.draw(p.name, r[0] + (r[2] - tw) / 2f, r[1] + r[3] - 11f, 5f,
                    Theme.withAlpha(active ? Theme.TEXT_PRIMARY : Theme.TEXT_SECONDARY, alpha));
        }

        float gb = gridBottom(y, presets.size());

        float[] rb = rainbowRect(x, gb, w);
        boolean on = tm.isRainbow();
        int rbBg = Theme.withAlpha(on ? Theme.ACCENT_FAINT
                : Theme.mix(Theme.SURFACE_1, Theme.SURFACE_2, rainbowHover), alpha);
        Render2D.rect(rb[0], rb[1], rb[2], rb[3], rbBg, Theme.CARD_CORNER);

        float rgPad = 6f;
        float barX = rb[0] + rgPad, barY = rb[1] + rgPad, barW = rb[2] - rgPad * 2f, barH = 6f;
        drawRainbowBar(barX, barY, barW, barH, alpha);

        int rbOutline = on ? Theme.withAlpha(Theme.ACCENT, alpha)
                : Theme.withAlpha(Theme.OUTLINE_SOFT, alpha);
        Render2D.outline(rb[0], rb[1], rb[2], rb[3], on ? 1.1f : 0.7f, rbOutline, Theme.CARD_CORNER);

        Fonts.BOLD.draw("RGB Flow", rb[0] + rgPad, rb[1] + 15f, 6f,
                Theme.withAlpha(Theme.TEXT_PRIMARY, alpha));
        String state = on ? "on" : "off";
        float sw = Fonts.BOLD.getWidth(state, 5.5f);
        Fonts.BOLD.draw(state, rb[0] + rb[2] - rgPad - sw, rb[1] + 15.5f, 5.5f,
                Theme.withAlpha(on ? Theme.ACCENT : Theme.TEXT_MUTED, alpha));

        float[] spd = sliderRect(x, y, w, presets.size(), SL_SPEED);
        float[] sat = sliderRect(x, y, w, presets.size(), SL_SAT);
        drawLabeledSlider(spd, "Speed", norm(tm.getRainbowSpeed(), 0.02f, 1.5f), Theme.ACCENT, alpha);
        drawLabeledSlider(sat, "Saturation", norm(tm.getSaturation(), 0.1f, 1f), Theme.ACCENT, alpha);

        float[] rR = sliderRect(x, y, w, presets.size(), SL_R);
        Fonts.BOLD.draw("Custom color (RGB)", x, rR[1] - 15f, 5.5f,
                Theme.withAlpha(Theme.TEXT_SECONDARY, alpha));

        float[] rG = sliderRect(x, y, w, presets.size(), SL_G);
        float[] rB = sliderRect(x, y, w, presets.size(), SL_B);
        drawLabeledSlider(rR, "R", tm.getCustomR() / 255f, new Color(255, 70, 70).getRGB(), alpha);
        drawLabeledSlider(rG, "G", tm.getCustomG() / 255f, new Color(70, 220, 90).getRGB(), alpha);
        drawLabeledSlider(rB, "B", tm.getCustomB() / 255f, new Color(80, 140, 255).getRGB(), alpha);

        float[] pv = previewRect(x, y, w, presets.size());
        int c1 = new Color((int) tm.getCustomR(), (int) tm.getCustomG(), (int) tm.getCustomB()).getRGB();
        int c2 = new Color((int) tm.getCustomR2(), (int) tm.getCustomG2(), (int) tm.getCustomB2()).getRGB();
        if (tm.isCustomGradient()) {
            Render2D.gradientRect(pv[0], pv[1], pv[2], pv[3],
                    new int[]{Theme.withAlpha(c1, alpha), Theme.withAlpha(c2, alpha),
                            Theme.withAlpha(c2, alpha), Theme.withAlpha(c1, alpha)}, 5f);
        } else {
            Render2D.rect(pv[0], pv[1], pv[2], pv[3], Theme.withAlpha(c1, alpha), 5f);
        }
        Render2D.outline(pv[0], pv[1], pv[2], pv[3], 0.8f, Theme.withAlpha(Theme.OUTLINE, alpha), 5f);
    }

    private void drawRainbowBar(float x, float y, float w, float h, float alpha) {
        int seg = 7;
        float sw = w / seg;
        for (int i = 0; i < seg; i++) {
            int c0 = Color.HSBtoRGB((float) i / seg, 0.85f, 1f);
            int c1 = Color.HSBtoRGB((float) (i + 1) / seg, 0.85f, 1f);
            int[] g = {Theme.withAlpha(c0, alpha), Theme.withAlpha(c1, alpha),
                    Theme.withAlpha(c1, alpha), Theme.withAlpha(c0, alpha)};
            float r0 = i == 0 ? 3f : 0f, r1 = i == seg - 1 ? 3f : 0f;
            Render2D.gradientRect(x + i * sw, y, sw + 0.5f, h, g, r0, r1, r1, r0);
        }
    }

    private void drawLabeledSlider(float[] r, String label, float value, int color, float alpha) {
        float sx = r[0], sy = r[1], sw = r[2], sh = r[3];
        Fonts.BOLD.draw(label, sx, sy - 8.5f, 5f, Theme.withAlpha(Theme.TEXT_MUTED, alpha));
        Render2D.rect(sx, sy, sw, sh, Theme.withAlpha(Theme.SURFACE_INNER, alpha), sh / 2f);
        float fill = Math.max(sh, sw * Theme.clamp(value, 0f, 1f));
        Render2D.rect(sx, sy, fill, sh, Theme.withAlpha(color, alpha), sh / 2f);
        float kx = sx + sw * Theme.clamp(value, 0f, 1f);
        float ks = sh + 3f;
        Render2D.rect(kx - ks / 2f, sy + sh / 2f - ks / 2f, ks, ks,
                Theme.withAlpha(0xFFFFFFFF, alpha), ks / 2f);
    }

    // ==================== ВВОД ====================

    public boolean mouseClicked(float mx, float my, int button, float x, float y, float w, float h) {
        if (button != 0) return false;
        ThemeManager tm = ThemeManager.get();
        List<ThemeManager.Preset> presets = tm.presets();

        for (int i = 0; i < presets.size(); i++) {
            if (inside(mx, my, cardRect(x, y, w, i))) {
                tm.apply(i);
                return true;
            }
        }

        if (inside(mx, my, rainbowRect(x, gridBottom(y, presets.size()), w))) {
            tm.toggleRainbow();
            return true;
        }

        for (int id = SL_SPEED; id <= SL_B; id++) {
            if (insideSlider(mx, my, sliderRect(x, y, w, presets.size(), id))) {
                draggingSlider = id;
                applySlider(id, mx, sliderRect(x, y, w, presets.size(), id), tm);
                return true;
            }
        }
        return false;
    }

    public boolean mouseDragged(float mx, float my, int button, float x, float y, float w, float h) {
        if (draggingSlider < 0 || button != 0) return false;
        ThemeManager tm = ThemeManager.get();
        int count = tm.presets().size();
        applySlider(draggingSlider, mx, sliderRect(x, y, w, count, draggingSlider), tm);
        return true;
    }

    public boolean mouseReleased(int button) {
        if (draggingSlider >= 0) {
            draggingSlider = -1;
            ThemeManager.get().persist();
            return true;
        }
        return false;
    }

    private void applySlider(int id, float mx, float[] r, ThemeManager tm) {
        float t = Theme.clamp((mx - r[0]) / r[2], 0f, 1f);
        switch (id) {
            case SL_SPEED -> { tm.setRainbow(true); tm.setRainbowSpeed(lerp(0.02f, 1.5f, t)); }
            case SL_SAT   -> { tm.setRainbow(true); tm.setSaturation(lerp(0.1f, 1f, t)); }
            case SL_R     -> tm.setCustomR(t * 255f);
            case SL_G     -> tm.setCustomG(t * 255f);
            case SL_B     -> tm.setCustomB(t * 255f);
        }
    }

    // ==================== УТИЛИТЫ ====================

    private static boolean inside(float mx, float my, float[] r) {
        return mx >= r[0] && mx <= r[0] + r[2] && my >= r[1] && my <= r[1] + r[3];
    }

    private static boolean insideSlider(float mx, float my, float[] r) {
        float pad = 4f;
        return mx >= r[0] - pad && mx <= r[0] + r[2] + pad
                && my >= r[1] - pad && my <= r[1] + r[3] + pad;
    }

    private static float norm(float v, float lo, float hi) {
        return Theme.clamp((v - lo) / (hi - lo), 0f, 1f);
    }

    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }

    private static int lighten(int argb, float t) {
        int a = (argb >>> 24) & 0xFF, r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
        r = (int) (r + (255 - r) * t);
        g = (int) (g + (255 - g) * t);
        b = (int) (b + (255 - b) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
