package ezdlc.modules.impl.legit;

import ezdlc.Initialization;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.countermine.trackers.gun.GunDetector;
import ezdlc.countermine.trackers.gun.GunType;
import ezdlc.events.api.EventHandler;
import ezdlc.events.api.EventManager;
import ezdlc.events.impl.DeathEvent;
import ezdlc.events.impl.GameLeftEvent;
import ezdlc.events.impl.KillEvent;
import ezdlc.events.impl.PostMovementEvent;
import ezdlc.events.impl.ShootEvent;
import ezdlc.events.impl.WorldChangeEvent;
import ezdlc.events.impl.WorldRenderEvent;
import ezdlc.modules.impl.misc.Settings;
import ezdlc.modules.impl.movement.AutoSprint;
import ezdlc.modules.impl.rage.autoshoot.AutoShoot;
import ezdlc.modules.impl.rage.BackTrack;
import ezdlc.countermine.trackers.EffectTracker;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.MultiSelectSetting;
import ezdlc.modules.module.setting.implement.RangeSetting;
import ezdlc.modules.module.setting.implement.SeparatorSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.screens.hud.DebugInfo;
import ezdlc.util.Instance;
import ezdlc.util.move.AutoStop;
import ezdlc.util.move.KeyBindUtil;
import ezdlc.util.move.MoveUtil;
import ezdlc.util.ray.Angle;
import ezdlc.util.ray.AngleConnection;
import ezdlc.util.ray.MathAngle;
import ezdlc.countermine.model.ModelHitbox;
import ezdlc.countermine.combat.PenetrationUtil;
import ezdlc.countermine.combat.ReactionTracker;
import ezdlc.modules.impl.rage.autoshoot.ShootExecutor;
import ezdlc.util.string.PlayerInteractionHelper;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.network.packet.c2s.play.ClientTickEndC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

@Getter
public final class TriggerBot extends ModuleStructure {
    public static TriggerBot getInstance() {
        return Instance.get(TriggerBot.class);
    }

    private final CMData cmData;
    private final ReactionTracker reactionTracker = new ReactionTracker();
    @Setter
    private long lastShootTime = 0;
    private long targetLostTime = 0;
    private boolean isSpraying = false;
    private CMPlayer lastTarget = null;

    private boolean isShooting = false;
    private boolean pendingSpray = false;
    private boolean pendingAutoStop = false;
    private int pendingBeforeTicks = 0;
    private int extraLegitStopTicks = 0;
    private int toShoot = 0;
    private int toUnScope = -1;
    private int unScopeSlot = -1;
    private boolean needUnScope = false;
    private boolean pendingUnScopeSwitch = false;
    private int syntheticTapTicks = 0;
    private long pendingStartTime = 0;
    private long pendingTimeoutMs = 0;

    BooleanSetting humanize = new BooleanSetting("Humanization", "Randomized reaction delays and intervals")
            .setValue(true);

    RangeSetting reactionDelayRange = new RangeSetting("Reaction Delay", "Reaction delay range (ms)")
            .range(0, 500)
            .rangeValues(70, 130);

    RangeSetting abortDelay = new RangeSetting("Abort Delay", "Random hold ticks before aborting block break")
            .range(0, 5)
            .rangeValues(1, 2);

    private static final double MAX_SPRAY_DISTANCE = 35.0;

    SliderSettings releaseDelay = new SliderSettings("Release Delay", "Delay before stopping spray when target lost (ms)")
            .setValue(60).range(0, 300);

    MultiSelectSetting hitboxes = new MultiSelectSetting("Hitboxes", "Target hitboxes to aim at")
            .value("Head", "Body", "Arms", "Legs")
            .selected("Head", "Body", "Arms", "Legs");

    SliderSettings hitboxExpand = new SliderSettings("Hitbox Expand", "Hitbox expansion tolerance in blocks")
            .setValue(0.04f).range(0.0f, 0.2f);

    SliderSettings gracePeriod = new SliderSettings("Grace Period", "Tolerance time (ms) to keep aim timer if cursor slips off briefly")
            .setValue(100).range(0, 300);

    BooleanSetting dynamicPoints = new BooleanSetting("Dynamic Points", "Aim points depend on weapon type")
            .setValue(false);

    BooleanSetting dynamicRange = new BooleanSetting("Dynamic Range", "Max distance depends on weapon type")
            .setValue(true);

    SliderSettings maxRange = new SliderSettings("Max Range", "Maximum shooting distance in blocks")
            .setValue(100).range(10, 200)
            .visible(() -> !dynamicRange.isValue());

    BooleanSetting checkSmoke = new BooleanSetting("Check Smoke", "Don't shoot if target is in smoke")
            .setValue(true);

    BooleanSetting checkFlash = new BooleanSetting("Check Flash", "Don't shoot while flashed")
            .setValue(true);

    BooleanSetting penetrationEnabled = new BooleanSetting("Wall Penetration", "Shoot through walls")
            .setValue(false);

    BooleanSetting autoStop = new BooleanSetting("Use AutoStop", "Stop movement before/during shooting (or wait for low speed if weapon AutoStop is Off)")
            .setValue(true);

    BooleanSetting autoScope = new BooleanSetting("Auto Scope", "Automatically scope on sniper rifles")
            .setValue(false);

    BooleanSetting autoUnScope = new BooleanSetting("Auto UnScope", "Automatically remove scope")
            .setValue(true)
            .visible(autoScope::isValue);

    public TriggerBot() {
        super("TriggerBot", "Automatically shoots when aiming at a target", ModuleCategory.LEGIT);
        settings(
                new SeparatorSetting("Main"),
                humanize, reactionDelayRange, abortDelay,
                new SeparatorSetting("Spray"),
                releaseDelay,
                new SeparatorSetting("Hitboxes"),
                hitboxes, hitboxExpand, gracePeriod,
                new SeparatorSetting("Other"),
                dynamicPoints, dynamicRange, maxRange,
                checkSmoke, checkFlash, penetrationEnabled, autoStop, autoScope, autoUnScope
        );

        cmData = Initialization.getInstance().getManager().getCmData();
    }

    private void clearState() {
        stopSpray();
        releaseSyntheticTap();
        resetTarget();
        cancelPendingShot();
        toUnScope = -1;
        unScopeSlot = -1;
        needUnScope = false;
        pendingUnScopeSwitch = false;
    }

    private boolean isInvalidGun(@Nullable GunType gun) {
        return gun != null && (gun.isOther() || gun.isKnife() || gun.isGrenade());
    }

    private boolean isScopeValid(@Nullable GunType gun) {
        if (gun != null && gun.isSniper() && Settings.getInstance().isOnlyInScope(gun)) {
            return Initialization.getInstance().getManager().getGunDetector().getScopeType().inScope()
                    || autoScope.isValue();
        }
        return true;
    }

    private boolean isMovingForStop() {
        if (mc.player == null) return false;
        if (MoveUtil.hasPlayerMovement() || MoveUtil.hasMovementKeyPressed()) return true;
        Vec3d vel = mc.player.getVelocity();
        return Math.hypot(vel.x, vel.z) > 0.015;
    }

    private boolean needsRotationSync(@Nullable GunType currentGun) {
        if (mc.player == null) return false;
        Angle silent = AngleConnection.INSTANCE.getCurrentAngle();
        float yaw = silent != null ? silent.getYaw() : mc.player.getYaw();
        float pitch = silent != null ? silent.getPitch() : mc.player.getPitch();
        Angle server = AngleConnection.INSTANCE.getSafeServerAngle();
        if (Math.abs(MathHelper.wrapDegrees(yaw - server.getYaw())) <= 0.02f
                && Math.abs(pitch - server.getPitch()) <= 0.02f) {
            return false;
        }
        return getTargetUnderCrosshair(currentGun, getLookVecForAngle(server.getYaw(), server.getPitch())) == null;
    }

    public boolean shouldSpray(@Nullable GunType gun, @Nullable CMPlayer target) {
        if (gun == null || !gun.isAutomatic()) return false;

        if (target != null && mc.player != null) {
            Vec3d targetPos = target.getLerpedPos();
            if (targetPos != null) {
                double dist = mc.player.getEyePos().distanceTo(targetPos);
                return !(dist > MAX_SPRAY_DISTANCE);
            }
        }
        return true;
    }

    private void updateVisibilityReaction(long now, @Nullable GunType currentGun) {
        double maxThickness = (penetrationEnabled.isValue() && currentGun != null)
                ? Settings.getInstance().getPenetrationThickness(currentGun)
                : 0.0;
        reactionTracker.update(
                cmData,
                now,
                checkSmoke.isValue(),
                (long) gracePeriod.getValue(),
                true,
                0L,
                reactionDelayRange.getMinInt(),
                reactionDelayRange.getMaxInt(),
                maxThickness
        );
    }

    private boolean isReactionReady(@Nullable CMPlayer target, long now) {
        return isReactionReady(target, now, 0L);
    }

    private boolean isReactionReady(@Nullable CMPlayer target, long now, long leadMs) {
        return reactionTracker.isReady(
                target,
                now,
                true,
                0L,
                reactionDelayRange.getMinInt(),
                reactionDelayRange.getMaxInt(),
                leadMs
        );
    }

    @Override
    public void deactivate() {
        clearState();
        reactionTracker.clear();
        if (mc.options != null) {
            KeyBindUtil.setInputPressed(mc.options.attackKey);
        }
        Initialization.getInstance().getManager().getShootExecutor().resetRevolver();
    }

    @EventHandler
    public void on(GameLeftEvent e) {
        clearState();
        reactionTracker.clear();
    }

    @EventHandler
    public void on(WorldChangeEvent e) {
        clearState();
        reactionTracker.clear();
    }

    @EventHandler
    public void on(DeathEvent e) {
        clearState();
        reactionTracker.clear();
    }

    @EventHandler
    public void on(KillEvent e) {
        if (!isState()) return;

        reactionTracker.remove(e.target().getUuid());
        if (lastTarget != null && e.target().getUuid().equals(lastTarget.getUuid())) {
            stopSpray();
            resetTarget();
        }
    }

    private float getEffectiveRange(@Nullable GunType gun) {
        float range = dynamicRange.isValue()
                ? Settings.getInstance().getRange(gun)
                : (float) maxRange.getValue();
        if (gun == GunType.ZEUS_X27) {
            float zeusRange = Settings.getInstance().getRange(GunType.ZEUS_X27);
            if (zeusRange > 0.0f) {
                return range > 0.0f ? Math.min(range, zeusRange) : zeusRange;
            }
        }
        return range;
    }

    public boolean canShootInAir(@Nullable GunType gun) {
        if (mc.player == null || mc.player.isOnGround() || gun == GunType.ZEUS_X27) {
            return true;
        }
        Settings s = Settings.getInstance();
        if (s.isOnlyOnGround(gun)) {
            return false;
        }
        if (Initialization.getInstance().getManager().getServerManager().isBigCraft()) {
            return Math.abs(mc.player.getVelocity().y) <= 0.085;
        }
        return true;
    }

    @EventHandler
    public void on(WorldRenderEvent e) {
        if (mc.player == null || mc.world == null || mc.currentScreen != null
                || mc.player.getGameMode() == GameMode.SPECTATOR
                || !cmData.isHasBullets()
                || !cmData.isAnyEnemyAlive()
                || (checkFlash.isValue() && EffectTracker.getInstance() != null && EffectTracker.getInstance().isFlashed())) {
            clearState();
            return;
        }

        GunDetector gunDetector = Initialization.getInstance().getManager().getGunDetector();
        GunType currentGun = gunDetector.getCurrentGun();

        if (isInvalidGun(currentGun) || gunDetector.isSwitchDelayActive(1000L)) {
            clearState();
            return;
        }

        long now = System.currentTimeMillis();
        updateVisibilityReaction(now, currentGun);

        if (isSpraying) {
            if (!cmData.isHasBullets() || !cmData.isAnyEnemyAlive()
                    || !isScopeValid(currentGun)
                    || !canShootInAir(currentGun)
                    || (currentGun != null && !shouldSpray(currentGun, lastTarget))) {
                stopSpray();
                resetTarget();
                return;
            }

            CMPlayer target = getTargetUnderCrosshair(currentGun);
            if (target != null && target.isAlive() && !target.isTeammate()) {
                lastTarget = target;
                targetLostTime = 0;
            } else {
                if (lastTarget == null || !lastTarget.isAlive() || lastTarget.isTeammate()) {
                    stopSpray();
                    resetTarget();
                    return;
                }
                if (targetLostTime == 0) {
                    targetLostTime = now;
                }
                if (now - targetLostTime >= (long) releaseDelay.getValue()) {
                    stopSpray();
                    resetTarget();
                    return;
                }
            }

            AutoStop.Mode stopMode = getEffectiveAutoStopMode(currentGun);
            if (isMovingForStop() && mc.player.isOnGround() && stopMode != AutoStop.Mode.OFF) {
                AutoStop.getInstance().setSprayStopping(true, stopMode, Settings.getInstance().getPartialSpeed(currentGun));
            } else if ((!mc.player.isOnGround() || stopMode == AutoStop.Mode.OFF) && AutoStop.getInstance().isStop()) {
                AutoStop.getInstance().setSprayStopping(false);
            }
            lastShootTime = now;
            return;
        }

        if (currentGun == GunType.REVOLVER_R8) {
            cancelPendingShot();
            return;
        }

        CMPlayer target = getTargetUnderCrosshair(currentGun);

        if (isShooting) {
            if (target != null && target.isAlive() && !target.isTeammate()) {
                targetLostTime = 0;
                lastTarget = target;
            }
            if (pendingTimeoutMs > 0 && now - pendingStartTime > pendingTimeoutMs) {
                cancelPendingShot();
            }
            return;
        }

        if (target == null) {
            handleTargetLost();
            return;
        }

        targetLostTime = 0;
        lastTarget = target;

        if (!isScopeValid(currentGun) || !canShootInAir(currentGun)) {
            cancelPendingShot();
            return;
        }

        AutoStop.Mode stopMode = getEffectiveAutoStopMode(currentGun);
        int beforeTicks = Settings.getInstance().getStopBeforeTicks(currentGun);
        boolean needStopWait = isMovingForStop() && mc.player.isOnGround() && stopMode != AutoStop.Mode.OFF && beforeTicks > 0;
        long leadMs = needStopWait ? beforeTicks * 50L : 0L;

        if (!isReactionReady(target, now, leadMs)) return;
        long elapsed = reactionTracker.getElapsed(target, now);

        boolean needRotSync = needsRotationSync(currentGun);
        boolean needAutoScope = autoScope.isValue() && currentGun != null && currentGun.isSniper()
                && !Initialization.getInstance().getManager().getGunDetector().getScopeType().inScope();
        boolean canSpray = shouldSpray(currentGun, target);

        if (canSpray) {
            if (needStopWait || needRotSync || needAutoScope) {
                queuePendingShot(true, needStopWait, stopMode, currentGun, beforeTicks, now);
            } else {
                startSprayNow(currentGun, target, now);
            }
            return;
        }

        long gunDelay = Settings.getInstance().getDelay(currentGun);
        if (humanize.isValue() && gunDelay > 20) {
            gunDelay += (long) ((Math.random() * 14.0) - 7.0);
        }

        if (now - lastShootTime < gunDelay) return;

        if (needStopWait || needRotSync || needAutoScope) {
            queuePendingShot(false, needStopWait, stopMode, currentGun, beforeTicks, now);
        } else {
            performTriggerShootTap(elapsed, currentGun);
        }
    }

    private void queuePendingShot(boolean spray, boolean withAutoStop, AutoStop.Mode stopMode, @Nullable GunType currentGun, int beforeTicks, long now) {
        if (autoScope.isValue() && currentGun != null && currentGun.isSniper()
                && !Initialization.getInstance().getManager().getGunDetector().getScopeType().inScope()
                && mc.player != null && mc.player.networkHandler != null) {
            Angle silent = AngleConnection.INSTANCE.getCurrentAngle();
            float scopeYaw = silent != null ? silent.getYaw() : mc.player.getYaw();
            float scopePitch = silent != null ? silent.getPitch() : mc.player.getPitch();
            mc.player.networkHandler.sendPacket(new PlayerInteractItemC2SPacket(Hand.MAIN_HAND, 0, scopeYaw, scopePitch));
        }
        if (withAutoStop) {
            AutoStop.getInstance().stop(beforeTicks + 1, stopMode, Settings.getInstance().getPartialSpeed(currentGun));
            sendStopPacket();
        }
        isShooting = true;
        pendingSpray = spray;
        pendingAutoStop = withAutoStop;
        pendingBeforeTicks = beforeTicks;
        extraLegitStopTicks = 0;
        toShoot = withAutoStop ? beforeTicks : 1;
        pendingStartTime = now;
        pendingTimeoutMs = Math.max(toShoot, 1) * 100L + 350L;
    }

    private void startSprayNow(@Nullable GunType currentGun, CMPlayer target, long now) {
        cancelPendingShot();
        isSpraying = true;
        lastTarget = target;
        targetLostTime = 0;
        if (mc.options != null) {
            mc.options.attackKey.setPressed(true);
            net.minecraft.client.option.KeyBinding.onKeyPressed(KeyBindUtil.getBoundKey(mc.options.attackKey));
        }
        AutoStop.Mode stopMode = getEffectiveAutoStopMode(currentGun);
        if (isMovingForStop() && mc.player != null && mc.player.isOnGround() && stopMode != AutoStop.Mode.OFF) {
            AutoStop.getInstance().setSprayStopping(true, stopMode, Settings.getInstance().getPartialSpeed(currentGun));
            sendStopPacket();
        }
        lastShootTime = now;
    }

    @EventHandler
    public void on(PostMovementEvent e) {
        handleSyntheticTap();
        handleUnScope();
        if (!isState() || !isShooting) return;

        if (mc.player == null || mc.world == null || mc.currentScreen != null
                || mc.player.getGameMode() == GameMode.SPECTATOR
                || !cmData.isHasBullets()
                || !cmData.isAnyEnemyAlive()
                || (checkFlash.isValue() && EffectTracker.getInstance() != null && EffectTracker.getInstance().isFlashed())) {
            clearState();
            return;
        }

        GunDetector gunDetector = Initialization.getInstance().getManager().getGunDetector();
        GunType currentGun = gunDetector.getCurrentGun();
        if (currentGun == GunType.REVOLVER_R8 || isInvalidGun(currentGun) || gunDetector.isSwitchDelayActive(1000L)
                || !isScopeValid(currentGun) || !canShootInAir(currentGun)) {
            cancelPendingShot();
            return;
        }

        if (lastTarget != null && (!lastTarget.isAlive() || lastTarget.isTeammate())) {
            cancelPendingShot();
            resetTarget();
            return;
        }

        if (toShoot > 1) {
            toShoot--;
            AutoStop.Mode stopMode = getEffectiveAutoStopMode(currentGun);
            if (pendingAutoStop && isMovingForStop() && mc.player.isOnGround() && stopMode != AutoStop.Mode.OFF) {
                AutoStop.getInstance().stop(2, stopMode, Settings.getInstance().getPartialSpeed(currentGun));
                sendStopPacket();
            }
            return;
        }

        CMPlayer verifiedTarget = getTargetUnderCrosshair(currentGun);
        if (verifiedTarget == null || !verifiedTarget.isAlive() || verifiedTarget.isTeammate()) {
            cancelPendingShot();
            return;
        }

        long now = System.currentTimeMillis();
        lastTarget = verifiedTarget;
        targetLostTime = 0;

        if (!isReactionReady(verifiedTarget, now)) {
            AutoStop.Mode stopMode = getEffectiveAutoStopMode(currentGun);
            if (pendingAutoStop && isMovingForStop() && mc.player.isOnGround() && stopMode != AutoStop.Mode.OFF) {
                AutoStop.getInstance().stop(2, stopMode, Settings.getInstance().getPartialSpeed(currentGun));
                sendStopPacket();
            }
            return;
        }

        AutoStop.Mode legitMode = getEffectiveAutoStopMode(currentGun);
        if (pendingAutoStop && pendingBeforeTicks > 0 && legitMode == AutoStop.Mode.LEGIT
                && extraLegitStopTicks < 2 && mc.player.isOnGround() && !AutoStop.getInstance().isLegitSettled()) {
            extraLegitStopTicks++;
            AutoStop.getInstance().stop(2, legitMode, Settings.getInstance().getPartialSpeed(currentGun));
            sendStopPacket();
            return;
        }

        if (pendingSpray && shouldSpray(currentGun, verifiedTarget)) {
            startSprayNow(currentGun, verifiedTarget, now);
            return;
        }

        long elapsed = reactionTracker.getElapsed(verifiedTarget, now);
        performTriggerShootTap(elapsed, currentGun);
    }

    private void performTriggerShootTap(long elapsed, @Nullable GunType currentGun) {
        isShooting = false;
        pendingSpray = false;
        pendingAutoStop = false;
        pendingBeforeTicks = 0;
        extraLegitStopTicks = 0;
        toShoot = 0;
        pendingStartTime = 0;
        pendingTimeoutMs = 0;

        if (mc.player == null || mc.world == null
                || mc.player.getGameMode() == GameMode.SPECTATOR
                || !cmData.isHasBullets()
                || !cmData.isAnyEnemyAlive()) {
            return;
        }

        lastShootTime = System.currentTimeMillis();
        shoot();

        if (currentGun != null && currentGun.isSniper()
                && currentGun != GunType.SCAR_20 && currentGun != GunType.G3SG1
                && autoScope.isValue() && autoUnScope.isValue()) {
            unScopeSlot = currentGun.isPistol() ? 1 : 0;
            pendingUnScopeSwitch = true;
            toUnScope = ThreadLocalRandom.current().nextInt(6, 10);
            needUnScope = true;
        }

        AutoStop.Mode stopMode = getEffectiveAutoStopMode(currentGun);
        int afterTicks = Settings.getInstance().getStopAfterTicks(currentGun);
        if ((isMovingForStop() || AutoStop.getInstance().isStop()) && mc.player.isOnGround() && stopMode != AutoStop.Mode.OFF && afterTicks > 0) {
            AutoStop.getInstance().stop(afterTicks, stopMode, Settings.getInstance().getPartialSpeed(currentGun));
        } else if ((stopMode == AutoStop.Mode.LEGIT || stopMode == AutoStop.Mode.LEGIT_PARTIAL) && AutoStop.getInstance().isStop()) {
            AutoStop.getInstance().clear();
        }

        DebugInfo.getInstance().info("TriggerBot - Shoot for " + elapsed + " ms.", 2000);
    }

    private void handleUnScope() {
        if (!needUnScope || pendingUnScopeSwitch || --toUnScope > 0 || unScopeSlot == -1 || mc.player == null) return;
        mc.player.getInventory().setSelectedSlot(unScopeSlot);
        needUnScope = false;
        toUnScope = -1;
        unScopeSlot = -1;
        PlayerInteractionHelper.interactItem(Hand.MAIN_HAND, AngleConnection.INSTANCE.getRotation());
    }

    public AutoStop.Mode getEffectiveAutoStopMode(@Nullable GunType gun) {
        if (!autoStop.isValue()) return AutoStop.Mode.OFF;
        AutoStop.Mode mode = Settings.getInstance().getAutoStopType(gun);
        if (mode == AutoStop.Mode.LEGIT && mc.player != null && mc.player.isSneaking()) {
            return AutoStop.Mode.OFF;
        }
        return mode;
    }

    private void sendStopPacket() {
        if (mc.player == null) return;

        if (mc.player.isSprinting()) {
            mc.player.setSprinting(false);
            PlayerInteractionHelper.sendPacketWithOutEvent(
                    new ClientCommandC2SPacket(mc.player, ClientCommandC2SPacket.Mode.STOP_SPRINTING)
            );
            AutoSprint autoSprint = AutoSprint.getInstance();
            if (autoSprint != null) {
                autoSprint.resetServerState();
            }
        }

        if (Initialization.getInstance().getManager().getServerManager().isBigCraft()) {
            return;
        }

        boolean hasSilent = AngleConnection.INSTANCE.getCurrentAngle() != null;
        Angle angle = hasSilent ? AngleConnection.INSTANCE.getCurrentAngle() : MathAngle.cameraAngle();
        Angle ref = hasSilent ? AngleConnection.INSTANCE.getSafeServerAngle() : MathAngle.cameraAngle();
        Angle adj = Angle.adjustSensitivity(angle.getYaw(), angle.getPitch(), ref.getYaw(), ref.getPitch());
        AngleConnection.INSTANCE.updateServerAngle(adj.getYaw(), adj.getPitch());

        PlayerInteractionHelper.sendPacketWithOutEvent(
                new PlayerMoveC2SPacket.Full(
                        mc.player.getEntityPos(),
                        adj.getYaw(), adj.getPitch(),
                        mc.player.isOnGround(),
                        mc.player.horizontalCollision
                )
        );
        PlayerInteractionHelper.sendPacketWithOutEvent(ClientTickEndC2SPacket.INSTANCE);
    }

    private void cancelPendingShot() {
        boolean releaseAutoStop = pendingAutoStop && !isSpraying;
        isShooting = false;
        pendingSpray = false;
        pendingAutoStop = false;
        pendingBeforeTicks = 0;
        extraLegitStopTicks = 0;
        toShoot = 0;
        pendingStartTime = 0;
        pendingTimeoutMs = 0;
        if (releaseAutoStop && AutoStop.getInstance().isStop()) {
            AutoShoot as = AutoShoot.getInstance();
            ShootExecutor su = Initialization.getInstance().getManager().getShootExecutor();
            if (as == null || !as.isState() || su == null || !su.isShooting) {
                AutoStop.getInstance().clear();
                if (mc.currentScreen == null) {
                    KeyBindUtil.updateMovementKeys();
                }
            }
        }
    }

    private void handleTargetLost() {
        if (isSpraying) {
            stopSpray();
            resetTarget();
            return;
        }
        long now = System.currentTimeMillis();
        if (targetLostTime == 0) {
            targetLostTime = now;
        }
        long grace = (long) gracePeriod.getValue();
        if (now - targetLostTime >= grace) {
            resetTarget();
        }
    }

    private void stopSpray() {
        if (isSpraying && mc.options != null) {
            if (mc.currentScreen == null) {
                KeyBindUtil.setInputPressed(mc.options.attackKey);
            } else {
                mc.options.attackKey.setPressed(false);
            }
        }
        isSpraying = false;
        targetLostTime = 0;
        if (AutoStop.getInstance().isStop()) {
            AutoStop.getInstance().setSprayStopping(false);
            if (mc.currentScreen == null) {
                KeyBindUtil.updateMovementKeys();
            }
        }
    }

    public boolean isSyntheticTapActive() {
        return syntheticTapTicks > 0;
    }

    public int sampleAbortDelayTicks() {
        int minT = Math.max(0, abortDelay.getMinInt());
        int maxT = Math.max(minT, abortDelay.getMaxInt());
        return minT >= maxT ? minT : ThreadLocalRandom.current().nextInt(minT, maxT + 1);
    }

    private void shoot() {
        if (mc.player == null || mc.options == null) return;
        Initialization.getInstance().getManager().getGunDetector().preShoot();

        Angle angle = AngleConnection.INSTANCE.getCurrentAngle();
        float yaw = angle != null ? angle.getYaw() : mc.player.getYaw();
        float pitch = angle != null ? angle.getPitch() : mc.player.getPitch();

        int abortTicks = sampleAbortDelayTicks();
        if (abortTicks <= 0) {
            if (!isSpraying) {
                if (mc.currentScreen == null) {
                    KeyBindUtil.setInputPressed(mc.options.attackKey);
                } else {
                    mc.options.attackKey.setPressed(false);
                }
            }
            KeyBinding.onKeyPressed(KeyBindUtil.getBoundKey(mc.options.attackKey));
            syntheticTapTicks = 1;
        } else {
            mc.options.attackKey.setPressed(true);
            KeyBinding.onKeyPressed(KeyBindUtil.getBoundKey(mc.options.attackKey));
            syntheticTapTicks = abortTicks;
        }

        EventManager.callEvent(new ShootEvent(yaw, pitch));
    }

    private void handleSyntheticTap() {
        if (syntheticTapTicks <= 0 || --syntheticTapTicks > 0) return;
        releaseSyntheticTap();
    }

    private void releaseSyntheticTap() {
        syntheticTapTicks = 0;
        if (!isSpraying && mc.options != null) {
            if (mc.currentScreen == null) {
                KeyBindUtil.setInputPressed(mc.options.attackKey);
            } else {
                mc.options.attackKey.setPressed(false);
            }
        }
        if (pendingUnScopeSwitch) {
            pendingUnScopeSwitch = false;
            if (mc.player != null && needUnScope) {
                mc.player.getInventory().setSelectedSlot(2);
            }
        }
    }

    private void resetTarget() {
        lastTarget = null;
        cancelPendingShot();
    }

    private boolean hasLineOfSight(Vec3d start, Vec3d end, double maxThickness) {
        if (mc.world == null) return false;
        double limit = Math.max(0.0, maxThickness);
        return PenetrationUtil.getThicknessFast(start, end, limit) <= limit;
    }

    private Vec3d getLookVecForAngle(float yaw, float pitch) {
        NoRecoil nr = NoRecoil.getInstance();
        if (nr != null && nr.isState() && nr.isControlling() && NoRecoil.shouldWork()) {
            yaw = MathHelper.wrapDegrees(yaw + nr.getTotalRecoilYaw());
            pitch = MathHelper.clamp(pitch + nr.getTotalRecoilPitch(), -90.0f, 90.0f);
        }
        return Vec3d.fromPolar(pitch, yaw).normalize();
    }

    private Vec3d getEffectiveLookVec() {
        Angle current = AngleConnection.INSTANCE.getCurrentAngle();
        float yaw = current != null ? current.getYaw() : mc.player.getYaw();
        float pitch = current != null ? current.getPitch() : mc.player.getPitch();
        return getLookVecForAngle(yaw, pitch);
    }

    private CMPlayer getTargetUnderCrosshair(@Nullable GunType currentGun) {
        if (mc.player == null || mc.world == null || cmData.getPlayers().isEmpty()) return null;
        return getTargetUnderCrosshair(currentGun, getEffectiveLookVec());
    }

    private CMPlayer getTargetUnderCrosshair(@Nullable GunType currentGun, Vec3d lookVec) {
        if (mc.player == null || mc.world == null || cmData.getPlayers().isEmpty() || lookVec == null) return null;

        Vec3d eyePos = mc.player.getEyePos();

        float effectiveRange = getEffectiveRange(currentGun);
        double maxDistVal = effectiveRange > 0 ? effectiveRange : 100.0;
        Vec3d rayEnd = eyePos.add(lookVec.multiply(maxDistVal));

        Set<String> enabledPoints = getEnabledPoints();
        Settings s = Settings.getInstance();
        double maxThickness = penetrationEnabled.isValue() ? s.getPenetrationThickness(currentGun) : 0.0;
        double exp = hitboxExpand.getValue();

        CMPlayer closestTarget = null;
        double closestHitDist = maxDistVal;
        double closestTeammateDist = maxDistVal;

        BackTrack bt = BackTrack.getInstance();
        boolean btActive = bt != null && bt.isState() && bt.getEffectiveServerDelayMs() > 0L;

        for (CMPlayer player : cmData.getPlayers()) {
            if (player == null || !player.isAlive()) continue;

            if (player.isTeammate()) {
                Vec3d mateHit = raycastTeammate(player, eyePos, rayEnd);
                if (mateHit != null) {
                    double dist = eyePos.distanceTo(mateHit);
                    if (dist < closestTeammateDist) {
                        closestTeammateDist = dist;
                    }
                }
                continue;
            }

            if (checkSmoke.isValue() && EffectTracker.getInstance() != null && EffectTracker.getInstance().isEntityInSmoke(player)) continue;

            Vec3d lerpedPos = player.getLerpedPos();
            BackTrack.InterpolatedSnapshot snap = btActive ? bt.getInterpolatedSnapshot(player) : null;
            Vec3d checkPos = snap != null && snap.pos() != null ? snap.pos() : lerpedPos;
            if (checkPos == null) continue;

            double distToPlayer = eyePos.distanceTo(checkPos);
            if (effectiveRange > 0 && distToPlayer > effectiveRange + 2.0) continue;

            Vec3d hitPoint = raycastPlayer(player, snap, eyePos, rayEnd, enabledPoints, exp);
            if (hitPoint != null) {
                double distToHit = eyePos.distanceTo(hitPoint);
                if (distToHit < closestHitDist && (effectiveRange <= 0 || distToHit <= effectiveRange)) {
                    if (hasLineOfSight(eyePos, hitPoint, maxThickness)) {
                        closestHitDist = distToHit;
                        closestTarget = player;
                    }
                }
            }
        }

        if (closestTarget != null && closestTeammateDist < closestHitDist) {
            return null;
        }

        return closestTarget;
    }

    private @Nullable Vec3d raycastTeammate(CMPlayer player, Vec3d eyePos, Vec3d rayEnd) {
        Vec3d bestHit = null;
        double bestDistSq = Double.MAX_VALUE;

        List<ModelHitbox> dynamicBoxes = player.getHitboxes(true);
        if (dynamicBoxes != null && !dynamicBoxes.isEmpty()) {
            for (ModelHitbox hb : dynamicBoxes) {
                if (hb == null) continue;
                Optional<Vec3d> hitOpt = hb.raycast(eyePos, rayEnd, 0.0);
                if (hitOpt.isPresent()) {
                    Vec3d hit = hitOpt.get();
                    double distSq = eyePos.squaredDistanceTo(hit);
                    if (distSq < bestDistSq) {
                        bestDistSq = distSq;
                        bestHit = hit;
                    }
                }
            }
            return bestHit;
        }

        Box fullBox = player.getLerpedFullBodyBox();
        if (fullBox != null) {
            return fullBox.raycast(eyePos, rayEnd).orElse(null);
        }
        return null;
    }

    private @Nullable Vec3d raycastPlayer(CMPlayer player, @Nullable BackTrack.InterpolatedSnapshot snap,
                                          Vec3d eyePos, Vec3d rayEnd, Set<String> enabledPoints, double expand) {
        if (snap != null) {
            if (snap.hitboxes() != null && !snap.hitboxes().isEmpty()) {
                Vec3d off = snap.hitboxOffset() != null ? snap.hitboxOffset() : Vec3d.ZERO;
                Vec3d localStart = eyePos.subtract(off);
                Vec3d localEnd = rayEnd.subtract(off);
                Vec3d bestHit = null;
                double bestDistSq = Double.MAX_VALUE;
                boolean foundType = false;

                for (ModelHitbox hb : snap.hitboxes()) {
                    if (hb == null || !enabledPoints.contains(hb.getHitboxType())) continue;
                    foundType = true;
                    Optional<Vec3d> hitOpt = hb.raycast(localStart, localEnd, expand);
                    if (hitOpt.isPresent()) {
                        Vec3d hit = hitOpt.get().add(off);
                        double distSq = eyePos.squaredDistanceTo(hit);
                        if (distSq < bestDistSq) {
                            bestDistSq = distSq;
                            bestHit = hit;
                        }
                    }
                }
                if (foundType) {
                    return bestHit;
                }
            }
            Vec3d snapFallback = raycastBoxes(
                    enabledPoints.contains("Head") ? snap.headBox() : null,
                    enabledPoints.contains("Body") ? snap.bodyBox() : null,
                    null,
                    null,
                    eyePos,
                    rayEnd,
                    expand
            );
            if (snapFallback != null || snap.headBox() != null || snap.bodyBox() != null) {
                return snapFallback;
            }
        }

        List<ModelHitbox> dynamicBoxes = player.getHitboxes(true);
        if (dynamicBoxes == null || dynamicBoxes.isEmpty()) {
            dynamicBoxes = ezdlc.countermine.model.ModelHitboxCalculator.calculateHitboxes(player, PenetrationUtil.ALL_POINTS, true);
        }
        if (dynamicBoxes != null && !dynamicBoxes.isEmpty()) {
            Vec3d bestHit = null;
            double bestDistSq = Double.MAX_VALUE;

            for (ModelHitbox hb : dynamicBoxes) {
                if (hb == null || !enabledPoints.contains(hb.getHitboxType())) continue;
                Optional<Vec3d> hitOpt = hb.raycast(eyePos, rayEnd, expand);
                if (hitOpt.isPresent()) {
                    Vec3d hit = hitOpt.get();
                    double distSq = eyePos.squaredDistanceTo(hit);
                    if (distSq < bestDistSq) {
                        bestDistSq = distSq;
                        bestHit = hit;
                    }
                }
            }
            return bestHit;
        }

        return null;
    }

    private @Nullable Vec3d raycastBoxes(@Nullable Box headBox, @Nullable Box bodyBox, @Nullable Box armsBox, @Nullable Box legsBox,
                                         Vec3d eyePos, Vec3d rayEnd, double expand) {
        Vec3d bestHit = null;
        double bestDistSq = Double.MAX_VALUE;

        Box[] boxes = {headBox, bodyBox, armsBox, legsBox};
        for (Box box : boxes) {
            if (box == null) continue;
            Box targetBox = expand > 0.0 ? box.expand(expand) : box;
            Optional<Vec3d> hitOpt = targetBox.raycast(eyePos, rayEnd);
            if (hitOpt.isPresent()) {
                Vec3d hit = hitOpt.get();
                double distSq = eyePos.squaredDistanceTo(hit);
                if (distSq < bestDistSq) {
                    bestDistSq = distSq;
                    bestHit = hit;
                }
            }
        }
        return bestHit;
    }

    private Set<String> getEnabledPoints() {
        if (!dynamicPoints.isValue()) {
            return hitboxes.getSelectedAsSet();
        }
        GunType currentGun = Initialization.getInstance()
                .getManager()
                .getGunDetector()
                .getCurrentGun();
        return Settings.getInstance().getRayPoints(currentGun);
    }

    public CMPlayer getRevolverTarget() {
        if (!isState() || mc.player == null || mc.world == null || mc.currentScreen != null
                || mc.player.getGameMode() == GameMode.SPECTATOR
                || !cmData.isHasBullets()
                || !cmData.isAnyEnemyAlive()) {
            return null;
        }
        GunDetector gd = Initialization.getInstance().getManager().getGunDetector();
        GunType gun = gd.getCurrentGun();
        if (gun != GunType.REVOLVER_R8 || gd.isSwitchDelayActive(1000L)
                || !isScopeValid(gun) || !canShootInAir(gun)) {
            return null;
        }

        long now = System.currentTimeMillis();
        updateVisibilityReaction(now, gun);
        CMPlayer target = getTargetUnderCrosshair(gun);
        if (target != null && target.isAlive() && !target.isTeammate()) {
            targetLostTime = 0;
            lastTarget = target;
            return isReactionReady(target, now) ? target : null;
        }

        resetTarget();
        return null;
    }

    public boolean canContinueRevolverCocking(@Nullable CMPlayer cockingTarget) {
        if (!isState() || mc.player == null || mc.world == null || mc.currentScreen != null
                || mc.player.getGameMode() == GameMode.SPECTATOR
                || !cmData.isHasBullets()
                || !cmData.isAnyEnemyAlive()
                || cockingTarget == null || !cockingTarget.isAlive() || cockingTarget.isTeammate()) {
            return false;
        }
        GunDetector gd = Initialization.getInstance().getManager().getGunDetector();
        GunType gun = gd.getCurrentGun();
        if (gun != GunType.REVOLVER_R8 || gd.isSwitchDelayActive(1000L)
                || !isScopeValid(gun) || !canShootInAir(gun)) {
            return false;
        }

        long now = System.currentTimeMillis();
        CMPlayer target = getTargetUnderCrosshair(gun);
        if (target != null && target.isAlive() && !target.isTeammate()) {
            targetLostTime = 0;
            lastTarget = target;
            return true;
        }

        if (targetLostTime == 0) {
            targetLostTime = now;
        }
        if (now - targetLostTime < (long) gracePeriod.getValue()) {
            return true;
        }

        resetTarget();
        return false;
    }

    public boolean canFireRevolverNow() {
        if (!isState() || mc.player == null || mc.world == null || mc.currentScreen != null
                || mc.player.getGameMode() == GameMode.SPECTATOR
                || !cmData.isHasBullets()
                || !cmData.isAnyEnemyAlive()) {
            return false;
        }
        GunDetector gd = Initialization.getInstance().getManager().getGunDetector();
        GunType gun = gd.getCurrentGun();
        if (gun != GunType.REVOLVER_R8 || gd.isSwitchDelayActive(1000L)
                || !isScopeValid(gun) || !canShootInAir(gun)) {
            return false;
        }
        CMPlayer target = getTargetUnderCrosshair(gun);
        return target != null && target.isAlive() && !target.isTeammate();
    }
}