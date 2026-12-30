package ezdlc.modules.impl.render;

import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.HandOffsetEvent;
import ezdlc.modules.module.setting.Setting;
import ezdlc.util.Instance;
import lombok.Getter;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.util.math.MatrixStack;

@Getter
public class ViewModel extends ModuleStructure {
    private static ViewModel instance;

    public static ViewModel getInstance() {
        return instance != null ? instance : (instance = Instance.get(ViewModel.class));
    }

    SliderSettings offsetX = new SliderSettings("Offset X", "Left/right for hands")
            .setValue(0.0F).range(-1.0F, 1.0F);

    SliderSettings offsetY = new SliderSettings("Offset Y", "Up/down for hands")
            .setValue(0.0F).range(-1.0F, 1.0F);

    SliderSettings offsetZ = new SliderSettings("Offset Z", "Forward/backward for hands")
            .setValue(0.0F).range(-2.5F, 2.5F);

    SliderSettings size = new SliderSettings("Size", "Scale size for hands")
            .setValue(1.0F).range(0.1F, 3.0F);

    public ViewModel() {
        super("ViewModel", "Customizes held item position, scale, and rotation", ModuleCategory.RENDER);
        settings(offsetX, offsetY, offsetZ, size);
        instance = this;
    }

    public SliderSettings getScale() {
        return size;
    }

    public void applyTransform(MatrixStack matrices) {
        float x = offsetX.getValue();
        float y = offsetY.getValue();
        float z = -offsetZ.getValue();
        if (x != 0.0F || y != 0.0F || z != 0.0F) matrices.translate(x, y, z);

        float s = size.getValue();
        if (s != 1.0F) matrices.scale(s, s, s);
    }

    public boolean hasOffset() {
        return offsetX.getValue() != 0.0F || offsetY.getValue() != 0.0F || offsetZ.getValue() != 0.0F;
    }

    public boolean isEffective() {
        return hasOffset() || size.getValue() != 1.0F;
    }

    @Override
    public Setting get(String name) {
        if ("scale".equalsIgnoreCase(name) || "size".equalsIgnoreCase(name)) {
            return size;
        }
        return super.get(name);
    }

    @EventHandler
    public void on(HandOffsetEvent event) {
        applyTransform(event.getMatrices());
    }
}
