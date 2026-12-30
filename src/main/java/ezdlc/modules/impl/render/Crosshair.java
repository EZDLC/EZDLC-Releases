package ezdlc.modules.impl.render;

import ezdlc.Initialization;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.trackers.gun.GunDetector;
import ezdlc.countermine.trackers.gun.GunType;
import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.DrawEvent;
import ezdlc.modules.impl.legit.NoRecoil;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.ColorSetting;
import ezdlc.modules.module.setting.implement.SeparatorSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.Instance;
import ezdlc.util.render.Render2D;
import lombok.Getter;
import net.minecraft.world.GameMode;

@Getter
public class Crosshair extends ModuleStructure {
    public static Crosshair getInstance() {
        return Instance.get(Crosshair.class);
    }

    BooleanSetting onlySniper = new BooleanSetting("Only Sniper", "Show crosshair only with sniper rifles")
            .setValue(true);
    BooleanSetting notInScope = new BooleanSetting("Not In Scope", "Don't show crosshair when scoped")
            .setValue(true);
    BooleanSetting recoilCrosshair = new BooleanSetting("Recoil Crosshair", "Show recoil crosshair")
            .setValue(true);

    ColorSetting color = new ColorSetting("Color", "Crosshair color")
            .value(0xFFFFFFFF);
    SliderSettings size = new SliderSettings("Size", "Crosshair line size")
            .setValue(10.0F).range(0.5F, 10.0F);
    SliderSettings thickness = new SliderSettings("Thickness", "Line thickness")
            .setValue(1.5F).range(0.5F, 4.0F);
    SliderSettings gap = new SliderSettings("Gap", "Center gap")
            .setValue(3.0F).range(0.0F, 15.0F);
    BooleanSetting dot = new BooleanSetting("Center Dot", "Draw dot in the center")
            .setValue(true);
    SliderSettings dotSize = new SliderSettings("Dot Size", "Center dot size")
            .setValue(1.0F).range(1.0F, 8.0F)
            .visible(dot::isValue);

    ColorSetting recoilColor = new ColorSetting("Recoil Color", "Crosshair color during recoil")
            .value(0xFFFF0000);
    SliderSettings recoilSize = new SliderSettings("Recoil Size", "Crosshair line size during recoil")
            .setValue(10.0F).range(0.5F, 10.0F);
    SliderSettings recoilThickness = new SliderSettings("Recoil Thickness", "Line thickness during recoil")
            .setValue(1.5F).range(0.5F, 4.0F);
    SliderSettings recoilGap = new SliderSettings("Recoil Gap", "Center gap during recoil")
            .setValue(3.0F).range(0.0F, 15.0F);
    BooleanSetting recoilDot = new BooleanSetting("Recoil Center Dot", "Draw dot during recoil")
            .setValue(true);
    SliderSettings recoilDotSize = new SliderSettings("Recoil Dot Size", "Center dot size during recoil")
            .setValue(1.0F).range(1.0F, 8.0F)
            .visible(recoilDot::isValue);

    private final CMData cmData;

    private float smoothOffsetX = 0f;
    private float smoothOffsetY = 0f;
    private long lastFrameTime = 0;
    private float recoilAnim = 0f;
    private long lastRecoilAnimTime = System.currentTimeMillis();

    public Crosshair() {
        super("Crosshair", "Simple custom crosshair", ModuleCategory.RENDER);
        settings(
                onlySniper, notInScope, recoilCrosshair,
                new SeparatorSetting("Main Crosshair"),
                color, size, thickness, gap, dot, dotSize,
                new SeparatorSetting("Recoil Crosshair"),
                recoilColor, recoilSize, recoilThickness, recoilGap, recoilDot, recoilDotSize
        );
        cmData = Initialization.getInstance().getManager().getCmData();
    }

    @Override
    public void deactivate() {
        smoothOffsetX = 0f;
        smoothOffsetY = 0f;
        lastFrameTime = 0;
        recoilAnim = 0f;
        lastRecoilAnimTime = 0;
    }

    @EventHandler
    public void recoil(DrawEvent e) {
        long nowMs = System.currentTimeMillis();
        float animDt = lastRecoilAnimTime > 0 ? Math.min((nowMs - lastRecoilAnimTime) / 1000f, 0.1f) : 1.0f / 60.0f;
        lastRecoilAnimTime = nowMs;

        boolean active = mc.player != null
                && mc.player.getGameMode() != GameMode.SPECTATOR
                && recoilCrosshair.isValue();

        NoRecoil nr = NoRecoil.getInstance();
        boolean hasActiveRecoil = active && nr.isControlling();
        if (hasActiveRecoil && nr.isState() && nr.getSilentAim().isValue()) hasActiveRecoil = false;

        float target = hasActiveRecoil ? 1.0f : 0.0f;
        float animSpeed = target == 0f ? 14.0f : 16.0f;
        recoilAnim += (target - recoilAnim) * Math.min(1.0f, animSpeed * animDt);
        if (target == 0f && recoilAnim < 0.001f) recoilAnim = 0f;

        if (recoilAnim <= 0.001f) {
            smoothOffsetX = 0f;
            smoothOffsetY = 0f;
            lastFrameTime = 0;
            return;
        }

        float screenWidth = Render2D.getFixedScaledWidth();
        float screenHeight = Render2D.getFixedScaledHeight();

        float centerX = screenWidth / 2;
        float centerY = screenHeight / 2;

        float gameFov = cmData.getGameFov();
        if (gameFov <= 0) {
            smoothOffsetX = 0f;
            smoothOffsetY = 0f;
            lastFrameTime = 0;
            return;
        }

        float targetOffsetX = 0f;
        float targetOffsetY = 0f;

        if (hasActiveRecoil) {
            float recoilYaw = nr.getTotalRecoilYaw();
            float recoilPitch = nr.getTotalRecoilPitch();

            AspectRatio aspectRatio = AspectRatio.getInstance();
            double aspect;
            if (aspectRatio != null && aspectRatio.isState()) {
                aspect = aspectRatio.getAspectRatio();
            } else {
                aspect = screenWidth / (double) screenHeight;
            }
            double verticalFovRad = Math.toRadians(gameFov);
            double horizontalFovRad = 2 * Math.atan(aspect * Math.tan(verticalFovRad / 2));

            targetOffsetX = (float) ((screenWidth / 2.0) * Math.tan(Math.toRadians(recoilYaw)) / Math.tan(horizontalFovRad / 2));
            targetOffsetY = (float) -((screenHeight / 2.0) * Math.tan(Math.toRadians(recoilPitch)) / Math.tan(verticalFovRad / 2));
        }

        long now = System.nanoTime();
        float dt = lastFrameTime > 0 ? (now - lastFrameTime) / 1_000_000_000.0f : 1.0f / 60.0f;
        lastFrameTime = now;
        if (dt > 0.1f) dt = 0.1f;

        float speed = hasActiveRecoil ? 24.0f : 16.0f;
        float factor = 1.0f - (float) Math.exp(-speed * dt);
        smoothOffsetX += (targetOffsetX - smoothOffsetX) * factor;
        smoothOffsetY += (targetOffsetY - smoothOffsetY) * factor;

        if (!hasActiveRecoil && Math.abs(smoothOffsetX) < 0.05f && Math.abs(smoothOffsetY) < 0.05f) {
            smoothOffsetX = 0f;
            smoothOffsetY = 0f;
        }

        float drawCenterX = centerX + smoothOffsetX;
        float drawCenterY = centerY - smoothOffsetY;

        float eased = 1.0f - (float) Math.pow(1.0 - recoilAnim, 3);
        int baseColor = recoilColor.getColor();
        int baseAlpha = (baseColor >>> 24) & 0xFF;
        if (baseAlpha == 0) baseAlpha = 255;
        int alpha = Math.round(baseAlpha * eased);
        int col = (alpha << 24) | (baseColor & 0x00FFFFFF);

        float sz = recoilSize.getValue();
        float th = recoilThickness.getValue();
        float gp = recoilGap.getValue();

        Render2D.rect(drawCenterX - th / 2, drawCenterY - gp - sz, th, sz, col);
        Render2D.rect(drawCenterX - th / 2, drawCenterY + gp, th, sz, col);
        Render2D.rect(drawCenterX - gp - sz, drawCenterY - th / 2, sz, th, col);
        Render2D.rect(drawCenterX + gp, drawCenterY - th / 2, sz, th, col);

        if (recoilDot.isValue()) {
            float ds = recoilDotSize.getValue();
            Render2D.rect(drawCenterX - ds / 2, drawCenterY - ds / 2, ds, ds, col);
        }
    }

    public boolean shouldReplaceVanillaCrosshair() {
        if (!isState()) return false;
        GunDetector gunDetector = Initialization.getInstance().getManager().getGunDetector();

        if (gunDetector == null) return !onlySniper.isValue();
        if (notInScope.isValue() && gunDetector.getScopeType().inScope()) return false;
        if (!onlySniper.isValue()) return true;

        GunType currentGun = gunDetector.getCurrentGun();
        return currentGun != null && currentGun.isSniper();
    }

    @EventHandler
    public void crosshair(DrawEvent e) {
        GunDetector gunDetector = Initialization.getInstance().getManager().getGunDetector();
        GunType currentGun = gunDetector.getCurrentGun();

        if (onlySniper.isValue() && (currentGun == null || !currentGun.isSniper())) return;
        if (notInScope.isValue() && gunDetector.getScopeType().inScope()) return;

        int screenWidth = mc.getWindow().getScaledWidth();
        int screenHeight = mc.getWindow().getScaledHeight();

        int centerX = screenWidth / 2;
        int centerY = screenHeight / 2;

        int col = color.getColor();
        float sz = size.getValue();
        float th = thickness.getValue();
        float gp = gap.getValue();

        Render2D.rect(centerX - th / 2, centerY - gp - sz, th, sz, col);
        Render2D.rect(centerX - th / 2, centerY + gp, th, sz, col);
        Render2D.rect(centerX - gp - sz, centerY - th / 2, sz, th, col);
        Render2D.rect(centerX + gp, centerY - th / 2, sz, th, col);

        if (dot.isValue()) {
            float ds = dotSize.getValue();
            Render2D.rect(centerX - ds / 2, centerY - ds / 2, ds, ds, col);
        }
    }
}