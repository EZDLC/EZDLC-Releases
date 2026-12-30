package ezdlc.modules.impl.render;

import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.FovEvent;
import ezdlc.events.impl.KillEvent;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.Instance;

public class KillZoom extends ModuleStructure {

    public static KillZoom getInstance() {
        return Instance.get(KillZoom.class);
    }

    SliderSettings duration = new SliderSettings("Duration", "Effect duration in ms")
            .range(100, 2000)
            .setValue(500);

    SliderSettings zoomAmount = new SliderSettings("Zoom Strength", "1 unit = 1% zoom")
            .range(1, 100)
            .setValue(25);

    long killTime = -1;
    float smoothZoom = 0;

    public KillZoom() {
        super("KillZoom", "Camera zoom on kill", ModuleCategory.RENDER);
        settings(duration, zoomAmount);
    }

    @Override
    public void deactivate() {
        killTime = -1;
        smoothZoom = 0;
    }

    @EventHandler
    public void onKill(KillEvent e) {
        if (!isState()) return;
        killTime = System.currentTimeMillis();
    }

    @EventHandler
    public void onFov(FovEvent e) {
        if (!isState()) return;
        if (!isEffectActive()) {
            smoothZoom = Math.max(0, smoothZoom - smoothZoom * 0.01f);
            if (smoothZoom > 0.01f) {
                applyZoom(e);
            }
            return;
        }

        float alpha = computeAlpha(getProgress());
        float targetZoom = alpha * zoomAmount.getValue();
        smoothZoom += (targetZoom - smoothZoom) * 0.01f;
        applyZoom(e);
    }

    private void applyZoom(FovEvent e) {
        if (smoothZoom < 0.01f) return;
        float currentFov = e.getFov() > 0 ? e.getFov() : mc.options.getFov().getValue().floatValue();
        float reduction = currentFov * (smoothZoom / 100f);
        e.setFov(currentFov - reduction);
        e.cancel();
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