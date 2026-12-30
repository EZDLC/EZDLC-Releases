package ezdlc.screens.hud;

import ezdlc.Initialization;
import ezdlc.client.draggables.AbstractHudElement;
import ezdlc.countermine.core.CMData;
import ezdlc.screens.clickgui.ColorMath;
import ezdlc.screens.clickgui.UiColorUtils;
import ezdlc.util.animations.Direction;
import ezdlc.util.render.font.Fonts;
import net.minecraft.client.gui.DrawContext;

import java.util.Locale;

public class BombInfo extends AbstractHudElement {

    private static final float BOMB_TIMER_SECONDS = 40.0f;

    private float animatedWidth = 50.0f;
    private long lastUpdateTime = System.currentTimeMillis();
    private static final float ANIMATION_SPEED = 8.0f;

    private String currentStatus = "NO BOMB";
    private boolean bombPlanted = false;
    private boolean bombDefused = false;
    private long lastCheck = 0L;
    private static final long CHECK_MS = 50L;

    public BombInfo() {
        super("BombInfo", 300, 60, 50, (int) HudStyle.ROW_HEIGHT, true);
        stopAnimation();
    }

    @Override
    public boolean visible() {
        if (bombPlanted || bombDefused || isChat(mc.currentScreen)) return true;
        return !scaleAnimation.isFinished(Direction.BACKWARDS);
    }

    @Override
    public void tick() {
        long now = System.currentTimeMillis();
        if (now - lastCheck >= CHECK_MS) {
            lastCheck = now;
            try {
                CMData data = Initialization.getInstance().getManager().getCmData();
                bombPlanted = data.isBombPlanted();
                bombDefused = data.isBombDefused();

                if (!bombPlanted && bombDefused) {
                    currentStatus = "DEFUSED";
                    return;
                }

                if (bombPlanted) {
                    long elapsedMs = System.currentTimeMillis() - data.getBombDate();
                    float remaining = BOMB_TIMER_SECONDS - (elapsedMs / 1000.0f);
                    if (remaining < 0.0f) remaining = 0.0f;

                    currentStatus = String.format(Locale.US, "%.1fs", remaining);
                } else {
                    currentStatus = "NO BOMB";
                }
            } catch (Exception ignored) {
                bombPlanted = false;
                currentStatus = "ERROR";
            }
        }

        if (bombPlanted || isChat(mc.currentScreen)) {
            startAnimation();
        } else {
            stopAnimation();
        }
    }

    private float lerp(float current, float target, float deltaTime) {
        float factor = (float) (1.0 - Math.pow(0.001, deltaTime * ANIMATION_SPEED));
        return current + (target - current) * factor;
    }

    @Override
    public void drawDraggable(DrawContext context, int alphaInt) {
        if (alphaInt <= 0) return;
        float alpha = alphaInt / 255.0f;

        long now = System.currentTimeMillis();
        float dt = Math.min((now - lastUpdateTime) / 1000.0f, 0.1f);
        lastUpdateTime = now;

        if (bombPlanted) {
            try {
                CMData data = Initialization.getInstance().getManager().getCmData();
                if (data != null && data.isBombPlanted()) {
                    long bDate = data.getBombDate();
                    if (bDate > 0) {
                        long elapsedMs = now - bDate;
                        float remaining = BOMB_TIMER_SECONDS - (elapsedMs / 1000.0f);
                        if (remaining < 0.0f) remaining = 0.0f;
                        currentStatus = String.format(Locale.US, "%.1fs", remaining);
                    }
                }
            } catch (Exception ignored) {}
        }

        String label = "Bomb";
        String value = currentStatus;

        float wLbl = Fonts.INTER_MEDIUM.getWidth(label, 6.0f);
        float wVal = Fonts.INTER_MEDIUM.getWidth(value, 6.0f);
        float leftPillW = 4.0f + wLbl + 4.0f;
        float rightPillW = 4.0f + wVal + 4.0f;
        float targetW = leftPillW + HudStyle.ROW_GAP + rightPillW;

        animatedWidth = lerp(animatedWidth, targetW, dt);
        if (Math.abs(animatedWidth - targetW) < 0.4f) animatedWidth = targetW;

        setWidth((int) Math.ceil(animatedWidth));
        setHeight((int) Math.ceil(HudStyle.ROW_HEIGHT));

        float x = getX();
        float y = getY();

        HudStyle.drawPill(context, x, y, leftPillW, HudStyle.ROW_HEIGHT, alpha, HudStyle.PILL_RADIUS, HudStyle.HEADER_BG_ALPHA);
        Fonts.INTER_MEDIUM.draw(label, x + 4.0f, y + 2.5f, 6.0f,
                UiColorUtils.withAlpha(UiColorUtils.getTextMuted(), alpha));

        float rightX = x + leftPillW + HudStyle.ROW_GAP;
        HudStyle.drawPill(context, rightX, y, rightPillW, HudStyle.ROW_HEIGHT, alpha, HudStyle.PILL_RADIUS, HudStyle.ROW_BG_ALPHA);

        int valColor;
        if (bombPlanted && !bombDefused) {
            valColor = ColorMath.rgba(255, 69, 58, 255);
        } else if (!bombPlanted && bombDefused) {
            valColor = ColorMath.rgba(0, 255, 0, 255);
        } else {
            valColor = UiColorUtils.getTextMuted();
        }

        Fonts.INTER_MEDIUM.draw(value, rightX + 4.0f, y + 2.5f, 6.0f,
                ColorMath.withAlpha(valColor, (int) (255 * alpha)));
    }
}