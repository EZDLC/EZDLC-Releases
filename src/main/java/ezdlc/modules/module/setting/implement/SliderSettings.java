package ezdlc.modules.module.setting.implement;

import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;
import ezdlc.modules.module.setting.Setting;
import org.lwjgl.glfw.GLFW;

import java.util.function.Supplier;

@Getter
@Setter
@Accessors(chain = true)
public class SliderSettings extends Setting {
    private float value, min, max;
    private boolean integer;
    private int key = GLFW.GLFW_KEY_UNKNOWN;
    private int type = 1;
    private boolean holdMode = false;
    private float bindValue;
    private boolean bindActive = false;
    private boolean bindValueInitialized = false;

    public SliderSettings(String name, String description) {
        super(name, description);
    }

    public SliderSettings setValue(float value) {
        this.value = value;
        if (!this.bindValueInitialized) {
            this.bindValue = value;
            this.bindValueInitialized = true;
        }
        return this;
    }

    public SliderSettings setBindValue(float bindValue) {
        this.bindValue = bindValue;
        this.bindValueInitialized = true;
        return this;
    }

    public float getBaseValue() {
        return value;
    }

    public float getValue() {
        if (key != GLFW.GLFW_KEY_UNKNOWN && bindActive) {
            return Math.max(min, Math.min(max, bindValue));
        }
        return value;
    }

    public SliderSettings range(float min, float max) {
        this.min = min;
        this.max = max;
        return this;
    }

    public SliderSettings range(int min, int max) {
        this.min = min;
        this.max = max;
        this.integer = true;
        return this;
    }

    public int getInt() {
        return Math.round(getValue());
    }

    public SliderSettings visible(Supplier<Boolean> visible) {
        setVisible(visible);
        return this;
    }
}