package ezdlc.modules.impl.rage.autoshoot.rotations;

import ezdlc.IMinecraft;
import ezdlc.Initialization;
import ezdlc.countermine.combat.HumanizedAimEngine;
import ezdlc.countermine.combat.ml.AimDatasetStore;
import ezdlc.countermine.combat.ml.NeuralModel;
import ezdlc.countermine.combat.ml.NeuralAimEngine;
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
import net.minecraft.util.math.Vec3d;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class NeuralRotation implements StrikeRotation, IMinecraft {
    private final NeuralAimEngine engine = new NeuralAimEngine();
    private boolean returnPending = false;
    private boolean lastSilentAim = false;
    private Angle neuralSilentAngle = null;
    private UUID shotConfirmTargetUuid = null;
    private long shotConfirmEnterMs = 0L;
    private long shotConfirmLastOnTargetMs = 0L;
    private long shotConfirmRequiredMs = 0L;

    @Override
    public String getName() {
        return "Neural";
    }

    public void notifyShot() {
        engine.notifyShot();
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
            neuralSilentAngle = adj;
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
        if (!engine.isInitialized() || mc.player == null) {
            reset();
            return;
        }
        boolean aaActive = AntiAim.getInstance() != null && AntiAim.getInstance().isState();
        if (silentAim && aaActive) {
            reset();
            return;
        }
        this.returnPending = false;
        this.lastSilentAim = silentAim;
        engine.beginPostShot(silentAim);
    }

    @Override
    public boolean isReturning() {
        return engine.isReturning();
    }

    @Override
    public void updateReturning() {
        if (returnPending && !isSilentHolding()) {
            startReturning(lastSilentAim);
        }
        AutoShoot as = AutoShoot.getInstance();
        if (!lastSilentAim) {
            if (!engine.stepPostShot(buildParams(as, false, false))) {
                reset();
            }
            return;
        }
        boolean aaActive = AntiAim.getInstance() != null && AntiAim.getInstance().isState();
        if (!engine.isReturning() || !engine.isInitialized() || mc.player == null || aaActive) {
            reset();
            return;
        }
        Angle adj = engine.getSilentReturnAngle(buildParams(as, true, false));
        if (adj == null) {
            reset();
            return;
        }
        neuralSilentAngle = adj;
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
        if (target == null || !engine.isInitialized() || engine.isReturning() || engine.isSwitchHolding()) {
            resetShotConfirm();
            return false;
        }
        long now = System.currentTimeMillis();
        Angle current = getCurrentAngle(silentAim);
        if (current == null || !ToleranceBoxUtil.isAngleWithinTolerance(target, aimPoint, current, onlyBody)) {
            if (shotConfirmEnterMs > 0L && now - shotConfirmLastOnTargetMs > 55L) {
                resetShotConfirm();
            }
            return false;
        }
        shotConfirmLastOnTargetMs = now;
        AutoShoot as = AutoShoot.getInstance();
        if (as != null && as.isSpraying()) {
            return true;
        }
        Vec3d refPos = aimPoint != null ? aimPoint : (target.getLerpedPos() != null ? target.getLerpedPos() : target.getPos());
        double dist = (mc.player != null && refPos != null) ? mc.player.getEyePos().distanceTo(refPos) : 10.0;
        if (shotConfirmEnterMs == 0L || shotConfirmTargetUuid == null || !shotConfirmTargetUuid.equals(target.getUuid())) {
            shotConfirmTargetUuid = target.getUuid();
            shotConfirmEnterMs = now;
            boolean useMlShot = as == null || as.getMlReaction().isValue();
            if (useMlShot) {
                NeuralModel model = AimDatasetStore.getInstance().getNeuralModel();
                NeuralModel.ReactionProfile profile = model != null ? model.getReactionProfile() : null;
                if (profile != null && profile.shotConfirmSampleCount >= 8) {
                    shotConfirmRequiredMs = profile.sampleShotConfirmMs(dist, ThreadLocalRandom.current());
                    return false;
                }
            }
            double distScale = Math.min(1.0, Math.max(0.0, (dist - 3.5) / 3.5));
            long minConfirm = Math.round(8.0 + 12.0 * distScale);
            long maxConfirm = Math.round(18.0 + 28.0 * distScale);
            shotConfirmRequiredMs = ThreadLocalRandom.current().nextLong(minConfirm, maxConfirm + 1L);
            return false;
        }
        return now - shotConfirmEnterMs >= shotConfirmRequiredMs;
    }

    private void resetShotConfirm() {
        shotConfirmTargetUuid = null;
        shotConfirmEnterMs = 0L;
        shotConfirmLastOnTargetMs = 0L;
        shotConfirmRequiredMs = 0L;
    }

    @Override
    public Angle getCurrentAngle(boolean silentAim) {
        if (silentAim) {
            if (neuralSilentAngle != null) return neuralSilentAngle;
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
        neuralSilentAngle = null;
        resetShotConfirm();
        engine.resetAll();
        AngleConnection.INSTANCE.removeRotations(TaskPriority.AUTO_SHOOT);
    }

    private boolean isSilentHolding() {
        return Initialization.getInstance() != null
                && Initialization.getInstance().getManager() != null
                && Initialization.getInstance().getManager().getShootExecutor().isSilentHolding();
    }

    private NeuralAimEngine.Params buildParams(AutoShoot as, boolean silentAim, boolean spraying) {
        String source = as != null ? as.getMlSource().getSelected() : "Auto";
        float mlSpeed = as != null ? as.getMlSpeed().getValue() : 1.0f;
        float mlVariance = as != null ? as.getMlVariance().getValue() : 1.0f;
        boolean switchDelay = as != null && as.getSmoothSwitchDelay().isValue();
        float switchDelayMs = as != null ? as.getSmoothSwitchDelayMs().getValue() : 65.0f;

        NoRecoil nr = NoRecoil.getInstance();
        boolean controlRecoil = nr != null && nr.isState() && nr.getAdjustAutoShoot().isValue() && nr.isControlling();

        HumanizedAimEngine.Params fallback = new HumanizedAimEngine.Params(
                true,
                silentAim,
                spraying,
                as != null ? as.getSmoothSpeed().getValue() : 0.35f,
                silentAim ? 1.0f : (as != null ? as.getSmoothCenterStrength().getValue() : 0.7f),
                as != null ? as.getSmoothCurveArc().getValue() : 0.14f,
                true,
                as != null ? as.getSmoothSpeedVariance().getValue() : 0.09f,
                as != null ? as.getSmoothJitter().getValue() : 0.08f,
                as != null ? as.getSmoothDrift().getValue() : 0.05f,
                0.75f,
                as != null && as.getSmoothOvershoot().isValue(),
                as != null ? as.getSmoothOvershootAmount().getValue() : 0.09f,
                as != null ? as.getSmoothOvershootPause().getValue() : 50.0f,
                switchDelay,
                switchDelayMs,
                controlRecoil,
                controlRecoil ? nr.getTotalRecoilYaw() : 0.0f,
                controlRecoil ? nr.getTotalRecoilPitch() : 0.0f,
                90.0f
        );

        return new NeuralAimEngine.Params(
                source,
                silentAim,
                spraying,
                mlSpeed,
                mlVariance,
                switchDelay,
                switchDelayMs,
                controlRecoil,
                controlRecoil ? nr.getTotalRecoilYaw() : 0.0f,
                controlRecoil ? nr.getTotalRecoilPitch() : 0.0f,
                fallback
        );
    }
}
