package ezdlc.screens.clickgui;

import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;
import net.minecraft.client.gui.DrawContext;

public final class SettingIndicatorRenderer {

    public static final int BETA_COLOR = ColorMath.fromHex("ffa733");
    public static final int DANGER_COLOR = ColorMath.fromHex("e74c3c");

    private SettingIndicatorRenderer() {}

    public static float renderBadge(DrawContext context, float x, float y, float height, String text, int color, float alpha) {
        if (text == null || text.isEmpty() || alpha <= 0.001F) {
            return 0.0F;
        }

        float fontS = 5.0F;
        float textW = Fonts.DEFAULT.getWidth(text, fontS);
        float badgeW = textW + 6.0F;
        float badgeH = 8.5F;
        float badgeY = y + (height - badgeH) / 2.0F;

        int bg = ColorMath.withAlpha(color, 0.25F * alpha);
        Render2D.rect(x, badgeY, badgeW, badgeH, bg, 2.5F);

        int border = ColorMath.withAlpha(color, 0.7F * alpha);
        Render2D.outline(x, badgeY, badgeW, badgeH, 0.6F, border, 2.5F);

        int textCol = ColorMath.withAlpha(ColorMath.WHITE, alpha);
        Fonts.DEFAULT.draw(text, x + 3.0F, badgeY + (badgeH - fontS) / 2.0F, fontS, textCol);

        return badgeW + 3.0F;
    }
}
