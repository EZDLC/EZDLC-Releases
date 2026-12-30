package ezdlc.modules.impl.rage.autoshoot;

import ezdlc.IMinecraft;
import ezdlc.Initialization;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.countermine.trackers.gun.GunDetector;
import ezdlc.countermine.trackers.gun.GunType;
import ezdlc.events.api.EventManager;
import ezdlc.events.impl.AutoShootEvent;
import ezdlc.events.impl.ShootEvent;
import ezdlc.modules.impl.legit.TriggerBot;
import ezdlc.modules.impl.misc.Settings;
import ezdlc.modules.impl.rage.AntiAim;
import ezdlc.modules.impl.rage.BackTrack;
import ezdlc.modules.impl.rage.autoshoot.rotations.SmoothRotation;
import ezdlc.modules.impl.rage.autoshoot.rotations.ToleranceBoxUtil;
import ezdlc.screens.hud.DebugInfo;
import ezdlc.util.math.TaskPriority;
import ezdlc.util.move.AutoStop;
import ezdlc.util.move.KeyBindUtil;
import ezdlc.util.move.MoveUtil;
import ezdlc.util.ray.Angle;
import ezdlc.util.ray.AngleConfig;
import ezdlc.util.ray.AngleConnection;
import ezdlc.util.ray.impl.IdentityConstructor;
import lombok.Getter;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

import java.util.Set;

final class RevolverController implements IMinecraft {
    private final ShootExecutor executor;
    private final CMData cmData;

    @Getter
    private boolean cocking = false;
    private int cockingTicks = 0;
    private long lastShotTime = 0L;
    private CMPlayer target = null;
    private Vec3d aimPoint = null;
    private boolean fromAutoShoot = false;
    private long btDepthMs = -1L;
    private boolean flushTriggered = false;
    private int releaseTapTicks = 0;

    RevolverController(ShootExecutor executor, CMData cmData) {
        this.executor = executor;
        this.cmData = cmData;
    }

    boolean isSyntheticAttackActive() {
        return cocking || releaseTapTicks > 0;
    }

    void update() {
        if (releaseTapTicks > 0 && --releaseTapTicks == 0) {
            releaseAttackKey();
        }
        if (mc.player == null) {
            reset();
            return;
        }

        GunDetector gunDetector = Initialization.getInstance().getManager().getGunDetector();
        if (gunDetector.getCurrentGun() != GunType.REVOLVER_R8
                || !cmData.isHasBullets()
                || !mc.player.isAlive()
                || mc.player.getGameMode() == GameMode.SPECTATOR) {
            reset();
            return;
        }

        AutoShoot as = AutoShoot.getInstance();
        TriggerBot tb = TriggerBot.getInstance();
        boolean asActive = as != null && as.isState();
        boolean tbActive = tb != null && tb.isState();
        if (!asActive && !tbActive) {
            reset();
            return;
        }

        long now = System.currentTimeMillis();
        long shootDelay = Settings.getInstance().getDelay(GunType.REVOLVER_R8);
        if (now - lastShotTime < shootDelay) {
            if (cocking) {
                abortCocking();
                cockingTicks = 0;
            }
            return;
        }

        if (!checkTarget()) {
            if (cocking) {
                abortCocking();
                cockingTicks = 0;
            }
            return;
        }

        AutoStop.Mode stopMode = asActive ? as.getEffectiveAutoStopMode(GunType.REVOLVER_R8)
                : (tbActive ? tb.getEffectiveAutoStopMode(GunType.REVOLVER_R8) : Settings.getInstance().getAutoStopType(GunType.REVOLVER_R8));
        boolean shouldStop = MoveUtil.isPlayerMoving()
                && executor.canAutoStop(GunType.REVOLVER_R8)
                && stopMode != AutoStop.Mode.OFF;
        int stopTicks = Settings.getInstance().getStopBeforeTicks(GunType.REVOLVER_R8);
        if (asActive && as.getShiftShoot().isValue()) {
            stopTicks *= 2;
        }

        if (!cocking) {
            if (fromAutoShoot && flushTriggered) {
                BackTrack bt = BackTrack.getInstance();
                if (bt != null && bt.isState()) {
                    bt.startFlush(Math.max(0L, btDepthMs), bt.getRecommendedFlushPauseMs() + 200L);
                }
            }
            startCocking();
            cockingTicks = 1;
            if (shouldStop && stopTicks >= 4) {
                executor.autoStop(stopTicks + 1, stopMode);
                executor.sendStopPacket();
            }
            return;
        }

        cockingTicks++;
        if (mc.options != null) {
            mc.options.attackKey.setPressed(true);
        }
        if (shouldStop && stopTicks > 0 && (4 - cockingTicks <= stopTicks)) {
            executor.autoStop(stopTicks, stopMode);
            executor.sendStopPacket();
        }

        if (cockingTicks >= 4) {
            fire();
        }
    }

    private void startCocking() {
        if (mc.player == null || mc.options == null) return;
        AntiAim antiAim = AntiAim.getInstance();
        if (antiAim != null && antiAim.isState()) {
            antiAim.stopSpin(2);
        }
        releaseTapTicks = 0;
        mc.options.attackKey.setPressed(true);
        KeyBinding.onKeyPressed(KeyBindUtil.getBoundKey(mc.options.attackKey));
        cocking = true;
    }

    private void releaseAttackKey() {
        if (mc.options == null) return;
        if (mc.currentScreen == null) {
            KeyBindUtil.setInputPressed(mc.options.attackKey);
        } else {
            mc.options.attackKey.setPressed(false);
        }
    }

    private void abortCocking() {
        if (cocking || releaseTapTicks > 0) {
            releaseTapTicks = 0;
            releaseAttackKey();
        }
        cocking = false;
        if (AutoStop.getInstance().isStop()) {
            AutoStop.getInstance().clear();
            if (mc.currentScreen == null) {
                KeyBindUtil.updateMovementKeys();
            }
        }
    }

    void reset() {
        boolean wasActive = cocking || target != null;
        if (cocking) {
            abortCocking();
        }
        clearState();
        if (wasActive && AutoStop.getInstance().isStop()) {
            AutoStop.getInstance().clear();
            if (mc.currentScreen == null) {
                KeyBindUtil.updateMovementKeys();
            }
        }
    }

    private void clearState() {
        cocking = false;
        cockingTicks = 0;
        target = null;
        aimPoint = null;
        fromAutoShoot = false;
        btDepthMs = -1L;
        flushTriggered = false;
    }

    private boolean checkTarget() {
        AutoShoot as = AutoShoot.getInstance();
        TriggerBot tb = TriggerBot.getInstance();
        boolean asActive = as != null && as.isState();
        boolean tbActive = tb != null && tb.isState();

        if (cocking) {
            if (target == null || !target.isAlive() || target.isTeammate() || !cmData.getPlayers().contains(target)) {
                return false;
            }
            if (fromAutoShoot) {
                if (!asActive) return false;
                updateAutoShootAimPoint(as);
                return aimPoint != null;
            }
            return tbActive && tb.canContinueRevolverCocking(target);
        }

        target = null;
        aimPoint = null;
        fromAutoShoot = false;

        if (asActive && as.isRevolverReady() && tryAcquireAutoShootTarget(as)) {
            return true;
        }
        if (tbActive) {
            CMPlayer tbTarget = tb.getRevolverTarget();
            if (tbTarget != null && tbTarget.isAlive() && !tbTarget.isTeammate()) {
                target = tbTarget;
                aimPoint = null;
                fromAutoShoot = false;
                return true;
            }
        }
        return false;
    }

    private void updateAutoShootAimPoint(AutoShoot as) {
        BackTrack bt = BackTrack.getInstance();
        double extraThick = as.getCurrentMaxBlocks(GunType.REVOLVER_R8) + 2.0;
        Set<String> rayPoints = as.getRayPoints(target, GunType.REVOLVER_R8);

        if (bt != null && bt.isState() && bt.getAutoShootTarget().isValue()) {
            if (btDepthMs >= 0L) {
                Vec3d lockedPoint = bt.getAimPointAtDepth(target, btDepthMs, rayPoints, extraThick);
                if (lockedPoint != null) {
                    aimPoint = lockedPoint;
                }
            }
        } else {
            Vec3d updatedPoint = as.getBestAimPoint(target, extraThick);
            if (updatedPoint != null) {
                aimPoint = updatedPoint;
            }
        }
        if (aimPoint == null) {
            Box headBox = target.getRealHeadBox();
            if (headBox != null) {
                aimPoint = headBox.getCenter();
            }
        }
    }

    private boolean tryAcquireAutoShootTarget(AutoShoot as) {
        CMPlayer candidate = as.getCurrentTarget();
        if (candidate == null || !candidate.isAlive() || candidate.isTeammate()) {
            return false;
        }
        BackTrack bt = BackTrack.getInstance();
        if (bt != null && bt.isState() && bt.getAutoShootTarget().isValue()) {
            double maxThick = as.getCurrentMaxBlocks(GunType.REVOLVER_R8);
            Set<String> rayPoints = as.getRayPoints(candidate, GunType.REVOLVER_R8);
            BackTrack.TargetSelection sel = bt.evaluateTarget(candidate, rayPoints, maxThick);
            if (sel == null) return false;
            aimPoint = sel.point();
            btDepthMs = sel.requiresFlush() ? sel.flushToDelayMs() : sel.depthMs();
            flushTriggered = sel.requiresFlush();
            executor.setLastShootBtTick((int) Math.round(btDepthMs / 50.0));
            target = candidate;
            fromAutoShoot = true;
            return true;
        }

        aimPoint = as.getBestAimPoint(candidate, null);
        btDepthMs = -1L;
        flushTriggered = false;
        executor.setLastShootBtTick(-1);
        if (aimPoint != null) {
            target = candidate;
            fromAutoShoot = true;
            return true;
        }
        return false;
    }

    private void fire() {
        if (mc.player == null) {
            reset();
            return;
        }

        AutoShoot as = AutoShoot.getInstance();
        boolean silent = as != null && as.isState() && as.getSilentAim().isValue();

        BackTrack bt = BackTrack.getInstance();
        if (fromAutoShoot && btDepthMs >= 0L && bt != null && bt.isState() && bt.getAutoShootTarget().isValue()) {
            if (bt.isFlushing() || target == null || as == null) {
                reset();
                return;
            }
            Vec3d verified = bt.getAimPointAtDepth(
                    target, btDepthMs,
                    as.getRayPoints(target, GunType.REVOLVER_R8),
                    as.getCurrentMaxBlocks(GunType.REVOLVER_R8) + 2.0
            );
            if (verified != null) {
                aimPoint = verified;
            }
        }

        float fireYaw = mc.player.getYaw();
        float firePitch = mc.player.getPitch();

        if (fromAutoShoot) {
            if (aimPoint == null && target != null) {
                Box headBox = target.getRealHeadBox();
                if (headBox != null) {
                    aimPoint = headBox.getCenter();
                }
            }
            if (aimPoint != null) {
                Angle resolved = resolveFireAngle(as, silent);
                fireYaw = resolved.getYaw();
                firePitch = resolved.getPitch();
            }
        } else {
            TriggerBot tb = TriggerBot.getInstance();
            if (tb == null || !tb.canFireRevolverNow()) {
                abortCocking();
                clearState();
                return;
            }
        }

        Initialization.getInstance().getManager().getGunDetector().preShoot();

        if (mc.options != null) {
            TriggerBot tbRef = TriggerBot.getInstance();
            int ticks = (fromAutoShoot && as != null)
                    ? as.sampleAbortDelayTicks()
                    : (tbRef != null ? tbRef.sampleAbortDelayTicks() : 1);
            if (ticks <= 0) {
                releaseTapTicks = 0;
                releaseAttackKey();
            } else {
                mc.options.attackKey.setPressed(true);
                releaseTapTicks = ticks;
            }
        }

        EventManager.callEvent(new ShootEvent(fireYaw, firePitch));

        if (fromAutoShoot && target != null) {
            EventManager.callEvent(new AutoShootEvent(
                    target, target.getRealHeadBox(), target.getLerpedBodyBox(), true
            ));
            if (as != null) {
                as.setLastShootTime(System.currentTimeMillis());
            }
            String debugText = "AutoShoot (Revolver) - Shoot";
            int btTick = executor.getLastShootBtTick();
            if (btTick > 0) {
                debugText += " (BackTrack: " + btTick + " tick)";
            }
            DebugInfo.getInstance().info(debugText, 5000);
            executor.setLastShootBtTick(-1);
        }

        TriggerBot tb = TriggerBot.getInstance();
        if (!fromAutoShoot && tb != null && tb.isState()) {
            tb.setLastShootTime(System.currentTimeMillis());
        }

        if (as != null && as.getShiftShoot().isValue()) {
            executor.setUnShiftTicks(1);
        }

        applyPostFireHold(as, tb, fireYaw, firePitch, silent);
        lastShotTime = System.currentTimeMillis();
        clearState();
    }

    private Angle resolveFireAngle(AutoShoot as, boolean silent) {
        if (as != null && as.getRotationMode().isSelected("Smooth")) {
            SmoothRotation smooth = as.getRotationManager().getSmoothRotation();
            boolean isSmoothValid = smooth != null && smooth.isInitialized() && !smooth.isReturning();
            Angle current = isSmoothValid ? smooth.getCurrentAngle(silent) : null;
            if (current != null && ToleranceBoxUtil.isAngleWithinTolerance(target, aimPoint, current, as.isBodyTarget(GunType.REVOLVER_R8, target))) {
                executor.setTargetAngles(current.getYaw(), current.getPitch());
                return current;
            }
        }
        executor.calculateAngle(aimPoint);
        Angle computed = new Angle(executor.getTargetYaw(), executor.getTargetPitch());
        executor.applyRotation(computed, silent);
        return computed;
    }

    private void applyPostFireHold(AutoShoot as, TriggerBot tb, float fireYaw, float firePitch, boolean silent) {
        int holdCount = (as != null && as.isState()) ? as.getHoldTicks().getInt() : 8;
        if (holdCount <= 0) holdCount = 8;
        AntiAim antiAim = AntiAim.getInstance();
        if (antiAim != null && antiAim.isState()) {
            holdCount = 2;
        }
        executor.setSilentHold(holdCount, new Angle(fireYaw, firePitch), silent);

        if (silent) {
            Angle shootAngle = new Angle(fireYaw, firePitch);
            AngleConfig identityConfig = new AngleConfig(new IdentityConstructor(), false, false, false);
            AngleConnection.INSTANCE.rotateTo(shootAngle, identityConfig, holdCount, TaskPriority.AUTO_SHOOT);
            AngleConnection.INSTANCE.setRotation(shootAngle);
        } else if (mc.player != null && (as == null || !as.getRotationMode().isSelected("Smooth"))) {
            mc.player.setYaw(fireYaw);
            mc.player.setPitch(firePitch);
        }

        if (antiAim != null && antiAim.isState()) {
            antiAim.stopSpin(2);
        }

        AutoStop.Mode stopMode = (as != null && as.isState()) ? as.getEffectiveAutoStopMode(GunType.REVOLVER_R8)
                : ((tb != null && tb.isState()) ? tb.getEffectiveAutoStopMode(GunType.REVOLVER_R8) : Settings.getInstance().getAutoStopType(GunType.REVOLVER_R8));
        boolean canStop = executor.canAutoStop(GunType.REVOLVER_R8)
                && stopMode != AutoStop.Mode.OFF
                && ((as != null && as.isState()) || (tb != null && tb.isState()));
        int afterTicks = canStop ? Settings.getInstance().getStopAfterTicks(GunType.REVOLVER_R8) : 0;

        if (afterTicks > 0) {
            executor.autoStop(afterTicks, stopMode);
        } else if (AutoStop.getInstance().isStop()) {
            AutoStop.getInstance().clear();
            if (mc.currentScreen == null) {
                KeyBindUtil.updateMovementKeys();
            }
        }
    }
}
