package ezdlc.modules.impl.render;

import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.FireHandsRenderEvent;
import ezdlc.events.impl.WorldChangeEvent;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.ColorSetting;
import ezdlc.modules.module.setting.implement.MultiSelectSetting;
import ezdlc.modules.module.setting.implement.SelectSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.render.HandsPartDetector;
import ezdlc.util.render.HandsPartDetector.HandsPart;
import ezdlc.util.render.shader.FireHandsRenderer;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.experimental.FieldDefaults;
import net.minecraft.entity.Entity;
import org.jetbrains.annotations.Nullable;

@Getter
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class FireHands extends ModuleStructure {

    @Getter
    private static FireHands instance;

    SelectSetting shader = new SelectSetting("Shader", "Shader mode for hands")
            .value("Fire", "Glow")
            .selected("Glow");

    MultiSelectSetting elements = new MultiSelectSetting("Elements", "Select what to make fire")
            .value("Arms", "Gloves", "Gun")
            .selected("Arms", "Gloves", "Gun");

    BooleanSetting flameTrail = new BooleanSetting("Flame trail", "Leaves a fiery flame trail when swinging or moving hands")
            .setValue(true);

    SliderSettings trailLength = new SliderSettings("Trail length", "Length of the flame trail")
            .setValue(0.25f).range(0.02f, 1.0f)
            .visible(flameTrail::isValue);

    SliderSettings trailStrength = new SliderSettings("Trail strength", "Strength of the flame trail")
            .setValue(0.7f).range(0.1f, 1.5f)
            .visible(flameTrail::isValue);

    SliderSettings intensity = new SliderSettings("Intensity", "Effect intensity")
            .setValue(1.0f).range(0.1f, 2.5f);

    SliderSettings speed = new SliderSettings("Speed", "Animation speed")
            .setValue(1.25f).range(0.2f, 3.0f);

    SliderSettings height = new SliderSettings("Height", "Flame height")
            .setValue(0.05f).range(0.01f, 0.3f)
            .visible(() -> shader.isSelected("Fire"));

    SliderSettings glow = new SliderSettings("Glow", "Glow blur radius")
            .setValue(3.20f).range(0.5f, 5.0f);

    SliderSettings wind = new SliderSettings("Wind", "Wind strength on fire")
            .setValue(0.50f).range(0.0f, 3.0f)
            .visible(() -> shader.isSelected("Fire"));

    SliderSettings wave = new SliderSettings("Waves", "Wave strength on fire")
            .setValue(0.0f).range(0.0f, 3.0f)
            .visible(() -> shader.isSelected("Fire"));

    SliderSettings rimSharpness = new SliderSettings("Rim Sharpness", "Sharpness of the edge line")
            .setValue(1.2f).range(0.2f, 2.5f)
            .visible(() -> shader.isSelected("Glow"));

    SliderSettings innerGlow = new SliderSettings("Inner Rim", "Glow intensity on the inside edge")
            .setValue(0.4f).range(0.0f, 1.5f)
            .visible(() -> shader.isSelected("Glow"));

    BooleanSetting enableGradient = new BooleanSetting("Gradient", "Dual-color gradient glow")
            .setValue(true)
            .visible(() -> shader.isSelected("Glow"));

    ColorSetting customColor = new ColorSetting("Color", "Primary glow/fire color")
            .value(0xFF40C8FF);

    ColorSetting secondaryColor = new ColorSetting("Color 2", "Secondary gradient color")
            .value(0xFFFF40B0)
            .visible(() -> shader.isSelected("Glow") && enableGradient.isValue());

    private final float[] fireGlowColor = new float[3];
    private final float[] fireSecondaryColor = new float[3];
    private final float[] glowSecondaryColor = new float[3];

    public FireHands() {
        super("FireHands", "Renders fire and trail around hands", ModuleCategory.RENDER);
        settings(
                shader,
                elements,
                flameTrail, trailLength, trailStrength,
                intensity, speed, height, glow, wind, wave,
                rimSharpness, innerGlow, enableGradient,
                customColor, secondaryColor
        );
        instance = this;
    }

    @Override
    public void activate() {
        HandsPartDetector.clearEntityCache();
        FireHandsRenderer renderer = FireHandsRenderer.getInstance();
        if (renderer != null) {
            renderer.setEnabled(true);
        }
    }

    @Override
    public void deactivate() {
        HandsPartDetector.clearEntityCache();
        FireHandsRenderer renderer = FireHandsRenderer.getInstance();
        if (renderer != null) {
            renderer.setEnabled(false);
        }
    }

    @EventHandler
    public void onWorldChange(WorldChangeEvent event) {
        HandsPartDetector.clearEntityCache();
        if (!isState()) return;

        FireHandsRenderer renderer = FireHandsRenderer.getInstance();
        if (renderer != null) {
            renderer.resetCameraTracking();
        }
    }

    public boolean shouldRenderAsFire(@Nullable Entity entity) {
        if (!isState()) return false;
        HandsPart part = HandsPartDetector.detect(entity);
        return isPartSelected(part);
    }

    public boolean isPartSelected(HandsPart part) {
        return elements.isSelected(part.getDisplayName());
    }

    public boolean isAllPartsSelected() {
        return elements.isAllSelected();
    }

    public void renderPre() {
        if (!isState()) return;
        FireHandsRenderer renderer = FireHandsRenderer.getInstance();
        if (renderer != null) {
            if (!renderer.isEnabled()) {
                renderer.setEnabled(true);
            }
            renderer.captureSceneBeforeHands();
        }
    }

    public void renderPost() {
        if (!isState()) return;
        FireHandsRenderer renderer = FireHandsRenderer.getInstance();
        if (renderer != null) {
            if (!renderer.isEnabled()) {
                renderer.setEnabled(true);
            }
            renderer.renderFireEffect();
        }
    }

    @EventHandler
    public void onFireHandsRender(FireHandsRenderEvent event) {
        if (!isState()) return;
        if (event.getPhase() == FireHandsRenderEvent.Phase.PRE) {
            renderPre();
        } else if (event.getPhase() == FireHandsRenderEvent.Phase.POST) {
            renderPost();
        }
    }

    public float[] getFireGlowColor() {
        int custom = customColor.getColor();
        fireGlowColor[0] = ((custom >> 16) & 0xFF) * 0.003921569f;
        fireGlowColor[1] = ((custom >> 8) & 0xFF) * 0.003921569f;
        fireGlowColor[2] = (custom & 0xFF) * 0.003921569f;
        return fireGlowColor;
    }

    public float[] getFireSecondaryColor(float[] glow) {
        fireSecondaryColor[0] = Math.min(1.0f, glow[0] + 0.25f);
        fireSecondaryColor[1] = Math.max(0.0f, glow[1] * 0.55f);
        fireSecondaryColor[2] = Math.max(0.0f, glow[2] * 0.45f);
        return fireSecondaryColor;
    }

    public float[] getSecondaryGlowColor() {
        if (!enableGradient.isValue()) {
            return getFireGlowColor();
        }
        int sec = secondaryColor.getColor();
        glowSecondaryColor[0] = ((sec >> 16) & 0xFF) * 0.003921569f;
        glowSecondaryColor[1] = ((sec >> 8) & 0xFF) * 0.003921569f;
        glowSecondaryColor[2] = (sec & 0xFF) * 0.003921569f;
        return glowSecondaryColor;
    }
}
