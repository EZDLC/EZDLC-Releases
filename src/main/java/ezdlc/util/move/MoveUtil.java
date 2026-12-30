package ezdlc.util.move;

import ezdlc.IMinecraft;
import ezdlc.util.ray.AngleConnection;
import net.minecraft.client.input.Input;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec2f;
import net.minecraft.util.math.Vec3d;

import java.util.Objects;

import static net.minecraft.util.math.MathHelper.wrapDegrees;

public class MoveUtil implements IMinecraft {

    private static int stationaryTicks = 0;

    public static void updateStationaryState() {
        if (mc.player == null) {
            stationaryTicks = 0;
            return;
        }
        Vec3d vel = mc.player.getVelocity();
        boolean movingNow = hasPlayerMovement() || Math.hypot(vel.x, vel.z) > 0.005;
        if (movingNow) {
            stationaryTicks = 0;
        } else {
            stationaryTicks = Math.min(stationaryTicks + 1, 1000);
        }
    }

    public static void resetStationaryState() {
        stationaryTicks = 0;
    }

    public static boolean hasPlayerMovement() {
        Input input = mc.player.input;
        if (input.hasForwardMovement()) {
            return true;
        }
        Vec2f vec = input.getMovementInput();
        return vec.x != 0f || vec.y != 0f;
    }

    public static boolean hasMovementKeyPressed() {
        if (mc.options == null || mc.currentScreen != null) return false;
        return mc.options.forwardKey.isPressed()
                || mc.options.backKey.isPressed()
                || mc.options.leftKey.isPressed()
                || mc.options.rightKey.isPressed();
    }

    public static boolean isPlayerMoving() {
        if (mc.player == null) return false;
        if (hasPlayerMovement() || hasMovementKeyPressed()) return true;
        Vec3d vel = mc.player.getVelocity();
        if (Math.hypot(vel.x, vel.z) > 0.005) return true;
        return stationaryTicks <= 1;
    }

    public static double getDistanceToGround() {
        for (double y = mc.player.getY(); y > 0; y -= 0.1) {
            if (!mc.world.getBlockState(mc.player.getBlockPos().down((int) ((mc.player.getY() - y) + 1))).isAir()) {
                return mc.player.getY() - y;
            }
        }
        return 256;
    }

    public static double getDegreesRelativeToView(
            Vec3d positionRelativeToPlayer,
            float yaw) {

        float optimalYaw =
                (float) Math.atan2(-positionRelativeToPlayer.x, positionRelativeToPlayer.z);
        double currentYaw = Math.toRadians(wrapDegrees(yaw));

        return Math.toDegrees(wrapDegrees((optimalYaw - currentYaw)));
    }

    // не трогай float yaw , он нужен
    public static void setVelocity(double velocity, float yaw) {
        final double[] direction = calculateDirection(velocity, yaw);
        Objects.requireNonNull(mc.player).setVelocity(direction[0], mc.player.getVelocity().getY(), direction[1]);
    }

    public static void setVelocityZeroY(double velocity, float yaw) {
        final double[] direction = calculateDirection(velocity, yaw);
        Objects.requireNonNull(mc.player).setVelocity(direction[0], 0, direction[1]);
    }

    public static void setVelocitySmooth(double targetVelocity, float smoothness, float yaw) {
        if (mc.player == null) return;

        smoothness = MathHelper.clamp(smoothness, 0.0f, 1.0f);

        double[] targetDirection = calculateDirection(targetVelocity, yaw);
        Vec3d currentVel = mc.player.getVelocity();
        Vec3d targetVel = new Vec3d(targetDirection[0], currentVel.y, targetDirection[1]);

        Vec3d smoothVel = currentVel.lerp(targetVel, 1.0f - smoothness);

        mc.player.setVelocity(smoothVel);
    }

    public static void setVelocityZeroYSmooth(double targetVelocity, float smoothness, float yaw) {
        if (mc.player == null) return;

        smoothness = MathHelper.clamp(smoothness, 0.0f, 1.0f);

        double[] targetDirection = calculateDirection(targetVelocity, yaw);
        Vec3d currentVel = mc.player.getVelocity();
        Vec3d targetVel = new Vec3d(targetDirection[0], 0, targetDirection[1]);

        Vec3d smoothVel = currentVel.lerp(targetVel, 1.0f - smoothness);

        mc.player.setVelocity(smoothVel.x, 0, smoothVel.z);
    }

    public static void setVelocityAccelerated(double targetVelocity, float accelerationFactor, float yaw) {
        if (mc.player == null) return;

        accelerationFactor = MathHelper.clamp(accelerationFactor, 0.01f, 1.0f);

        double[] targetDirection = calculateDirection(targetVelocity, yaw);
        Vec3d currentVel = mc.player.getVelocity();

        double newX = currentVel.x + (targetDirection[0] - currentVel.x) * accelerationFactor;
        double newZ = currentVel.z + (targetDirection[1] - currentVel.z) * accelerationFactor;

        mc.player.setVelocity(newX, currentVel.y, newZ);
    }

    public static double[] forward(final double d) {
        Vec2f movement = mc.player.input.getMovementInput();
        float f = movement.y;
        float f2 = movement.x;
        float f3 = AngleConnection.INSTANCE.getRotation().getYaw();
        if (f != 0.0f) {
            if (f2 > 0.0f) {
                f3 += ((f > 0.0f) ? -45 : 45);
            } else if (f2 < 0.0f) {
                f3 += ((f > 0.0f) ? 45 : -45);
            }
            f2 = 0.0f;
            if (f > 0.0f) {
                f = 1.0f;
            } else if (f < 0.0f) {
                f = -1.0f;
            }
        }
        final double d2 = Math.sin(Math.toRadians(f3 + 90.0f));
        final double d3 = Math.cos(Math.toRadians(f3 + 90.0f));
        final double d4 = f * d * d3 + f2 * d * d2;
        final double d5 = f * d * d2 - f2 * d * d3;
        return new double[]{d4, d5};
    }

    public static double[] calculateDirection(double distance, float yaw) {
        Vec2f movement = mc.player.input.getMovementInput();
        float forward = movement.y;
        float sideways = movement.x;
        return calculateDirection(forward, sideways, distance, yaw);
    }

    public static double[] calculateDirection(float forward, float sideways, double distance, float yaw) {
        if (forward != 0.0f) {
            if (sideways > 0.0f) {
                yaw += (forward > 0.0f) ? -45 : 45;
            } else if (sideways < 0.0f) {
                yaw += (forward > 0.0f) ? 45 : -45;
            }
            sideways = 0.0f;
            forward = (forward > 0.0f) ? 1.0f : -1.0f;
        }

        double sinYaw = Math.sin(Math.toRadians(yaw + 90.0f));
        double cosYaw = Math.cos(Math.toRadians(yaw + 90.0f));
        double xMovement = forward * distance * cosYaw + sideways * distance * sinYaw;
        double zMovement = forward * distance * sinYaw - sideways * distance * cosYaw;

        return new double[]{xMovement, zMovement};
    }

    public static final boolean moveKeyPressed(int keyNumber) {
        boolean w = mc.options.forwardKey.isPressed();
        boolean a = mc.options.leftKey.isPressed();
        boolean s = mc.options.backKey.isPressed();
        boolean d = mc.options.rightKey.isPressed();
        return keyNumber == 0 ? w : (keyNumber == 1 ? a : (keyNumber == 2 ? s : keyNumber == 3 && d));
    }

    public static boolean w() {
        return moveKeyPressed(0);
    }

    public static boolean a() {
        return moveKeyPressed(1);
    }

    public static boolean s() {
        return moveKeyPressed(2);
    }

    public static boolean d() {
        return moveKeyPressed(3);
    }

    public static float moveYaw(float entityYaw) {
        return entityYaw + (float)(!a() || !d() || w() && s() || !w() && !s() ? (w() && s() && (!a() || !d()) && (a() || d()) ? (a() ? -90 : (d() ? 90 : 0)) : (a() && d() && (!w() || !s()) || w() && s() && (!a() || !d()) ? 0 : (!a() && !d() && !s() ? 0 : (w() && !s() ? 45 : (s() && !w() ? (!a() && !d() ? 180 : 135) : ((w() || s()) && (!w() || !s()) ? 0 : 90))) * (a() ? -1 : 1)))) : (w() ? 0 : (s() ? 180 : 0)));
    }

    public static float calculateBodyYaw(float yaw, float prevBodyYaw, double prevX, double prevZ, double currentX, double currentZ, float handSwingProgress) {
        double motionX = currentX - prevX;
        double motionZ = currentZ - prevZ;
        float motionSquared = (float)(motionX * motionX + motionZ * motionZ);
        float bodyYaw = prevBodyYaw;
        float swing = mc.player.handSwingProgress;

        if (motionSquared > 0.0025000002F) {
            float movementYaw = (float) MathHelper.atan2(motionZ, motionX) * (180F / (float)Math.PI) - 90.0F;
            float yawDiff = MathHelper.abs(MathHelper.wrapDegrees(yaw) - movementYaw);
            if (95.0F < yawDiff && yawDiff < 265.0F) {
                bodyYaw = movementYaw - 180.0F;
            } else {
                bodyYaw = movementYaw;
            }
        }

        if (mc.player != null && mc.player.handSwingProgress - 0.2F > 0F) {
            bodyYaw = yaw;
        }

        float deltaYaw = MathHelper.wrapDegrees(bodyYaw - prevBodyYaw);
        bodyYaw = prevBodyYaw + deltaYaw * 0.3F;

        float yawOffsetDiff = MathHelper.wrapDegrees(yaw - bodyYaw);
        float maxHeadRotation = 52.0F;
        if (Math.abs(yawOffsetDiff) > maxHeadRotation) {
            bodyYaw += yawOffsetDiff - (float)MathHelper.sign((double)yawOffsetDiff) * maxHeadRotation;
        }

        return bodyYaw;
    }

    public static PlayerInput getDirectionalInputForDegrees(PlayerInput input, double dgs, float deadAngle) {
        boolean forwards = input.forward();
        boolean backwards = input.backward();
        boolean left = input.left();
        boolean right = input.right();

        if (dgs >= (-90.0F + deadAngle) && dgs <= (90.0F - deadAngle)) {
            forwards = true;
        } else if (dgs < (-90.0F - deadAngle) || dgs > (90.0F + deadAngle)) {
            backwards = true;
        }

        if (dgs >= (0.0F + deadAngle) && dgs <= (180.0F - deadAngle)) {
            right = true;
        } else if (dgs >= (-180.0F + deadAngle) && dgs <= (0.0F - deadAngle)) {
            left = true;
        }

        return new PlayerInput(forwards, backwards, left, right, input.jump(), input.sneak(), input.sprint());
    }

    public static PlayerInput getDirectionalInputForDegrees(PlayerInput input, double dgs) {
        return getDirectionalInputForDegrees(input, dgs, 20.0F);
    }
}
