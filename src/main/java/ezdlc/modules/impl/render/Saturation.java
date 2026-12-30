package ezdlc.modules.impl.render;

import ezdlc.Initialization;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.ColorSetting;
import ezdlc.modules.module.setting.implement.SelectSetting;
import ezdlc.modules.module.setting.implement.SeparatorSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.Instance;
import lombok.Getter;

import java.awt.Color;

@Getter
public class Saturation extends ModuleStructure {

    public static Saturation getInstance() {
        return Instance.get(Saturation.class);
    }

    private final SelectSetting mode = new SelectSetting("Mode", "Color preset")
            .value("Custom", "Vibrant", "Sunset", "Cyberpunk", "Noir", "Pastel", "Cold Blue", "Autumn")
            .selected("Custom");

    private final SliderSettings saturation = new SliderSettings("Saturation", "Color saturation")
            .range(0.0f, 3.0f)
            .setValue(1.25f)
            .visible(() -> mode.isSelected("Custom"));

    private final SliderSettings vibrance = new SliderSettings("Vibrance", "Smart vibrance")
            .range(0.0f, 2.0f)
            .setValue(1.15f)
            .visible(() -> mode.isSelected("Custom"));

    private final SliderSettings contrast = new SliderSettings("Contrast", "Contrast multiplier")
            .range(0.5f, 2.0f)
            .setValue(1.0f)
            .visible(() -> mode.isSelected("Custom"));

    private final SliderSettings brightness = new SliderSettings("Brightness", "Brightness offset")
            .range(-0.5f, 0.5f)
            .setValue(0.0f)
            .visible(() -> mode.isSelected("Custom"));

    private final SliderSettings exposure = new SliderSettings("Exposure", "Exposure multiplier")
            .range(0.5f, 2.0f)
            .setValue(1.0f)
            .visible(() -> mode.isSelected("Custom"));

    private final SliderSettings temperature = new SliderSettings("Temperature", "Cold / warm balance")
            .range(-1.0f, 1.0f)
            .setValue(0.0f)
            .visible(() -> mode.isSelected("Custom"));

    private final SliderSettings gamma = new SliderSettings("Gamma", "Gamma correction")
            .range(0.5f, 2.0f)
            .setValue(1.0f)
            .visible(() -> mode.isSelected("Custom"));

    private final BooleanSetting tint = new BooleanSetting("Tint", "Apply color tint")
            .setValue(false)
            .visible(() -> mode.isSelected("Custom"));

    private final ColorSetting tintColor = new ColorSetting("Tint Color", "Tint color")
            .setColor(new Color(255, 165, 0, 255).getRGB())
            .visible(() -> mode.isSelected("Custom") && tint.isValue());

    private final SliderSettings tintStrength = new SliderSettings("Tint Strength", "Tint intensity")
            .range(0.0f, 1.0f)
            .setValue(0.3f)
            .visible(() -> mode.isSelected("Custom") && tint.isValue());

    private final BooleanSetting invert = new BooleanSetting("Invert", "Invert colors")
            .setValue(false)
            .visible(() -> mode.isSelected("Custom"));

    private final BooleanSetting vignette = new BooleanSetting("Vignette", "Edge darkening vignette")
            .setValue(false);

    private final SliderSettings vignetteRadius = new SliderSettings("Vignette Radius", "Vignette start radius")
            .range(0.2f, 1.0f)
            .setValue(0.75f)
            .visible(() -> vignette.isValue());

    private final SliderSettings vignetteStrength = new SliderSettings("Vignette Strength", "Vignette intensity")
            .range(0.0f, 1.0f)
            .setValue(0.5f)
            .visible(() -> vignette.isValue());

    private final BooleanSetting affectGui = new BooleanSetting("Affect GUI", "Apply effect to entire screen including GUI")
            .setValue(false);

    public Saturation() {
        super("Saturation", "Custom saturation and color grading", ModuleCategory.RENDER);
        settings(
                new SeparatorSetting("Mode"),
                mode,
                new SeparatorSetting("Color Grading").visible(() -> mode.isSelected("Custom")),
                saturation,
                vibrance,
                contrast,
                brightness,
                exposure,
                temperature,
                gamma,
                new SeparatorSetting("Tint & Invert").visible(() -> mode.isSelected("Custom")),
                tint,
                tintColor,
                tintStrength,
                invert,
                new SeparatorSetting("Vignette"),
                vignette,
                vignetteRadius,
                vignetteStrength,
                new SeparatorSetting("Screen"),
                affectGui
        );
    }

    public boolean isAffectGui() {
        return affectGui.isValue();
    }

    public void renderPostProcess() {
        if (!isState() || mc.world == null || mc.player == null) return;
        if (Initialization.getInstance() == null || Initialization.getInstance().getManager() == null || Initialization.getInstance().getManager().getRenderCore() == null) return;

        float sat = saturation.getValue();
        float vib = vibrance.getValue();
        float con = contrast.getValue();
        float bri = brightness.getValue();
        float exp = exposure.getValue();
        float temp = temperature.getValue();
        float gam = gamma.getValue();
        boolean inv = invert.isValue();
        int tColor = tint.isValue() ? tintColor.getColor() : 0;
        float tStr = tint.isValue() ? tintStrength.getValue() : 0.0f;

        if (mode.isSelected("Vibrant")) {
            sat = 1.28f;
            vib = 1.20f;
            con = 1.05f;
            bri = 0.01f;
            exp = 1.0f;
            temp = 0.02f;
            gam = 1.03f;
            inv = false;
            tStr = 0.0f;
        } else if (mode.isSelected("Sunset")) {
            sat = 1.24f;
            vib = 1.18f;
            con = 1.06f;
            bri = 0.01f;
            exp = 1.0f;
            temp = 0.18f;
            gam = 1.03f;
            inv = false;
            tColor = 0xFFFFB86C;
            tStr = 0.06f;
        } else if (mode.isSelected("Cyberpunk")) {
            sat = 1.26f;
            vib = 1.24f;
            con = 1.09f;
            bri = 0.0f;
            exp = 1.0f;
            temp = -0.08f;
            gam = 1.02f;
            inv = false;
            tColor = 0xFFFF3399;
            tStr = 0.06f;
        } else if (mode.isSelected("Noir")) {
            sat = 0.0f;
            vib = 0.0f;
            con = 1.14f;
            bri = 0.01f;
            exp = 1.0f;
            temp = 0.0f;
            gam = 1.04f;
            inv = false;
            tStr = 0.0f;
        } else if (mode.isSelected("Pastel")) {
            sat = 1.14f;
            vib = 1.22f;
            con = 0.96f;
            bri = 0.02f;
            exp = 1.0f;
            temp = 0.04f;
            gam = 1.04f;
            inv = false;
            tStr = 0.0f;
        } else if (mode.isSelected("Cold Blue")) {
            sat = 1.22f;
            vib = 1.16f;
            con = 1.06f;
            bri = 0.01f;
            exp = 1.0f;
            temp = -0.16f;
            gam = 1.02f;
            inv = false;
            tColor = 0xFF58A6FF;
            tStr = 0.05f;
        } else if (mode.isSelected("Autumn")) {
            sat = 1.26f;
            vib = 1.20f;
            con = 1.07f;
            bri = 0.01f;
            exp = 1.0f;
            temp = 0.15f;
            gam = 1.03f;
            inv = false;
            tColor = 0xFFFF8C38;
            tStr = 0.05f;
        }

        boolean vig = vignette.isValue();
        float vigRad = vignetteRadius.getValue();
        float vigSmooth = 0.3f;
        float vigStr = vignetteStrength.getValue();

        Initialization.getInstance().getManager().getRenderCore().getSaturationPipeline().render(
                sat, vib, con, bri, exp, temp, gam, inv,
                tColor, tStr,
                vig, vigRad, vigSmooth, vigStr
        );
    }
}
