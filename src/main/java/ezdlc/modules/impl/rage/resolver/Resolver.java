package ezdlc.modules.impl.rage.resolver;

import ezdlc.Initialization;
import ezdlc.countermine.core.CMData;
import ezdlc.events.api.EventHandler;
import ezdlc.events.api.types.Priority;
import ezdlc.events.impl.TickEvent;
import ezdlc.events.impl.WorldChangeEvent;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.util.Instance;
import lombok.Getter;

public final class Resolver extends ModuleStructure {

    @Getter
    private final ResolverEngine engine = new ResolverEngine();

    private final BooleanSetting notifications = new BooleanSetting("Notifications", "Show pattern status in DebugInfo")
            .setValue(false);

    public Resolver() {
        super("Resolver", "Analyzes head rotation patterns and predicts them", ModuleCategory.RAGE);
        settings(notifications);
    }

    public static Resolver getInstance() {
        return Instance.get(Resolver.class);
    }

    @Override
    public void deactivate() {
        engine.clear();
    }

    @EventHandler(value = Priority.LOWEST)
    public void on(TickEvent e) {
        if (mc.world == null || mc.player == null) return;

        Initialization init = Initialization.getInstance();
        if (init == null || init.getManager() == null) return;

        CMData cmData = init.getManager().getCmData();
        if (cmData == null) return;

        engine.setNotificationsEnabled(notifications.isValue());
        engine.tick(cmData);
    }

    @EventHandler
    public void on(WorldChangeEvent e) {
        engine.clear();
    }
}