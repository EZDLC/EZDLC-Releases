package ezdlc.modules.impl.rage.autoshoot.rotations;

import ezdlc.IMinecraft;
import ezdlc.Initialization;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.countermine.trackers.gun.GunType;
import ezdlc.modules.impl.legit.NoRecoil;
import ezdlc.modules.impl.rage.AntiAim;
import ezdlc.modules.impl.rage.autoshoot.AutoShoot;
import ezdlc.util.math.MathUtils;
import ezdlc.util.math.TaskPriority;
import ezdlc.util.ray.Angle;
import ezdlc.util.ray.AngleConfig;
import ezdlc.util.ray.AngleConnection;
import ezdlc.util.ray.MathAngle;
import ezdlc.util.ray.impl.IdentityConstructor;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.concurrent.ThreadLocalRandom;

@Getter
@Setter
public class InstantRotation implements StrikeRotation, IMinecraft {
    private Angle instantSilentAngle = null;

    @Override
    public String getName() {
        return "Instant";
    }

    @Override
    public void update(CMPlayer target, Vec3d aimPoint, boolean silentAim) {
        if (isSilentHolding()) {
            return;
        }
        if (target == null || aimPoint == null || mc.player == null) {
            startReturning(silentAim);
            return;
        }

        Vec3d eye = (silentAim || mc.getRenderTickCounter() == null)
                ? mc.player.getEyePos()
                : mc.player.getCameraPosVec(mc.getRenderTickCounter().getTickProgress(false));
        double dx = aimPoint.x - eye.x;
        double dy = aimPoint.y - eye.y;
        double dz = aimPoint.z - eye.z;

        float targetYaw = MathHelper.wrapDegrees((float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0f);
        float targetPitch = MathHelper.clamp((float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))), -90.0f, 90.0f);

        NoRecoil nr = NoRecoil.getInstance();
        if (nr != null && nr.isState() && nr.getAdjustAutoShoot().isValue()
                && (silentAim || !nr.getSilentAim().isValue())) {
            float[] adj = NoRecoil.adjust(targetYaw, targetPitch);
            targetYaw = adj[0];
            targetPitch = adj[1];
        }

        AutoShoot as = AutoShoot.getInstance();
        GunType gun = Initialization.getInstance().getManager().getGunDetector().getCurrentGun();
        boolean onlyBody = as != null && as.isBodyTarget(gun, target);

        Angle ref = silentAim ? AngleConnection.INSTANCE.getSafeServerAngle() : MathAngle.cameraAngle();
        Angle adj = Angle.adjustSensitivity(targetYaw, targetPitch, ref.getYaw(), ref.getPitch());
        adj = applySafeTwoAxisGcd(target, aimPoint, adj, ref, onlyBody, silentAim);

        if (silentAim) {
            instantSilentAngle = adj;
            AngleConfig identityConfig = new AngleConfig(new IdentityConstructor(), false, false, false);
            int resetTicks = resolveResetTicks(as);
            AngleConnection.INSTANCE.rotateTo(adj, identityConfig, resetTicks, TaskPriority.AUTO_SHOOT);
            AngleConnection.INSTANCE.setRotation(adj);
        } else {
            mc.player.setYaw(adj.getYaw());
            mc.player.setPitch(adj.getPitch());
        }
    }

    private int resolveResetTicks(AutoShoot as) {
        if (as != null && as.isState() && as.isSpraying()) {
            return Integer.MAX_VALUE;
        }
        boolean hasActiveTarget = as != null && as.isState() && as.getCurrentTarget() != null;
        if (hasActiveTarget) {
            return Math.max(2, as.getHoldTicks().getInt());
        }
        boolean aaActive = AntiAim.getInstance() != null && AntiAim.getInstance().isState();
        if (aaActive) {
            return 1;
        }
        return (as != null && as.isState()) ? as.getHoldTicks().getInt() : 8;
    }

    private Angle applySafeTwoAxisGcd(CMPlayer target, Vec3d aimPoint, Angle adj, Angle ref, boolean onlyBody, boolean silentAim) {
        double gcd = MathUtils.computeGcd();
        if (gcd <= 1e-7) return adj;

        float dy = MathHelper.wrapDegrees(adj.getYaw() - ref.getYaw());
        float dp = adj.getPitch() - ref.getPitch();
        ThreadLocalRandom rng = ThreadLocalRandom.current();

        float yawShift = 0.0f;
        float pitchShift = 0.0f;
        boolean yawMoved = Math.abs(dy) >= gcd * 0.5f;
        boolean pitchMoved = Math.abs(dp) >= gcd * 0.5f;

        if (!yawMoved && !pitchMoved) {
            return adj;
        }

        if (yawMoved && !pitchMoved) {
            pitchShift = MathUtils.gcdStepFromCounts(rng.nextBoolean() ? 1L : -1L);
        } else if (pitchMoved && !yawMoved) {
            yawShift = MathUtils.gcdStepFromCounts(rng.nextBoolean() ? 1L : -1L);
        } else if (silentAim && rng.nextFloat() < 0.35f) {
            yawShift = MathUtils.gcdStepFromCounts(rng.nextBoolean() ? 1L : -1L);
            if (rng.nextBoolean()) {
                pitchShift = MathUtils.gcdStepFromCounts(rng.nextBoolean() ? 1L : -1L);
            }
        }

        if (yawShift == 0.0f && pitchShift == 0.0f) {
            return adj;
        }

        float candPitch = adj.getPitch() + pitchShift;
        if (candPitch > 90.0f || candPitch < -90.0f) {
            candPitch = adj.getPitch() - pitchShift;
        }
        Angle cand = new Angle(adj.getYaw() + yawShift, MathHelper.clamp(candPitch, -90.0f, 90.0f));
        return ToleranceBoxUtil.isAngleWithinTolerance(target, aimPoint, cand, onlyBody) ? cand : adj;
    }

    @Override
    public boolean isReadyToShoot(CMPlayer target, boolean onlyBody, boolean silentAim) {
        return isReadyToShoot(target, null, onlyBody, silentAim);
    }

    @Override
    public boolean isReadyToShoot(CMPlayer target, Vec3d aimPoint, boolean onlyBody, boolean silentAim) {
        Angle current = getCurrentAngle(silentAim);
        return current != null && ToleranceBoxUtil.isAngleWithinTolerance(target, aimPoint, current, onlyBody);
    }

    @Override
    public Angle getCurrentAngle(boolean silentAim) {
        if (silentAim) {
            return instantSilentAngle != null ? instantSilentAngle : AngleConnection.INSTANCE.getRotation();
        }
        return MathAngle.cameraAngle();
    }

    @Override
    public void startReturning(boolean silentAim) {
        if (isSilentHolding()) {
            return;
        }
        if (silentAim && instantSilentAngle != null) {
            boolean aaActive = AntiAim.getInstance() != null && AntiAim.getInstance().isState();
            if (!aaActive) {
                returnWithRandomization();
                return;
            }
        }
        if (instantSilentAngle != null) {
            reset();
        }
    }

    public void returnWithRandomization() {
        instantSilentAngle = null;
        if (mc.player == null) {
            AngleConnection.INSTANCE.removeRotations(TaskPriority.AUTO_SHOOT);
            return;
        }

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        long yawCounts = (rng.nextBoolean() ? 1L : -1L) * rng.nextLong(2L, 9L);
        long pitchCounts = (rng.nextBoolean() ? 1L : -1L) * rng.nextLong(1L, 5L);

        float targetYaw = mc.player.getYaw() + MathUtils.gcdStepFromCounts(yawCounts);
        float targetPitch = MathHelper.clamp(mc.player.getPitch() + MathUtils.gcdStepFromCounts(pitchCounts), -90.0f, 90.0f);

        Angle ref = AngleConnection.INSTANCE.getSafeServerAngle();
        Angle adj = Angle.adjustSensitivity(targetYaw, targetPitch, ref.getYaw(), ref.getPitch());
        AngleConfig identityConfig = new AngleConfig(new IdentityConstructor(), false, false, false);
        AngleConnection.INSTANCE.rotateTo(adj, identityConfig, 2, TaskPriority.AUTO_SHOOT);
        AngleConnection.INSTANCE.setRotation(adj);
    }

    @Override
    public void reset() {
        if (isSilentHolding()) {
            return;
        }
        forceReset();
    }

    public void forceReset() {
        instantSilentAngle = null;
        AngleConnection.INSTANCE.removeRotations(TaskPriority.AUTO_SHOOT);
    }

    private boolean isSilentHolding() {
        if (Initialization.getInstance() == null || Initialization.getInstance().getManager() == null) return false;
        var executor = Initialization.getInstance().getManager().getShootExecutor();
        return executor != null && executor.isSilentHolding();
    }
}
