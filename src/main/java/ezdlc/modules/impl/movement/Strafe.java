package ezdlc.modules.impl.movement;

import ezdlc.events.api.EventHandler;
import ezdlc.util.move.AutoStop;
import ezdlc.events.impl.TickEvent;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.Instance;
import ezdlc.util.move.MoveUtil;
import net.minecraft.util.math.Vec3d;

public final class Strafe extends ModuleStructure {
    public static Strafe getInstance() {
        return Instance.get(Strafe.class);
    }

    SliderSettings speed = new SliderSettings("Speed", "Setting the movement speed")
            .range(1.0f, 2.0f)
            .setValue(1.0f);

    SliderSettings smoothness = new SliderSettings("Smooth", "Adjusting the smoothness of movement")
            .range(0.0f, 1.0f)
            .setValue(0.1f);

    public Strafe() {
        super("Strafe", "Improves air control and strafing speed", ModuleCategory.MOVEMENT);
        settings(speed, smoothness);
        setWorkOnSafeMod(false);
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.player == null) return;
        CounterStrafe counterStrafe = CounterStrafe.getInstance();
        if (!MoveUtil.hasPlayerMovement()
                || AutoStop.getInstance().isStop()
                || (counterStrafe != null && counterStrafe.isStopping())) {
            return;
        }

        Vec3d currentVel = mc.player.getVelocity();
        double horizontalSpeed = Math.sqrt(currentVel.x * currentVel.x + currentVel.z * currentVel.z);

        if (horizontalSpeed < 0.01) return;

        double targetSpeed = horizontalSpeed * speed.getValue();

        float smooth = smoothness.getValue();
        if (smooth == 0.0f) {
            MoveUtil.setVelocity(targetSpeed, mc.player.getYaw());
        } else {
            MoveUtil.setVelocitySmooth(targetSpeed, smooth, mc.player.getYaw());
        }
    }
}
