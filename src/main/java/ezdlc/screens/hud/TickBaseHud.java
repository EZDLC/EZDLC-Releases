package ezdlc.screens.hud;

import ezdlc.client.draggables.AbstractHudElement;
import ezdlc.modules.impl.rage.TickBase;
import ezdlc.screens.clickgui.ColorMath;
import ezdlc.screens.clickgui.UiColorUtils;
import ezdlc.screens.clickgui.newgui.ThemeManager;
import ezdlc.util.animations.Direction;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;
import net.minecraft.client.gui.DrawContext;

import java.util.Locale;

public class TickBaseHud extends AbstractHudElement {

    private static final float CARD_WIDTH = 116.0f;
    private static final float CARD_HEIGHT = 24.0f;
    private static final float PADDING_X = 6.0f;
    private static final float BAR_HEIGHT = 3.5f;

    private float visualProgress = 0.0f;
    private long lastDrawNs = 0L;

    public TickBaseHud() {
        super("TickBase", 12, 120, (int) CARD_WIDTH, (int) CARD_HEIGHT, true);
        stopAnimation();
    }

    @Override
    public boolean visible() {
        return !scaleAnimation.isFinished(Direction.BACKWARDS);
    }

    @Override
    public void tick() {
        TickBase tickBase = TickBase.getInstance();
        boolean active = (tickBase != null && tickBase.isState()) || isChat(mc.currentScreen);
        if (active) {
            startAnimation();
        } else {
            stopAnimation();
        }
    }

    @Override
    public void drawDraggable(DrawContext context, int alphaInt) {
        if (alphaInt <= 0) return;
        float alpha = alphaInt / 255.0f;

        long nowNs = System.nanoTime();
        float dt = lastDrawNs > 0L
                ? (float) Math.min(0.05, Math.max(0.0, (nowNs - lastDrawNs) / 1_000_000_000.0))
                : 0.016f;
        lastDrawNs = nowNs;

        TickBase tickBase = TickBase.getInstance();
        double maxMs = tickBase != null ? Math.max(50.0, tickBase.getMaxBalanceMs()) : 200.0;
        double displayMs = tickBase != null ? tickBase.getDisplayBalanceMs(nowNs) : 0.0;
        double maxTicks = maxMs / 50.0;
        double currentTicks = displayMs / 50.0;

        float targetProgress = (float) Math.max(0.0, Math.min(1.0, displayMs / maxMs));
        if (tickBase == null || !tickBase.isState()) {
            if (isChat(mc.currentScreen)) {
                targetProgress = 0.75f;
                currentTicks = 3.0;
                maxTicks = 4.0;
            }
        }

        float blend = Math.min(1.0f, dt * 14.0f);
        visualProgress += (targetProgress - visualProgress) * blend;

        setWidth((int) Math.ceil(CARD_WIDTH));
        setHeight((int) Math.ceil(CARD_HEIGHT));

        float x = getX();
        float y = getY();

        HudStyle.drawPill(context, x, y, CARD_WIDTH, CARD_HEIGHT, alpha, HudStyle.PILL_RADIUS, HudStyle.ROW_BG_ALPHA);

        int accentColor = resolveStatusColor(tickBase);
        String statusText = resolveStatusText(tickBase);
        String ticksText = String.format(Locale.US, "%.1f/%.0ft", currentTicks, maxTicks);

        Fonts.INTER_SEMIBOLD.draw("TickBase", x + PADDING_X, y + 4.5f, 6.0f,
                UiColorUtils.withAlpha(UiColorUtils.getText(), alpha));

        float ticksW = Fonts.INTER_MEDIUM.getWidth(ticksText, 5.5f);
        Fonts.INTER_MEDIUM.draw(ticksText, x + CARD_WIDTH - PADDING_X - ticksW, y + 4.7f, 5.5f,
                ColorMath.withAlpha(accentColor, (int) (255 * alpha)));

        float statusW = Fonts.INTER_MEDIUM.getWidth(statusText, 5.2f);
        Fonts.INTER_MEDIUM.draw(statusText, x + CARD_WIDTH - PADDING_X - ticksW - 4.0f - statusW, y + 4.9f, 5.2f,
                UiColorUtils.withAlpha(UiColorUtils.getTextMuted(), alpha));

        float barX = x + PADDING_X;
        float barY = y + CARD_HEIGHT - PADDING_X - BAR_HEIGHT + 1.5f;
        float barW = CARD_WIDTH - PADDING_X * 2.0f;
        float barRadius = BAR_HEIGHT / 2.0f;

        int trackColor = ColorMath.rgba(255, 255, 255, (int) (28 * alpha));
        Render2D.rect(barX, barY, barW, BAR_HEIGHT, trackColor, barRadius);

        float fillW = barW * Math.max(0.0f, Math.min(1.0f, visualProgress));
        if (fillW > 0.5f) {
            Render2D.rect(barX, barY, Math.max(BAR_HEIGHT, fillW), BAR_HEIGHT,
                    ColorMath.withAlpha(accentColor, (int) (240 * alpha)), barRadius);
        }
    }

    private String resolveStatusText(TickBase tickBase) {
        if (tickBase == null || !tickBase.isState()) {
            return isChat(mc.currentScreen) ? "READY" : "OFF";
        }
        if (tickBase.getPauseTicks() > 0) {
            return "CD";
        }
        if (tickBase.isPendingKeyBurst()) {
            return "ARMED";
        }
        return switch (tickBase.getPhase()) {
            case CHARGING -> "CHARGE";
            case READY -> "READY";
            case RELEASING -> "BURST";
            case IDLE -> "IDLE";
        };
    }

    private int resolveStatusColor(TickBase tickBase) {
        if (tickBase == null || !tickBase.isState()) {
            return isChat(mc.currentScreen) ? ThemeManager.get().currentAccent() : UiColorUtils.getTextMuted();
        }
        if (tickBase.getPauseTicks() > 0) {
            return 0xFFFFAA44;
        }
        if (tickBase.isPendingKeyBurst()) {
            return 0xFFFFDD55;
        }
        return switch (tickBase.getPhase()) {
            case RELEASING -> 0xFFFF5555;
            case READY -> 0xFF55FF77;
            case CHARGING -> ThemeManager.get().currentAccent();
            case IDLE -> UiColorUtils.getTextMuted();
        };
    }
}
