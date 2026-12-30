package ezdlc.modules.module.setting.implement;

import ezdlc.modules.module.setting.Setting;
import lombok.Getter;
import lombok.Setter;
import org.lwjgl.glfw.GLFW;

import java.util.*;
import java.util.function.Supplier;

@Getter
@Setter
public class MultiSelectSetting extends Setting {
    private List<String> list;
    private List<String> selected = new ArrayList<>();
    private boolean useSet = false;
    private int key = GLFW.GLFW_KEY_UNKNOWN;
    private int type = 1;
    private boolean holdMode = false;
    private List<String> bindSelected = new ArrayList<>();
    private boolean bindActive = false;

    public MultiSelectSetting(String name, String description) {
        super(name, description);
    }

    public MultiSelectSetting value(String... settings) {
        list = Arrays.asList(settings);
        return this;
    }

    public MultiSelectSetting selected(String... settings) {
        selected = new ArrayList<>(Arrays.asList(settings));
        bindSelected = new ArrayList<>(selected);
        return this;
    }

    public MultiSelectSetting visible(Supplier<Boolean> visible) {
        setVisible(visible);
        return this;
    }

    public List<String> getBaseSelected() {
        return selected;
    }

    public List<String> getSelected() {
        if (key != GLFW.GLFW_KEY_UNKNOWN && bindActive) {
            return bindSelected;
        }
        return selected;
    }

    public boolean isSelected(String name) {
        return getSelected().contains(name);
    }

    public boolean isAllSelected() {
        List<String> cur = getSelected();
        return list != null && !list.isEmpty() && cur.size() >= list.size();
    }

    public void add(String value) {
        if (!selected.contains(value)) {
            selected.add(value);
        }
    }

    public void remove(String value) {
        selected.remove(value);
    }

    public void toggle(String value) {
        if (selected.contains(value)) {
            selected.remove(value);
        } else {
            selected.add(value);
        }
    }

    public Set<String> getSelectedAsSet() {
        return new LinkedHashSet<>(getSelected());
    }

    public int getSelectedCount() {
        return getSelected().size();
    }

    public void clear() {
        selected.clear();
    }

    public void selectAll() {
        selected = new ArrayList<>(list);
    }

    public void selectNone() {
        selected.clear();
    }
}