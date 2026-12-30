package ezdlc.modules.impl.legit.aimassist;

import ezdlc.IMinecraft;
import ezdlc.countermine.combat.HumanizedAimEngine;
import ezdlc.countermine.combat.ml.NeuralAimEngine;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.modules.impl.legit.NoRecoil;
import ezdlc.util.math.TaskPriority;
import ezdlc.util.ray.Angle;
import ezdlc.util.ray.AngleConfig;
import ezdlc.util.ray.AngleConnection;
import ezdlc.util.ray.impl.IdentityConstructor;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

final class AimAssistRotator implements IMinecraft {
    private final AimAssist module;
    private final HumanizedAimEngine engine = new HumanizedAimEngine();
    private final NeuralAimEngine neuralEngine = new NeuralAimEngine();
    private boolean lastSilent = false;
    private boolean lastNeural = false;

    AimAssistRotator(AimAssist module) {
        this.module = module;
    }

    private boolean isNeuralMode() {
        return module.getRotationMode().isSelected("Neural");
    }

    boolean isInitialized() {
        return isNeuralMode() ? neuralEngine.isInitialized() : engine.isInitialized();
    }

    boolean isReturning() {
        return isNeuralMode() ? neuralEngine.isReturning() : engine.isReturning();
    }

    void onTargetLost(boolean silentAim) {
        if (isNeuralMode()) {
            if (neuralEngine.isInitialized()) {
                neuralEngine.beginPostShot(silentAim);
            } else {
                neuralEngine.resetAll();
            }
            return;
        }
        engine.resetTarget();
        if (silentAim && engine.isInitialized()) {
            engine.beginReturning(module.getHumanize().isValue());
        } else if (!silentAim && engine.isInitialized()) {
            engine.beginCoasting(module.getHumanize().isValue());
        } else {
            engine.resetAll();
        }
    }

    void onClearAim(boolean silentAim) {
        if (isNeuralMode()) {
            if (silentAim && neuralEngine.isInitialized()) {
                neuralEngine.beginPostShot(true);
            } else {
                neuralEngine.resetAll();
            }
            return;
        }
        engine.resetPerceptionState();
        if (silentAim && engine.isInitialized()) {
            engine.beginReturning(module.getHumanize().isValue());
        } else {
            engine.resetAll();
        }
    }

    void handleNoTarget(boolean silentAim) {
        if (isNeuralMode()) {
            if (silentAim && neuralEngine.isInitialized()) {
                neuralEngine.beginPostShot(true);
                updateSilentReturn();
            } else if (!silentAim && neuralEngine.isInitialized()) {
                if (!neuralEngine.isReturning()) {
                    neuralEngine.beginPostShot(false);
                }
                if (!neuralEngine.stepPostShot(buildNeuralParams(false))) {
                    neuralEngine.trackIdleHandMotion();
                }
            } else {
                neuralEngine.resetAll();
                neuralEngine.trackIdleHandMotion();
            }
            return;
        }
        engine.resetPerceptionState();
        if (silentAim && engine.isInitialized()) {
            engine.beginReturning(module.getHumanize().isValue());
            updateSilentReturn();
        } else if (!silentAim && engine.isInitialized()) {
            if (!engine.isCoasting()) {
                engine.beginCoasting(module.getHumanize().isValue());
            }
            if (!engine.stepCoast()) {
                engine.trackIdleHandMotion();
            }
        } else {
            engine.resetAll();
            engine.trackIdleHandMotion();
        }
    }

    void trackIdleHand() {
        engine.trackIdleHandMotion();
        neuralEngine.trackIdleHandMotion();
    }

    void onDeactivate() {
        engine.onDeactivate();
        neuralEngine.resetAll();
    }

    void resetAimState() {
        engine.resetAll();
        neuralEngine.resetAll();
    }

    void updateAim(CMPlayer target, Vec3d aimPos) {
        boolean silent = module.getSilentAim().isValue();
        boolean neural = isNeuralMode();
        if (neural != lastNeural) {
            engine.resetAll();
            neuralEngine.resetAll();
            lastNeural = neural;
        }
        boolean silentChanged = lastSilent != silent;
        lastSilent = silent;

        Angle adjusted = neural
                ? neuralEngine.stepAim(target, aimPos, buildNeuralParams(silent), silentChanged)
                : engine.stepAim(target, aimPos, buildParams(silent), silentChanged);
        if (silent && adjusted != null) {
            AngleConfig identityConfig = new AngleConfig(new IdentityConstructor(), false, false, false);
            AngleConnection.INSTANCE.rotateTo(adjusted, identityConfig, 2, TaskPriority.AUTO_SHOOT);
            AngleConnection.INSTANCE.setRotation(adjusted);
        }
    }

    void updateSilentReturn() {
        Angle adjusted = isNeuralMode()
                ? neuralEngine.getSilentReturnAngle(buildNeuralParams(true))
                : engine.stepSilentReturn(buildParams(true), 0.25f, 1.1f, true);
        if (adjusted == null) {
            AngleConnection.INSTANCE.removeRotations(TaskPriority.AUTO_SHOOT);
            return;
        }
        AngleConfig identityConfig = new AngleConfig(new IdentityConstructor(), false, false, false);
        AngleConnection.INSTANCE.rotateTo(adjusted, identityConfig, 2, TaskPriority.AUTO_SHOOT);
        AngleConnection.INSTANCE.setRotation(adjusted);
    }

    private NeuralAimEngine.Params buildNeuralParams(boolean silent) {
        NoRecoil nr = NoRecoil.getInstance();
        boolean controlRecoil = nr != null && nr.isState() && nr.isControlling()
                && (silent || nr.getAdjustAimAssist().isValue());
        boolean spraying = mc.options != null && mc.options.attackKey.isPressed();
        return new NeuralAimEngine.Params(
                module.getMlSource().getSelected(),
                silent,
                spraying,
                module.getMlSpeed().getValue(),
                module.getMlVariance().getValue(),
                module.getSwitchDelay().isValue(),
                module.getSwitchDelayMs().getValue(),
                controlRecoil,
                controlRecoil ? nr.getTotalRecoilYaw() : 0.0f,
                controlRecoil ? nr.getTotalRecoilPitch() : 0.0f,
                buildParams(silent)
        );
    }

    private HumanizedAimEngine.Params buildParams(boolean silent) {
        float center = module.getCenterStrength().getValue();
        float boneScale = (module.getBoneVariance().isValue() && center < 0.01f)
                ? 1.2f
                : MathHelper.lerp(center, 0.65f, 0.20f);

        NoRecoil nr = NoRecoil.getInstance();
        boolean controlRecoil = nr != null && nr.isState() && nr.isControlling()
                && (silent || nr.getAdjustAimAssist().isValue());

        return new HumanizedAimEngine.Params(
                module.getHumanize().isValue(),
                silent,
                false,
                module.getAimSpeed().getValue(),
                center,
                module.getCurveArc().getValue(),
                module.getCurveEasing().isValue(),
                module.getSpeedVariance().getValue(),
                module.getHumanJitter().getValue(),
                0.0f,
                boneScale,
                module.getOvershoot().isValue(),
                module.getOvershootAmount().getValue(),
                module.getOvershootPause().getValue(),
                module.getSwitchDelay().isValue(),
                module.getSwitchDelayMs().getValue(),
                controlRecoil,
                controlRecoil ? nr.getTotalRecoilYaw() : 0.0f,
                controlRecoil ? nr.getTotalRecoilPitch() : 0.0f,
                0.0f
        );
    }
}
