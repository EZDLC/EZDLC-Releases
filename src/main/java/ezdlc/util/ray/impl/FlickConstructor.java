package ezdlc.util.ray.impl;

import ezdlc.util.ray.Angle;
import ezdlc.util.ray.impl.base.RotateConstructor;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

public class FlickConstructor extends RotateConstructor {

    private final float speed;
    private final float boostThreshold;
    private final float boostMultiplier;
    private final float jitterMax;
    private final float jitterSmooth;

    private float currentJitterYaw = 0f;
    private float currentJitterPitch = 0f;
    private long lastCallTime = 0L;

    private float lastAppliedYaw = Float.NaN;
    private float lastAppliedPitch = Float.NaN;
    private int stuckTicks = 0;
    private static final int STUCK_THRESHOLD = 5;

    public FlickConstructor(float speed, float boostThreshold, float boostMultiplier,
                            float jitterMax, float jitterSmooth) {
        super("Flick");
        this.speed = MathHelper.clamp(speed, 0.001f, 0.999f);
        this.boostThreshold = boostThreshold;
        this.boostMultiplier = boostMultiplier;
        this.jitterMax = jitterMax;
        this.jitterSmooth = jitterSmooth;
    }

    @Override
    public Angle limitAngleChange(Angle currentAngle, Angle targetAngle, Vec3d vec3d, Entity entity) {
        long now = System.nanoTime();
        float delta = lastCallTime > 0
                ? (now - lastCallTime) / 1_000_000_000.0f
                : 1.0f / 60.0f;
        lastCallTime = now;
        if (delta > 0.25f) delta = 0.25f;

        float effectiveCurrentYaw = currentAngle.getYaw();
        float effectiveCurrentPitch = currentAngle.getPitch();

        if (!Float.isNaN(lastAppliedYaw)) {
            effectiveCurrentYaw = lastAppliedYaw;
            effectiveCurrentPitch = lastAppliedPitch;
        }

        float yawDiff = MathHelper.wrapDegrees(targetAngle.getYaw() - effectiveCurrentYaw);
        float pitchDiff = targetAngle.getPitch() - effectiveCurrentPitch;

        float distance = (float) Math.sqrt(yawDiff * yawDiff + pitchDiff * pitchDiff);

        if (distance < 0.01f) {
            stuckTicks++;
            if (stuckTicks >= STUCK_THRESHOLD) {
                yawDiff = 0.5f;
                pitchDiff = 0.5f;
                distance = 0.707f;
                stuckTicks = 0;
            }
        } else {
            stuckTicks = 0;
        }

        float factor = 1.0f - (float) Math.pow(1.0f - speed, delta * 20.0f);

        if (distance < boostThreshold && distance > 0.01f) {
            float boost = 1.0f + (boostMultiplier - 1.0f)
                    * (1.0f - distance / boostThreshold);
            factor = Math.min(1.0f, factor * boost);
        }

        if (distance < 0.5f) {
            factor = 1.0f;
        }

        float newYaw = effectiveCurrentYaw + yawDiff * factor;
        float newPitch = effectiveCurrentPitch + pitchDiff * factor;

        float jitterScale = 1.0f;
        if (distance < 1.5f) {
            jitterScale = Math.max(0.0f, distance / 1.5f);
        }

        if (jitterScale > 0.01f) {
            float targetJitterYaw = (float) (Math.random() * 2.0 - 1.0) * jitterMax;
            float targetJitterPitch = (float) (Math.random() * 2.0 - 1.0) * jitterMax;
            currentJitterYaw += (targetJitterYaw - currentJitterYaw) * jitterSmooth;
            currentJitterPitch += (targetJitterPitch - currentJitterPitch) * jitterSmooth;

            currentJitterYaw *= jitterScale;
            currentJitterPitch *= jitterScale;

            newYaw += currentJitterYaw;
            newPitch += currentJitterPitch;
        } else {
            currentJitterYaw = 0f;
            currentJitterPitch = 0f;
        }

        lastAppliedYaw = newYaw;
        lastAppliedPitch = newPitch;

        return new Angle(newYaw, newPitch);
    }

    @Override
    public Vec3d randomValue() {
        return new Vec3d(0, 0, 0);
    }

    public void reset() {
        currentJitterYaw = 0f;
        currentJitterPitch = 0f;
        lastCallTime = 0L;
        lastAppliedYaw = Float.NaN;
        lastAppliedPitch = Float.NaN;
        stuckTicks = 0;
    }
}