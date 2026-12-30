package ezdlc.screens.clickgui.newgui;

import ezdlc.Initialization;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;
import ezdlc.util.render.shader.Scissor;
import lombok.Getter;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public class SearchBar {

    private static final float H = 22f;
    private static final float RESULT_H = 22f;

    @Getter
    private boolean active = false;
    @Getter
    private String text = "";
    private int cursor = 0;
    @Getter
    private float activeAnim = 0f;
    private float cursorBlink = 0f;
    @Getter
    private List<ModuleStructure> results = new ArrayList<>();
    private int selectedResult = 0;
    private double scroll = 0;
    private double scrollTarget = 0;

    public void setActive(boolean a) {
        if (a != active) {
            active = a;
            cursorBlink = 0f;
            if (!a) {
                text = "";
                cursor = 0;
                results.clear();
            }
        }
    }

    public void tick(float dt) {
        activeAnim = Theme.approach(activeAnim, active ? 1f : 0f, dt, 12f);
        cursorBlink += dt;
        if (cursorBlink > 1f) cursorBlink -= 1f;
        scroll = scroll + (scrollTarget - scroll) * Math.min(1f, dt * 15f);
    }

    public void render(float x, float y, float w, float alpha) {
        Render2D.rect(x, y, w, H, Theme.withAlpha(Theme.SURFACE_INNER, alpha * (active ? 0.75f : 0.55f)), 7f);
        int ol = active ? Theme.mix(Theme.OUTLINE, Theme.ACCENT_SOFT, activeAnim) : Theme.OUTLINE_SOFT;
        Render2D.outline(x, y, w, H, 0.7f, Theme.withAlpha(ol, alpha), 7f);

        Fonts.GUI_ICONS.draw("F", x + 6f, y + (H - 9f) / 2f + 0.5f, 9f, Theme.withAlpha(active ? Theme.ACCENT : Theme.TEXT_MUTED, alpha));

        float textAreaX = x + 20f;
        float textAreaY = y + (H - 6f) / 2f - 0.2f;
        float textAreaW = w - 28f;

        if (text.isEmpty()) {
            String placeholder = active ? "Write to search…" : "Search for modules";
            Fonts.BOLD.draw(placeholder, textAreaX, textAreaY, 6f, Theme.withAlpha(Theme.TEXT_MUTED, alpha * (active ? 0.7f : 1f)));
        } else {
            Scissor.enable(textAreaX - 1f, y + 1f, textAreaW, H - 2f, 2);
            Fonts.BOLD.draw(text, textAreaX, textAreaY, 6f, Theme.withAlpha(Theme.TEXT_PRIMARY, alpha));
            Scissor.disable();
        }

        if (active) {
            float ca = (float) (Math.sin(cursorBlink * Math.PI * 2f) * 0.5f + 0.5f);
            if (ca > 0.3f) {
                String before = cursor <= text.length() ? text.substring(0, cursor) : text;
                float cx = textAreaX + Fonts.BOLD.getWidth(before, 6f);
                Render2D.rect(cx, y + 4f, 0.7f, H - 8f, Theme.withAlpha(Theme.ACCENT, alpha * ca), 0.5f);
            }
        }

        if (!text.isEmpty()) {
            float cbX = x + w - 12f;
            float cbY = y + (H - 7f) / 2f + 0.5f;
            Fonts.BOLD.draw("×", cbX, cbY - 2f, 9f, Theme.withAlpha(Theme.TEXT_MUTED, alpha));
        }
    }

    public void renderResults(float x, float y, float w, float maxH, float mouseX, float mouseY, int guiScale, float alpha) {
        if (activeAnim < 0.02f) return;
        if (results.isEmpty()) {
            String none = text.isEmpty() ? "Write to search…" : "Nothing found";
            float nw = Fonts.BOLD.getWidth(none, 6f);
            float a = alpha * activeAnim;
            Render2D.rect(x, y, w, 30f, Theme.withAlpha(Theme.SURFACE_INNER, a * 0.7f), 9f);
            Render2D.outline(x, y, w, 30f, 0.6f, Theme.withAlpha(Theme.OUTLINE_SOFT, a), 9f);
            Fonts.BOLD.draw(none, x + (w - nw) / 2f, y + (30f - 6f) / 2f, 6f, Theme.withAlpha(Theme.TEXT_MUTED, a));
            return;
        }

        float contentH = results.size() * RESULT_H;
        float drawH = Math.min(contentH + 10f, maxH);
        float a = alpha * activeAnim;

        Render2D.rect(x, y, w, drawH, Theme.withAlpha(Theme.SURFACE_INNER, a * 0.8f), 9f);
        Render2D.outline(x, y, w, drawH, 0.7f, Theme.withAlpha(Theme.OUTLINE_SOFT, a), 9f);

        Scissor.enable(x + 1, y + 1, w - 2, drawH - 2, guiScale);

        float yCursor = y + 5f + (float) scroll;
        int idx = 0;
        for (ModuleStructure m : results) {
            boolean hover = mouseX >= x && mouseX <= x + w && mouseY >= yCursor && mouseY <= yCursor + RESULT_H;
            boolean sel = idx == selectedResult;

            int bg = hover || sel ? Theme.SURFACE_2 : Theme.SURFACE_1;
            Render2D.rect(x + 4f, yCursor, w - 8f, RESULT_H - 2f, Theme.withAlpha(bg, a), 5f);
            if (sel) Render2D.outline(x + 4f, yCursor, w - 8f, RESULT_H - 2f, 0.6f, Theme.withAlpha(Theme.ACCENT_SOFT, a), 5f);

            int dotC = m.isState() ? Theme.ACCENT : Theme.TEXT_MUTED;
            Render2D.rect(x + 12f, yCursor + (RESULT_H - 6f) / 2f - 1f, 5f, 5f, Theme.withAlpha(dotC, a), 2.5f);

            Fonts.BOLD.draw(m.getName(), x + 22f, yCursor + (RESULT_H - 7f) / 2f - 0.7f, 6.5f, Theme.withAlpha(Theme.TEXT_PRIMARY, a));

            String cat = m.getCategory().getReadableName();
            float cw = Fonts.BOLD.getWidth(cat, 5f);
            Fonts.BOLD.draw(cat, x + w - 12f - cw, yCursor + (RESULT_H - 5f) / 2f - 0.3f, 5f, Theme.withAlpha(Theme.TEXT_MUTED, a));

            yCursor += RESULT_H;
            idx++;
        }

        Scissor.disable();
    }

    public void rebuildResults() {
        results.clear();
        if (text.isEmpty()) return;
        try {
            var repo = Initialization.getInstance().getManager().getModuleRepository();
            if (repo == null) return;
            String q = text.toLowerCase();
            for (ModuleStructure m : repo.modules()) {
                if (m.getName().toLowerCase().contains(q)) {
                    results.add(m);
                }
            }
        } catch (Exception ignored) {}
        if (selectedResult >= results.size()) selectedResult = Math.max(0, results.size() - 1);
    }

    public ModuleStructure resultAt(float mouseX, float mouseY, float x, float y, float w) {
        if (results.isEmpty()) return null;
        float yCursor = y + 5f + (float) scroll;
        for (ModuleStructure m : results) {
            if (mouseY >= yCursor && mouseY <= yCursor + RESULT_H - 2f && mouseX >= x + 4f && mouseX <= x + w - 4f) {
                return m;
            }
            yCursor += RESULT_H;
        }
        return null;
    }

    public boolean handleKey(int key) {
        if (!active) return false;
        if (key == GLFW.GLFW_KEY_BACKSPACE) {
            if (cursor > 0 && !text.isEmpty()) {
                text = text.substring(0, cursor - 1) + text.substring(cursor);
                cursor--;
                rebuildResults();
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_DELETE) {
            if (cursor < text.length()) {
                text = text.substring(0, cursor) + text.substring(cursor + 1);
                rebuildResults();
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_LEFT) { cursor = Math.max(0, cursor - 1); return true; }
        if (key == GLFW.GLFW_KEY_RIGHT) { cursor = Math.min(text.length(), cursor + 1); return true; }
        if (key == GLFW.GLFW_KEY_HOME) { cursor = 0; return true; }
        if (key == GLFW.GLFW_KEY_END) { cursor = text.length(); return true; }
        if (key == GLFW.GLFW_KEY_UP) { selectedResult = Math.max(0, selectedResult - 1); return true; }
        if (key == GLFW.GLFW_KEY_DOWN) { selectedResult = Math.min(results.size() - 1, selectedResult + 1); return true; }
        return false;
    }

    public boolean handleChar(char c) {
        if (!active) return false;
        if (c < 32) return false;
        text = text.substring(0, cursor) + c + text.substring(cursor);
        cursor++;
        rebuildResults();
        return true;
    }

    public void handleScroll(double v) {
        scrollTarget += v * 22.0;
    }

    public ModuleStructure selectedModule() {
        if (results.isEmpty()) return null;
        return results.get(Math.min(selectedResult, results.size() - 1));
    }
}