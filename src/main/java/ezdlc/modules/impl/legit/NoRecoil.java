package ezdlc.modules.impl.legit;

import ezdlc.Initialization;
import ezdlc.countermine.trackers.gun.GunType;
import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.DrawEvent;
import ezdlc.events.impl.PacketEvent;
import ezdlc.events.impl.TickEvent;
import ezdlc.modules.impl.legit.aimassist.AimAssist;
import ezdlc.modules.impl.rage.autoshoot.AutoShoot;
import ezdlc.modules.impl.rage.BackTrack;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.SeparatorSetting;
import ezdlc.util.Instance;
import ezdlc.util.math.TaskPriority;
import ezdlc.util.ray.Angle;
import ezdlc.util.ray.AngleConnection;
import ezdlc.util.ray.AngleConstructor;
import ezdlc.util.ray.impl.IdentityConstructor;
import lombok.Getter;
import net.minecraft.entity.EntityPosition;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerRotationS2CPacket;
import net.minecraft.network.packet.s2c.play.PositionFlag;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

@Getter
public final class NoRecoil extends ModuleStructure {
    public static NoRecoil getInstance() {
        return Instance.get(NoRecoil.class);
    }

    private boolean controlling = false;

    private float totalRecoilYaw = 0f;
    private float totalRecoilPitch = 0f;

    private float appliedRecoilYaw = 0f;
    private float appliedRecoilPitch = 0f;

    private float interpStartYaw = 0f;
    private float interpStartPitch = 0f;
    private long interpStartTime = 0;

    private float lastDeltaYaw = 0f;
    private float lastDeltaPitch = 0f;

    private long lastRecoilPacketTime = 0;
    private float currentInterpDurationMs = 50.0f;
    private float sprayPitchGain = 0.90f;
    private float sprayYawGain = 0.78f;
    private float lastRawDeltaYaw = 0.0f;
    private int yawFlipLagPackets = 0;

    BooleanSetting silentAim = new BooleanSetting("Silent Control", "Control spray without changing camera")
            .setValue(false);

    BooleanSetting humanize = new BooleanSetting("Humanize", "Add natural human variance to spray control")
            .setValue(true);

    BooleanSetting adjustManual = new BooleanSetting("Manual Control", "Control spray manually")
            .setValue(true);
    BooleanSetting adjustAimAssist = new BooleanSetting("Control in AimAssist", "Control spray when AimAssist is enabled")
            .setValue(true);
    BooleanSetting adjustAutoShoot = new BooleanSetting("Control in AutoShoot", "Control spray when AutoShoot is enabled")
            .setValue(true);

    public NoRecoil() {
        super("NoRecoil", "Automatically controls spray", ModuleCategory.LEGIT);
        settings(
                silentAim, humanize,
                new SeparatorSetting("Control"),
                adjustManual, adjustAimAssist, adjustAutoShoot
        );

        setUnregisterEvents(false);
    }

    public static boolean isRecoilPacket(PlayerRotationS2CPacket packet) {
        if (packet == null) return false;
        return packet.relativeYaw() && packet.relativePitch();
    }

    public static boolean isRecoilPacket(PlayerPositionLookS2CPacket packet) {
        if (packet == null) return false;

        Set<PositionFlag> flags = packet.relatives();
        if (flags == null) return false;

        if (!flags.contains(PositionFlag.Y_ROT) || !flags.contains(PositionFlag.X_ROT)) {
            return false;
        }

        if (!flags.contains(PositionFlag.X) || !flags.contains(PositionFlag.Y) || !flags.contains(PositionFlag.Z)) {
            return false;
        }

        EntityPosition change = packet.change();
        if (change == null || change.position() == null) return false;

        return change.position().lengthSquared() < 1e-4;
    }

    @EventHandler
    public void onPacket(PacketEvent e) {
        if (mc.player == null) return;

        if (!shouldWork()) {
            if (controlling) clear();
            return;
        }

        if (e.isSend()) return;

        float deltaYaw;
        float deltaPitch;

        if (e.getPacket() instanceof PlayerPositionLookS2CPacket packet) {
            if (!isRecoilPacket(packet)) {
                if (controlling) clear();
                return;
            }

            EntityPosition pos = packet.change();
            deltaYaw = pos.yaw();
            deltaPitch = pos.pitch();
        } else if (e.getPacket() instanceof PlayerRotationS2CPacket packet) {
            if (!isRecoilPacket(packet)) {
                if (controlling) clear();
                return;
            }

            deltaYaw = packet.yaw();
            deltaPitch = packet.pitch();
        } else {
            return;
        }

        if (Math.abs(deltaYaw) < 0.0001f && Math.abs(deltaPitch) < 0.0001f) {
            return;
        }

        var manager = Initialization.getInstance() != null ? Initialization.getInstance().getManager() : null;
        float recoilScale = (manager != null && manager.getServerManager() != null && manager.getServerManager().getActiveServer() != null)
                ? manager.getServerManager().getActiveServer().getRecoilFactor()
                : 1.0f;
        deltaYaw *= recoilScale;
        deltaPitch *= recoilScale;

        if (humanize.isValue()) {
            ThreadLocalRandom rng = ThreadLocalRandom.current();
            boolean yawFlipped = controlling
                    && Math.abs(lastRawDeltaYaw) > 0.08f
                    && Math.abs(deltaYaw) > 0.08f
                    && lastRawDeltaYaw * deltaYaw < 0.0f;
            lastRawDeltaYaw = deltaYaw;
            if (!controlling) {
                sprayPitchGain = MathHelper.clamp(0.90f + (float) rng.nextGaussian() * 0.055f, 0.80f, 1.00f);
                sprayYawGain = MathHelper.clamp(0.79f + (float) rng.nextGaussian() * 0.09f, 0.60f, 0.95f);
                yawFlipLagPackets = 0;
                currentInterpDurationMs = MathHelper.clamp(82.0f + (float) rng.nextGaussian() * 16.0f, 58.0f, 118.0f);
            } else {
                sprayPitchGain = MathHelper.clamp(
                        sprayPitchGain + (0.90f - sprayPitchGain) * 0.22f + (float) rng.nextGaussian() * 0.025f,
                        0.78f, 1.01f
                );
                sprayYawGain = MathHelper.clamp(
                        sprayYawGain + (0.78f - sprayYawGain) * 0.20f + (float) rng.nextGaussian() * 0.045f,
                        0.56f, 0.96f
                );
                if (yawFlipped) {
                    yawFlipLagPackets = rng.nextInt(1, 3);
                    currentInterpDurationMs = MathHelper.clamp(96.0f + (float) rng.nextGaussian() * 18.0f, 68.0f, 138.0f);
                } else {
                    currentInterpDurationMs = MathHelper.clamp(68.0f + (float) rng.nextGaussian() * 14.0f, 48.0f, 102.0f);
                }
            }
            float effYawGain = sprayYawGain;
            if (yawFlipLagPackets > 0) {
                effYawGain *= rng.nextFloat(0.42f, 0.68f);
                yawFlipLagPackets--;
            }
            deltaPitch = deltaPitch * sprayPitchGain + MathHelper.clamp((float) rng.nextGaussian() * 0.025f, -0.06f, 0.06f);
            deltaYaw = deltaYaw * effYawGain + MathHelper.clamp((float) rng.nextGaussian() * 0.04f, -0.10f, 0.10f);
        } else {
            lastRawDeltaYaw = deltaYaw;
            yawFlipLagPackets = 0;
            currentInterpDurationMs = 50.0f;
        }

        interpStartYaw = appliedRecoilYaw;
        interpStartPitch = appliedRecoilPitch;
        interpStartTime = System.currentTimeMillis();

        totalRecoilYaw += deltaYaw;
        totalRecoilPitch += deltaPitch;
        lastDeltaYaw = deltaYaw;
        lastDeltaPitch = deltaPitch;
        controlling = true;
        lastRecoilPacketTime = System.currentTimeMillis();

        if (isState()) {
            boolean inAimAssist = AimAssist.getInstance().isState() && AimAssist.getInstance().getCurrentTarget() != null;
            boolean inAutoShoot = AutoShoot.getInstance().isState() && AutoShoot.getInstance().getCurrentTarget() != null;
            boolean canControl = inAutoShoot ? adjustAutoShoot.isValue() : (inAimAssist ? adjustAimAssist.isValue() : adjustManual.isValue());
            boolean useSilent = silentAim.isValue()
                    && (!inAutoShoot || AutoShoot.getInstance().getSilentAim().isValue())
                    && (!inAimAssist || AimAssist.getInstance().getSilentAim().isValue());
            if (canControl && useSilent) {
                startSilentControl();
            } else {
                AngleConnection.INSTANCE.removeRotations(TaskPriority.NO_RECOIL);
            }
        }
    }

    @EventHandler
    public void onDraw(DrawEvent e) {
        if (!isState() || silentAim.isValue() || mc.player == null || mc.world == null) {
            return;
        }

        boolean inAimAssist = AimAssist.getInstance().isState() && AimAssist.getInstance().getCurrentTarget() != null;
        boolean inAutoShoot = AutoShoot.getInstance().isState() && AutoShoot.getInstance().getCurrentTarget() != null;
        boolean canControl = inAimAssist ? adjustAimAssist.isValue() : adjustManual.isValue();
        if (!canControl || inAutoShoot || (inAimAssist && adjustAimAssist.isValue())) {
            appliedRecoilYaw = totalRecoilYaw;
            appliedRecoilPitch = totalRecoilPitch;
            interpStartYaw = totalRecoilYaw;
            interpStartPitch = totalRecoilPitch;
            return;
        }

        if (!controlling && Math.abs(totalRecoilYaw - appliedRecoilYaw) < 0.0001f && Math.abs(totalRecoilPitch - appliedRecoilPitch) < 0.0001f) {
            return;
        }

        long elapsed = System.currentTimeMillis() - interpStartTime;
        float progress = interpStartTime > 0 ? MathHelper.clamp(elapsed / Math.max(1.0f, currentInterpDurationMs), 0.0f, 1.0f) : 1.0f;

        float targetCompYaw = MathHelper.lerp(progress, interpStartYaw, totalRecoilYaw);
        float targetCompPitch = MathHelper.lerp(progress, interpStartPitch, totalRecoilPitch);

        float stepYaw = targetCompYaw - appliedRecoilYaw;
        float stepPitch = targetCompPitch - appliedRecoilPitch;

        if (Math.abs(stepYaw) < 0.0001f && Math.abs(stepPitch) < 0.0001f) {
            return;
        }

        float currentYaw = mc.player.getYaw();
        float currentPitch = mc.player.getPitch();

        Angle adjusted = Angle.adjustSensitivity(currentYaw - stepYaw, currentPitch - stepPitch, currentYaw, currentPitch);

        float realDeltaYaw = currentYaw - adjusted.getYaw();
        float realDeltaPitch = currentPitch - adjusted.getPitch();

        if (realDeltaYaw != 0f || realDeltaPitch != 0f) {
            mc.player.setYaw(adjusted.getYaw());
            mc.player.setPitch(adjusted.getPitch());

            appliedRecoilYaw += realDeltaYaw;
            appliedRecoilPitch += realDeltaPitch;
        }
    }

    private void startSilentControl() {
        ezdlc.modules.impl.rage.AntiAim antiAim = ezdlc.modules.impl.rage.AntiAim.getInstance();
        if (antiAim != null && antiAim.isState()) {
            return;
        }

        AngleConstructor recoilPlan = new AngleConstructor(
                new Angle(0, 0),
                Vec3d.ZERO,
                null,
                new IdentityConstructor(),
                Integer.MAX_VALUE,
                0f,
                false,
                false
        ) {
            @Override
            public Angle nextRotation(Angle fromAngle, boolean isResetting) {
                if (mc.player == null) return fromAngle;
                float targetYaw = MathHelper.wrapDegrees(mc.player.getYaw() - totalRecoilYaw);
                float targetPitch = MathHelper.clamp(mc.player.getPitch() - totalRecoilPitch, -89.9f, 89.9f);
                return new Angle(targetYaw, targetPitch);
            }
        };
        AngleConnection.INSTANCE.rotateTo(recoilPlan, TaskPriority.NO_RECOIL);
        float targetYaw = MathHelper.wrapDegrees(mc.player.getYaw() - totalRecoilYaw);
        float targetPitch = MathHelper.clamp(mc.player.getPitch() - totalRecoilPitch, -89.9f, 89.9f);
        AngleConnection.INSTANCE.setRotation(new Angle(targetYaw, targetPitch));
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.player == null) {
            if (controlling) clear();
            return;
        }

        if (!shouldWork()) {
            if (controlling) clear();
            return;
        }

        if (controlling) {
            long now = System.currentTimeMillis();
            long timeout = (!mc.options.attackKey.isPressed()) ? 300L : 450L;
            BackTrack backTrack = BackTrack.getInstance();
            if (backTrack != null && backTrack.isState()) {
                timeout += backTrack.getPingDelayMs();
            }
            if (now - lastRecoilPacketTime > timeout) {
                clear();
            }
        }
    }

    @Override
    public void deactivate() {
        clear();
    }

    public static boolean shouldWork() {
        GunType currentGun = Initialization.getInstance().getManager().getGunDetector().getCurrentGun();
        if (currentGun != null) {
            return !currentGun.isOther()
                    && !currentGun.isKnife()
                    && !currentGun.isGrenade()
                    && !currentGun.isSniper();
        }
        return true;
    }

    public static float[] adjust(float yaw, float pitch) {
        NoRecoil nr = getInstance();
        if (!nr.isControlling()) return new float[]{yaw, pitch};

        float newYaw = MathHelper.wrapDegrees(yaw - nr.getTotalRecoilYaw());
        float newPitch = MathHelper.clamp(pitch - nr.getTotalRecoilPitch(), -89.9f, 89.9f);

        return new float[]{newYaw, newPitch};
    }

    private void clear() {
        controlling = false;
        totalRecoilYaw = 0f;
        totalRecoilPitch = 0f;
        appliedRecoilYaw = 0f;
        appliedRecoilPitch = 0f;
        interpStartYaw = 0f;
        interpStartPitch = 0f;
        interpStartTime = 0;
        lastDeltaYaw = 0f;
        lastDeltaPitch = 0f;
        lastRawDeltaYaw = 0f;
        yawFlipLagPackets = 0;
        sprayPitchGain = 0.90f;
        sprayYawGain = 0.78f;
        currentInterpDurationMs = 50.0f;

        AngleConnection.INSTANCE.removeRotations(TaskPriority.NO_RECOIL);
    }
}