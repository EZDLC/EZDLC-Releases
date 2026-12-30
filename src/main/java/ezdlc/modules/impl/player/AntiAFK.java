package ezdlc.modules.impl.player;

import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.InputEvent;
import ezdlc.util.move.AutoStop;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.Instance;
import ezdlc.util.timer.StopWatch;
import lombok.Getter;
import net.minecraft.util.PlayerInput;

@Getter
public class AntiAFK extends ModuleStructure {
    public static AntiAFK getInstance() {
        return Instance.get(AntiAFK.class);
    }

    private final StopWatch timer = new StopWatch();
    private boolean movingLeft = true;
    private boolean prevPauseOnLostFocus = true;

    SliderSettings strafeDuration = new SliderSettings("Strafe Duration", "Duration of one strafe in milliseconds")
            .range(100, 5000)
            .setValue(1000);

    public AntiAFK() {
        super("AntiAFK", "Strafes left and right to prevent AFK kick", ModuleCategory.PLAYER);
        settings(strafeDuration);
    }

    @Override
    public void activate() {
        timer.reset();
        movingLeft = true;
        if (mc.options != null) {
            prevPauseOnLostFocus = mc.options.pauseOnLostFocus;
            mc.options.pauseOnLostFocus = false;
        }
    }

    @Override
    public void deactivate() {
        timer.reset();
        movingLeft = true;
        if (mc.options != null) {
            mc.options.pauseOnLostFocus = prevPauseOnLostFocus;
        }
    }

    @EventHandler
    public void onInput(InputEvent e) {
        if (mc.player == null || mc.world == null || !mc.player.isAlive()) return;

        if (mc.options != null && mc.options.pauseOnLostFocus) {
            mc.options.pauseOnLostFocus = false;
        }

        if (mc.getInactivityFpsLimiter() != null) {
            mc.getInactivityFpsLimiter().onInput();
        }

        AutoStop autoStop = AutoStop.getInstance();
        if (autoStop != null && autoStop.isStop()) return;

        FreeCam freeCam = FreeCam.getInstance();
        if (freeCam != null && freeCam.isState()) return;

        if (timer.finished(strafeDuration.getValue())) {
            movingLeft = !movingLeft;
            timer.reset();
        }

        boolean left = movingLeft;
        boolean right = !movingLeft;

        e.setInput(new PlayerInput(
                e.getInput().forward(),
                e.getInput().backward(),
                left,
                right,
                e.getInput().jump(),
                e.getInput().sneak(),
                e.getInput().sprint()
        ));
    }
}
