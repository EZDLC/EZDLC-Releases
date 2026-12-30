package ezdlc.modules.impl.render;

import ezdlc.IMinecraft;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.ColorSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.Instance;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;

import java.awt.*;

public class CustomFog extends ModuleStructure implements IMinecraft {
    public static CustomFog getInstance() {
        return Instance.get(CustomFog.class);
    }

    public ColorSetting color1 = new ColorSetting("Color 1", "First fog color")
            .setColor(new Color(135, 206, 235, 255).getRGB());
    public ColorSetting color2 = new ColorSetting("Color 2", "Second fog color for gradient")
            .setColor(new Color(70, 130, 180, 255).getRGB());
    public BooleanSetting gradient = new BooleanSetting("Gradient", "Use gradient between colors")
            .setValue(true);
    public SliderSettings gradientSpeed = new SliderSettings("Gradient Speed", "Speed of color transition")
            .setValue(2.0F).range(0.5F, 10.0F)
            .visible(() -> gradient.isValue());

    public SliderSettings fogMultiplier = new SliderSettings("Fog Distance", "Fog distance multiplier (0 = no fog, 1 = normal, >1 = more fog)")
            .setValue(1.0F).range(0.0F, 2.0F);
    public SliderSettings fogStartOffset = new SliderSettings("Start Offset", "Fog start offset in blocks")
            .setValue(0.0F).range(-32.0F, 32.0F);
    public SliderSettings fogEndOffset = new SliderSettings("End Offset", "Fog end offset in blocks")
            .setValue(0.0F).range(-64.0F, 64.0F);

    public BooleanSetting exponentialFog = new BooleanSetting("Exponential Fog", "Fog with exponential density (like older versions)")
            .setValue(false);
    public SliderSettings fogDensity = new SliderSettings("Fog Density", "Exponential fog density")
            .setValue(0.1F).range(0.0F, 1.0F)
            .visible(() -> exponentialFog.isValue());

    public SliderSettings fogType = new SliderSettings("Fog Mode", "0 = auto, 1 = air, 2 = water, 3 = lava")
            .range(0, 3).setValue(0);
    public BooleanSetting underwaterFog = new BooleanSetting("Underwater Fog", "Separate fog settings underwater")
            .setValue(false);
    public SliderSettings underwaterMultiplier = new SliderSettings("Underwater Multiplier", "Fog multiplier underwater")
            .setValue(1.5F).range(0.5F, 3.0F)
            .visible(() -> underwaterFog.isValue());

    public BooleanSetting skyFog = new BooleanSetting("Sky Fog", "Affect sky fog")
            .setValue(true);
    public BooleanSetting cloudFog = new BooleanSetting("Cloud Fog", "Affect cloud fog")
            .setValue(true);

    public CustomFog() {
        super("CustomFog", "Advanced fog configuration", ModuleCategory.RENDER);
        settings(
                color1, color2, gradient, gradientSpeed,
                fogMultiplier, fogStartOffset, fogEndOffset,
                exponentialFog, fogDensity,
                fogType, underwaterFog, underwaterMultiplier,
                skyFog, cloudFog
        );
    }

    public int getFogColor() {
        if (!gradient.isValue()) {
            return color1.getColor();
        }

        long time = System.currentTimeMillis();
        float speed = gradientSpeed.getValue();
        float t = (float) ((Math.sin(time / 1000.0 * speed) + 1) / 2);

        int c1 = color1.getColor();
        int c2 = color2.getColor();

        int a1 = (c1 >> 24) & 0xFF;
        int r1 = (c1 >> 16) & 0xFF;
        int g1 = (c1 >> 8) & 0xFF;
        int b1 = c1 & 0xFF;

        int a2 = (c2 >> 24) & 0xFF;
        int r2 = (c2 >> 16) & 0xFF;
        int g2 = (c2 >> 8) & 0xFF;
        int b2 = c2 & 0xFF;

        int a = (int) (a1 + (a2 - a1) * t);
        int r = (int) (r1 + (r2 - r1) * t);
        int g = (int) (g1 + (g2 - g1) * t);
        int b = (int) (b1 + (b2 - b1) * t);

        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public boolean isExponentialFog() {
        return exponentialFog.isValue();
    }

    public float getFogDensity() {
        return fogDensity.getValue();
    }

    public float getFogEndOffset() {
        return fogEndOffset.getValue();
    }

    public int getFogType() {
        return (int) fogType.getValue();
    }

    public boolean isUnderwaterFogEnabled() {
        return underwaterFog.isValue();
    }

    public float getUnderwaterMultiplier() {
        return underwaterMultiplier.getValue();
    }

    public boolean shouldAffectSky() {
        return skyFog.isValue();
    }

    public boolean shouldAffectClouds() {
        return cloudFog.isValue();
    }

    public float getFogStart() {
        float baseStart = 0;
        float multiplier = fogMultiplier.getValue();
        float startOffset = fogStartOffset.getValue();

        if (multiplier <= 0.01f) {
            return Float.MAX_VALUE;
        }

        return baseStart * multiplier + startOffset;
    }

    public float getFogEnd(float originalEnd) {
        float multiplier = fogMultiplier.getValue();
        float endOffset = fogEndOffset.getValue();

        if (multiplier <= 0.01f) {
            return Float.MAX_VALUE;
        }

        return originalEnd * multiplier + endOffset;
    }
}