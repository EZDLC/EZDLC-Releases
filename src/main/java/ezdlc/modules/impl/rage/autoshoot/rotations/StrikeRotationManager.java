package ezdlc.modules.impl.rage.autoshoot.rotations;

import ezdlc.countermine.core.CMPlayer;
import ezdlc.util.ray.Angle;
import lombok.Getter;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.Map;

@Getter
public class StrikeRotationManager {
    private final Map<String, StrikeRotation> modes = new HashMap<>();
    private final InstantRotation instantRotation;
    private final SmoothRotation smoothRotation;
    private final NeuralRotation neuralRotation;

    public StrikeRotationManager() {
        this.instantRotation = new InstantRotation();
        this.smoothRotation = new SmoothRotation();
        this.neuralRotation = new NeuralRotation();
        modes.put(instantRotation.getName(), instantRotation);
        modes.put(smoothRotation.getName(), smoothRotation);
        modes.put(neuralRotation.getName(), neuralRotation);
    }

    public void trackIdleHand() {
        smoothRotation.trackIdleHand();
        neuralRotation.trackIdleHand();
    }

    public StrikeRotation getMode(String modeName) {
        return modes.getOrDefault(modeName, instantRotation);
    }

    public void update(String modeName, CMPlayer target, Vec3d aimPoint, boolean silentAim) {
        getMode(modeName).update(target, aimPoint, silentAim);
    }

    public boolean isReadyToShoot(String modeName, CMPlayer target, boolean onlyBody, boolean silentAim) {
        return getMode(modeName).isReadyToShoot(target, onlyBody, silentAim);
    }

    public boolean isReadyToShoot(String modeName, CMPlayer target, Vec3d aimPoint, boolean onlyBody, boolean silentAim) {
        return getMode(modeName).isReadyToShoot(target, aimPoint, onlyBody, silentAim);
    }

    public Angle getCurrentAngle(String modeName, boolean silentAim) {
        return getMode(modeName).getCurrentAngle(silentAim);
    }

    public void startReturning(String modeName, boolean silentAim) {
        getMode(modeName).startReturning(silentAim);
    }

    public void startReturning(boolean silentAim) {
        for (StrikeRotation mode : modes.values()) {
            mode.startReturning(silentAim);
        }
    }

    public boolean isReturning(String modeName) {
        return getMode(modeName).isReturning();
    }

    public void updateReturning(String modeName) {
        getMode(modeName).updateReturning();
    }

    public void updateReturning() {
        for (StrikeRotation mode : modes.values()) {
            if (mode.isReturning()) {
                mode.updateReturning();
            }
        }
    }

    public void reset() {
        for (StrikeRotation mode : modes.values()) {
            mode.reset();
        }
    }

    public void forceReset() {
        for (StrikeRotation mode : modes.values()) {
            if (mode instanceof InstantRotation ir) {
                ir.forceReset();
            } else if (mode instanceof SmoothRotation sr) {
                sr.forceReset();
            } else if (mode instanceof NeuralRotation nr) {
                nr.forceReset();
            } else {
                mode.reset();
            }
        }
    }
}
