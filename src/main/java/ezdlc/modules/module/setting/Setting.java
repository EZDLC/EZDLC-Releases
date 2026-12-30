package ezdlc.modules.module.setting;

import lombok.Getter;
import lombok.Setter;

import java.util.function.Supplier;

@Getter
public class Setting {
    private final String name;
    private String description;

    private Supplier<Boolean> visible;

    private boolean saveable = true;

    @Setter
    private boolean bindVisible = true;

    public Setting(String name) {
        this.name = name;
    }

    public Setting(String name, String description) {
        this.name = name;
        this.description = description;
    }

    public boolean isVisible() {
        return visible == null || visible.get();
    }

    public Setting setVisible(Supplier<Boolean> visible) {
        this.visible = visible;
        return this;
    }

    public Setting visible(Supplier<Boolean> visible) {
        this.visible = visible;
        return this;
    }

    public boolean isSaveable() {
        return saveable;
    }

    public Setting setSaveable(boolean saveable) {
        this.saveable = saveable;
        return this;
    }
}
