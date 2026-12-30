package ezdlc.screens.hud;

import ezdlc.client.draggables.AbstractHudElement;
import ezdlc.countermine.trackers.EffectTracker;
import ezdlc.modules.impl.render.FlashTimer;
import ezdlc.screens.clickgui.ColorMath;
import ezdlc.screens.clickgui.UiColorUtils;
import ezdlc.screens.clickgui.newgui.ThemeManager;
import ezdlc.util.animations.Direction;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;
import net.minecraft.client.gui.DrawContext;

import java.util.Locale;

public class FlashTimerHud extends AbstractHudElement {

    private static final float CARD_WIDTH = 116.0f;
    private static final float CARD_HEIGHT = 24.0f;
    private static final float PADDING_X = 6.0f;
    private static final float BAR_HEIGHT = 3.5f;

    private float visualProgress = 0.0f;
    private long lastDrawNs = 0L;

    public FlashTimerHud() {
        super("FlashTimer", 12, 150, (int) CARD_WIDTH, (int) CARD_HEIGHT, true);
        stopAnimation();
    }

    @Override
    public boolean visible() {
        return !scaleAnimation.isFinished(Direction.BACKWARDS);
    }

    @Override
    public void tick() {
        FlashTimer flashTimer = FlashTimer.getInstance();
        EffectTracker effectTracker = EffectTracker.getInstance();
        boolean flashed = effectTracker != null && effectTracker.isFlashed();
        boolean active = flashTimer != null && flashTimer.isState() && (flashed || isChat(mc.currentScreen));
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

        EffectTracker effectTracker = EffectTracker.getInstance();
        long remainingMs = effectTracker != null ? effectTracker.getFlashRemainingMs() : 0L;
        float targetProgress = effectTracker != null ? effectTracker.getFlashProgress() : 0.0f;

        if (remainingMs <= 0L && isChat(mc.currentScreen)) {
            remainingMs = 1500L;
            targetProgress = 0.75f;
        }

        float blend = Math.min(1.0f, dt * 14.0f);
        visualProgress += (targetProgress - visualProgress) * blend;

        setWidth((int) Math.ceil(CARD_WIDTH));
        setHeight((int) Math.ceil(CARD_HEIGHT));

        float x = getX();
        float y = getY();

        HudStyle.drawPill(context, x, y, CARD_WIDTH, CARD_HEIGHT, alpha, HudStyle.PILL_RADIUS, HudStyle.ROW_BG_ALPHA);

        int accentColor = ThemeManager.get().currentAccent();
        String timeText = String.format(Locale.US, "%.1fs", remainingMs / 1000.0f);

        Fonts.INTER_SEMIBOLD.draw("FlashTimer", x + PADDING_X, y + 4.5f, 6.0f,
                UiColorUtils.withAlpha(UiColorUtils.getText(), alpha));

        float timeW = Fonts.INTER_MEDIUM.getWidth(timeText, 5.5f);
        Fonts.INTER_MEDIUM.draw(timeText, x + CARD_WIDTH - PADDING_X - timeW, y + 4.7f, 5.5f,
                ColorMath.withAlpha(accentColor, (int) (255 * alpha)));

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
}
