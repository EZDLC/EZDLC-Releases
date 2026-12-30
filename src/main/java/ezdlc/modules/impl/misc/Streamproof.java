package ezdlc.modules.impl.misc;

import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.util.Instance;
import ezdlc.util.window.StreamproofManager;
import net.minecraft.client.option.Perspective;

public class Streamproof extends ModuleStructure {

    public static Streamproof getInstance() {
        return Instance.get(Streamproof.class);
    }

    public Streamproof() {
        super("Streamproof", "Hides client visuals from screen capture", ModuleCategory.MISC);
    }

    @Override
    public void activate() {
        if (mc != null && mc.options != null) {
            mc.options.setPerspective(Perspective.FIRST_PERSON);
        }
        if (mc != null && mc.getWindow() != null) {
            mc.updateWindowTitle();
        }
    }

    @Override
    public void deactivate() {
        StreamproofManager.getInstance().hideOverlay();
        if (mc != null && mc.getWindow() != null) {
            mc.updateWindowTitle();
        }
    }
}
