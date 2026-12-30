package ezdlc.screens.clickgui.newgui;

import ezdlc.UserProfile;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;

import java.awt.Color;

public class Shell {

    public void renderBackdrop(float screenW, float screenH, float alpha) {
        int dimA = (int) (165 * alpha);
        if (dimA > 0) {
            Render2D.rect(0, 0, screenW, screenH, new Color(0, 0, 0, dimA).getRGB(), 0);
        }
    }

    public void renderPanel(float x, float y, float alpha) {
        float w = Theme.PANEL_W;
        float h = Theme.PANEL_H;
        float r = Theme.CORNER;

        int shadowA = (int) (110 * alpha);
        if (shadowA > 0) {
            Render2D.blur(x - 14, y - 10, w + 28, h + 28, 14f, r + 6, new Color(0, 0, 0, shadowA).getRGB());
        }

        int[] grad9 = {
                Theme.withAlpha(Theme.PANEL_TOP, alpha),
                Theme.withAlpha(Theme.PANEL_TOP, alpha),
                Theme.withAlpha(Theme.PANEL_TOP, alpha),
                Theme.withAlpha(Theme.PANEL_MID, alpha),
                Theme.withAlpha(Theme.PANEL_MID, alpha),
                Theme.withAlpha(Theme.PANEL_MID, alpha),
                Theme.withAlpha(Theme.PANEL_BOT, alpha),
                Theme.withAlpha(Theme.PANEL_BOT, alpha),
                Theme.withAlpha(Theme.PANEL_BOT, alpha)
        };
        Render2D.gradientRect9(x, y, w, h, grad9, r);

        int topGlowA = (int) (70 * alpha);
        if (topGlowA > 0) {
            int c0 = Theme.PANEL_TOP;
            int c1 = Theme.PANEL_TOP;
            int[] gl = {c0, c1, c1, c0};
            Render2D.gradientRect(x + r, y, w - r * 2f, 1.5f, gl, 0);
        }

        Render2D.outline(x, y, w, h, 0.8f, Theme.withAlpha(Theme.OUTLINE, alpha), r);
    }

    public void renderHeader(float x, float y, float alpha, String title) {
        float w = Theme.PANEL_W;
        float hx = x + Theme.SIDE_PAD;
        float hy = y + Theme.SIDE_PAD;

        Fonts.BOLD.draw(title, hx + 2f, hy - 1f, 9.5f, Theme.withAlpha(Theme.TEXT_PRIMARY, alpha));

        float divY = y + Theme.HEADER_H - 0.5f;
        Render2D.rect(x + Theme.SIDE_PAD, divY, w - Theme.SIDE_PAD * 2f, 0.5f, Theme.withAlpha(Theme.OUTLINE_SOFT, alpha), 0);
    }

    public void renderFooter(float x, float y, float alpha) {
        float w = Theme.PANEL_W;
        float h = Theme.PANEL_H;
        float fy = y + h - Theme.FOOTER_H;

        Render2D.rect(x + Theme.SIDE_PAD, fy, w - Theme.SIDE_PAD * 2f, 0.5f, Theme.withAlpha(Theme.OUTLINE_SOFT, alpha), 0);

        String user = tryUsername();
        if (user != null && !user.isEmpty()) {
            float dotX = x + Theme.SIDE_PAD;
            float dotY = fy + (Theme.FOOTER_H - 4f) / 2f;
            Render2D.rect(dotX, dotY, 4f, 4f, Theme.withAlpha(new Color(60, 220, 140).getRGB(), alpha), 2f);
            Fonts.BOLD.draw(user, dotX + 7f, fy + (Theme.FOOTER_H - 6f) / 2f - 0.5f, 5.5f, Theme.withAlpha(Theme.TEXT_SECONDARY, alpha));
        }
    }

    private String tryUsername() {
        try {
            UserProfile up = UserProfile.getInstance();
            if (up != null) {
                String login = up.profile("login");
                if (login != null && !login.isEmpty()) return login;
                String u = up.profile("username");
                if (u != null && !u.isEmpty() && !"Unknown".equalsIgnoreCase(u)) return u;
            }
        } catch (Throwable ignored) {}
        return null;
    }
}
