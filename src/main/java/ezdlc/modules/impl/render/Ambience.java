package ezdlc.modules.impl.render;

import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.TickEvent;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.Instance;

@FieldDefaults(level = AccessLevel.PUBLIC)
public class Ambience extends ModuleStructure {

    public static Ambience getInstance() {
        return Instance.get(Ambience.class);
    }

    public SliderSettings time = new SliderSettings("Time", "Time of day (0-24000)")
            .range(0, 24000)
            .setValue(1000);

    private double animatedTime = 1000;

    public Ambience() {
        super("Ambience", "Changes world time", ModuleCategory.RENDER);
        settings(time);
    }

    @Override
    public void activate() {
        animatedTime = time.getValue();
        if (mc.world != null) {
            mc.world.getLevelProperties().setTimeOfDay((long) animatedTime);
        }
    }

    @EventHandler
    public void on(TickEvent e) {
        double targetTime = time.getValue();
        double speed = 150 / 1000.0;
        double diff = targetTime - animatedTime;
        animatedTime += diff * speed;
        if (mc.world != null) {
            mc.world.getLevelProperties().setTimeOfDay((long) animatedTime);
        }
    }

    public long getCustomTime() {
        return (long) animatedTime;
    }
}