package ezdlc.util.ray;

import ezdlc.util.ray.impl.LinearConstructor;
import ezdlc.util.ray.impl.base.RotateConstructor;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;

@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class AngleConfig {
    public static AngleConfig DEFAULT = new AngleConfig(new LinearConstructor(), true, true, false);

    public static boolean moveCorrection, freeCorrection, overrideInput;
    RotateConstructor angleSmooth;
    int resetThreshold = 0;

    public AngleConfig(boolean moveCorrection, boolean freeCorrection) {
        this(new LinearConstructor(), moveCorrection, freeCorrection, false);
    }

    public AngleConfig(boolean moveCorrection, boolean freeCorrection, boolean overrideInput) {
        this(new LinearConstructor(), moveCorrection, freeCorrection, overrideInput);
    }

    public AngleConfig(boolean moveCorrection) {
        this(new LinearConstructor(), moveCorrection, true, false);
    }

    public AngleConfig(RotateConstructor angleSmooth, boolean moveCorrection, boolean freeCorrection, boolean overrideInput) {
        this.angleSmooth = angleSmooth;
        AngleConfig.moveCorrection = moveCorrection;
        AngleConfig.freeCorrection = freeCorrection;
        AngleConfig.overrideInput = overrideInput;
    }

    public AngleConstructor createRotationPlan(Angle angle, Vec3d vec, Entity entity, int reset) {
        return new AngleConstructor(angle, vec, entity, angleSmooth, reset, resetThreshold, moveCorrection, freeCorrection);
    }

    public AngleConstructor createRotationPlan(Angle angle, Vec3d vec, Entity entity, boolean moveCorrection, boolean freeCorrection) {
        return new AngleConstructor(angle, vec, entity, angleSmooth, 1, resetThreshold, moveCorrection, freeCorrection);
    }
}