package ezdlc.util.move;

import ezdlc.IMinecraft;
import ezdlc.Initialization;
import ezdlc.events.api.EventHandler;
import ezdlc.events.api.EventManager;
import ezdlc.events.api.types.Priority;
import ezdlc.events.impl.*;
import ezdlc.mixin.InputMixin;
import net.minecraft.entity.Entity;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Vec2f;
import net.minecraft.util.math.Vec3d;

public final class AutoStop implements IMinecraft {

    public enum Mode {
        FULL,
        PARTIAL,
        LEGIT,
        LEGIT_PARTIAL,
        OFF;

        public static Mode fromString(String value) {
            if (value == null) return OFF;
            return switch (value) {
                case "Full" -> FULL;
                case "Partial" -> PARTIAL;
                case "Legit" -> LEGIT;
                case "LegitPartial" -> LEGIT_PARTIAL;
                default -> OFF;
            };
        }
    }

    private static final AutoStop INSTANCE = new AutoStop();

    public static AutoStop getInstance() {
        return INSTANCE;
    }

    private boolean stop = false;
    private boolean sprayStopping = false;
    private int ticksRemaining = 0;
    private Mode mode = Mode.OFF;
    private float partialMultiplier = 0.5f;
    private boolean legitKeysBlocked = false;
    private int tickCounter = 0;

    public static final int LEGIT_COUNTER_FWD = 1;
    public static final int LEGIT_COUNTER_BACK = 2;
    public static final int LEGIT_COUNTER_LEFT = 4;
    public static final int LEGIT_COUNTER_RIGHT = 8;
    private static final double LEGIT_STOP_EPS_SQ = 0.008 * 0.008;
    private static final double LEGIT_SETTLED_SPEED_SQ = 0.045 * 0.045;

    private AutoStop() {
    }

    public void init() {
        EventManager.register(this);
    }

    public void stop(int ticks, Mode stopMode) {
        stop(ticks, stopMode, 0.5f);
    }

    public void stop(int ticks, Mode stopMode, float partialMultiplier) {
        if (stopMode == null || stopMode == Mode.OFF || ticks <= 0) return;
        if (stopMode == Mode.LEGIT && mc.player != null && mc.player.isSneaking()) {
            if (isStop() && this.mode == Mode.LEGIT) {
                clear();
            }
            return;
        }
        boolean wasStopping = isStop() && this.mode == stopMode;
        if ((this.mode == Mode.LEGIT || this.mode == Mode.LEGIT_PARTIAL) && stopMode != this.mode) {
            resetLegitKeys(true);
        }
        this.mode = stopMode;
        this.partialMultiplier = Math.max(0.05f, Math.min(1.0f, partialMultiplier));
        this.stop = true;
        this.ticksRemaining = Math.max(this.ticksRemaining, ticks);
        stopInput();
        if (!wasStopping && stopMode == Mode.PARTIAL) {
            dampPartialVelocity();
        }
    }

    public void stop(int ticks) {
        stop(ticks, Mode.FULL, 0.5f);
    }

    public void setSprayStopping(boolean sprayStopping, Mode stopMode) {
        setSprayStopping(sprayStopping, stopMode, 0.5f);
    }

    public void setSprayStopping(boolean sprayStopping, Mode stopMode, float partialMultiplier) {
        if (sprayStopping) {
            if (stopMode == null || stopMode == Mode.OFF
                    || (stopMode == Mode.LEGIT && mc.player != null && mc.player.isSneaking())) {
                setSprayStopping(false, Mode.OFF, 0.5f);
                return;
            }
            boolean wasStopping = isStop() && this.mode == stopMode;
            if ((this.mode == Mode.LEGIT || this.mode == Mode.LEGIT_PARTIAL) && stopMode != this.mode) {
                resetLegitKeys(true);
            }
            this.mode = stopMode;
            this.partialMultiplier = Math.max(0.05f, Math.min(1.0f, partialMultiplier));
            this.sprayStopping = true;
            stopInput();
            if (!wasStopping && stopMode == Mode.PARTIAL) {
                dampPartialVelocity();
            }
        } else {
            clear();
        }
    }

    private void dampPartialVelocity() {
        if (mc.player == null) return;
        Vec3d vel = mc.player.getVelocity();
        double yVelo = resolveVerticalVelocity(vel.getY());
        mc.player.setVelocity(vel.x * partialMultiplier, yVelo, vel.z * partialMultiplier);
    }

    public void setSprayStopping(boolean sprayStopping) {
        setSprayStopping(sprayStopping, Mode.FULL, 0.5f);
    }

    public boolean isStop() {
        return mode != Mode.OFF && (stop || ticksRemaining > 0 || sprayStopping);
    }

    @EventHandler(Priority.LOWEST)
    public void onInput(InputEvent e) {
        if (!isStop() || mc.player == null) return;

        if (mode == Mode.FULL) {
            e.inputNoneSneak();
        } else if (mode == Mode.PARTIAL) {
            e.setSprinting(false);
        } else if (mode == Mode.LEGIT_PARTIAL) {
            mc.player.setSprinting(false);
            releasePhysicalSprintKey();
            e.setSprinting(false);
        } else if (mode == Mode.LEGIT) {
            if (mc.player.isSneaking()) {
                clear();
                return;
            }
            mc.player.setSprinting(false);
            releasePhysicalMovementKeys();
            PlayerInput in = e.getInput();
            int mask = solveLegitCounterMask();
            e.setDirectional(
                    (mask & LEGIT_COUNTER_FWD) != 0,
                    (mask & LEGIT_COUNTER_BACK) != 0,
                    (mask & LEGIT_COUNTER_LEFT) != 0,
                    (mask & LEGIT_COUNTER_RIGHT) != 0,
                    in.sneak(),
                    false,
                    in.jump()
            );
        }
    }

    @EventHandler
    public void onMove(MoveEvent e) {
        if (!isStop() || mc.player == null) return;

        double yVelo = resolveVerticalVelocity(e.getMovement().getY());
        if (mode == Mode.FULL) {
            e.setMovement(new Vec3d(0, yVelo, 0));
            mc.player.setVelocity(0.0, yVelo, 0.0);
        } else if (mode == Mode.PARTIAL) {
            Vec3d mov = e.getMovement();
            e.setMovement(new Vec3d(mov.x * partialMultiplier, yVelo, mov.z * partialMultiplier));
        }
    }

    @EventHandler
    public void onTravel(PlayerTravelEvent e) {
        if (!isStop() || mc.player == null) return;

        if (e.isPre()) {
            tickCounter++;

            if (mode == Mode.FULL) {
                stopInput();
                if (mc.player.isOnGround() || !Initialization.getInstance().getManager().getServerManager().isBigCraft()) {
                    e.cancel();
                }
            } else if (mode == Mode.LEGIT_PARTIAL) {
                if (mc.player.isSprinting()) {
                    mc.player.setSprinting(false);
                }
            } else if (mode == Mode.LEGIT) {
                if (mc.player.isSneaking()) {
                    clear();
                    return;
                }
                if (mc.player.isSprinting()) {
                    mc.player.setSprinting(false);
                }
            }

            if (ticksRemaining > 0) {
                ticksRemaining--;
                if (ticksRemaining == 0) {
                    stop = false;
                    if (!sprayStopping) {
                        boolean wasLegit = mode == Mode.LEGIT || mode == Mode.LEGIT_PARTIAL;
                        mode = Mode.OFF;
                        resetLegitKeys(wasLegit);
                    }
                }
            }
        }
    }

    @EventHandler
    public void onKey(InputEventSecond e) {
        if (isStop() && mode != Mode.LEGIT && mode != Mode.LEGIT_PARTIAL) stopInput();
    }

    @EventHandler
    public void on(TickEvent e) {
        if (!isStop()) return;

        stopInput();
    }

    @EventHandler
    public void on(WorldChangeEvent e) {
        clear();
    }

    @EventHandler
    public void on(GameLeftEvent e) {
        clear();
    }

    @EventHandler
    public void on(DeathEvent e) {
        clear();
    }

    public void stopInput() {
        if (mc.player == null || mc.player.input == null) return;

        if (mode == Mode.FULL) {
            mc.player.input.playerInput = new PlayerInput(
                    false,
                    false,
                    false,
                    false,
                    false,
                    mc.player.input.playerInput.sneak(),
                    false
            );
            ((InputMixin) mc.player.input).setMovementVector(Vec2f.ZERO);

            double yVelo = resolveVerticalVelocity(mc.player.getVelocity().getY());
            mc.player.setVelocity(0.0, yVelo, 0.0);
        } else if (mode == Mode.PARTIAL) {
            mc.player.setSprinting(false);
        } else if (mode == Mode.LEGIT_PARTIAL) {
            mc.player.setSprinting(false);
            releasePhysicalSprintKey();
            PlayerInput cur = mc.player.input.playerInput;
            mc.player.input.playerInput = new PlayerInput(
                    cur.forward(),
                    cur.backward(),
                    cur.left(),
                    cur.right(),
                    cur.jump(),
                    cur.sneak(),
                    false
            );
        } else if (mode == Mode.LEGIT) {
            if (mc.player.isSneaking()) {
                clear();
                return;
            }
            mc.player.setSprinting(false);
            releasePhysicalMovementKeys();
            int mask = solveLegitCounterMask();
            boolean f = (mask & LEGIT_COUNTER_FWD) != 0;
            boolean b = (mask & LEGIT_COUNTER_BACK) != 0;
            boolean l = (mask & LEGIT_COUNTER_LEFT) != 0;
            boolean r = (mask & LEGIT_COUNTER_RIGHT) != 0;
            float forwardMul = f == b ? 0.0f : (f ? 1.0f : -1.0f);
            float sidewaysMul = l == r ? 0.0f : (l ? 1.0f : -1.0f);
            Vec2f vec = new Vec2f(sidewaysMul, forwardMul);
            if (vec.lengthSquared() > 0.0f) {
                vec = vec.normalize();
            }
            mc.player.input.playerInput = new PlayerInput(
                    f,
                    b,
                    l,
                    r,
                    mc.player.input.playerInput.jump(),
                    mc.player.input.playerInput.sneak(),
                    false
            );
            ((InputMixin) mc.player.input).setMovementVector(vec);
        }
    }

    private double resolveVerticalVelocity(double currentY) {
        if (mc.player != null && mc.player.isOnGround()) return currentY;

        return Initialization.getInstance().getManager().getServerManager().isBigCraft() ? currentY : 0.0;
    }

    public int solveLegitCounterMask() {
        if (mc.player == null) return 0;
        Vec3d vel = mc.player.getVelocity();
        double vx = vel.x;
        double vz = vel.z;
        double speedSq = vx * vx + vz * vz;
        if (speedSq <= LEGIT_STOP_EPS_SQ) return 0;

        boolean onGround = mc.player.isOnGround();
        float moveSpeed = mc.player.getMovementSpeed();
        if (mc.player.isSprinting()) {
            moveSpeed /= 1.3f;
        }
        float slipperiness = onGround && mc.world != null
                ? mc.world.getBlockState(mc.player.getVelocityAffectingPos()).getBlock().getSlipperiness()
                : 1.0f;
        float itemMul = mc.player.isUsingItem() && !mc.player.hasVehicle() ? 0.2f : 1.0f;
        float stepAccel = (onGround
                ? moveSpeed * (0.21600002f / (slipperiness * slipperiness * slipperiness))
                : 0.02f) * itemMul;
        if (stepAccel <= 1.0e-5f) return 0;

        float yaw = mc.player.getYaw();
        double bestScore = Math.sqrt(speedSq) * 0.96;
        int bestMask = 0;

        for (int fwd = -1; fwd <= 1; fwd++) {
            for (int side = -1; side <= 1; side++) {
                if (fwd == 0 && side == 0) continue;
                float dirScale = (fwd != 0 && side != 0) ? 1.0f : 0.98f;
                Vec3d delta = Entity.movementInputToVelocity(new Vec3d(side, 0.0, fwd), stepAccel * dirScale, yaw);
                double nx = vx + delta.x;
                double nz = vz + delta.z;
                double mag = Math.hypot(nx, nz);
                double dot = nx * vx + nz * vz;
                double score = dot < 0.0 ? mag * 1.3 : mag;
                if (score < bestScore) {
                    bestScore = score;
                    int mask = 0;
                    if (fwd > 0) mask |= LEGIT_COUNTER_FWD;
                    else if (fwd < 0) mask |= LEGIT_COUNTER_BACK;
                    if (side > 0) mask |= LEGIT_COUNTER_LEFT;
                    else if (side < 0) mask |= LEGIT_COUNTER_RIGHT;
                    bestMask = mask;
                }
            }
        }
        return bestMask;
    }

    public boolean isLegitSettled() {
        if (mc.player == null) return true;
        Vec3d vel = mc.player.getVelocity();
        return vel.x * vel.x + vel.z * vel.z <= LEGIT_SETTLED_SPEED_SQ;
    }

    public int getTickCounter() {
        return tickCounter;
    }

    private void releasePhysicalSprintKey() {
        if (mc.options == null) return;
        legitKeysBlocked = true;
        mc.options.sprintKey.setPressed(false);
    }

    private void releasePhysicalMovementKeys() {
        if (mc.options == null) return;
        legitKeysBlocked = true;
        mc.options.forwardKey.setPressed(false);
        mc.options.backKey.setPressed(false);
        mc.options.leftKey.setPressed(false);
        mc.options.rightKey.setPressed(false);
        mc.options.sprintKey.setPressed(false);
    }

    private void resetLegitKeys(boolean wasLegit) {
        boolean shouldRestore = wasLegit || legitKeysBlocked;
        legitKeysBlocked = false;
        if (shouldRestore && mc.currentScreen == null) {
            KeyBindUtil.updateMovementKeys();
        }
    }

    public void clear() {
        boolean wasLegit = mode == Mode.LEGIT || mode == Mode.LEGIT_PARTIAL;
        stop = false;
        sprayStopping = false;
        ticksRemaining = 0;
        mode = Mode.OFF;
        partialMultiplier = 0.5f;
        resetLegitKeys(wasLegit);
    }
}
