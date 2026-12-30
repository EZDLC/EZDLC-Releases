package ezdlc.screens.clickgui.impl.background.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import ezdlc.UserProfile;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;
import ezdlc.util.render.gif.GifRender;
import ezdlc.util.render.shader.Scissor;

import java.awt.*;

public class AvatarRenderer {

    private static final int FORCED_GUI_SCALE = 2;
    private static final MinecraftClient mc = MinecraftClient.getInstance();

    public void render(DrawContext context, float bgX, float bgY, float alphaMultiplier) {
        int alpha = (int) (255 * alphaMultiplier);
        int alphaFon = (int) (105 * alphaMultiplier);
        int alphaText = (int) (200 * alphaMultiplier);

        UserProfile userProfile = UserProfile.getInstance();
        String username = userProfile.profile("username");

        Render2D.blur(bgX + 15f, bgY + 15f, 1, 1, 0f, 0, alphaText);
        context.getMatrices().pushMatrix();
        Render2D.blur(bgX + 15f, bgY + 15f, 1, 1, 0f, 0, alphaText);
        GifRender.drawBackground(bgX + 12.5f, bgY + 12.5f, 70, 30, 7, applyAlpha(-1, alpha));
        Render2D.rect(bgX + 15f, bgY + 15f, 25, 25, new Color(42, 42, 42, alpha).getRGB(), 15);
        GifRender.drawAvatar(bgX + 16f, bgY + 16f, 23, 23, 15, applyAlpha(-1, alpha));
        Render2D.rect(bgX + 33, bgY + 33, 5, 5, new Color(0, 255, 0, alpha).getRGB(), 10);
        context.getMatrices().popMatrix();

        Render2D.rect(bgX + 12.5f, bgY + 12.5f, 70, 30, new Color(0, 0, 0, alphaFon).getRGB(), 7);

        float textX = bgX + 44;
        float textY = bgY + 22;
        float maxTextWidth = 35f;
        float textHeight = 14f;

        float drawTextX = textX;
        if (username != null) {
            float textW = Fonts.BOLD.getWidth(username, 6);
            if (textW > maxTextWidth) {
                float overflow = textW - maxTextWidth;
                float scrollDuration = Math.max(1200.0F, overflow * 60.0F);
                float pauseDuration = 1000.0F;
                float totalPeriod = (scrollDuration + pauseDuration) * 2.0F;
                float t = (System.currentTimeMillis() % (long) totalPeriod);
                float progress;
                if (t < pauseDuration) {
                    progress = 0.0F;
                } else if (t < pauseDuration + scrollDuration) {
                    float p = (t - pauseDuration) / scrollDuration;
                    progress = (float) (0.5 - 0.5 * Math.cos(p * Math.PI));
                } else if (t < pauseDuration * 2.0F + scrollDuration) {
                    progress = 1.0F;
                } else {
                    float p = (t - (pauseDuration * 2.0F + scrollDuration)) / scrollDuration;
                    progress = (float) (0.5 + 0.5 * Math.cos(p * Math.PI));
                }
                drawTextX = textX - progress * overflow;
            }
        }

        Scissor.enable(textX, textY - 2, maxTextWidth, textHeight, FORCED_GUI_SCALE);
        if (username != null) {
            Fonts.BOLD.draw(username, drawTextX, textY, 6, new Color(255, 255, 255, alphaText).getRGB());
        }
        Render2D.blur(textX, textY + 7, 1, 1, 0f, 0, alphaText);
        Scissor.disable();

        Render2D.blur(textX, textY + 7, 1, 1, 0f, 0, alphaText);
    }

    private int applyAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }
}