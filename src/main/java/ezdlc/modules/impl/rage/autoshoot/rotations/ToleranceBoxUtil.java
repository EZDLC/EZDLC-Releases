package ezdlc.modules.impl.rage.autoshoot.rotations;

import ezdlc.IMinecraft;
import ezdlc.Initialization;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.countermine.model.ModelHitbox;
import ezdlc.countermine.trackers.gun.GunType;
import ezdlc.modules.impl.legit.NoRecoil;
import ezdlc.modules.impl.rage.autoshoot.AutoShoot;
import ezdlc.modules.impl.rage.autoshoot.ShootExecutor;
import ezdlc.util.ray.Angle;
import ezdlc.util.ray.AngleConnection;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.List;

public final class ToleranceBoxUtil implements IMinecraft {

    public static Box getToleranceBox(CMPlayer target, boolean isBody) {
        if (target == null) return null;
        Box baseBox = isBody ? target.getLerpedBodyBox() : ShootExecutor.getEffectiveHeadBox(target);
        if (baseBox == null) return null;

        Vec3d center = baseBox.getCenter();
        double hx = (baseBox.maxX - baseBox.minX) * 0.25;
        double hy = (baseBox.maxY - baseBox.minY) * 0.25;
        double hz = (baseBox.maxZ - baseBox.minZ) * 0.25;

        return new Box(
                center.x - hx, center.y - hy, center.z - hz,
                center.x + hx, center.y + hy, center.z + hz
        );
    }

    public static boolean isAngleWithinTolerance(CMPlayer target, Angle angle, boolean isBody) {
        return isAngleWithinTolerance(target, null, angle, isBody);
    }

    public static boolean isAngleWithinTolerance(CMPlayer target, Vec3d aimPoint, Angle angle, boolean isBody) {
        if (target == null || angle == null || mc.player == null) return false;

        float testYaw = angle.getYaw();
        float testPitch = angle.getPitch();

        AutoShoot as = AutoShoot.getInstance();
        NoRecoil nr = NoRecoil.getInstance();
        boolean adjustRecoil = nr != null && nr.isState() && nr.getAdjustAutoShoot().isValue() && nr.isControlling();
        if (adjustRecoil) {
            testYaw += nr.getTotalRecoilYaw();
            testPitch += nr.getTotalRecoilPitch();
        }

        Vec3d eyePos = mc.player.getEyePos();
        Vec3d lookVec = AngleConnection.getVectorFromRotation(testYaw, testPitch).normalize();
        Vec3d rayEnd = eyePos.add(lookVec.multiply(100.0));

        List<ModelHitbox> hitboxes = target.getHitboxes(true);
        if (hitboxes != null) {
            if (aimPoint != null) {
                for (ModelHitbox hb : hitboxes) {
                    if (hb.contains(aimPoint) && hb.raycast(eyePos, rayEnd).isPresent()) {
                        return true;
                    }
                }
            } else {
                String expectedType = isBody ? "Body" : "Head";
                for (ModelHitbox hb : hitboxes) {
                    if (expectedType.equalsIgnoreCase(hb.getHitboxType()) && hb.raycast(eyePos, rayEnd).isPresent()) {
                        return true;
                    }
                }
            }
        }

        if (aimPoint != null) {
            Box aimBox = new Box(
                    aimPoint.x - 0.15, aimPoint.y - 0.15, aimPoint.z - 0.15,
                    aimPoint.x + 0.15, aimPoint.y + 0.15, aimPoint.z + 0.15
            );
            if (aimBox.raycast(eyePos, rayEnd).isPresent()) {
                return true;
            }
        }

        Box bodyBox = target.getLerpedBodyBox();
        Vec3d targetPoint = aimPoint != null
                ? aimPoint
                : (isBody ? (bodyBox != null ? bodyBox.getCenter() : null) : ShootExecutor.getEffectiveHeadCenter(target));

        if (targetPoint == null) {
            return false;
        }

        double dx = targetPoint.x - eyePos.x;
        double dy = targetPoint.y - eyePos.y;
        double dz = targetPoint.z - eyePos.z;
        float neededYaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0f;
        float neededPitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));

        if (adjustRecoil) {
            float[] adj = NoRecoil.adjust(neededYaw, neededPitch);
            neededYaw = adj[0];
            neededPitch = adj[1];
        }

        float yawDiff = Math.abs(MathHelper.wrapDegrees(neededYaw - angle.getYaw()));
        float pitchDiff = Math.abs(neededPitch - angle.getPitch());
        double dist = Math.hypot(dx, Math.hypot(dy, dz));

        boolean spraying = as != null && as.isState() && as.isSpraying();
        GunType gun = Initialization.getInstance().getManager().getGunDetector().getCurrentGun();
        boolean automatic = gun != null && gun.isAutomatic();

        double toleranceBase = (spraying || automatic) ? 0.32 : 0.18;
        double minAllowed = (spraying || automatic) ? 2.2 : 1.0;
        double angularTolerance = Math.toDegrees(Math.atan2(toleranceBase, Math.max(1.0, dist)));
        double maxAllowedDiff = Math.max(minAllowed, angularTolerance);

        return Math.hypot(yawDiff, pitchDiff) <= maxAllowedDiff;
    }
}
