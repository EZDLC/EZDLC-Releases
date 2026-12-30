package ezdlc.screens.hud;

import ezdlc.client.draggables.AbstractHudElement;
import ezdlc.modules.impl.render.HUD;
import ezdlc.screens.clickgui.ColorMath;
import ezdlc.screens.clickgui.UiColorUtils;
import ezdlc.screens.clickgui.GuiTextures;
import ezdlc.screens.clickgui.newgui.ThemeManager;
import ezdlc.screens.clickgui.ScissorStackUtils;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;
import ezdlc.util.string.PlayerInteractionHelper;
import ezdlc.mixin.BossBarHudAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;

public class Watermark extends AbstractHudElement {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");
    private static final Identifier IC_FPS = Identifier.of("ezdlc", "textures/hud/fps.png");
    private static final Identifier IC_PING = Identifier.of("ezdlc", "textures/hud/ping.png");
    private static final Identifier IC_TIME = Identifier.of("ezdlc", "textures/hud/time.png");
    private static final Identifier IC_BPS = Identifier.of("ezdlc", "textures/hud/bps.png");
    private static final Identifier IC_USER = Identifier.of("ezdlc", "textures/hud/user.png");

    private static final int TOP_MARGIN = 5;

    private float animatedWidth = 100.0f;
    private float animatedX = -1f;
    private float animatedY = -1f;
    private long lastFrameTime = 0L;

    private String curFpsVal = "";
    private String curPingVal = "";
    private String curBpsVal = "";
    private String curTimeStr = "";

    private String oldFpsVal = "";
    private String oldPingVal = "";
    private String oldBpsVal = "";
    private String oldTimeStr = "";

    private float fpsFlip = 1.0f;
    private float pingFlip = 1.0f;
    private float bpsFlip = 1.0f;
    private float timeFlip = 1.0f;

    public Watermark() {
        super("Watermark", 5, TOP_MARGIN, 100, (int) HudStyle.CAPSULE_HEIGHT, false);
        startAnimation();
    }

    @Override
    public boolean visible() {
        return true;
    }

    @Override
    public void tick() {
    }

    @Override
    public void drawDraggable(DrawContext context, int alphaInt) {
        if (alphaInt <= 0) return;
        float alpha = alphaInt / 255.0f;
        long now = System.currentTimeMillis();

        float dt = lastFrameTime <= 0L ? 0.016f : Math.min(0.1f, (now - lastFrameTime) / 1000.0f);
        lastFrameTime = now;
        float k = (float) (1.0 - Math.pow(0.001, dt * 8.0f));

        MinecraftClient client = MinecraftClient.getInstance();
        int fps = client.getCurrentFps();
        int ping = PlayerInteractionHelper.getPing();
        String rawName = client.getSession() != null ? client.getSession().getUsername() : "User";
        String userName = ezdlc.modules.impl.misc.NameProtect.isEnabled()
                ? ezdlc.modules.impl.misc.NameProtect.getReplaceName()
                : rawName;
        String timeStr = LocalTime.now().format(TIME_FORMAT);
        String fpsVal = String.valueOf(fps);
        String pingVal = String.valueOf(ping);

        boolean showBps = HUD.getInstance() != null && HUD.getInstance().showBps.isValue();
        String bpsVal = String.format(Locale.US, "%.1f", PlayerInteractionHelper.getBPS());

        if (!fpsVal.equals(curFpsVal)) { oldFpsVal = curFpsVal; curFpsVal = fpsVal; fpsFlip = 0.0f; }
        if (!pingVal.equals(curPingVal)) { oldPingVal = curPingVal; curPingVal = pingVal; pingFlip = 0.0f; }
        if (!bpsVal.equals(curBpsVal)) { oldBpsVal = curBpsVal; curBpsVal = bpsVal; bpsFlip = 0.0f; }
        if (!timeStr.equals(curTimeStr)) { oldTimeStr = curTimeStr; curTimeStr = timeStr; timeFlip = 0.0f; }

        fpsFlip = Math.min(1.0f, fpsFlip + dt / 0.32f);
        pingFlip = Math.min(1.0f, pingFlip + dt / 0.32f);
        bpsFlip = Math.min(1.0f, bpsFlip + dt / 0.28f);
        timeFlip = Math.min(1.0f, timeFlip + dt / 0.35f);

        float iconSize = 7.5f;
        float iconGap = 2.5f;

        float logoW = 16.0f;
        float logoH = 8.5f;
        float logoChipW = logoW;

        float userTextW = Fonts.INTER_MEDIUM.getWidth(userName, 6.0f);
        float userChipW = iconSize + iconGap + userTextW;

        float fpsNumW = Fonts.INTER_MEDIUM.getWidth(fpsVal, 6.0f);
        float fpsUnitW = Fonts.INTER_MEDIUM.getWidth("FPS", 6.0f);
        float fpsChipW = iconSize + iconGap + fpsNumW + 2.0f + fpsUnitW;

        float pingNumW = Fonts.INTER_MEDIUM.getWidth(pingVal, 6.0f);
        float pingUnitW = Fonts.INTER_MEDIUM.getWidth("MS", 6.0f);
        float pingChipW = iconSize + iconGap + pingNumW + 2.0f + pingUnitW;

        float timeTextW = Fonts.INTER_MEDIUM.getWidth(timeStr, 6.0f);
        float timeChipW = iconSize + iconGap + timeTextW;

        float bpsNumW = Fonts.INTER_MEDIUM.getWidth(bpsVal, 6.0f);
        float bpsUnitW = Fonts.INTER_MEDIUM.getWidth("BPS", 6.0f);
        float bpsChipW = iconSize + iconGap + bpsNumW + 2.0f + bpsUnitW;

        float chipGap = 5.0f;
        float pad = 4.0f;

        float targetW = pad + logoChipW + chipGap + userChipW + chipGap + fpsChipW + chipGap + pingChipW + chipGap + timeChipW;
        if (showBps) {
            targetW += chipGap + bpsChipW;
        }
        targetW += pad;

        animatedWidth += (targetW - animatedWidth) * k;

        int screenW = client.getWindow().getScaledWidth();
        float targetX = (screenW - animatedWidth) / 2.0f;
        if (animatedX < 0f) animatedX = targetX;
        animatedX += (targetX - animatedX) * k;

        int bossBarsCount = 0;
        if (client.inGameHud != null && client.inGameHud.getBossBarHud() instanceof BossBarHudAccessor accessor) {
            Map<?, ?> bossBars = accessor.getBossBars();
            if (bossBars != null) {
                bossBarsCount = bossBars.size();
            }
        }
        float targetY = bossBarsCount > 0 ? (12 + bossBarsCount * 19 + 10.0f) : TOP_MARGIN;
        if (animatedY < 0f) animatedY = targetY;
        animatedY += (targetY - animatedY) * k;

        setWidth((int) Math.ceil(animatedWidth));
        setHeight((int) Math.ceil(HudStyle.CAPSULE_HEIGHT));
        setX((int) Math.round(animatedX));
        setY((int) Math.round(animatedY));

        float x = Math.round(animatedX * 2.0f) / 2.0f;
        float y = Math.round(animatedY * 2.0f) / 2.0f;
        float h = HudStyle.CAPSULE_HEIGHT;
        float w = animatedWidth;

        HudStyle.drawCapsule(context, x, y, w, h, alpha, HudStyle.CAPSULE_RADIUS);

        float cx = x + pad;
        float textY = y + 4.5f;
        float iconY = y + (h - iconSize) / 2.0f;
        int accent = ThemeManager.get().currentAccent();
        int textCol = UiColorUtils.withAlpha(UiColorUtils.getText(), alpha);
        int mutedCol = UiColorUtils.withAlpha(UiColorUtils.getTextMuted(), alpha);

        Render2D.textureLinear(GuiTextures.IC_LOGOTYPE, cx, y + (h - logoH) / 2.0f, logoW, logoH,
                ColorMath.withAlpha(accent, (int) (255 * alpha)));
        cx += logoChipW + chipGap;

        Render2D.textureLinear(IC_USER, cx, iconY, iconSize, iconSize, mutedCol);
        cx += iconSize + iconGap;
        Fonts.INTER_MEDIUM.draw(userName, cx, textY, 6.0f, textCol);
        cx += userTextW + chipGap;

        Render2D.textureLinear(IC_FPS, cx, iconY, iconSize, iconSize, mutedCol);
        cx += iconSize + iconGap;
        float fpsFieldW = Math.max(fpsNumW, Fonts.INTER_MEDIUM.getWidth(oldFpsVal, 6.0f));
        ScissorStackUtils.push(context, cx - 1.0f, y, fpsFieldW + 2.0f, h);
        float drawnFpsW = HudStyle.drawFlipText(Fonts.INTER_MEDIUM, curFpsVal, oldFpsVal, cx, textY, 6.0f, mutedCol, alpha, fpsFlip);
        ScissorStackUtils.pop(context);
        cx += drawnFpsW + 2.0f;
        Fonts.INTER_MEDIUM.draw("FPS", cx, textY, 6.0f, textCol);
        cx += fpsUnitW + chipGap;

        Render2D.textureLinear(IC_PING, cx, iconY, iconSize, iconSize, mutedCol);
        cx += iconSize + iconGap;
        float pingFieldW = Math.max(pingNumW, Fonts.INTER_MEDIUM.getWidth(oldPingVal, 6.0f));
        ScissorStackUtils.push(context, cx - 1.0f, y, pingFieldW + 2.0f, h);
        float drawnPingW = HudStyle.drawFlipText(Fonts.INTER_MEDIUM, curPingVal, oldPingVal, cx, textY, 6.0f, mutedCol, alpha, pingFlip);
        ScissorStackUtils.pop(context);
        cx += drawnPingW + 2.0f;
        Fonts.INTER_MEDIUM.draw("MS", cx, textY, 6.0f, textCol);
        cx += pingUnitW + chipGap;

        Render2D.textureLinear(IC_TIME, cx, iconY, iconSize, iconSize, mutedCol);
        cx += iconSize + iconGap;
        float timeFieldW = Math.max(timeTextW, Fonts.INTER_MEDIUM.getWidth(oldTimeStr, 6.0f));
        ScissorStackUtils.push(context, cx - 1.0f, y, timeFieldW + 2.0f, h);
        float drawnTimeW = HudStyle.drawFlipText(Fonts.INTER_MEDIUM, curTimeStr, oldTimeStr, cx, textY, 6.0f, textCol, alpha, timeFlip);
        ScissorStackUtils.pop(context);
        cx += drawnTimeW;

        if (showBps) {
            cx += chipGap;
            Render2D.textureLinear(IC_BPS, cx, iconY, iconSize, iconSize, mutedCol);
            cx += iconSize + iconGap;
            float bpsFieldW = Math.max(bpsNumW, Fonts.INTER_MEDIUM.getWidth(oldBpsVal, 6.0f));
            ScissorStackUtils.push(context, cx - 1.0f, y, bpsFieldW + 2.0f, h);
            float drawnBpsW = HudStyle.drawFlipText(Fonts.INTER_MEDIUM, curBpsVal, oldBpsVal, cx, textY, 6.0f, mutedCol, alpha, bpsFlip);
            ScissorStackUtils.pop(context);
            cx += drawnBpsW + 2.0f;
            Fonts.INTER_MEDIUM.draw("BPS", cx, textY, 6.0f, textCol);
        }
    }
}