package ezdlc.modules.module.setting.implement;

import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;
import ezdlc.modules.module.setting.Setting;

import java.util.function.Supplier;

@Getter
@Setter
@Accessors(chain = true)
public class TextSetting extends Setting {
    private String text;
    private int min = 0;
    private int max = 0;
    private boolean spoiler = false;
    private boolean revealed = false;

    public TextSetting(String name, String description) {
        super(name, description);
    }

    public TextSetting visible(Supplier<Boolean> visible) {
        setVisible(visible);
        return this;
    }

    public TextSetting spoiler(boolean spoiler) {
        this.spoiler = spoiler;
        return this;
    }

    public TextSetting max(int max) {
        this.max = max;
        if (this.text != null && max > 0 && this.text.length() > max) {
            this.text = this.text.substring(0, max);
        }
        return this;
    }

    public TextSetting maxLength(int max) {
        return max(max);
    }

    public TextSetting limit(int max) {
        return max(max);
    }

    public TextSetting min(int min) {
        this.min = min;
        return this;
    }

    public TextSetting range(int min, int max) {
        this.min = min;
        return max(max);
    }

    public TextSetting setMax(int max) {
        return max(max);
    }

    public TextSetting setText(String text) {
        if (text != null && this.max > 0 && text.length() > this.max) {
            this.text = text.substring(0, this.max);
        } else {
            this.text = text;
        }
        return this;
    }

    public void resetSpoiler() {
        this.revealed = false;
    }
}