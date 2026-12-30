package ezdlc.modules.impl.movement;

import ezdlc.Initialization;
import ezdlc.util.move.AutoStop;
import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.TickEvent;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.Instance;
import ezdlc.util.move.MoveUtil;
import ezdlc.util.string.PlayerInteractionHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

public final class Flight extends ModuleStructure {
    public static Flight getInstance() {
        return Instance.get(Flight.class);
    }

    private boolean down = true;
    private int tickCounter = 0;

    BooleanSetting strafe = new BooleanSetting("Strafe", "Enable strafe movements for flight")
            .setValue(true);

    SliderSettings speedMultiplier = new SliderSettings("Speed Multiplier", "Speed multiplier for strafe movements")
            .setValue(1.7F).range(0.1F, 2.0F);

    SliderSettings downAmount = new SliderSettings("Descent", "Blocks to descend per tick")
            .setValue(0.1F).range(0.1F, 0.5F);

    SliderSettings upAmount = new SliderSettings("Ascent", "Blocks to ascend per tick")
            .setValue(0.7F).range(0.1F, 0.9F);

    SliderSettings delay = new SliderSettings("Delay", "Ticks between movements")
            .setValue(1).range(1, 3);

    public Flight() {
        super("Flight", "Allows flying freely in the air", ModuleCategory.MOVEMENT);
        setWorkOnSafeMod(false);
        settings(/*strafe, */speedMultiplier, downAmount, upAmount/*, delay*/);
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.player.getGameMode() == GameMode.SPECTATOR || mc.player.isOnGround() || AutoStop.getInstance().isStop()) return;

        if (!mc.options.jumpKey.isPressed() && mc.options.sneakKey.isPressed()) return;

        tickCounter++;

        if (tickCounter >= delay.getValue()) {
            tickCounter = 0;

            double newY;
            if (down) {
                newY = mc.player.getY() - downAmount.getValue();
                down = false;
            } else {
                newY = mc.options.jumpKey.isPressed()
                        ? mc.player.getY() + upAmount.getValue()
                        : mc.player.getY() + downAmount.getValue();
                down = true;
            }

            if (strafe.isValue()) {
                strafe();
            } else {
                Vec3d vel = mc.player.getVelocity();
                mc.player.setVelocity(vel.x, 0, vel.z);
            }

            mc.player.setPosition(mc.player.getX(), newY, mc.player.getZ());
        }
    }

    private void strafe() {
        if (MoveUtil.hasPlayerMovement()) {
            MoveUtil.setVelocityZeroY(mc.player.getMovementSpeed() * speedMultiplier.getValue(), mc.player.getYaw());
        } else {
            MoveUtil.setVelocityZeroY(0, mc.player.getYaw());
        }
    }
}