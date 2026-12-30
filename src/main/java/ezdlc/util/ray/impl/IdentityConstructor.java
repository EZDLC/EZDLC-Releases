package ezdlc.util.ray.impl;

import ezdlc.util.ray.Angle;
import ezdlc.util.ray.impl.base.RotateConstructor;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;

public class IdentityConstructor extends RotateConstructor {

    public IdentityConstructor() {
        super("Identity");
    }

    @Override
    public Angle limitAngleChange(Angle currentAngle, Angle targetAngle, Vec3d vec3d, Entity entity) {
        return targetAngle;
    }

    @Override
    public Vec3d randomValue() {
        return Vec3d.ZERO;
    }
}