package ezdlc.modules.module.setting.implement;

import ezdlc.modules.module.setting.Setting;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.util.function.Supplier;

@Getter
@Setter
@Accessors(chain = true)
public class SeparatorSetting extends Setting {
    private String text;
    private int lineColor = 0x30FFFFFF;
    private int textColor = 0x80FFFFFF;
    private int bgColor = 0x80000000;

    public SeparatorSetting(String text) {
        super(text, "");
        this.text = text;
    }

    public SeparatorSetting() {
        super("", "");
        this.text = null;
    }

    public SeparatorSetting visible(Supplier<Boolean> visible) {
        setVisible(visible);
        return this;
    }
}