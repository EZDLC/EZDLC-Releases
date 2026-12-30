package ezdlc.modules.impl.render;

import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.util.Instance;

public final class FlashTimer extends ModuleStructure {
    public static FlashTimer getInstance() {
        return Instance.get(FlashTimer.class);
    }

    public FlashTimer() {
        super("FlashTimer", "Displays remaining flashbang duration", ModuleCategory.RENDER);
    }
}
