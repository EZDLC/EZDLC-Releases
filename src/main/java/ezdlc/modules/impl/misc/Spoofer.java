package ezdlc.modules.impl.misc;

import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.TextSetting;
import ezdlc.util.Instance;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;

@FieldDefaults(level = AccessLevel.PUBLIC)
public class Spoofer extends ModuleStructure {
    public static Spoofer getInstance() {
        return Instance.get(Spoofer.class);
    }

    BooleanSetting brand = new BooleanSetting("Spoof Brand", "Spoof client brand to the server")
            .setValue(false);
    TextSetting brandName = new TextSetting("Brand Name", "Which brand to spoof to")
            .setText("quilt")
            .setMin(1)
            .setMax(32)
            .visible(() -> brand.isValue());
    BooleanSetting hideChannels = new BooleanSetting("Hide Channels", "Filter modded plugin channels and payloads")
            .setValue(true);

    public Spoofer() {
        super("Spoofer", "Hides some client data", ModuleCategory.MISC);
        settings(brand, brandName, hideChannels);
        setWorkOnSafeMod(false);
    }
}