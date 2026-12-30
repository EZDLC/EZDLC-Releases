package ezdlc.modules.module.setting.implement;

import ezdlc.modules.module.setting.Setting;
import ezdlc.screens.clickgui.ColorMath;
import ezdlc.screens.clickgui.newgui.ThemeManager;
import lombok.Getter;
import lombok.Setter;

import java.awt.*;
import java.util.function.Supplier;

@Getter
@Setter
public class ColorSetting extends Setting {
    private float hue = 0,
            saturation = 1,
            brightness = 1,
            alpha = 1;

    private int[] presets = new int[0];

    private boolean clientColor = false;
    private boolean canToggleClient = true;
    private boolean rainbow = false;
    private float rainbowSpeed = 1.0f;

    private float clientTransition = 0f;
    private long lastTransitionTime = 0L;

    public ColorSetting(String name) {
        super(name, "");
    }

    public ColorSetting(String name, String description) {
        super(name, description);
    }

    public ColorSetting value(int value) {
        setColor(value);
        return this;
    }

    public ColorSetting presets(int... presets) {
        this.presets = presets;
        return this;
    }

    public ColorSetting visible(Supplier<Boolean> visible) {
        setVisible(visible);
        return this;
    }

    public ColorSetting clientToggle(boolean canToggle) {
        this.canToggleClient = canToggle;
        return this;
    }

    public void toggleRainbow() {
        this.rainbow = !this.rainbow;
        if (this.rainbow) {
            if (this.saturation < 0.35f) {
                this.saturation = 0.85f;
            }
            if (this.brightness < 0.35f) {
                this.brightness = 1.0f;
            }
        }
    }

    public float getEffectiveHue() {
        if (!rainbow) {
            return hue;
        }
        return (float) ((System.currentTimeMillis() * 0.00025 * rainbowSpeed) % 1.0);
    }

    public int getColor() {
        float effectiveHue = getEffectiveHue();
        int customRgb = Color.HSBtoRGB(effectiveHue, saturation, brightness);
        int alphaInt = Math.round(alpha * 255);
        int customColor = (alphaInt << 24) | (customRgb & 0x00FFFFFF);

        long now = System.currentTimeMillis();
        float dt = lastTransitionTime <= 0L ? 0.016f : Math.min((now - lastTransitionTime) / 1000f, 0.1f);
        lastTransitionTime = now;

        float target = clientColor ? 1.0f : 0.0f;
        if (Math.abs(clientTransition - target) > 0.001f) {
            clientTransition += (target - clientTransition) * Math.min(dt * 8.0f, 1.0f);
        } else {
            clientTransition = target;
        }

        if (clientTransition <= 0.001f) {
            return customColor;
        }
        int themeColor = isSecondary() ? ThemeManager.get().currentAccent2() : ThemeManager.get().currentAccent();
        if (clientTransition >= 0.999f) {
            return themeColor;
        }
        return ColorMath.interpolate(customColor, themeColor, clientTransition);
    }

    public boolean isSecondary() {
        if (getName() == null) return false;
        String n = getName().toLowerCase();
        return n.contains("2") || n.contains("second") || n.contains("crack") || n.contains("sheen") || n.contains("glint") || n.contains("core");
    }

    public int getColorWithAlpha() {
        return getColor();
    }

    public int getColorNoAlpha() {
        return getColor() | 0xFF000000;
    }

    public ColorSetting setColor(int color) {
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        int a = (color >> 24) & 0xFF;

        float[] hsb = Color.RGBtoHSB(r, g, b, null);

        hue = hsb[0];
        saturation = hsb[1];
        brightness = hsb[2];
        alpha = a / 255f;

        return this;
    }

    public Color getAwtColor() {
        int color = getColor();
        return new Color(color, true);
    }

    public ColorSetting setHue(float hue) {
        this.hue = Math.max(0f, Math.min(1f, hue));
        return this;
    }

    public ColorSetting setSaturation(float saturation) {
        this.saturation = Math.max(0f, Math.min(1f, saturation));
        return this;
    }

    public ColorSetting setBrightness(float brightness) {
        this.brightness = Math.max(0f, Math.min(1f, brightness));
        return this;
    }

    public ColorSetting setAlpha(float alpha) {
        this.alpha = Math.max(0f, Math.min(1f, alpha));
        return this;
    }

    public void toggleClientColor() {
        if (canToggleClient) {
            clientColor = !clientColor;
        }
    }

    public void setClientColor(boolean clientColor) {
        if (canToggleClient) {
            this.clientColor = clientColor;
        } else {
            this.clientColor = false;
        }
        this.clientTransition = this.clientColor ? 1.0f : 0.0f;
    }
}