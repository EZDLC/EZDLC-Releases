package ezdlc.screens.hud;

import ezdlc.Initialization;
import ezdlc.client.draggables.AbstractHudElement;
import ezdlc.countermine.trackers.gun.GunDetector;
import ezdlc.countermine.trackers.gun.GunType;
import ezdlc.screens.clickgui.ColorMath;
import ezdlc.screens.clickgui.UiColorUtils;
import ezdlc.screens.clickgui.newgui.ThemeManager;
import ezdlc.util.animations.Direction;
import ezdlc.util.render.font.Fonts;
import net.minecraft.client.gui.DrawContext;

public class GunInfo extends AbstractHudElement {

    private float animatedWidth = 50.0f;
    private long lastUpdateTime = System.currentTimeMillis();
    private static final float ANIMATION_SPEED = 8.0f;

    private String currentGun = "NONE";
    private long lastGunCheck = 0L;
    private static final long GUN_CHECK_MS = 150L;

    public GunInfo() {
        super("GunInfo", 300, 40, 50, (int) HudStyle.ROW_HEIGHT, true);
        stopAnimation();
    }

    @Override
    public boolean visible() {
        return !scaleAnimation.isFinished(Direction.BACKWARDS);
    }

    @Override
    public void tick() {
        startAnimation();

        long now = System.currentTimeMillis();
        if (now - lastGunCheck >= GUN_CHECK_MS && mc.player != null) {
            lastGunCheck = now;
            try {
                GunDetector gunDetector = Initialization.getInstance().getManager().getGunDetector();
                GunType gun = gunDetector.getCurrentGun();
                if (gun != null) {
                    var scope = gunDetector.getScopeType();
                    String gunName = gun.name();
                    if (scope.inScope()) gunName += " " + scope.name() + " SCOPE";
                    this.currentGun = gunName.replace("_", " ");
                } else {
                    currentGun = "NONE";
                }
            } catch (Exception ignored) {}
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

        String label = "Gun";
        String value = currentGun;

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

        HudStyle.drawPill(context, x, y, leftPillW, HudStyle.ROW_HEIGHT, alpha, HudStyle.PILL_RADIUS, HudStyle.ROW_BG_ALPHA);
        Fonts.INTER_MEDIUM.draw(label, x + 4.0f, y + 2.5f, 6.0f,
                UiColorUtils.withAlpha(UiColorUtils.getTextMuted(), alpha));

        float rightX = x + leftPillW + HudStyle.ROW_GAP;
        HudStyle.drawPill(context, rightX, y, rightPillW, HudStyle.ROW_HEIGHT, alpha, HudStyle.PILL_RADIUS, HudStyle.HEADER_BG_ALPHA);

        boolean has = !"NONE".equals(currentGun);
        int valColor = has ? ThemeManager.get().currentAccent() : UiColorUtils.getTextMuted();
        Fonts.INTER_MEDIUM.draw(value, rightX + 4.0f, y + 2.5f, 6.0f,
                ColorMath.withAlpha(valColor, (int) (255 * alpha)));
    }
}
