package ezdlc.screens.hud;

import ezdlc.client.draggables.AbstractHudElement;
import ezdlc.events.api.EventHandler;
import ezdlc.events.api.EventManager;
import ezdlc.events.api.types.Listener;
import ezdlc.events.impl.KillEvent;
import ezdlc.screens.clickgui.ColorMath;
import ezdlc.screens.clickgui.UiColorUtils;
import ezdlc.screens.clickgui.newgui.ThemeManager;
import ezdlc.util.animations.Animation;
import ezdlc.util.animations.Direction;
import ezdlc.util.animations.OutBack;
import ezdlc.util.render.font.Fonts;
import lombok.Getter;
import net.minecraft.client.gui.DrawContext;

public class KillStreak extends AbstractHudElement implements Listener {

    @Getter
    private static KillStreak instance;

    private static final long STREAK_INCREMENT_COOLDOWN = 250L;

    private int currentStreak = 0;
    private long lastKillTime = 0L;
    private long streakResetTime = 0L;
    private long lastStreakIncrementTime = 0L;

    private String lastStreakStr = "";
    private String oldStreakStr = "";
    private long streakAnimStart = 0L;

    private final Animation pulseAnimation = new OutBack().setMs(300).setValue(1);

    public KillStreak() {
        super("KillStreak", 10, 30, 80, (int) HudStyle.ROW_HEIGHT, true);
        instance = this;
        startAnimation();
        EventManager.register(this);
    }

    @Override
    public void tick() {
        long now = System.currentTimeMillis();

        if (streakResetTime > 0L && now > streakResetTime) {
            currentStreak = 0;
            streakResetTime = 0L;
        }

        if (lastKillTime > 0L && now - lastKillTime > 5000L && currentStreak > 0) {
            streakResetTime = now + 3000L;
        }

        pulseAnimation.update();
    }

    @EventHandler
    public void onKill(KillEvent e) {
        long now = System.currentTimeMillis();

        if (now - lastStreakIncrementTime < STREAK_INCREMENT_COOLDOWN) {
            return;
        }

        currentStreak++;
        lastKillTime = now;
        lastStreakIncrementTime = now;
        streakResetTime = 0L;

        pulseAnimation.reset();
        pulseAnimation.setDirection(Direction.FORWARDS);

        if (currentStreak > 0 && currentStreak % 5 == 0) {
            pulseAnimation.setMs(600);
        }
    }

    @Override
    public void drawDraggable(DrawContext context, int alphaInt) {
        if (alphaInt <= 0) return;
        float alpha = alphaInt / 255.0f;
        long now = System.currentTimeMillis();

        String streakStr = String.valueOf(currentStreak);

        if (!streakStr.equals(lastStreakStr)) {
            oldStreakStr = lastStreakStr;
            lastStreakStr = streakStr;
            streakAnimStart = now;
        }

        float streakP = Math.min(1.0f, (now - streakAnimStart) / 220.0f);

        String label = "Streak";
        float labelW = Fonts.INTER_MEDIUM.getWidth(label, 6.0f);
        float valW = Fonts.INTER_MEDIUM.getWidth(streakStr, 6.0f);

        float leftPillW = 4.0f + labelW + 4.0f;
        float rightPillW = 4.0f + Math.max(valW, 10.0f) + 4.0f;
        float targetW = leftPillW + HudStyle.ROW_GAP + rightPillW;

        setWidth((int) Math.ceil(targetW));
        setHeight((int) Math.ceil(HudStyle.ROW_HEIGHT));

        float x = getX();
        float y = getY();

        HudStyle.drawPill(context, x, y, leftPillW, HudStyle.ROW_HEIGHT, alpha, HudStyle.PILL_RADIUS, HudStyle.HEADER_BG_ALPHA);
        Fonts.INTER_MEDIUM.draw(label, x + 4.0f, y + 2.5f, 6.0f,
                UiColorUtils.withAlpha(UiColorUtils.getTextMuted(), alpha));

        float rightX = x + leftPillW + HudStyle.ROW_GAP;
        HudStyle.drawPill(context, rightX, y, rightPillW, HudStyle.ROW_HEIGHT, alpha, HudStyle.PILL_RADIUS, HudStyle.ROW_BG_ALPHA);

        int accent = getStreakColor();
        float valX = rightX + 4.0f;
        if (streakP < 1.0f && !oldStreakStr.isEmpty()) {
            HudStyle.drawFlipText(Fonts.INTER_MEDIUM, streakStr, oldStreakStr, valX, y + 2.5f, 6.0f,
                    accent, alpha, streakP);
        } else {
            Fonts.INTER_MEDIUM.draw(streakStr, valX, y + 2.5f, 6.0f,
                    ColorMath.withAlpha(accent, (int) (255 * alpha)));
        }
    }

    private int getStreakColor() {
        if (currentStreak >= 20) return ColorMath.rgba(255, 69, 58, 255);
        if (currentStreak >= 10) return ColorMath.rgba(255, 149, 0, 255);
        if (currentStreak >= 5) return ColorMath.rgba(255, 204, 0, 255);
        return ThemeManager.get().currentAccent();
    }

    public int getCurrentStreak() {
        return currentStreak;
    }

    public void resetStreak() {
        currentStreak = 0;
        lastKillTime = 0L;
        streakResetTime = 0L;
    }
}
