package ezdlc.screens.clickgui.newgui;

import ezdlc.modules.module.ModuleStructure;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;
import ezdlc.util.render.shader.Scissor;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ModuleList {

    public static final float ROW_H = 30f;
    private static final float ROW_GAP = 4f;

    private List<ModuleStructure> modules = new ArrayList<>();

    private final Map<ModuleStructure, Float> hoverAnim = new HashMap<>();
    private final Map<ModuleStructure, Float> toggleAnim = new HashMap<>();
    private final Map<ModuleStructure, Float> selectAnim = new HashMap<>();
    private final Map<ModuleStructure, Float> favoriteAnim = new HashMap<>();

    private double scroll = 0.0;
    private double scrollTarget = 0.0;
    private float topFade = 0f;
    private float bottomFade = 0f;

    public void setModules(List<ModuleStructure> list) {
        this.modules = new ArrayList<>(list);
        this.modules.sort((a, b) -> {
            if (a.isFavorite() != b.isFavorite()) return a.isFavorite() ? -1 : 1;
            return a.getName().compareToIgnoreCase(b.getName());
        });
        scroll = 0;
        scrollTarget = 0;
        hoverAnim.clear();
    }

    public void tick(float dt, float listX, float listY, float listW, float listH,
                     float mouseX, float mouseY, ModuleStructure selected) {
        scroll = scroll + (scrollTarget - scroll) * Math.min(1f, dt * 15f);

        float contentH = modules.size() * (ROW_H + ROW_GAP);
        float maxScroll = Math.max(0, contentH - listH);
        if (scrollTarget < -maxScroll) scrollTarget = -maxScroll;
        if (scrollTarget > 0) scrollTarget = 0;

        topFade = (float) Math.min(1.0, -scroll / 20.0);
        bottomFade = (float) Math.min(1.0, Math.max(0.0, (maxScroll + scroll) / 20.0));

        float yCursor = listY + (float) scroll;
        for (ModuleStructure m : modules) {
            boolean isHover = mouseX >= listX && mouseX <= listX + listW
                    && mouseY >= yCursor && mouseY <= yCursor + ROW_H
                    && mouseY >= listY && mouseY <= listY + listH;

            hoverAnim.put(m, Theme.approach(hoverAnim.getOrDefault(m, 0f), isHover ? 1f : 0f, dt, 12f));
            toggleAnim.put(m, Theme.approach(toggleAnim.getOrDefault(m, m.isState() ? 1f : 0f), m.isState() ? 1f : 0f, dt, 10f));
            selectAnim.put(m, Theme.approach(selectAnim.getOrDefault(m, 0f), m == selected ? 1f : 0f, dt, 11f));
            favoriteAnim.put(m, Theme.approach(favoriteAnim.getOrDefault(m, m.isFavorite() ? 1f : 0f), m.isFavorite() ? 1f : 0f, dt, 10f));

            yCursor += ROW_H + ROW_GAP;
        }
    }

    public void render(float listX, float listY, float listW, float listH,
                       float mouseX, float mouseY, int guiScale, float alpha,
                       ModuleStructure selected, ModuleStructure binding) {
        Render2D.rect(listX, listY, listW, listH, Theme.withAlpha(Theme.SURFACE_INNER, alpha * 0.55f), 10f);
        Render2D.outline(listX, listY, listW, listH, 0.6f, Theme.withAlpha(Theme.OUTLINE_SOFT, alpha), 10f);

        Fonts.BOLD.draw("MODULES", listX + 8f, listY - 11f, 5f, Theme.withAlpha(Theme.TEXT_MUTED, alpha));
        String cnt = String.valueOf(modules.size());
        float cntW = Fonts.BOLD.getWidth(cnt, 5f);
        Fonts.BOLD.draw(cnt, listX + listW - 8f - cntW, listY - 11f, 5f, Theme.withAlpha(Theme.TEXT_MUTED, alpha));

        Scissor.enable(listX, listY, listW, listH, guiScale);

        float yCursor = listY + (float) scroll + 4f;
        for (ModuleStructure m : modules) {
            float yTop = yCursor;
            if (yTop + ROW_H < listY - 4 || yTop > listY + listH + 4) {
                yCursor += ROW_H + ROW_GAP;
                continue;
            }

            float h = hoverAnim.getOrDefault(m, 0f);
            float t = toggleAnim.getOrDefault(m, 0f);
            float s = selectAnim.getOrDefault(m, 0f);
            float fav = favoriteAnim.getOrDefault(m, 0f);

            int bgBase = Theme.SURFACE_1;
            int bgHover = Theme.SURFACE_2;
            int bg = Theme.mix(bgBase, bgHover, h);
            if (s > 0.01f) bg = Theme.mix(bg, Theme.withAlpha(Theme.ACCENT, 40), s);
            bg = Theme.withAlpha(bg, alpha);

            Render2D.rect(listX + 6f, yTop, listW - 12f, ROW_H, bg, Theme.CARD_CORNER);

            float leftLineAlpha = t > 0.01f ? t * 0.85f : s;
            if (leftLineAlpha > 0.01f) {
                float lineX = listX + 6f;
                float lineY = yTop + (t > 0.01f ? 7f : 5f);
                float lineH = t > 0.01f ? ROW_H - 14f : ROW_H - 10f;
                Render2D.rect(lineX, lineY, 2.5f, lineH, Theme.withAlpha(Theme.ACCENT, alpha * leftLineAlpha), 1.5f);
            }

            if (s > 0.01f && t <= 0.01f) {
                Render2D.outline(listX + 6f, yTop, listW - 12f, ROW_H, 0.7f, Theme.withAlpha(Theme.ACCENT_SOFT, alpha * s), Theme.CARD_CORNER);
            }

            float dotX = listX + 16f;
            float dotY = yTop + (ROW_H - 6f) / 2f;
            int dotColor = Theme.mix(Theme.withAlpha(Theme.TEXT_MUTED, 180), Theme.ACCENT, t);
            Render2D.rect(dotX, dotY, 6f, 6f, Theme.withAlpha(dotColor, alpha), 3f);
            if (t > 0.05f) {
                Render2D.rect(dotX - 1f, dotY - 1f, 8f, 8f, Theme.withAlpha(Theme.ACCENT_GLOW, alpha * t * 0.7f), 4f);
                Render2D.rect(dotX, dotY, 6f, 6f, Theme.withAlpha(Theme.ACCENT, alpha), 3f);
            }

            int nameColor = Theme.mix(Theme.TEXT_SECONDARY, Theme.TEXT_PRIMARY, Math.max(t, h * 0.6f));
            Fonts.BOLD.draw(m.getName(), listX + 28f, yTop + (ROW_H - 7f) / 2f - 0.2f, 7f, Theme.withAlpha(nameColor, alpha));

            float rightX = listX + listW - 10f;
            String bindTxt = bindText(m, m == binding);
            if (bindTxt != null) {
                float bw = Fonts.BOLD.getWidth(bindTxt, 5.2f);
                float bpad = 4.5f;
                float bh = 11f;
                float bx = rightX - bw - bpad * 2f;
                float by = yTop + (ROW_H - bh) / 2f;
                int bindBg = m == binding ? Theme.withAlpha(Theme.ACCENT_FAINT, alpha) : Theme.withAlpha(Theme.SURFACE_1, alpha * 1.1f);
                int bindOl = m == binding ? Theme.withAlpha(Theme.ACCENT_SOFT, alpha) : Theme.withAlpha(Theme.OUTLINE_SOFT, alpha);
                int bindTxtC = m == binding ? Theme.withAlpha(Theme.ACCENT, alpha) : Theme.withAlpha(Theme.TEXT_MUTED, alpha);
                Render2D.rect(bx, by, bw + bpad * 2f, bh, bindBg, 3.5f);
                Render2D.outline(bx, by, bw + bpad * 2f, bh, 0.5f, bindOl, 3.5f);
                Fonts.BOLD.draw(bindTxt, bx + bpad, by + (bh - 5.2f) / 2f - 0.2f, 5.2f, bindTxtC);
                rightX = bx - 4f;
            }

            if (fav > 0.02f || h > 0.02f) {
                float sx = rightX - 7f;
                float sy = yTop + (ROW_H - 7f) / 2f;
                int col = Theme.mix(Theme.withAlpha(Theme.TEXT_MUTED, (int)(150 * h)), Theme.FAV_GOLD, fav);
                Fonts.GUI_ICONS.draw("D", sx, sy + 1f, 7.5f, Theme.withAlpha(col, alpha * Math.max(fav, h * 0.55f)));
            }

            yCursor += ROW_H + ROW_GAP;
        }
        Scissor.disable();

        renderScrollFade(listX, listY, listW, listH, topFade * alpha, bottomFade * alpha);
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

    private String bindText(ModuleStructure m, boolean listening) {
        if (listening) return "…";
        int key = m.getKey();
        if (key == GLFW.GLFW_KEY_UNKNOWN) return null;
        String name = GLFW.glfwGetKeyName(key, 0);
        if (name != null && !name.isEmpty()) return name.toUpperCase();
        return switch (key) {
            case GLFW.GLFW_KEY_LEFT_SHIFT -> "LSHIFT";
            case GLFW.GLFW_KEY_RIGHT_SHIFT -> "RSHIFT";
            case GLFW.GLFW_KEY_LEFT_CONTROL -> "LCTRL";
            case GLFW.GLFW_KEY_RIGHT_CONTROL -> "RCTRL";
            case GLFW.GLFW_KEY_LEFT_ALT -> "LALT";
            case GLFW.GLFW_KEY_RIGHT_ALT -> "RALT";
            case GLFW.GLFW_KEY_TAB -> "TAB";
            case GLFW.GLFW_KEY_CAPS_LOCK -> "CAPS";
            case GLFW.GLFW_KEY_ENTER -> "ENTER";
            case GLFW.GLFW_KEY_SPACE -> "SPACE";
            case GLFW.GLFW_KEY_ESCAPE -> "ESC";
            default -> "KEY " + key;
        };
    }

    public ModuleStructure hit(float mouseX, float mouseY, float listX, float listY, float listW, float listH) {
        if (mouseX < listX || mouseX > listX + listW || mouseY < listY || mouseY > listY + listH) return null;
        float yCursor = listY + (float) scroll + 4f;
        for (ModuleStructure m : modules) {
            if (mouseY >= yCursor && mouseY <= yCursor + ROW_H && mouseX >= listX + 6f && mouseX <= listX + listW - 6f) {
                return m;
            }
            yCursor += ROW_H + ROW_GAP;
        }
        return null;
    }

    public boolean hitStar(float mouseX, float mouseY, float listX, float listY, float listW, float listH, ModuleStructure m) {
        if (m == null) return false;
        float yCursor = listY + (float) scroll + 4f;
        for (ModuleStructure mm : modules) {
            if (mm == m) {
                float rightX = listX + listW - 10f;
                String bindTxt = bindText(mm, false);
                if (bindTxt != null) {
                    float bw = Fonts.BOLD.getWidth(bindTxt, 5.2f);
                    rightX = rightX - bw - 9f - 4f;
                }
                float sx = rightX - 7f;
                float sy = yCursor + (ROW_H - 7f) / 2f;
                return mouseX >= sx - 2f && mouseX <= sx + 10f && mouseY >= sy - 1f && mouseY <= sy + 10f;
            }
            yCursor += ROW_H + ROW_GAP;
        }
        return false;
    }

    public void handleScroll(double vertical) {
        scrollTarget += vertical * 22.0;
    }

    public void scrollToModule(ModuleStructure m, float listH) {
        int idx = modules.indexOf(m);
        if (idx < 0) return;
        float y = idx * (ROW_H + ROW_GAP);
        if (y < -scroll) scrollTarget = -y;
        else if (y + ROW_H > -scroll + listH) scrollTarget = -(y + ROW_H - listH);
    }

    public List<ModuleStructure> modules() { return modules; }
}
