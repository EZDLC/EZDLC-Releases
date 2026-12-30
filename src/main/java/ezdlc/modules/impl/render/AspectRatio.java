package ezdlc.modules.impl.render;

import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.MouseRotationEvent;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.SelectSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.Instance;

public class AspectRatio extends ModuleStructure {
    public static AspectRatio getInstance() {
        return Instance.get(AspectRatio.class);
    }

    public SelectSetting preset = new SelectSetting("Preset", "Aspect ratio preset")
            .value("Custom", "4:3", "5:4", "16:10", "16:9", "21:9", "1:1")
            .selected("Custom");

    public SliderSettings ratio = new SliderSettings("Ratio", "Target screen aspect ratio")
            .range(0.1f, 5.0f)
            .setValue(1.78f)
            .visible(() -> preset.isSelected("Custom"));

    public BooleanSetting compensateSensitivity = new BooleanSetting("Compensate Sens", "Compensates horizontal mouse sensitivity for aspect ratio")
            .setValue(false);

    public AspectRatio() {
        super("AspectRatio", "Changes the game rendering aspect ratio", ModuleCategory.RENDER);
        settings(preset, ratio, compensateSensitivity);
    }

    public float getAspectRatio() {
        return switch (preset.getSelected()) {
            case "4:3" -> 4f / 3f;
            case "5:4" -> 5f / 4f;
            case "16:10" -> 16f / 10f;
            case "16:9" -> 16f / 9f;
            case "21:9" -> 21f / 9f;
            case "1:1" -> 1f;
            default -> {
                float r = ratio.getValue();
                yield r <= 0.1f ? 1.777f : r;
            }
        };
    }

    @EventHandler
    public void onMouseRotation(MouseRotationEvent event) {
        if (!compensateSensitivity.isValue() || mc.getWindow() == null) return;
        int width = mc.getWindow().getFramebufferWidth();
        int height = mc.getWindow().getFramebufferHeight();
        if (width <= 0 || height <= 0) return;
        float windowAspect = (float) width / height;
        event.setCursorDeltaX(event.getCursorDeltaX() * (getAspectRatio() / windowAspect));
    }
}
