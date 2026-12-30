package ezdlc.screens.hud;

import ezdlc.client.draggables.AbstractHudElement;
import ezdlc.modules.impl.render.HUD;
import ezdlc.screens.clickgui.ColorMath;
import ezdlc.screens.clickgui.UiColorUtils;
import ezdlc.screens.clickgui.newgui.ThemeManager;
import ezdlc.util.render.font.Fonts;
import ezdlc.util.string.PlayerInteractionHelper;
import net.minecraft.client.gui.DrawContext;

import java.util.Locale;

public class Info extends AbstractHudElement {

    private float animatedWidth = 120.0f;
    private long lastFrameTime = 0L;

    public Info() {
        super("Info", 10, 5, 120, (int) HudStyle.CAPSULE_HEIGHT, true);
        startAnimation();
    }

    @Override
    public void tick() {
    }

    @Override
    public void drawDraggable(DrawContext context, int alphaInt) {
        if (alphaInt <= 0) return;
        if (mc.player == null) return;

        float alpha = alphaInt / 255.0f;
        long now = System.currentTimeMillis();

        float dt = lastFrameTime <= 0L ? 0.016f : Math.min(0.1f, (now - lastFrameTime) / 1000.0f);
        lastFrameTime = now;
        float k = (float) (1.0 - Math.pow(0.001, dt * 8.0f));

        boolean showBps = HUD.getInstance() != null && HUD.getInstance().showBps.isValue();

        int px = (int) mc.player.getX();
        int py = (int) mc.player.getY();
        int pz = (int) mc.player.getZ();

        String xVal = String.valueOf(px);
        String yVal = String.valueOf(py);
        String zVal = String.valueOf(pz);
        String bpsVal = String.format(Locale.US, "%.1f", PlayerInteractionHelper.getBPS());

        float wXLbl = Fonts.INTER_REGULAR.getWidth("X", 6.0f);
        float wYLbl = Fonts.INTER_REGULAR.getWidth("Y", 6.0f);
        float wZLbl = Fonts.INTER_REGULAR.getWidth("Z", 6.0f);
        float wXVal = Fonts.INTER_MEDIUM.getWidth(xVal, 6.0f);
        float wYVal = Fonts.INTER_MEDIUM.getWidth(yVal, 6.0f);
        float wZVal = Fonts.INTER_MEDIUM.getWidth(zVal, 6.0f);
        float wBpsVal = Fonts.INTER_MEDIUM.getWidth(bpsVal, 6.0f);
        float wBpsUnit = Fonts.INTER_REGULAR.getWidth("BPS", 6.0f);

        float pad = 5.0f;
        float gap = 2.0f;
        float divGap = 5.0f;

        float targetW = pad
                + wXLbl + gap + wXVal + divGap + HudStyle.DIVIDER_WIDTH + divGap
                + wYLbl + gap + wYVal + divGap + HudStyle.DIVIDER_WIDTH + divGap
                + wZLbl + gap + wZVal;

        if (showBps) {
            targetW += divGap + HudStyle.DIVIDER_WIDTH + divGap + wBpsVal + gap + wBpsUnit;
        }
        targetW += pad;

        animatedWidth += (targetW - animatedWidth) * k;

        setWidth((int) Math.ceil(animatedWidth));
        setHeight((int) Math.ceil(HudStyle.CAPSULE_HEIGHT));

        float x = getX();
        float y = getY();
        float h = HudStyle.CAPSULE_HEIGHT;
        float w = animatedWidth;

        HudStyle.drawCapsule(context, x, y, w, h, alpha, HudStyle.CAPSULE_RADIUS);

        float textY = y + 4.5f;
        float divCenterY = y + h / 2.0f;
        float cx = x + pad;

        int textCol = UiColorUtils.withAlpha(UiColorUtils.getText(), alpha);
        int mutedCol = UiColorUtils.withAlpha(UiColorUtils.getTextMuted(), alpha);

        Fonts.INTER_REGULAR.draw("X", cx, textY, 6.0f, mutedCol);
        cx += wXLbl + gap;
        Fonts.INTER_MEDIUM.draw(xVal, cx, textY, 6.0f, textCol);
        cx += wXVal + divGap;

        HudStyle.drawDivider(cx, divCenterY, alpha);
        cx += HudStyle.DIVIDER_WIDTH + divGap;

        Fonts.INTER_REGULAR.draw("Y", cx, textY, 6.0f, mutedCol);
        cx += wYLbl + gap;
        Fonts.INTER_MEDIUM.draw(yVal, cx, textY, 6.0f, textCol);
        cx += wYVal + divGap;

        HudStyle.drawDivider(cx, divCenterY, alpha);
        cx += HudStyle.DIVIDER_WIDTH + divGap;

        Fonts.INTER_REGULAR.draw("Z", cx, textY, 6.0f, mutedCol);
        cx += wZLbl + gap;
        Fonts.INTER_MEDIUM.draw(zVal, cx, textY, 6.0f, textCol);
        cx += wZVal;

        if (showBps) {
            cx += divGap;
            HudStyle.drawDivider(cx, divCenterY, alpha);
            cx += HudStyle.DIVIDER_WIDTH + divGap;

            Fonts.INTER_MEDIUM.draw(bpsVal, cx, textY, 6.0f, textCol);
            cx += wBpsVal + gap;
            Fonts.INTER_REGULAR.draw("BPS", cx, textY, 6.0f, mutedCol);
        }
    }
}
