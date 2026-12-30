package ezdlc.screens.clickgui.newgui;

import ezdlc.modules.module.ModuleStructure;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;
import org.lwjgl.glfw.GLFW;

public final class BindPopup {

    public static final float W = 220f;
    public static final float H = 110f;

    private static final float BTN_W = 86f;
    private static final float BTN_H = 22f;
    private static final float BTN_GAP = 8f;

    private ModuleStructure module;
    private float x, y;

    public boolean isOpen() {
        return module != null;
    }

    public ModuleStructure getModule() {
        return module;
    }

    public void open(ModuleStructure m) {
        this.module = m;
    }

    public void close() {
        this.module = null;
    }

    public void layout(float panelX, float panelY) {
        this.x = panelX + (Theme.PANEL_W - W) / 2f;
        this.y = panelY + (Theme.PANEL_H - H) / 2f;
    }

    public float getX() {
        return x;
    }

    public float getY() {
        return y;
    }

    public void render(float mouseX, float mouseY, float alpha) {
        if (module == null) return;

        Render2D.rect(x - 6f, y - 6f, W + 12f, H + 12f, Theme.withAlpha(0xFF000000, alpha * 0.30f), 14f);

        Render2D.rect(x, y, W, H, Theme.withAlpha(Theme.PANEL_MID, alpha * 0.98f), 10f);
        Render2D.outline(x, y, W, H, 0.8f, Theme.withAlpha(Theme.OUTLINE_STRONG, alpha), 10f);

        String title = "Бинд: " + module.getName();
        Fonts.BOLD.draw(title, x + 12f, y + 11f, 7.5f, Theme.withAlpha(Theme.TEXT_PRIMARY, alpha));

        Fonts.BOLD.draw("Режим", x + 12f, y + 28f, 5.8f, Theme.withAlpha(Theme.TEXT_MUTED, alpha));

        float btnY = y + 36f;
        float toggleX = x + 12f;
        float holdX = toggleX + BTN_W + BTN_GAP;
        boolean hold = module.isHoldMode();

        drawModeButton(toggleX, btnY, "Toggle", !hold, isHover(mouseX, mouseY, toggleX, btnY, BTN_W, BTN_H), alpha);
        drawModeButton(holdX, btnY, "Hold", hold, isHover(mouseX, mouseY, holdX, btnY, BTN_W, BTN_H), alpha);

        float keyY = btnY + BTN_H + 10f;
        float keyW = W - 24f;
        Render2D.rect(x + 12f, keyY, keyW, 22f, Theme.withAlpha(Theme.SURFACE_INNER, alpha * 0.7f), 5f);
        Render2D.outline(x + 12f, keyY, keyW, 22f, 0.6f, Theme.withAlpha(Theme.OUTLINE_SOFT, alpha), 5f);

        String label = "Клавиша";
        Fonts.BOLD.draw(label, x + 18f, keyY + (22f - 5.8f) / 2f, 5.8f, Theme.withAlpha(Theme.TEXT_MUTED, alpha));

        String keyName = keyName(module.getKey());
        if (keyName == null) keyName = "Нажмите клавишу...";
        float kw = Fonts.BOLD.getWidth(keyName, 6.2f);
        Fonts.BOLD.draw(keyName, x + 12f + keyW - kw - 6f, keyY + (22f - 6.2f) / 2f - 0.2f, 6.2f,
                Theme.withAlpha(module.getKey() == GLFW.GLFW_KEY_UNKNOWN ? Theme.TEXT_MUTED : Theme.ACCENT_ALT, alpha));

        String hint = "ESC — закрыть   ·   DEL — сбросить";
        float hw = Fonts.BOLD.getWidth(hint, 5.0f);
        Fonts.BOLD.draw(hint, x + (W - hw) / 2f, y + H - 11f, 5.0f, Theme.withAlpha(Theme.TEXT_DISABLED, alpha));
    }

    private void drawModeButton(float bx, float by, String label, boolean active, boolean hover, float alpha) {
        int bg = active
                ? Theme.withAlpha(Theme.ACCENT_FAINT, alpha)
                : Theme.withAlpha(hover ? Theme.SURFACE_2 : Theme.SURFACE_1, alpha);
        int ol = active
                ? Theme.withAlpha(Theme.ACCENT_SOFT, alpha)
                : Theme.withAlpha(hover ? Theme.OUTLINE : Theme.OUTLINE_SOFT, alpha);
        int tx = active
                ? Theme.withAlpha(Theme.ACCENT_ALT, alpha)
                : Theme.withAlpha(Theme.TEXT_SECONDARY, alpha);

        Render2D.rect(bx, by, BTN_W, BTN_H, bg, 5f);
        Render2D.outline(bx, by, BTN_W, BTN_H, 0.6f, ol, 5f);

        float tw = Fonts.BOLD.getWidth(label, 6.2f);
        Fonts.BOLD.draw(label, bx + (BTN_W - tw) / 2f, by + (BTN_H - 6.2f) / 2f - 0.2f, 6.2f, tx);
    }

    public boolean mouseClicked(double mx, double my, int button) {
        if (module == null) return false;

        float btnY = y + 36f;
        float toggleX = x + 12f;
        float holdX = toggleX + BTN_W + BTN_GAP;

        if (button == 0 && isHover(mx, my, toggleX, btnY, BTN_W, BTN_H)) {
            module.setHoldMode(false);
            return true;
        }
        if (button == 0 && isHover(mx, my, holdX, btnY, BTN_W, BTN_H)) {
            module.setHoldMode(true);
            return true;
        }

        if (!isHover(mx, my, x, y, W, H)) {
            close();
            return true;
        }

        return true;
    }

    public boolean keyPressed(int key) {
        if (module == null) return false;
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        if (key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE) {
            module.setKey(GLFW.GLFW_KEY_UNKNOWN);
            return true;
        }
        module.setKey(key);
        return true;
    }

    private static boolean isHover(double mx, double my, float bx, float by, float bw, float bh) {
        return mx >= bx && mx <= bx + bw && my >= by && my <= by + bh;
    }

    private static String keyName(int key) {
        if (key == GLFW.GLFW_KEY_UNKNOWN) return null;
        String n = GLFW.glfwGetKeyName(key, 0);
        if (n != null && !n.isEmpty()) return n.toUpperCase();
        return switch (key) {
            case GLFW.GLFW_KEY_LEFT_SHIFT -> "LSHIFT";
            case GLFW.GLFW_KEY_RIGHT_SHIFT -> "RSHIFT";
            case GLFW.GLFW_KEY_LEFT_CONTROL -> "LCTRL";
            case GLFW.GLFW_KEY_RIGHT_CONTROL -> "RCTRL";
            case GLFW.GLFW_KEY_LEFT_ALT -> "LALT";
            case GLFW.GLFW_KEY_RIGHT_ALT -> "RALT";
            case GLFW.GLFW_KEY_SPACE -> "SPACE";
            case GLFW.GLFW_KEY_ENTER -> "ENTER";
            case GLFW.GLFW_KEY_TAB -> "TAB";
            case GLFW.GLFW_KEY_CAPS_LOCK -> "CAPS";
            default -> "KEY " + key;
        };
    }
}
