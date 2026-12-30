package ezdlc.modules.impl.render;

import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.WorldChangeEvent;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.ColorSetting;
import ezdlc.modules.module.setting.implement.MultiSelectSetting;
import ezdlc.modules.module.setting.implement.SelectSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.render.HandsPartDetector;
import ezdlc.util.render.HandsPartDetector.HandsPart;
import ezdlc.util.render.shader.GlowHandsRenderer;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.experimental.FieldDefaults;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.DisplayEntity;
import org.jetbrains.annotations.Nullable;

@Getter
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class GlowHands extends ModuleStructure {

    @Getter
    private static GlowHands instance;

    MultiSelectSetting elements = new MultiSelectSetting("Elements", "Select what to glow")
            .value("Arms", "Gloves", "Gun")
            .selected("Arms", "Gloves", "Gun");

    SelectSetting glowStyle = new SelectSetting("Glow Style", "Visual style of the glow")
            .value("Default", "Neon", "Pulse", "Chroma")
            .selected("Default");

    SliderSettings glowRadius = new SliderSettings("Glow Radius", "Radius of glowing outline")
            .setValue(5.0F).range(1.0F, 16.0F);

    SliderSettings glowIntensity = new SliderSettings("Glow Intensity", "Brightness and bloom strength")
            .setValue(1.2F).range(0.2F, 3.0F);

    SliderSettings glowFalloff = new SliderSettings("Glow Softness", "Bloom falloff smoothness")
            .setValue(1.15F).range(0.4F, 2.5F);

    SliderSettings glowRim = new SliderSettings("Glow Rim", "Edge outline sharpness")
            .setValue(1.0F).range(0.0F, 2.5F);

    SliderSettings glowInner = new SliderSettings("Glow Inner", "Inner silhouette glow")
            .setValue(0.0F).range(0.0F, 1.5F);

    SliderSettings glowPulseSpeed = new SliderSettings("Glow Speed", "Animation speed for Pulse and Chroma")
            .setValue(1.5F).range(0.2F, 4.0F)
            .visible(() -> glowStyle.isSelected("Pulse") || glowStyle.isSelected("Chroma"));

    ColorSetting glowColor = new ColorSetting("Color", "Glow outline color")
            .value(0xFF00FFFF);

    public GlowHands() {
        super("GlowHands", "Renders ESP-style glow outline on hands", ModuleCategory.RENDER);
        settings(
                elements,
                glowStyle, glowRadius, glowIntensity, glowFalloff, glowRim, glowInner, glowPulseSpeed,
                glowColor
        );
        instance = this;
    }

    @Override
    public void activate() {
        HandsPartDetector.clearEntityCache();
        GlowHandsRenderer renderer = GlowHandsRenderer.getInstance();
        if (renderer != null) {
            renderer.setEnabled(true);
        }
    }

    @Override
    public void deactivate() {
        HandsPartDetector.clearEntityCache();
        GlowHandsRenderer renderer = GlowHandsRenderer.getInstance();
        if (renderer != null) {
            renderer.setEnabled(false);
        }
    }

    public void renderPre() {
        if (!isState()) return;
        GlowHandsRenderer renderer = GlowHandsRenderer.getInstance();
        if (renderer != null) {
            if (!renderer.isEnabled()) {
                renderer.setEnabled(true);
            }
            renderer.captureSceneBeforeHands();
        }
    }

    public void renderPost() {
        if (!isState()) return;
        GlowHandsRenderer renderer = GlowHandsRenderer.getInstance();
        if (renderer != null) {
            if (!renderer.isEnabled()) {
                renderer.setEnabled(true);
            }
            renderer.renderGlowEffect();
        }
    }

    @EventHandler
    public void onWorldChange(WorldChangeEvent event) {
        HandsPartDetector.clearEntityCache();
    }

    public boolean isPlayerHand(@Nullable Entity entity) {
        if (!(entity instanceof DisplayEntity.ItemDisplayEntity)) {
            return false;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) {
            return false;
        }
        return entity.getVehicle() == mc.player || entity.getRootVehicle() == mc.player;
    }

    public boolean shouldGlow(@Nullable Entity entity) {
        if (!isState() || !isPlayerHand(entity)) {
            return false;
        }
        HandsPart part = HandsPartDetector.detect(entity);
        return isPartSelected(part);
    }

    public boolean isPartSelected(HandsPart part) {
        return elements.isSelected(part.getDisplayName());
    }

    public boolean isAllPartsSelected() {
        return elements.isAllSelected();
    }

    public int getGlowOutlineColor() {
        return 0xFF000000 | (glowColor.getColorNoAlpha() & 0xFFFFFF);
    }

    public int getGlowColorRgb() {
        return glowColor.getColorNoAlpha() & 0xFFFFFF;
    }
}
