package ezdlc.modules.impl.render;

import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.ShaderHandsRenderEvent;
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
import ezdlc.util.render.shader.ShaderHandsRenderer;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.experimental.FieldDefaults;
import net.minecraft.entity.Entity;
import org.jetbrains.annotations.Nullable;

@Getter
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ShaderHands extends ModuleStructure {

    @Getter
    private static ShaderHands instance;

    SelectSetting shaderMode = new SelectSetting("Shader", "Hands shader mode")
            .value("Glass", "Lava", "Nebula", "Hologram", "Metallic", "Material", "Energy", "Crystal")
            .selected("Glass");

    MultiSelectSetting elements = new MultiSelectSetting("Elements", "Select what to apply shader to")
            .value("Arms", "Gloves", "Gun")
            .selected("Arms", "Gloves", "Gun");

    SliderSettings glassBlurRadius = new SliderSettings("Blur Strength", "Glass blur effect strength")
            .setValue(2.5f).range(1.0f, 5.0f)
            .visible(() -> shaderMode.isSelected("Glass"));

    SliderSettings glassBlurIterations = new SliderSettings("Quality", "Number of blur iterations")
            .setValue(3).range(1, 5)
            .visible(() -> shaderMode.isSelected("Glass"));

    SliderSettings glassSaturation = new SliderSettings("Saturation", "Color saturation")
            .setValue(0.0f).range(0.0f, 2.0f)
            .visible(() -> shaderMode.isSelected("Glass"));

    BooleanSetting glassEnableColorful = new BooleanSetting("Colored", "Enable colored glass mode")
            .setValue(false)
            .visible(() -> shaderMode.isSelected("Glass"));

    ColorSetting glassTintColor = new ColorSetting("Color", "Glass color")
            .value(0xFF00FFFF)
            .visible(() -> shaderMode.isSelected("Glass") && glassEnableColorful.isValue());

    BooleanSetting glassEnableEdgeGlow = new BooleanSetting("Edge Glow", "Glow effect on glass edges")
            .setValue(true)
            .visible(() -> shaderMode.isSelected("Glass"));

    SliderSettings glassEdgeGlowIntensity = new SliderSettings("Glow Strength", "Edge glow intensity")
            .setValue(0.2f).range(0.0f, 1.0f)
            .visible(() -> shaderMode.isSelected("Glass") && glassEnableEdgeGlow.isValue());

    SliderSettings glassRefract = new SliderSettings("Glass Refraction", "Glass refraction intensity")
            .setValue(1.0f).range(0.1f, 3.0f)
            .visible(() -> shaderMode.isSelected("Glass"));

    ColorSetting lavaColorPrimary = new ColorSetting("Magma Color", "Molten magma core color")
            .value(0xFFFF4500)
            .visible(() -> shaderMode.isSelected("Lava"));

    ColorSetting lavaColorSecondary = new ColorSetting("Crack Color", "Glowing crack and vein color")
            .value(0xFFFFD000)
            .visible(() -> shaderMode.isSelected("Lava"));

    ColorSetting lavaCrustColor = new ColorSetting("Crust Color", "Basalt crust rock color")
            .value(0xFF1C1917)
            .visible(() -> shaderMode.isSelected("Lava"));

    SliderSettings lavaSpeed = new SliderSettings("Flow Speed", "Lava flow animation speed")
            .setValue(1.0f).range(0.2f, 3.0f)
            .visible(() -> shaderMode.isSelected("Lava"));

    SliderSettings lavaScale = new SliderSettings("Scale", "Magma texture scale")
            .setValue(2.5f).range(1.0f, 6.0f)
            .visible(() -> shaderMode.isSelected("Lava"));

    SliderSettings lavaCrackWidth = new SliderSettings("Crack Width", "Magma crack width")
            .setValue(1.0f).range(0.2f, 2.0f)
            .visible(() -> shaderMode.isSelected("Lava"));

    SliderSettings lavaHeatGlow = new SliderSettings("Heat Glow", "Heat radiation and edge glow")
            .setValue(1.2f).range(0.0f, 2.5f)
            .visible(() -> shaderMode.isSelected("Lava"));

    ColorSetting nebulaColorPrimary = new ColorSetting("Nebula 1", "Primary nebula gas cloud color")
            .value(0xFF8B5CF6)
            .visible(() -> shaderMode.isSelected("Nebula"));

    ColorSetting nebulaColorSecondary = new ColorSetting("Nebula 2", "Secondary cosmic cloud color")
            .value(0xFF06B6D4)
            .visible(() -> shaderMode.isSelected("Nebula"));

    ColorSetting nebulaStarColor = new ColorSetting("Stars", "Twinkling star color")
            .value(0xFFF8FAFC)
            .visible(() -> shaderMode.isSelected("Nebula"));

    SliderSettings nebulaSpeed = new SliderSettings("Drift Speed", "Cosmic drift animation speed")
            .setValue(0.8f).range(0.1f, 2.5f)
            .visible(() -> shaderMode.isSelected("Nebula"));

    SliderSettings nebulaScale = new SliderSettings("Cloud Scale", "Nebula cloud scale")
            .setValue(1.5f).range(0.5f, 3.5f)
            .visible(() -> shaderMode.isSelected("Nebula"));

    SliderSettings nebulaStarDensity = new SliderSettings("Star Density", "Density and sparkle of stars")
            .setValue(1.5f).range(0.5f, 3.0f)
            .visible(() -> shaderMode.isSelected("Nebula"));

    SliderSettings nebulaGlow = new SliderSettings("Cosmic Glow", "Outer silhouette cosmic glow")
            .setValue(1.0f).range(0.0f, 2.0f)
            .visible(() -> shaderMode.isSelected("Nebula"));

    ColorSetting holoColorPrimary = new ColorSetting("Holo Color", "Hologram projector color")
            .value(0xFF00F5D4)
            .visible(() -> shaderMode.isSelected("Hologram"));

    ColorSetting holoColorSecondary = new ColorSetting("Holo Rim Color", "Edge rim and scanline highlight color")
            .value(0xFF3B82F6)
            .visible(() -> shaderMode.isSelected("Hologram"));

    SliderSettings holoScanlineDensity = new SliderSettings("Scanlines", "Scanline line frequency")
            .setValue(45.0f).range(15.0f, 100.0f)
            .visible(() -> shaderMode.isSelected("Hologram"));

    SliderSettings holoSpeed = new SliderSettings("Scan Speed", "Scanline movement speed")
            .setValue(1.2f).range(0.2f, 3.0f)
            .visible(() -> shaderMode.isSelected("Hologram"));

    SliderSettings holoGlitch = new SliderSettings("Glitch", "Digital distortion glitch frequency")
            .setValue(0.8f).range(0.0f, 2.0f)
            .visible(() -> shaderMode.isSelected("Hologram"));

    SliderSettings holoRimGlow = new SliderSettings("Rim Glow", "Fresnel edge glow intensity")
            .setValue(1.8f).range(0.5f, 3.0f)
            .visible(() -> shaderMode.isSelected("Hologram"));

    SliderSettings holoOpacity = new SliderSettings("Opacity", "Hologram opacity")
            .setValue(0.75f).range(0.1f, 1.0f)
            .visible(() -> shaderMode.isSelected("Hologram"));

    ColorSetting metallicBaseColor = new ColorSetting("Metal Color", "Metallic base tint color")
            .value(0xFFE2E8F0)
            .visible(() -> shaderMode.isSelected("Metallic"));

    ColorSetting metallicGlintColor = new ColorSetting("Metal Glint Color", "Secondary reflection and specular tint")
            .value(0xFFFFFFFF)
            .visible(() -> shaderMode.isSelected("Metallic"));

    SliderSettings metallicReflectivity = new SliderSettings("Reflectivity", "World reflection strength")
            .setValue(0.75f).range(0.1f, 1.0f)
            .visible(() -> shaderMode.isSelected("Metallic"));

    SliderSettings metallicGloss = new SliderSettings("Gloss", "Specular sharpness and shine")
            .setValue(2.0f).range(0.5f, 4.0f)
            .visible(() -> shaderMode.isSelected("Metallic"));

    SliderSettings metallicFresnel = new SliderSettings("Edge Sheen", "Fresnel rim shine")
            .setValue(1.5f).range(0.2f, 3.0f)
            .visible(() -> shaderMode.isSelected("Metallic"));

    SliderSettings metallicBrush = new SliderSettings("Brushed", "Brushed metal texture strength")
            .setValue(0.4f).range(0.0f, 1.0f)
            .visible(() -> shaderMode.isSelected("Metallic"));

    ColorSetting energyBoltColor = new ColorSetting("Bolt Color", "Electric arc lightning color")
            .value(0xFFA855F7)
            .visible(() -> shaderMode.isSelected("Energy"));

    ColorSetting energyCoreColor = new ColorSetting("Core Glow", "Hot core plasma color")
            .value(0xFF38BDF8)
            .visible(() -> shaderMode.isSelected("Energy"));

    SliderSettings energySpeed = new SliderSettings("Discharge Speed", "Electric arc animation speed")
            .setValue(2.0f).range(0.5f, 4.0f)
            .visible(() -> shaderMode.isSelected("Energy"));

    SliderSettings energyScale = new SliderSettings("Arc Scale", "Bolt density and complexity")
            .setValue(3.0f).range(1.0f, 5.0f)
            .visible(() -> shaderMode.isSelected("Energy"));

    SliderSettings energyIntensity = new SliderSettings("Intensity", "Plasma energy intensity")
            .setValue(1.5f).range(0.5f, 3.0f)
            .visible(() -> shaderMode.isSelected("Energy"));

    SliderSettings energyBranching = new SliderSettings("Branching", "Lightning branching factor")
            .setValue(1.5f).range(0.5f, 3.0f)
            .visible(() -> shaderMode.isSelected("Energy"));

    ColorSetting crystalColor = new ColorSetting("Gem Color", "Crystal gemstone color")
            .value(0xFF9333EA)
            .visible(() -> shaderMode.isSelected("Crystal"));

    ColorSetting crystalGlintColor = new ColorSetting("Crystal Glint Color", "Facet highlight and sparkle color")
            .value(0xFFF472B6)
            .visible(() -> shaderMode.isSelected("Crystal"));

    SliderSettings crystalScale = new SliderSettings("Facet Scale", "Crystal facet size")
            .setValue(3.0f).range(1.0f, 6.0f)
            .visible(() -> shaderMode.isSelected("Crystal"));

    SliderSettings crystalRefraction = new SliderSettings("Crystal Refraction", "Internal refraction index")
            .setValue(1.0f).range(0.2f, 2.0f)
            .visible(() -> shaderMode.isSelected("Crystal"));

    SliderSettings crystalDispersion = new SliderSettings("Dispersion", "Prismatic chromatic dispersion")
            .setValue(1.2f).range(0.0f, 2.0f)
            .visible(() -> shaderMode.isSelected("Crystal"));

    SliderSettings crystalSparkle = new SliderSettings("Sparkles", "Facet sparkling glint intensity")
            .setValue(1.5f).range(0.2f, 3.0f)
            .visible(() -> shaderMode.isSelected("Crystal"));

    ColorSetting materialColor = new ColorSetting("Material Color", "Base material color")
            .value(0xFF3B82F6)
            .visible(() -> shaderMode.isSelected("Material"));

    ColorSetting materialRimColor = new ColorSetting("Material Rim Color", "Rim highlight color")
            .value(0xFFFFFFFF)
            .visible(() -> shaderMode.isSelected("Material"));

    SliderSettings materialGloss = new SliderSettings("Specularity", "Specular shine strength")
            .setValue(0.3f).range(0.0f, 1.5f)
            .visible(() -> shaderMode.isSelected("Material"));

    SliderSettings materialRim = new SliderSettings("Rim", "Rim lighting intensity")
            .setValue(0.2f).range(0.0f, 1.5f)
            .visible(() -> shaderMode.isSelected("Material"));

    SliderSettings materialAo = new SliderSettings("AO Strength", "Ambient occlusion shading strength")
            .setValue(1.0f).range(0.0f, 1.5f)
            .visible(() -> shaderMode.isSelected("Material"));

    float[] color1 = new float[4];
    float[] color2 = new float[4];
    float[] color3 = new float[4];
    float[] params1 = new float[4];
    float[] params2 = new float[4];

    public ShaderHands() {
        super("ShaderHands", "Renders custom procedural shaders on hands", ModuleCategory.RENDER);
        settings(
                shaderMode,
                elements,
                glassBlurRadius, glassBlurIterations, glassSaturation, glassEnableColorful, glassTintColor, glassEnableEdgeGlow, glassEdgeGlowIntensity, glassRefract,
                lavaColorPrimary, lavaColorSecondary, lavaCrustColor, lavaSpeed, lavaScale, lavaCrackWidth, lavaHeatGlow,
                nebulaColorPrimary, nebulaColorSecondary, nebulaStarColor, nebulaSpeed, nebulaScale, nebulaStarDensity, nebulaGlow,
                holoColorPrimary, holoColorSecondary, holoScanlineDensity, holoSpeed, holoGlitch, holoRimGlow, holoOpacity,
                metallicBaseColor, metallicGlintColor, metallicReflectivity, metallicGloss, metallicFresnel, metallicBrush,
                energyBoltColor, energyCoreColor, energySpeed, energyScale, energyIntensity, energyBranching,
                crystalColor, crystalGlintColor, crystalScale, crystalRefraction, crystalDispersion, crystalSparkle,
                materialColor, materialRimColor, materialGloss, materialRim, materialAo
        );
        instance = this;
    }

    @Override
    public void activate() {
        HandsPartDetector.clearEntityCache();
        ShaderHandsRenderer renderer = ShaderHandsRenderer.getInstance();
        if (renderer != null) {
            renderer.setEnabled(true);
        }
    }

    @Override
    public void deactivate() {
        HandsPartDetector.clearEntityCache();
        ShaderHandsRenderer renderer = ShaderHandsRenderer.getInstance();
        if (renderer != null) {
            renderer.setEnabled(false);
        }
    }

    @EventHandler
    public void onWorldChange(WorldChangeEvent event) {
        HandsPartDetector.clearEntityCache();
    }

    public boolean shouldRenderAsShader(@Nullable Entity entity) {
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
        ShaderHandsRenderer renderer = ShaderHandsRenderer.getInstance();
        if (renderer != null) {
            if (!renderer.isEnabled()) {
                renderer.setEnabled(true);
            }
            renderer.captureSceneBeforeHands();
        }
    }

    public void renderPost() {
        if (!isState()) return;
        ShaderHandsRenderer renderer = ShaderHandsRenderer.getInstance();
        if (renderer != null) {
            if (!renderer.isEnabled()) {
                renderer.setEnabled(true);
            }
            renderer.renderShaderEffect();
        }
    }

    @EventHandler
    public void onShaderHandsRender(ShaderHandsRenderEvent event) {
        if (!isState()) return;
        if (event.getPhase() == ShaderHandsRenderEvent.Phase.PRE) {
            renderPre();
        } else if (event.getPhase() == ShaderHandsRenderEvent.Phase.POST) {
            renderPost();
        }
    }

    public int getShaderModeIndex() {
        return switch (shaderMode.getSelected()) {
            case "Lava" -> 1;
            case "Nebula" -> 2;
            case "Hologram" -> 3;
            case "Energy" -> 5;
            case "Crystal" -> 6;
            case "Metallic" -> 7;
            case "Material" -> 8;
            default -> 0;
        };
    }

    public float[] getColor1() {
        return getColor1(getShaderModeIndex());
    }

    public float[] getColor1(int mode) {
        switch (mode) {
            case 0 -> {
                if (glassEnableColorful.isValue()) {
                    toRgba(glassTintColor.getColor(), color1);
                } else {
                    color1[0] = 1f; color1[1] = 1f; color1[2] = 1f; color1[3] = 0f;
                }
            }
            case 1 -> toRgba(lavaColorPrimary.getColor(), color1);
            case 2 -> toRgba(nebulaColorPrimary.getColor(), color1);
            case 3 -> toRgba(holoColorPrimary.getColor(), color1);
            case 5 -> toRgba(energyBoltColor.getColor(), color1);
            case 6 -> toRgba(crystalColor.getColor(), color1);
            case 7 -> toRgba(metallicBaseColor.getColor(), color1);
            case 8 -> toRgba(materialColor.getColor(), color1);
            default -> {
                color1[0] = 1f; color1[1] = 1f; color1[2] = 1f; color1[3] = 1f;
            }
        }
        return color1;
    }

    public float[] getColor2() {
        return getColor2(getShaderModeIndex());
    }

    public float[] getColor2(int mode) {
        switch (mode) {
            case 0 -> {
                if (glassEnableColorful.isValue() && (glassTintColor.isClientColor() || ezdlc.screens.clickgui.UiColorUtils.isGradient())) {
                    toRgba(ezdlc.screens.clickgui.newgui.ThemeManager.get().currentAccent2(), color2);
                    if (!glassTintColor.isClientColor()) {
                        color2[3] = color1[3];
                    }
                } else {
                    color2[0] = 0f; color2[1] = 0f; color2[2] = 0f; color2[3] = 0f;
                }
            }
            case 1 -> toRgba(lavaColorSecondary.getColor(), color2);
            case 2 -> toRgba(nebulaColorSecondary.getColor(), color2);
            case 3 -> toRgba(holoColorSecondary.getColor(), color2);
            case 5 -> toRgba(energyCoreColor.getColor(), color2);
            case 6 -> toRgba(crystalGlintColor.getColor(), color2);
            case 7 -> toRgba(metallicGlintColor.getColor(), color2);
            case 8 -> toRgba(materialRimColor.getColor(), color2);
            default -> {
                color2[0] = 0f; color2[1] = 0f; color2[2] = 0f; color2[3] = 0f;
            }
        }
        return color2;
    }

    public float[] getColor3() {
        return getColor3(getShaderModeIndex());
    }

    public float[] getColor3(int mode) {
        switch (mode) {
            case 1 -> toRgba(lavaCrustColor.getColor(), color3);
            case 2 -> toRgba(nebulaStarColor.getColor(), color3);
            default -> {
                color3[0] = 0f; color3[1] = 0f; color3[2] = 0f; color3[3] = 0f;
            }
        }
        return color3;
    }

    public float[] getParams1() {
        return getParams1(getShaderModeIndex());
    }

    public float[] getParams1(int mode) {
        switch (mode) {
            case 0 -> {
                params1[0] = glassRefract.getValue();
                params1[1] = 0f;
                params1[2] = 0f;
                params1[3] = 0f;
            }
            case 1 -> {
                params1[0] = lavaSpeed.getValue();
                params1[1] = lavaScale.getValue();
                params1[2] = lavaCrackWidth.getValue();
                params1[3] = lavaHeatGlow.getValue();
            }
            case 2 -> {
                params1[0] = nebulaSpeed.getValue();
                params1[1] = nebulaScale.getValue();
                params1[2] = nebulaStarDensity.getValue();
                params1[3] = nebulaGlow.getValue();
            }
            case 3 -> {
                params1[0] = holoScanlineDensity.getValue();
                params1[1] = holoSpeed.getValue();
                params1[2] = holoGlitch.getValue();
                params1[3] = holoRimGlow.getValue();
            }
            case 5 -> {
                params1[0] = energySpeed.getValue();
                params1[1] = energyScale.getValue();
                params1[2] = energyIntensity.getValue();
                params1[3] = energyBranching.getValue();
            }
            case 6 -> {
                params1[0] = crystalScale.getValue();
                params1[1] = crystalRefraction.getValue();
                params1[2] = crystalDispersion.getValue();
                params1[3] = crystalSparkle.getValue();
            }
            case 7 -> {
                params1[0] = metallicReflectivity.getValue();
                params1[1] = metallicGloss.getValue();
                params1[2] = metallicFresnel.getValue();
                params1[3] = metallicBrush.getValue();
            }
            case 8 -> {
                params1[0] = materialGloss.getValue();
                params1[1] = materialRim.getValue();
                params1[2] = materialAo.getValue();
                params1[3] = 0f;
            }
            default -> {
                params1[0] = 0f; params1[1] = 0f; params1[2] = 0f; params1[3] = 0f;
            }
        }
        return params1;
    }

    public float[] getParams2() {
        return getParams2(getShaderModeIndex());
    }

    public float[] getParams2(int mode) {
        if (mode == 3) {
            params2[0] = holoOpacity.getValue();
            params2[1] = 0f;
            params2[2] = 0f;
            params2[3] = 0f;
        } else {
            params2[0] = 0f; params2[1] = 0f; params2[2] = 0f; params2[3] = 0f;
        }
        return params2;
    }

    public int getBlurIterationsCount() {
        return getBlurIterationsCount(getShaderModeIndex());
    }

    public int getBlurIterationsCount(int mode) {
        return mode == 0 ? glassBlurIterations.getInt() : 2;
    }

    public float getBlurRadiusValue() {
        return getBlurRadiusValue(getShaderModeIndex());
    }

    public float getBlurRadiusValue(int mode) {
        return mode == 0 ? glassBlurRadius.getValue() : 1.5f;
    }

    public float getSaturationValue() {
        return getSaturationValue(getShaderModeIndex());
    }

    public float getSaturationValue(int mode) {
        return mode == 0 ? glassSaturation.getValue() : 1.0f;
    }

    public float getEdgeGlowValue() {
        return getEdgeGlowValue(getShaderModeIndex());
    }

    public float getEdgeGlowValue(int mode) {
        if (mode == 0) {
            return glassEnableEdgeGlow.isValue() ? glassEdgeGlowIntensity.getValue() : 0.0f;
        }
        return 0.5f;
    }

    private void toRgba(int color, float[] out) {
        out[3] = ((color >> 24) & 0xFF) / 255.0f;
        out[0] = ((color >> 16) & 0xFF) / 255.0f;
        out[1] = ((color >> 8) & 0xFF) / 255.0f;
        out[2] = (color & 0xFF) / 255.0f;
    }

    public static float[] toRgba(int color) {
        float a = ((color >> 24) & 0xFF) / 255.0f;
        float r = ((color >> 16) & 0xFF) / 255.0f;
        float g = ((color >> 8) & 0xFF) / 255.0f;
        float b = (color & 0xFF) / 255.0f;
        return new float[]{r, g, b, a};
    }
}
