package ezdlc.modules.module.setting.implement;

import ezdlc.modules.module.setting.Setting;
import lombok.Getter;
import lombok.Setter;
import org.lwjgl.glfw.GLFW;

import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

@Getter
@Setter
public class SelectSetting extends Setting {
    private String selected;
    private List<String> list;
    private int key = GLFW.GLFW_KEY_UNKNOWN;
    private int type = 1;
    private boolean holdMode = false;
    private String bindSelected;
    private boolean bindActive = false;

    public SelectSetting(String name, String description) {
        super(name, description);
    }

    public SelectSetting value(String... values) {
        this.list = Arrays.asList(values);
        this.selected = list.isEmpty() ? "" : list.getFirst();
        this.bindSelected = this.selected;
        return this;
    }

    public SelectSetting visible(Supplier<Boolean> visible) {
        setVisible(visible);
        return this;
    }

    public SelectSetting selected(String string) {
        if (list.contains(string)) {
            this.selected = string;
            if (this.bindSelected == null || this.bindSelected.isEmpty()) {
                this.bindSelected = string;
            }
        }
        return this;
    }

    public String getBaseSelected() {
        return selected;
    }

    public String getSelected() {
        if (key != GLFW.GLFW_KEY_UNKNOWN && bindActive && bindSelected != null) {
            return bindSelected;
        }
        return selected;
    }

    public boolean isSelected(String name) {
        return getSelected().equals(name);
    }
}