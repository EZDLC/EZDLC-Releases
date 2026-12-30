package ezdlc.modules.impl.render;

import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;

public class FullBright extends ModuleStructure {
    public FullBright() {
        super("FullBright", "Increases world brightness for clear visibility in the dark", ModuleCategory.RENDER);
    }
}