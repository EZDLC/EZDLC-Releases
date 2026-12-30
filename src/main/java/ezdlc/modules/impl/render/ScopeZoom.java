package ezdlc.modules.impl.render;

import ezdlc.Initialization;
import ezdlc.countermine.trackers.gun.GunDetector;
import ezdlc.events.api.EventHandler;
import ezdlc.events.api.EventManager;
import ezdlc.events.impl.FovEvent;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.Instance;

public class ScopeZoom extends ModuleStructure {
    public static ScopeZoom getInstance() {
        return Instance.get(ScopeZoom.class);
    }

    SliderSettings firstScopeZoom = new SliderSettings("First Scope", "Zoom strength for first scope type (1-100%)")
            .range(1, 100)
            .setValue(30);

    SliderSettings secondScopeZoom = new SliderSettings("Second Scope", "Zoom strength for second scope type (1-100%)")
            .range(1, 100)
            .setValue(50);

    public ScopeZoom() {
        super("ScopeZoom", "Camera zoom based on scope type", ModuleCategory.RENDER);
        settings(firstScopeZoom, secondScopeZoom);
    }

    @EventHandler
    public void onFov(FovEvent e) {
        GunDetector.ScopeType scopeType = Initialization.getInstance().getManager().getGunDetector().getScopeType();
        float zoom = getZoomForScopeType(scopeType);
        if (zoom <= 0) return;

        float baseFov = e.getBaseFov() > 0 ? e.getBaseFov() : (e.getFov() > 0 ? e.getFov() : mc.options.getFov().getValue().floatValue());
        float reduction = baseFov * (zoom / 100f);
        e.setFov(baseFov - reduction);
    }

    private float getZoomForScopeType(GunDetector.ScopeType scopeType) {
        if (scopeType.isFirstScope()) {
            return firstScopeZoom.getValue();
        } else if (scopeType.isDoubleScope()) {
            return secondScopeZoom.getValue();
        }

        return 0;
    }
}