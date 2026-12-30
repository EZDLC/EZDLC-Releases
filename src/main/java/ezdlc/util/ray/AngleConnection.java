package ezdlc.util.ray;

import ezdlc.IMinecraft;
import ezdlc.events.api.EventHandler;
import ezdlc.events.api.EventManager;
import ezdlc.events.api.types.EventType;
import ezdlc.events.impl.*;
import ezdlc.modules.impl.legit.NoRecoil;
import ezdlc.util.math.TaskPriority;
import ezdlc.util.ray.impl.LinearConstructor;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.experimental.FieldDefaults;
import net.minecraft.entity.Entity;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.network.packet.s2c.play.PositionFlag;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

@Getter
@FieldDefaults(level = AccessLevel.PRIVATE)
public class AngleConnection implements IMinecraft {
    public static AngleConnection INSTANCE = new AngleConnection();

    public Angle currentAngle;
    Angle previousAngle;
    Angle serverAngle = Angle.DEFAULT;
    boolean hasServerAngle;
    Angle fakeAngle;

    AngleConstructor activeSmoothPlan;
    int activeSmoothPriority = Integer.MIN_VALUE;
    Angle immediateOverride;
    int immediatePriority = Integer.MIN_VALUE;
    int smoothTickCounter;
    boolean returningToCamera;

    float prevRenderYaw;
    float currentRenderYaw;
    float prevRenderPitch;
    float currentRenderPitch;
    float prevRenderBodyYaw;
    float currentRenderBodyYaw;
    boolean hasRenderAngle;

    public AngleConnection() {
        EventManager.register(this);
    }

    public static Vec3d getVectorFromRotation(float yaw, float pitch) {
        float yawRadians = (float) Math.toRadians(yaw);
        float pitchRadians = (float) Math.toRadians(pitch);
        double x = -Math.sin(yawRadians) * Math.cos(pitchRadians);
        double y = -Math.sin(pitchRadians);
        double z = Math.cos(yawRadians) * Math.cos(pitchRadians);
        return new Vec3d(x, y, z);
    }

    public static double computeRotationDifference(Angle a, Angle b) {
        return Math.hypot(Math.abs(computeAngleDifference(a.getYaw(), b.getYaw())), Math.abs(a.getPitch() - b.getPitch()));
    }

    public static float computeAngleDifference(float a, float b) {
        return MathHelper.wrapDegrees(a - b);
    }

    public void setRotation(Angle value) {
        this.previousAngle = this.currentAngle != null ? this.currentAngle : MathAngle.cameraAngle();
        this.currentAngle = value != null ? value.adjustSensitivity() : null;
    }

    public Angle getRotation() {
        return currentAngle != null ? currentAngle : MathAngle.cameraAngle();
    }

    public Angle getFakeRotation() {
        if (fakeAngle != null) return fakeAngle;
        return currentAngle != null ? currentAngle : previousAngle != null ? previousAngle : MathAngle.cameraAngle();
    }

    public void setFakeRotation(Angle angle) {
        this.fakeAngle = angle;
    }

    public Angle getPreviousRotation() {
        return currentAngle != null && previousAngle != null ? previousAngle :
                new Angle(mc.player.lastYaw, mc.player.lastPitch).adjustSensitivity();
    }

    public Angle getMoveRotation() {
        return currentAngle != null && activeSmoothPlan != null && activeSmoothPlan.isMoveCorrection() ?
                currentAngle : MathAngle.cameraAngle();
    }

    public void rotateTo(Angle angle, int reset, TaskPriority priority) {
        rotateTo(
                angle,
                new AngleConfig(new LinearConstructor(), false, false, false),
                reset,
                priority
        );
    }

    public void rotateTo(Angle.VecRotation vecRotation, Entity entity, int reset, AngleConfig config, TaskPriority priority) {
        rotateTo(config.createRotationPlan(vecRotation.getAngle(), vecRotation.getVec(), entity, reset), priority);
    }

    public void rotateTo(Angle angle, AngleConfig config, int reset, TaskPriority priority) {
        rotateTo(config.createRotationPlan(angle, angle.toVector(), null, reset), priority);
    }

    public void rotateTo(Angle angle, AngleConfig config, TaskPriority priority) {
        rotateTo(config.createRotationPlan(angle, angle.toVector(), null, 1), priority);
    }

    public void rotateTo(AngleConstructor plan, TaskPriority taskPriority) {
        int priority = taskPriority.getPriority();
        if (shouldOverride(priority)) {
            clearAll();
            activeSmoothPlan = plan;
            activeSmoothPriority = priority;
            smoothTickCounter = 0;
            returningToCamera = false;
        }
    }

    public void removeRotations(TaskPriority priority) {
        int p = priority.getPriority();
        if (immediateOverride != null && immediatePriority == p) {
            immediateOverride = null;
            immediatePriority = Integer.MIN_VALUE;
        }
        if (activeSmoothPlan != null && activeSmoothPriority == p) {
            activeSmoothPlan = null;
            activeSmoothPriority = Integer.MIN_VALUE;
            smoothTickCounter = 0;
            returningToCamera = true;
        }
    }

    public void replaceRotationIfSamePriority(Angle angle, int reset, TaskPriority priority) {
        int p = priority.getPriority();

        if (immediateOverride != null && immediatePriority == p) {
            setRotationImmediate(angle, priority);
            return;
        }

        if (activeSmoothPlan != null && activeSmoothPriority == p) {
            AngleConfig config = new AngleConfig(new LinearConstructor(), false, false, false);
            rotateTo(angle, config, reset, priority);
        }
    }

    @Deprecated
    public void setRotationImmediate(Angle angle, TaskPriority taskPriority) {
        int priority = taskPriority.getPriority();
        if (shouldOverride(priority)) {
            clearAll();
            immediateOverride = angle;
            immediatePriority = priority;
            setRotation(angle);
        }
    }

    @Deprecated
    public void removeRotationImmediate(TaskPriority taskPriority) {
        if (immediateOverride != null && immediatePriority == taskPriority.getPriority()) {
            clearAll();
        }
    }

    public void startReturning() {
        if (currentAngle != null) {
            returningToCamera = true;
        }
    }

    public void startReturningIfPriority(TaskPriority taskPriority) {
        if (immediatePriority == taskPriority.getPriority() && currentAngle != null) {
            returningToCamera = true;
        }
    }

    public void update() {
        Angle cameraAngle = MathAngle.cameraAngle();

        if (immediateOverride != null) {
            setRotation(immediateOverride);
            return;
        }

        if (activeSmoothPlan != null) {
            smoothTickCounter++;
            Angle from = currentAngle != null ? currentAngle : cameraAngle;
            Angle target = activeSmoothPlan.nextRotation(from, false);
            setRotation(target);

            if (smoothTickCounter >= activeSmoothPlan.getTicksUntilReset()) {
                activeSmoothPlan = null;
                activeSmoothPriority = Integer.MIN_VALUE;
                returningToCamera = true;
            }
            return;
        }

        if (returningToCamera && currentAngle != null) {
            alignCameraRemainderToServer();
            setRotation(null);
            returningToCamera = false;
            return;
        }

        if (currentAngle != null) {
            alignCameraRemainderToServer();
            setRotation(null);
        }
    }

    private void alignCameraRemainderToServer() {
        if (mc.player == null || !hasServerAngle) return;
        float camYaw = mc.player.getYaw();
        float camPitch = mc.player.getPitch();
        Angle aligned = Angle.adjustSensitivity(camYaw, camPitch, serverAngle.getYaw(), serverAngle.getPitch());
        float yawDelta = MathHelper.wrapDegrees(aligned.getYaw() - camYaw);
        float pitchDelta = aligned.getPitch() - camPitch;
        float maxRem = (float) ezdlc.util.math.MathUtils.computeGcd() * 0.55f;
        if ((Math.abs(yawDelta) > 1e-5f || Math.abs(pitchDelta) > 1e-5f)
                && Math.abs(yawDelta) <= maxRem && Math.abs(pitchDelta) <= maxRem) {
            mc.player.setYaw(camYaw + yawDelta);
            mc.player.setPitch(MathHelper.clamp(camPitch + pitchDelta, -90.0f, 90.0f));
        }
    }

    private boolean shouldOverride(int newPriority) {
        int currentMaxPriority = Math.max(
                activeSmoothPlan != null ? activeSmoothPriority : Integer.MIN_VALUE,
                immediateOverride != null ? immediatePriority : Integer.MIN_VALUE
        );
        return newPriority >= currentMaxPriority;
    }

    private void clearAll() {
        activeSmoothPlan = null;
        activeSmoothPriority = Integer.MIN_VALUE;
        immediateOverride = null;
        immediatePriority = Integer.MIN_VALUE;
        smoothTickCounter = 0;
        returningToCamera = false;
    }

    public void reset() {
        clearAll();
        currentAngle = null;
        previousAngle = null;
        fakeAngle = null;
    }

    private Vec3d fixVelocity(Vec3d currVelocity, Vec3d movementInput, float speed) {
        if (currentAngle != null) {
            float yaw = currentAngle.getYaw();
            double d = movementInput.lengthSquared();
            if (d < 1.0E-7) return Vec3d.ZERO;
            Vec3d vec3d = (d > 1.0 ? movementInput.normalize() : movementInput).multiply(speed);
            float f = MathHelper.sin(yaw * 0.017453292f);
            float g = MathHelper.cos(yaw * 0.017453292f);
            return new Vec3d(vec3d.x * g - vec3d.z * f, vec3d.y, vec3d.z * g + vec3d.x * f);
        }
        return currVelocity;
    }

    @EventHandler
    public void onPlayerVelocityStrafe(PlayerVelocityStrafeEvent e) {
        if (activeSmoothPlan != null && activeSmoothPlan.isMoveCorrection()) {
            e.setVelocity(fixVelocity(e.getVelocity(), e.getMovementInput(), e.getSpeed()));
        }
    }

    @EventHandler
    public void onTick(TickEvent e) {
        EventManager.callEvent(new RotationUpdateEvent(EventType.PRE));
        update();
        EventManager.callEvent(new RotationUpdateEvent(EventType.POST));
        updateRenderAngles();
    }

    private void updateRenderAngles() {
        if (mc.player == null) {
            hasRenderAngle = false;
            return;
        }

        Angle active = currentAngle;
        if (active == null && ezdlc.modules.impl.rage.AntiAim.getInstance() != null && ezdlc.modules.impl.rage.AntiAim.getInstance().isState() && ezdlc.modules.impl.rage.AntiAim.getInstance().isSpin()) {
            active = serverAngle;
        }

        if (active != null) {
            if (!hasRenderAngle) {
                prevRenderYaw = active.getYaw();
                currentRenderYaw = active.getYaw();
                prevRenderPitch = active.getPitch();
                currentRenderPitch = active.getPitch();
                prevRenderBodyYaw = mc.player.bodyYaw;
                currentRenderBodyYaw = mc.player.bodyYaw;
                hasRenderAngle = true;
            } else {
                prevRenderYaw = currentRenderYaw;
                currentRenderYaw = active.getYaw();
                prevRenderPitch = currentRenderPitch;
                currentRenderPitch = active.getPitch();
                prevRenderBodyYaw = currentRenderBodyYaw;
            }

            if (ezdlc.util.move.MoveUtil.hasPlayerMovement()) {
                currentRenderBodyYaw = mc.player.bodyYaw;
            } else {
                float offset = MathHelper.wrapDegrees(currentRenderYaw - currentRenderBodyYaw);
                if (Math.abs(offset) > 50.0F) {
                    currentRenderBodyYaw += offset - Math.signum(offset) * 50.0F;
                }
            }
        } else {
            hasRenderAngle = false;
        }
    }

    public Angle getSafeServerAngle() {
        return hasServerAngle ? serverAngle : MathAngle.cameraAngle();
    }

    public void updateServerAngle(float yaw, float pitch) {
        serverAngle = new Angle(yaw, pitch);
        hasServerAngle = true;
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (event.isCancelled()) return;
        if (event.isSend() && event.getPacket() instanceof PlayerMoveC2SPacket player && player.changesLook()) {
            serverAngle = new Angle(player.getYaw(1), player.getPitch(1));
            hasServerAngle = true;
        } else if (!event.isSend() && event.getPacket() instanceof PlayerPositionLookS2CPacket player) {
            NoRecoil nr = NoRecoil.getInstance();
            if (NoRecoil.isRecoilPacket(player) && nr != null && nr.isState() && NoRecoil.shouldWork()) {
                return;
            }
            Angle base = getSafeServerAngle();
            float yaw = player.relatives().contains(PositionFlag.Y_ROT)
                    ? base.getYaw() + player.change().yaw()
                    : player.change().yaw();
            float pitch = player.relatives().contains(PositionFlag.X_ROT)
                    ? MathHelper.clamp(base.getPitch() + player.change().pitch(), -90.0f, 90.0f)
                    : player.change().pitch();
            serverAngle = new Angle(yaw, pitch);
            hasServerAngle = true;
        }
    }
}