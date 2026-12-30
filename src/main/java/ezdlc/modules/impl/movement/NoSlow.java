package ezdlc.modules.impl.movement;

import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.MultiSelectSetting;
import ezdlc.util.Instance;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;

@FieldDefaults(level = AccessLevel.PRIVATE)
public class NoSlow extends ModuleStructure {
    public static NoSlow getInstance() {
        return Instance.get(NoSlow.class);
    }

    public MultiSelectSetting triggers = new MultiSelectSetting("What to work for", "Actions that bypass movement slowdown")
            .value("Shift", "Crouch")
            .selected("Shift");

    public NoSlow() {
        super("NoSlow", "Prevents movement slowdown when using items or crouching", ModuleCategory.MOVEMENT);
        settings(triggers);
        setWorkOnSafeMod(false);
    }
}