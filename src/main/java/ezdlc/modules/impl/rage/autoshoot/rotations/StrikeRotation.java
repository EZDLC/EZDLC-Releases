package ezdlc.modules.impl.rage.autoshoot.rotations;

import ezdlc.countermine.core.CMPlayer;
import ezdlc.util.ray.Angle;
import net.minecraft.util.math.Vec3d;

public interface StrikeRotation {
    String getName();

    void update(CMPlayer target, Vec3d aimPoint, boolean silentAim);

    boolean isReadyToShoot(CMPlayer target, boolean onlyBody, boolean silentAim);

    default boolean isReadyToShoot(CMPlayer target, Vec3d aimPoint, boolean onlyBody, boolean silentAim) {
        return isReadyToShoot(target, onlyBody, silentAim);
    }

    Angle getCurrentAngle(boolean silentAim);

    default void startReturning(boolean silentAim) {
        reset();
    }

    default boolean isReturning() {
        return false;
    }

    default void updateReturning() {
    }

    void reset();
}
