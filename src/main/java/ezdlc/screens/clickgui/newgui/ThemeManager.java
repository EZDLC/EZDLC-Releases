package ezdlc.screens.clickgui.newgui;

import lombok.Getter;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

@Getter
public final class ThemeManager {

    public static final class Preset {
        public final String name;
        public final int r, g, b;
        public final int r2, g2, b2;
        public final boolean gradient;

        public Preset(String name, int r, int g, int b) {
            this(name, r, g, b, r, g, b, false);
        }

        public Preset(String name, int r, int g, int b, int r2, int g2, int b2) {
            this(name, r, g, b, r2, g2, b2, true);
        }

        public Preset(String name, int r, int g, int b, int r2, int g2, int b2, boolean gradient) {
            this.name = name;
            this.r = r; this.g = g; this.b = b;
            this.r2 = r2; this.g2 = g2; this.b2 = b2;
            this.gradient = gradient;
        }

        public int getColor1() {
            return (255 << 24) | (r << 16) | (g << 8) | b;
        }

        public int getColor2() {
            return (255 << 24) | (r2 << 16) | (g2 << 8) | b2;
        }
    }

    private static final ThemeManager INSTANCE = new ThemeManager();
    public static ThemeManager get() { return INSTANCE; }

    private final List<Preset> presets = new ArrayList<>();

    private float curR = 0, curG = 95, curB = 230;
    private float tgtR = 0, tgtG = 95, tgtB = 230;
    private float curR2 = 0, curG2 = 195, curB2 = 235;
    private float tgtR2 = 0, tgtG2 = 195, tgtB2 = 235;

    private int selected = 0;
    private boolean gradient = true;

    private boolean rainbow = false;
    private float hue = 0f;
    private float rainbowSpeed = 0.18f;
    private float saturation = 0.85f;
    private float brightness = 1.0f;

    private float customR = 0, customG = 95, customB = 230;
    private float customR2 = 0, customG2 = 195, customB2 = 235;
    private boolean customGradient = true;
    private float gradientSpeed = 1.0f;

    private long lastTick = System.currentTimeMillis();

    private ThemeManager() {
        presets.add(new Preset("NeverLose",        0,  95, 230,   0, 195, 235));
        presets.add(new Preset("Cyberpunk",      255,   0, 128,   0, 240, 255));
        presets.add(new Preset("Sunset",         255,  75,  43, 255, 180,  40));
        presets.add(new Preset("Purple Haze",    142,  45, 226,  74,   0, 224));
        presets.add(new Preset("Toxic Lime",     168, 255,  60,  30, 220, 130));
        presets.add(new Preset("Emerald",         16, 185, 129,   5, 150, 105));
        presets.add(new Preset("Aqua Wave",        0, 210, 255,  58, 123, 213));
        presets.add(new Preset("Bloodline",      255,  30,  55, 255,  75,  85));
        presets.add(new Preset("Sakura",         255, 130, 175, 255, 195, 215));
        presets.add(new Preset("Royal Gold",     255, 195,   0, 255, 120,   0));
        presets.add(new Preset("Synthwave",      255,   0, 110, 131,  56, 236));
        presets.add(new Preset("Aurora",           0, 242, 254,  79, 172, 254));
        presets.add(new Preset("Midnight",        67,  72, 190, 180,  80, 250));
        presets.add(new Preset("Solar Flame",    255,  94,  98, 255, 153, 102));
        presets.add(new Preset("Mint Candy",      67, 233, 123,  56, 249, 215));
        presets.add(new Preset("Monochrome",     230, 235, 245, 120, 130, 145));

        ezdlc.util.config.impl.theme.ThemeConfig cfg = ezdlc.util.config.impl.theme.ThemeConfig.getInstance();
        rainbowSpeed = cfg.getRainbowSpeed();
        saturation = cfg.getSaturation();
        customR = cfg.getCustomR();
        customG = cfg.getCustomG();
        customB = cfg.getCustomB();
        customR2 = cfg.getCustomR2();
        customG2 = cfg.getCustomG2();
        customB2 = cfg.getCustomB2();
        customGradient = cfg.isCustomGradient();
        gradientSpeed = cfg.getGradientSpeed();

        int savedPreset = cfg.getSelectedPreset();
        if (savedPreset >= 0 && savedPreset < presets.size()) {
            apply(savedPreset);
        } else {
            setCustom(customR, customG, customB, customR2, customG2, customB2, customGradient);
        }
        if (cfg.isRainbow()) setRainbow(true);

        curR = tgtR; curG = tgtG; curB = tgtB;
        curR2 = tgtR2; curG2 = tgtG2; curB2 = tgtB2;
        recompute();
    }

    public List<Preset> presets() { return presets; }

    public int currentAccent() {
        if (!gradient) {
            return new Color(ci(curR), ci(curG), ci(curB), 255).getRGB();
        }
        float t = (System.currentTimeMillis() % 3600000L) / 1000.0F * 2.2F * gradientSpeed;
        float p = (float) (0.5 + 0.5 * Math.sin(t));
        return ezdlc.screens.clickgui.ColorMath.interpolate(
                new Color(ci(curR), ci(curG), ci(curB), 255).getRGB(),
                new Color(ci(curR2), ci(curG2), ci(curB2), 255).getRGB(),
                p
        );
    }

    public int currentAccent2() {
        if (!gradient) return currentAccent();
        float t = (System.currentTimeMillis() % 3600000L) / 1000.0F * 2.2F * gradientSpeed;
        float p = (float) (0.5 + 0.5 * Math.sin(t + 1.25F));
        return ezdlc.screens.clickgui.ColorMath.interpolate(
                new Color(ci(curR), ci(curG), ci(curB), 255).getRGB(),
                new Color(ci(curR2), ci(curG2), ci(curB2), 255).getRGB(),
                p
        );
    }

    public int accentAt(float ratio) {
        if (!gradient) return currentAccent();
        float t = (System.currentTimeMillis() % 3600000L) / 1000.0F * 2.2F * gradientSpeed;
        float p = (float) (0.5 + 0.5 * Math.sin(t + ratio * 2.2F));
        return ezdlc.screens.clickgui.ColorMath.interpolate(
                new Color(ci(curR), ci(curG), ci(curB), 255).getRGB(),
                new Color(ci(curR2), ci(curG2), ci(curB2), 255).getRGB(),
                p
        );
    }

    public void apply(int presetIndex) {
        if (presetIndex < 0 || presetIndex >= presets.size()) return;
        Preset p = presets.get(presetIndex);
        selected = presetIndex;
        rainbow = false;
        gradient = p.gradient;
        tgtR = p.r; tgtG = p.g; tgtB = p.b;
        tgtR2 = p.r2; tgtG2 = p.g2; tgtB2 = p.b2;
        customR = p.r; customG = p.g; customB = p.b;
        customR2 = p.r2; customG2 = p.g2; customB2 = p.b2;
        customGradient = p.gradient;
        persist();
    }

    public void apply(String name) {
        for (int i = 0; i < presets.size(); i++) {
            if (presets.get(i).name.equalsIgnoreCase(name)) {
                apply(i);
                return;
            }
        }
    }

    public void setRainbow(boolean v) {
        rainbow = v;
        if (v) selected = -1;
        persist();
    }

    public void toggleRainbow() { setRainbow(!rainbow); }

    public void setRainbowSpeed(float v) { rainbowSpeed = Theme.clamp(v, 0.02f, 1.5f); }
    public void setSaturation(float v) { saturation = Theme.clamp(v, 0.1f, 1f); }
    public void setBrightness(float v) { brightness = Theme.clamp(v, 0.3f, 1f); }

    public void setCustom(float r, float g, float b) {
        setCustom(r, g, b, customR2, customG2, customB2, customGradient);
    }

    public void setCustom(float r, float g, float b, float r2, float g2, float b2, boolean isGrad) {
        customR = Theme.clamp(r, 0, 255);
        customG = Theme.clamp(g, 0, 255);
        customB = Theme.clamp(b, 0, 255);
        customR2 = Theme.clamp(r2, 0, 255);
        customG2 = Theme.clamp(g2, 0, 255);
        customB2 = Theme.clamp(b2, 0, 255);
        customGradient = isGrad;
        rainbow = false;
        selected = -1;
        gradient = isGrad;
        tgtR = customR; tgtG = customG; tgtB = customB;
        tgtR2 = customR2; tgtG2 = customG2; tgtB2 = customB2;
    }

    public void setCustomR(float r) {
        customR = Theme.clamp(r, 0, 255);
        rainbow = false;
        selected = -1;
        tgtR = customR;
    }

    public void setCustomG(float g) {
        customG = Theme.clamp(g, 0, 255);
        rainbow = false;
        selected = -1;
        tgtG = customG;
    }

    public void setCustomB(float b) {
        customB = Theme.clamp(b, 0, 255);
        rainbow = false;
        selected = -1;
        tgtB = customB;
    }

    public void setCustomR2(float r2) {
        customR2 = Theme.clamp(r2, 0, 255);
        rainbow = false;
        selected = -1;
        tgtR2 = customR2;
    }

    public void setCustomG2(float g2) {
        customG2 = Theme.clamp(g2, 0, 255);
        rainbow = false;
        selected = -1;
        tgtG2 = customG2;
    }

    public void setCustomB2(float b2) {
        customB2 = Theme.clamp(b2, 0, 255);
        rainbow = false;
        selected = -1;
        tgtB2 = customB2;
    }

    public void setCustomGradient(boolean grad) {
        customGradient = grad;
        gradient = grad;
        selected = -1;
    }

    public float getGradientSpeed() {
        return gradientSpeed;
    }

    public void setGradientSpeed(float v) {
        gradientSpeed = Theme.clamp(v, 0.1f, 3.0f);
    }

    public float getGlassFrost() { return 0f; }
    public float getGlassWhiteness() { return 0f; }
    public float getHudWhiteness() { return 0f; }
    public float getGlassConvexity() { return 0f; }

    public void setGlassFrost(float v) {}
    public void setGlassWhiteness(float v) {}
    public void setHudWhiteness(float v) {}
    public void setGlassConvexity(float v) {}

    public void persist() {
        ezdlc.util.config.impl.theme.ThemeConfig cfg = ezdlc.util.config.impl.theme.ThemeConfig.getInstance();
        cfg.set(selected, rainbow, rainbowSpeed, saturation, customR, customG, customB, customR2, customG2, customB2, customGradient);
        cfg.setGradientSpeed(gradientSpeed);
        cfg.save();
    }

    public void tick() {
        long now = System.currentTimeMillis();
        float dt = Math.min(0.1f, (now - lastTick) / 1000f);
        lastTick = now;

        if (rainbow) {
            hue += rainbowSpeed * dt;
            hue -= (float) Math.floor(hue);
            int rgb = Color.HSBtoRGB(hue, saturation, brightness);
            tgtR = (rgb >> 16) & 0xFF;
            tgtG = (rgb >> 8) & 0xFF;
            tgtB = rgb & 0xFF;

            int rgb2 = Color.HSBtoRGB((hue + 0.15f) % 1.0f, saturation, brightness);
            tgtR2 = (rgb2 >> 16) & 0xFF;
            tgtG2 = (rgb2 >> 8) & 0xFF;
            tgtB2 = rgb2 & 0xFF;
        }

        float k = Theme.clamp(dt * 9f, 0f, 1f);
        curR += (tgtR - curR) * k;
        curG += (tgtG - curG) * k;
        curB += (tgtB - curB) * k;

        curR2 += (tgtR2 - curR2) * k;
        curG2 += (tgtG2 - curG2) * k;
        curB2 += (tgtB2 - curB2) * k;

        recompute();
    }

    private void recompute() {
        int r = ci(curR), g = ci(curG), b = ci(curB);
        int r2 = ci(curR2), g2 = ci(curG2), b2 = ci(curB2);

        Theme.IS_GRADIENT = gradient;

        Theme.ACCENT       = argb(255, r, g, b);
        Theme.ACCENT_SOFT  = argb(100, r, g, b);
        Theme.ACCENT_FAINT = argb(35, r, g, b);
        Theme.ACCENT_GLOW  = argb(150, r, g, b);
        Theme.ACCENT_ALT   = lighten(r, g, b, 0.32f);

        Theme.ACCENT_2       = gradient ? argb(255, r2, g2, b2) : Theme.ACCENT;
        Theme.ACCENT_2_SOFT  = gradient ? argb(100, r2, g2, b2) : Theme.ACCENT_SOFT;
        Theme.ACCENT_2_FAINT = gradient ? argb(35, r2, g2, b2) : Theme.ACCENT_FAINT;
        Theme.ACCENT_2_GLOW  = gradient ? argb(150, r2, g2, b2) : Theme.ACCENT_GLOW;

        ezdlc.screens.clickgui.UiColorUtils.setAccent(Theme.ACCENT);
        ezdlc.screens.clickgui.UiColorUtils.setAccent2(Theme.ACCENT_2);
        ezdlc.screens.clickgui.UiColorUtils.setGradient(gradient);

        Theme.HUD_ACCENT       = Theme.ACCENT;
        Theme.HUD_ACCENT_DIM   = argb(90, r, g, b);
        Theme.HUD_ACCENT_FAINT = Theme.ACCENT_FAINT;

        Theme.SURFACE_1 = 0x14FFFFFF;
        Theme.SURFACE_2 = 0x1EFFFFFF;
        Theme.SURFACE_3 = 0x2AFFFFFF;

        Theme.OUTLINE_SOFT   = 0x14FFFFFF;
        Theme.OUTLINE        = 0x20FFFFFF;
        Theme.OUTLINE_STRONG = 0x30FFFFFF;

        Theme.PANEL_TOP = 0xCC262626;
        Theme.PANEL_MID = 0xCC262626;
        Theme.PANEL_BOT = 0xCC262626;
        Theme.DIM_BG    = 0x70000000;

        Theme.HUD_BACKGROUND_1 = 0x99262626;
        Theme.HUD_BACKGROUND_2 = 0x99262626;

        Theme.TEXT_PRIMARY   = 0xFFF5F5F5;
        Theme.TEXT_SECONDARY = 0xFFC8C8C8;
        Theme.TEXT_MUTED     = 0xFF888888;
        Theme.TEXT_DISABLED  = 0xFF555555;
    }

    private static int ci(float v) { return Theme.clamp((int) (v + 0.5f), 0, 255); }

    private static int argb(int a, int r, int g, int b) {
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int lighten(int r, int g, int b, float t) {
        int nr = (int) (r + (255 - r) * t);
        int ng = (int) (g + (255 - g) * t);
        int nb = (int) (b + (255 - b) * t);
        return argb(255, nr, ng, nb);
    }
}