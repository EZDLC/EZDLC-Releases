package ezdlc.modules.impl.rage.autoshoot;

import ezdlc.IMinecraft;
import ezdlc.Initialization;
import ezdlc.countermine.combat.PenetrationUtil;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.countermine.trackers.gun.GunType;
import ezdlc.modules.impl.misc.Settings;
import ezdlc.modules.impl.rage.BackTrack;
import ezdlc.countermine.trackers.EffectTracker;
import ezdlc.util.render.FovHelper;
import ezdlc.util.string.PlayerInteractionHelper;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.List;
import java.util.Set;

final class TargetSelector implements IMinecraft {
    private static final double FAR_TAP_DISTANCE = 35.0;

    private final AutoShoot autoShoot;
    private final CMData cmData;

    record TargetSelection(@Nullable CMPlayer potentialTarget, @Nullable CMPlayer currentTarget) {
    }

    TargetSelector(AutoShoot autoShoot, CMData cmData) {
        this.autoShoot = autoShoot;
        this.cmData = cmData;
    }

    TargetSelection selectBestTarget(GunType currentGun) {
        List<CMPlayer> potentialTargets = getPotentialTargets();
        if (potentialTargets.isEmpty()) {
            return null;
        }

        List<CMPlayer> sortedByAngle = potentialTargets.stream()
                .sorted(Comparator.comparingDouble(FovHelper::getAngleToPlayer))
                .toList();

        CMPlayer potential = sortedByAngle.getFirst();
        CMPlayer wallTarget = null;
        CMPlayer visibleTarget = null;
        for (CMPlayer p : sortedByAngle) {
            if (!canPenetrate(p, currentGun)) continue;
            if (PenetrationUtil.canSeeFast(p)) {
                visibleTarget = p;
                break;
            }
            if (wallTarget == null) {
                wallTarget = p;
            }
        }
        return new TargetSelection(potential, visibleTarget != null ? visibleTarget : wallTarget);
    }

    List<CMPlayer> getPotentialTargets() {
        boolean checkFov = autoShoot.getUseFov().isValue();
        float fovValue = autoShoot.getFov().getValue();
        return cmData.getPlayers().stream()
                .filter(CMPlayer::isAlive)
                .filter(player -> !player.isTeammate())
                .filter(player -> !checkFov || FovHelper.isPlayerInFov(player, fovValue))
                .toList();
    }

    boolean isValidTarget(@Nullable CMPlayer target, @Nullable GunType gun) {
        if (target == null || target.isTeammate() || !target.isAlive() || mc.player == null) {
            return false;
        }
        if (autoShoot.getCheckSmoke().isValue() && EffectTracker.getInstance() != null && EffectTracker.getInstance().isEntityInSmoke(target)) {
            return false;
        }
        Settings s = Settings.getInstance();
        if (s.isOnlyOnGround(gun) && !mc.player.isOnGround()) {
            return false;
        }
        float effectiveRange = s.getRange(gun);
        if (effectiveRange > 0 && target.getPos().distanceTo(mc.player.getEntityPos()) > effectiveRange) {
            return false;
        }
        return !autoShoot.getPriorityToPotential().isValue() || canPenetrate(target, gun);
    }

    boolean canPenetrate(CMPlayer player, GunType gun) {
        boolean alreadyTracking = player.equals(autoShoot.getCurrentTarget());
        boolean avoidEdge = autoShoot.getAvoidEdgePeek().isValue();
        Set<String> rayPoints = getRayPoints(player, gun);
        double rawMax = getCurrentMaxBlocks(gun);
        double effectiveMax = (!Settings.getInstance().isWallBangEnabled(gun) || rawMax <= 0) ? 0.0 : rawMax;

        BackTrack bt = BackTrack.getInstance();
        if (alreadyTracking && bt != null && bt.isState() && bt.getAutoShootTarget().isValue()) {
            boolean canBt = bt.canHitBacktrack(player, rayPoints, effectiveMax);
            if (!bt.getFlushForLive().isValue() || canBt) {
                return canBt;
            }
        }

        if (!avoidEdge && PenetrationUtil.canSeeFast(player)) return true;

        if (avoidEdge) {
            return PenetrationUtil.getBestTargetPointWithinMaxThickness(player, rayPoints, effectiveMax, true) != null;
        }

        if (PenetrationUtil.canSee(player, rayPoints, PenetrationUtil.DEFAULT_STEP)) return true;

        if (effectiveMax <= 0) return false;

        if (alreadyTracking && autoShoot.getUsePredictForPenetration().isValue() && !autoShoot.getPredictMode().isSelected("Off")) {
            Vec3d predictedBase = ShootExecutor.predictBasePos(player, getPredictTicks());
            if (PenetrationUtil.canShootThrough(player, predictedBase, effectiveMax, rayPoints)) return true;
        }

        return PenetrationUtil.canShootThrough(player, effectiveMax, rayPoints);
    }

    @Nullable Vec3d getBestAimPoint(CMPlayer target, @Nullable Double maxThickness) {
        GunType currentGun = Initialization.getInstance().getManager().getGunDetector().getCurrentGun();
        if (maxThickness == null) maxThickness = getCurrentMaxBlocks(currentGun);
        boolean avoidEdge = autoShoot.getAvoidEdgePeek().isValue();

        BackTrack bt = BackTrack.getInstance();
        if (bt != null && bt.isState() && bt.getAutoShootTarget().isValue()) {
            Vec3d btPoint = bt.getBestBacktrackPoint(target, getRayPoints(target, currentGun), maxThickness);
            if (!bt.getFlushForLive().isValue() || btPoint != null) {
                return btPoint;
            }
        }

        Vec3d predictedBase = autoShoot.getPredictMode().isSelected("Off")
                ? null
                : ShootExecutor.predictBasePos(target, getPredictTicks());
        var point = PenetrationUtil.getBestTargetPointWithinMaxThickness(
                target, predictedBase, getRayPoints(target, currentGun), maxThickness, PenetrationUtil.DEFAULT_STEP, avoidEdge
        );
        return point != null ? point.pos() : null;
    }

    Set<String> getRayPoints(CMPlayer target, GunType gun) {
        if (autoShoot.getBodyAim().isValue()) {
            return getBodyAimPointsSet();
        }
        if (gun == GunType.AWP && target != null && PenetrationUtil.canSee(target, Set.of("Body"), PenetrationUtil.DEFAULT_STEP)) {
            return Set.of("Body");
        }
        return Settings.getInstance().getRayPoints(gun);
    }

    Set<String> getBodyAimPointsSet() {
        Set<String> points = autoShoot.getBodyAimPoints().getSelectedAsSet();
        return points.isEmpty() ? Set.of("Body") : points;
    }

    boolean isBodyTarget(@Nullable GunType gun, @Nullable CMPlayer target) {
        return autoShoot.getBodyAim().isValue()
                || (gun == GunType.AWP
                && Settings.getInstance().getRayPoints(gun).contains("Body")
                && target != null && PenetrationUtil.canSee(target, Set.of("Body"), PenetrationUtil.DEFAULT_STEP));
    }

    double getCurrentMaxBlocks(GunType gun) {
        return autoShoot.getAutoWall().isValue() ? Settings.getInstance().getPenetrationThickness(gun) : 0;
    }

    double getPredictTicks() {
        double ticks = autoShoot.getDynamicTicks().isValue()
                ? MathHelper.clamp(PlayerInteractionHelper.getPing() / 225.0, 0.01f, 1.0f)
                : autoShoot.getPredictTicksSettingValue();

        return switch (autoShoot.getPredictMode().getSelected()) {
            case "Backward Predict" -> -ticks;
            case "Forward Predict" -> ticks;
            default -> 0;
        };
    }

    double getTargetDistance(@Nullable CMPlayer target) {
        if (target == null || mc.player == null) return -1.0;
        Vec3d targetPos = target.getLerpedPos() != null ? target.getLerpedPos() : target.getPos();
        return targetPos != null ? mc.player.getEyePos().distanceTo(targetPos) : -1.0;
    }

    boolean isFarTap(@Nullable GunType gun, @Nullable CMPlayer target) {
        return gun != null && gun.isAutomatic() && getTargetDistance(target) > FAR_TAP_DISTANCE;
    }

    int getEffectiveShootDelay(@Nullable GunType gun, @Nullable CMPlayer target, long currentTapDelay) {
        int baseDelay = Settings.getInstance().getDelay(gun);
        return isFarTap(gun, target) ? (int) Math.max(baseDelay, currentTapDelay) : baseDelay;
    }

    boolean shouldSpray(@Nullable GunType gun, @Nullable CMPlayer target) {
        if (gun == null || !gun.isAutomatic()) return false;
        double dist = getTargetDistance(target);
        if (dist >= 0.0) {
            if (dist > FAR_TAP_DISTANCE) return false;
            float maxRange = Settings.getInstance().getRange(gun);
            double maxDist = maxRange > 0 ? maxRange : 64.0;
            return dist <= maxDist;
        }
        return true;
    }

    boolean isScopeValid(@Nullable GunType gun) {
        if (gun != null && gun.isSniper() && Settings.getInstance().isOnlyInScope(gun)) {
            return Initialization.getInstance().getManager().getGunDetector().getScopeType().inScope()
                    || autoShoot.getAutoScope().isValue();
        }
        return true;
    }

    boolean canShootInAir(@Nullable GunType gun) {
        if (mc.player == null || mc.player.isOnGround() || gun == GunType.ZEUS_X27) {
            return true;
        }
        if (Settings.getInstance().isOnlyOnGround(gun)) {
            return false;
        }
        if (Initialization.getInstance().getManager().getServerManager().isBigCraft()) {
            return Math.abs(mc.player.getVelocity().y) <= 0.05;
        }
        return true;
    }
}
