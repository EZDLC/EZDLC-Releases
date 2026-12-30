package ezdlc.modules.impl.rage.autoshoot.rotations;

import ezdlc.IMinecraft;
import ezdlc.Initialization;
import ezdlc.countermine.combat.HumanizedAimEngine;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.modules.impl.legit.NoRecoil;
import ezdlc.modules.impl.rage.AntiAim;
import ezdlc.modules.impl.rage.autoshoot.AutoShoot;
import ezdlc.util.math.TaskPriority;
import ezdlc.util.ray.Angle;
import ezdlc.util.ray.AngleConfig;
import ezdlc.util.ray.AngleConnection;
import ezdlc.util.ray.MathAngle;
import ezdlc.util.ray.impl.IdentityConstructor;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.util.math.Vec3d;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

@Getter
@Setter
public class SmoothRotation implements StrikeRotation, IMinecraft {
    private final HumanizedAimEngine engine = new HumanizedAimEngine();
    private boolean returnPending = false;
    private boolean lastSilentAim = false;
    private Angle smoothSilentAngle = null;
    private UUID shotConfirmTargetUuid = null;
    private long shotConfirmEnterMs = 0L;
    private long shotConfirmRequiredMs = 0L;

    @Override
    public String getName() {
        return "Smooth";
    }

    public void trackIdleHand() {
        engine.trackIdleHandMotion();
    }

    public boolean isInitialized() {
        return engine.isInitialized();
    }

    @Override
    public void update(CMPlayer target, Vec3d aimPoint, boolean silentAim) {
        if (isSilentHolding()) {
            engine.markFrameNow();
            return;
        }
        if (target == null || aimPoint == null || mc.player == null) {
            startReturning(silentAim);
            return;
        }

        returnPending = false;
        boolean silentChanged = lastSilentAim != silentAim;
        lastSilentAim = silentAim;

        AutoShoot as = AutoShoot.getInstance();
        boolean spraying = as != null && as.isState() && as.isSpraying();
        Angle adj = engine.stepAim(target, aimPoint, buildParams(as, silentAim, spraying), silentChanged);

        if (silentAim && adj != null) {
            smoothSilentAngle = adj;
            AngleConfig identityConfig = new AngleConfig(new IdentityConstructor(), false, false, false);
            boolean aaActive = AntiAim.getInstance() != null && AntiAim.getInstance().isState();
            boolean hasActiveTarget = as != null && as.isState() && (as.isSpraying() || as.getCurrentTarget() != null);
            int resetTicks = hasActiveTarget ? Math.max(2, as.getHoldTicks().getInt()) : (aaActive ? 1 : (as != null && as.isState() ? as.getHoldTicks().getInt() : 8));
            AngleConnection.INSTANCE.rotateTo(adj, identityConfig, resetTicks, TaskPriority.AUTO_SHOOT);
            AngleConnection.INSTANCE.setRotation(adj);
        }
    }

    @Override
    public void startReturning(boolean silentAim) {
        if (isSilentHolding()) {
            this.returnPending = true;
            this.lastSilentAim = silentAim;
            return;
        }
        AutoShoot as = AutoShoot.getInstance();
        boolean humanize = as != null && as.getSmoothHumanize().isValue();
        boolean aaActive = AntiAim.getInstance() != null && AntiAim.getInstance().isState();
        if (!engine.isInitialized() || mc.player == null) {
            reset();
            return;
        }
        if (!silentAim) {
            this.returnPending = false;
            this.lastSilentAim = false;
            if (!engine.isCoasting()) {
                engine.beginCoasting(humanize);
            }
            return;
        }
        if (aaActive) {
            reset();
            return;
        }
        this.returnPending = false;
        this.lastSilentAim = true;
        engine.beginReturning(humanize);
    }

    @Override
    public boolean isReturning() {
        return engine.isReturning() || engine.isCoasting();
    }

    @Override
    public void updateReturning() {
        if (returnPending && !isSilentHolding()) {
            startReturning(lastSilentAim);
        }

        if (engine.isCoasting() && !lastSilentAim) {
            if (!engine.stepCoast()) {
                reset();
            }
            return;
        }

        boolean aaActive = AntiAim.getInstance() != null && AntiAim.getInstance().isState();
        if (!engine.isReturning() || !engine.isInitialized() || mc.player == null || !lastSilentAim || aaActive) {
            reset();
            return;
        }

        AutoShoot as = AutoShoot.getInstance();
        Angle adj = engine.stepSilentReturn(buildParams(as, true, false), 0.4f, 1.5f, false);
        if (adj == null) {
            reset();
            return;
        }

        smoothSilentAngle = adj;
        AngleConfig identityConfig = new AngleConfig(new IdentityConstructor(), false, false, false);
        int resetTicks = (as != null && as.isState() ? as.getHoldTicks().getInt() : 8);
        AngleConnection.INSTANCE.rotateTo(adj, identityConfig, resetTicks, TaskPriority.AUTO_SHOOT);
        AngleConnection.INSTANCE.setRotation(adj);
    }

    @Override
    public boolean isReadyToShoot(CMPlayer target, boolean onlyBody, boolean silentAim) {
        return isReadyToShoot(target, null, onlyBody, silentAim);
    }

    @Override
    public boolean isReadyToShoot(CMPlayer target, Vec3d aimPoint, boolean onlyBody, boolean silentAim) {
        if (target == null
                || !engine.isInitialized()
                || engine.isReturning()
                || engine.isSwitchHolding()
                || engine.isOvershootActive()
                || engine.isOvershootHolding()
                || engine.isOvershootRecovering()
                || engine.isPostOvershootSettling()) {
            resetShotConfirm();
            return false;
        }
        Angle current = getCurrentAngle(silentAim);
        if (current == null || !ToleranceBoxUtil.isAngleWithinTolerance(target, aimPoint, current, onlyBody)) {
            resetShotConfirm();
            return false;
        }
        AutoShoot as = AutoShoot.getInstance();
        boolean confirmNeeded = as != null && as.getSmoothHumanize().isValue() && !as.isSpraying();
        if (!confirmNeeded) {
            return true;
        }
        Vec3d refPos = aimPoint != null ? aimPoint : (target.getLerpedPos() != null ? target.getLerpedPos() : target.getPos());
        double dist = (mc.player != null && refPos != null) ? mc.player.getEyePos().distanceTo(refPos) : 10.0;
        long now = System.currentTimeMillis();
        if (shotConfirmEnterMs == 0L || shotConfirmTargetUuid == null || !shotConfirmTargetUuid.equals(target.getUuid())) {
            shotConfirmTargetUuid = target.getUuid();
            shotConfirmEnterMs = now;
            double distScale = Math.min(1.0, Math.max(0.0, (dist - 3.5) / 3.5));
            long minConfirm = Math.round(6.0 + 9.0 * distScale);
            long maxConfirm = Math.round(14.0 + 22.0 * distScale);
            shotConfirmRequiredMs = ThreadLocalRandom.current().nextLong(minConfirm, maxConfirm + 1L);
            return false;
        }
        return now - shotConfirmEnterMs >= shotConfirmRequiredMs;
    }

    private void resetShotConfirm() {
        shotConfirmTargetUuid = null;
        shotConfirmEnterMs = 0L;
        shotConfirmRequiredMs = 0L;
    }

    @Override
    public Angle getCurrentAngle(boolean silentAim) {
        if (silentAim) {
            if (smoothSilentAngle != null) return smoothSilentAngle;
            if (engine.isInitialized()) return new Angle(engine.getCurrentYaw(), engine.getCurrentPitch());
            return AngleConnection.INSTANCE.getRotation();
        }
        return engine.isInitialized() ? new Angle(engine.getCurrentYaw(), engine.getCurrentPitch()) : MathAngle.cameraAngle();
    }

    @Override
    public void reset() {
        if (isSilentHolding()) {
            return;
        }
        forceReset();
    }

    public void forceReset() {
        returnPending = false;
        smoothSilentAngle = null;
        resetShotConfirm();
        engine.resetAll();
        AngleConnection.INSTANCE.removeRotations(TaskPriority.AUTO_SHOOT);
    }

    private boolean isSilentHolding() {
        return Initialization.getInstance() != null
                && Initialization.getInstance().getManager() != null
                && Initialization.getInstance().getManager().getShootExecutor().isSilentHolding();
    }

    private HumanizedAimEngine.Params buildParams(AutoShoot as, boolean silentAim, boolean spraying) {
        float speed = as != null ? as.getSmoothSpeed().getValue() : 0.3f;
        float center = silentAim ? 1.0f : (as != null ? as.getSmoothCenterStrength().getValue() : 1.0f);
        boolean humanize = as != null && as.getSmoothHumanize().isValue();
        float curveArc = as != null ? as.getSmoothCurveArc().getValue() : 0.12f;
        boolean curveEasing = as != null && as.getSmoothCurveEasing().isValue();
        float speedVariance = as != null ? as.getSmoothSpeedVariance().getValue() : 0.05f;
        float jitter = as != null ? as.getSmoothJitter().getValue() : 0.08f;
        float drift = as != null ? as.getSmoothDrift().getValue() : 0.05f;
        float targetOffset = as != null ? as.getSmoothTargetOffset().getValue() : 0.02f;
        float boneScale = Math.max(0.008f, targetOffset) / 0.04f;
        boolean overshoot = as != null && as.getSmoothOvershoot().isValue();
        float overshootAmount = as != null ? as.getSmoothOvershootAmount().getValue() : 0.10f;
        float overshootPause = as != null ? as.getSmoothOvershootPause().getValue() : 40.0f;
        boolean switchDelay = as != null && as.getSmoothSwitchDelay().isValue();
        float switchDelayMs = as != null ? as.getSmoothSwitchDelayMs().getValue() : 65.0f;

        NoRecoil nr = NoRecoil.getInstance();
        boolean controlRecoil = nr != null && nr.isState() && nr.getAdjustAutoShoot().isValue() && nr.isControlling();

        return new HumanizedAimEngine.Params(
                humanize,
                silentAim,
                spraying,
                speed,
                center,
                curveArc,
                curveEasing,
                speedVariance,
                jitter,
                drift,
                boneScale,
                overshoot,
                overshootAmount,
                overshootPause,
                switchDelay,
                switchDelayMs,
                controlRecoil,
                controlRecoil ? nr.getTotalRecoilYaw() : 0.0f,
                controlRecoil ? nr.getTotalRecoilPitch() : 0.0f,
                90.0f
        );
    }
}
