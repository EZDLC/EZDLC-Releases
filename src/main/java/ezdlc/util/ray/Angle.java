package ezdlc.util.ray;

import lombok.*;
import lombok.experimental.FieldDefaults;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import ezdlc.util.math.MathUtils;

import static net.minecraft.util.math.MathHelper.wrapDegrees;

@Getter
@Setter
@ToString
@FieldDefaults(level = AccessLevel.PRIVATE)
public class Angle {
    public static Angle DEFAULT = new Angle(0, 0);
    float yaw, pitch;

    boolean adjustedSens = false;

    public Angle(float yaw, float pitch) {
        this.yaw = yaw;
        this.pitch = Math.clamp(pitch, -90, 90);
    }

    public Angle adjustSensitivity() {
        double gcd = MathUtils.computeGcd();

        Angle previousAngle = AngleConnection.INSTANCE.getSafeServerAngle();

        float adjustedYaw = adjustAxisYaw(yaw, previousAngle.yaw, gcd);
        float adjustedPitch = adjustAxisPitch(pitch, previousAngle.pitch, gcd);

        return new Angle(adjustedYaw, adjustedPitch);
    }

    public static Angle adjustSensitivity(float yaw, float pitch, float prevYaw, float prevPitch) {
        double gcd = MathUtils.computeGcd();

        float adjustedYaw = adjustAxisYaw(yaw, prevYaw, gcd);
        float adjustedPitch = adjustAxisPitch(pitch, prevPitch, gcd);

        return new Angle(adjustedYaw, adjustedPitch);
    }

    public Angle random(float f) {
        return new Angle(yaw + MathUtils.getRandom(-f, f), pitch + MathUtils.getRandom(-f, f));
    }

    private static float adjustAxisYaw(float axisValue, float previousValue, double gcd) {
        if (gcd <= 1e-7) return axisValue;
        float delta = MathHelper.wrapDegrees(axisValue - previousValue);
        long counts = Math.round(delta / gcd);
        return previousValue + MathUtils.gcdStepFromCounts(counts);
    }

    private static float adjustAxisPitch(float axisValue, float previousValue, double gcd) {
        if (gcd <= 1e-7) return MathHelper.clamp(axisValue, -90f, 90f);
        float delta = axisValue - previousValue;
        long counts = Math.round(delta / gcd);
        float adjusted = previousValue + MathUtils.gcdStepFromCounts(counts);
        if (adjusted > 90.0f) {
            counts = (long) Math.floor((90.0f - previousValue) / gcd);
            adjusted = previousValue + MathUtils.gcdStepFromCounts(counts);
        } else if (adjusted < -90.0f) {
            counts = (long) Math.ceil((-90.0f - previousValue) / gcd);
            adjusted = previousValue + MathUtils.gcdStepFromCounts(counts);
        }
        return MathHelper.clamp(adjusted, -90f, 90f);
    }

    public final Vec3d toVector() {
        float f = pitch * 0.017453292F;
        float g = -yaw * 0.017453292F;
        float h = MathHelper.cos(g);
        float i = MathHelper.sin(g);
        float j = MathHelper.cos(f);
        float k = MathHelper.sin(f);
        return new Vec3d(i * j, -k, h * j);
    }

    public Angle addYaw(float yaw) {
        return new Angle(this.yaw + yaw, this.pitch);
    }

    public Angle addPitch(float pitch) {
        this.pitch = MathHelper.clamp(this.pitch + pitch, -90, 90);
        return this;
    }

    public Angle of(Angle angle) {
        return new Angle(angle.getYaw(), angle.getPitch());
    }

    @ToString
    @Getter
    @RequiredArgsConstructor
    @FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
    public static class VecRotation {
        final Angle angle;
        final Vec3d vec;
    }
}