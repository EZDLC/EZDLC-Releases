package ezdlc.modules.impl.render;

import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.DrawEvent;
import ezdlc.events.impl.KillEvent;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.ColorSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.ColorUtil;
import ezdlc.util.Instance;
import ezdlc.util.render.Render2D;
import java.awt.*;

public class KillFlash extends ModuleStructure {
    public static KillFlash getInstance() {
        return Instance.get(KillFlash.class);
    }

    ColorSetting color = new ColorSetting("Color", "Vignette color")
            .setColor(new Color(255, 60, 60, 255).getRGB());

    SliderSettings duration = new SliderSettings("Duration", "Effect duration in ms")
            .range(100, 2000)
            .setValue(500);

    SliderSettings vignetteWidth = new SliderSettings("Vignette Width", "Gradient thickness at screen edges (1–100)")
            .range(1, 100)
            .setValue(50);

    final int[] vignetteColors = new int[4];
    long killTime = -1;

    public KillFlash() {
        super("KillFlash", "Vignette on screen edges on kill", ModuleCategory.RENDER);
        settings(color, duration, vignetteWidth);
    }

    @Override
    public void deactivate() {
        killTime = -1;
    }

    @EventHandler
    public void onKill(KillEvent e) {
        if (!isState()) return;
        killTime = System.currentTimeMillis();
    }

    @EventHandler
    public void onDraw(DrawEvent e) {
        if (!isState() || !isEffectActive()) return;

        float progress = getProgress();
        if (progress >= 1f) {
            killTime = -1;
            return;
        }

        float alpha = computeAlpha(progress);

        float w = Render2D.getFixedScaledWidth();
        float h = Render2D.getFixedScaledHeight();

        int c = color.getColor();
        int ca = ColorUtil.setAlpha(c, (int) (alpha * 255));
        int cTrans = ColorUtil.setAlpha(c, 0);

        float vFrac = vignetteWidth.getValue() / 100f * 0.56f;
        int vignetteW = (int) (w * vFrac);
        int vignetteH = (int) (h * vFrac);

        vignetteColors[0] = ca;
        vignetteColors[1] = cTrans;
        vignetteColors[2] = cTrans;
        vignetteColors[3] = ca;
        Render2D.gradientRect(0, 0, vignetteW, h, vignetteColors, 0);

        vignetteColors[0] = cTrans;
        vignetteColors[1] = ca;
        vignetteColors[2] = ca;
        vignetteColors[3] = cTrans;
        Render2D.gradientRect(w - vignetteW, 0, vignetteW, h, vignetteColors, 0);

        vignetteColors[0] = ca;
        vignetteColors[1] = ca;
        vignetteColors[2] = cTrans;
        vignetteColors[3] = cTrans;
        Render2D.gradientRect(0, 0, w, vignetteH, vignetteColors, 0);

        vignetteColors[0] = cTrans;
        vignetteColors[1] = cTrans;
        vignetteColors[2] = ca;
        vignetteColors[3] = ca;
        Render2D.gradientRect(0, h - vignetteH, w, vignetteH, vignetteColors, 0);
    }

    private boolean isEffectActive() {
        return killTime >= 0 && System.currentTimeMillis() - killTime <= (long) duration.getValue();
    }

    private float getProgress() {
        if (killTime < 0) return 1f;
        long elapsed = System.currentTimeMillis() - killTime;
        return Math.min(1f, (float) elapsed / (long) duration.getValue());
    }

    private float computeAlpha(float progress) {
        float alpha;
        if (progress < 0.2f) {
            alpha = progress / 0.2f;
        } else {
            alpha = 1.0f - ((progress - 0.2f) / 0.8f);
        }
        return Math.max(0f, Math.min(1f, alpha)) * 0.8f;
    }
}