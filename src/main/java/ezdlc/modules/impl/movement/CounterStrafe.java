package ezdlc.modules.impl.movement;

import ezdlc.events.api.EventHandler;
import ezdlc.events.api.types.Priority;
import ezdlc.events.impl.DeathEvent;
import ezdlc.events.impl.GameLeftEvent;
import ezdlc.events.impl.InputEvent;
import ezdlc.events.impl.MoveEvent;
import ezdlc.events.impl.PlayerTravelEvent;
import ezdlc.events.impl.WorldChangeEvent;
import ezdlc.mixin.InputMixin;
import ezdlc.modules.impl.misc.Settings;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.SelectSetting;
import ezdlc.util.Instance;
import ezdlc.util.move.AutoStop;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Vec2f;
import net.minecraft.util.math.Vec3d;

public final class CounterStrafe extends ModuleStructure {
    public static CounterStrafe getInstance() {
        return Instance.get(CounterStrafe.class);
    }

    private static final double STOP_EPS_SQ = 1.0e-5;

    SelectSetting mode = new SelectSetting("Mode", "Method used to stop when movement input ends")
            .value("Rage", "Legit")
            .selected("Rage");

    private boolean hadMovementInput = false;
    private boolean stopping = false;
    private boolean rageActive = false;

    public CounterStrafe() {
        super("CounterStrafe", "Automatically stops the player when movement input ends", ModuleCategory.MOVEMENT);
        settings(mode);
    }

    public boolean isStopping() {
        return isState() && (stopping || rageActive);
    }

    @Override
    public void deactivate() {
        reset();
    }

    @EventHandler
    public void onWorldChange(WorldChangeEvent e) {
        reset();
    }

    @EventHandler
    public void onGameLeft(GameLeftEvent e) {
        reset();
    }

    @EventHandler
    public void onDeath(DeathEvent e) {
        reset();
    }

    @EventHandler(Priority.LOW)
    public void onInput(InputEvent e) {
        rageActive = false;
        if (mc.player == null || mc.player.isSpectator() || mc.player.hasVehicle() || AutoStop.getInstance().isStop()) {
            reset();
            return;
        }

        PlayerInput in = e.getInput();
        boolean hasInput = in.forward() || in.backward() || in.left() || in.right();
        if (hasInput) {
            hadMovementInput = true;
            stopping = false;
            return;
        }

        if (hadMovementInput) {
            hadMovementInput = false;
            Vec3d vel = mc.player.getVelocity();
            if (vel.x * vel.x + vel.z * vel.z > STOP_EPS_SQ) {
                stopping = true;
            }
        }

        if (!stopping) {
            return;
        }

        boolean safeMode = Settings.getInstance() != null && Settings.getInstance().getSafeMod().isValue();
        if (mode.isSelected("Rage") && !safeMode) {
            stopping = false;
            rageActive = true;
            e.setDirectional(false, false, false, false, in.sneak(), false, in.jump());
            mc.player.setSprinting(false);
            Vec3d vel = mc.player.getVelocity();
            mc.player.setVelocity(0.0, vel.y, 0.0);
            return;
        }

        if (mc.player.isSneaking()) {
            stopping = false;
            return;
        }

        int mask = AutoStop.getInstance().solveLegitCounterMask();
        if (mask == 0) {
            stopping = false;
            return;
        }

        mc.player.setSprinting(false);
        e.setDirectional(
                (mask & AutoStop.LEGIT_COUNTER_FWD) != 0,
                (mask & AutoStop.LEGIT_COUNTER_BACK) != 0,
                (mask & AutoStop.LEGIT_COUNTER_LEFT) != 0,
                (mask & AutoStop.LEGIT_COUNTER_RIGHT) != 0,
                in.sneak(),
                false,
                in.jump()
        );
    }

    @EventHandler
    public void onTravel(PlayerTravelEvent e) {
        if (!rageActive || !e.isPre() || mc.player == null || mc.player.input == null || AutoStop.getInstance().isStop()) {
            return;
        }
        ((InputMixin) mc.player.input).setMovementVector(Vec2f.ZERO);
        Vec3d vel = mc.player.getVelocity();
        mc.player.setVelocity(0.0, vel.y, 0.0);
    }

    @EventHandler
    public void onMove(MoveEvent e) {
        if (!rageActive || mc.player == null || AutoStop.getInstance().isStop()) {
            return;
        }
        Vec3d mov = e.getMovement();
        e.setMovement(new Vec3d(0.0, mov.y, 0.0));
        mc.player.setVelocity(0.0, mc.player.getVelocity().y, 0.0);
    }

    private void reset() {
        hadMovementInput = false;
        stopping = false;
        rageActive = false;
    }
}
