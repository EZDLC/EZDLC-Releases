package ezdlc.modules.impl.movement;

import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.TickEvent;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.Instance;
import ezdlc.util.player.TimerUtil;

public class Timer extends ModuleStructure {
    public static Timer getInstance() {
        return Instance.get(Timer.class);
    }

    SliderSettings speed = new SliderSettings("Speed", "Modified game speed")
            .setMin(0.1F)
            .setMax(10.0F)
            .setValue(1.0F);

    public Timer() {
        super("Timer", "Modifies game tick speed", ModuleCategory.MOVEMENT);
        setWorkOnSafeMod(false);
        settings(speed);
    }

    @EventHandler
    public void on(TickEvent e) {
        if (mc.player == null || mc.world == null) return;

        TimerUtil.setTimer(this.speed.getValue());
    }

    @Override
    public void deactivate() {
        TimerUtil.resetTimer();
    }
}