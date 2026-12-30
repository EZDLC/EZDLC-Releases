package ezdlc.modules.impl.rage.autoshoot;

import ezdlc.Initialization;
import ezdlc.countermine.combat.ReactionTracker;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.countermine.trackers.EffectTracker;
import ezdlc.countermine.trackers.gun.GunDetector;
import ezdlc.countermine.trackers.gun.GunType;
import ezdlc.events.api.EventHandler;
import ezdlc.events.api.types.Priority;
import ezdlc.events.impl.*;
import ezdlc.manager.Manager;
import ezdlc.modules.impl.legit.TriggerBot;
import ezdlc.modules.impl.misc.Settings;
import ezdlc.modules.impl.rage.AntiAim;
import ezdlc.modules.impl.rage.BackTrack;
import ezdlc.modules.impl.rage.autoshoot.rotations.StrikeRotationManager;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.*;
import ezdlc.screens.hud.DebugInfo;
import ezdlc.util.Instance;
import ezdlc.util.move.AutoStop;
import ezdlc.util.move.KeyBindUtil;
import ezdlc.util.move.MoveUtil;
import ezdlc.util.render.FovHelper;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

@Getter
public final class AutoShoot extends ModuleStructure {
    public static AutoShoot getInstance() {
        return Instance.get(AutoShoot.class);
    }

    private static final long FAR_TAP_MIN_DELAY_MS = 100L;
    private static final long FAR_TAP_MAX_DELAY_MS = 150L;

    private final CMData cmData;
    private final FovHelper fovHelper = new FovHelper();
    private final ReactionTracker reactionTracker = new ReactionTracker();
    private final TargetSelector TargetSelector;

    public CMPlayer potentialTarget = null;
    public CMPlayer currentTarget = null;
    @Setter
    private long lastShootTime = 0;
    private long lastKillTime = 0;
    private long lastHitTime = 0;

    private long waitDelay = 0;
    private long toWait = 0;
    private boolean isKillDelayActive = false;
    private boolean isSpraying = false;
    private boolean sprayAutoStopping = false;
    private long sprayStopStartTime = 0;
    private int sprayStopStartTick = 0;
    @Setter
    private boolean manualShootPending = false;
    private long manualShootStartTime = 0;
    private long currentTapDelay = 125L;

    SelectSetting rotationMode = new SelectSetting("Rotation Mode", "How to aim on the player")
            .value("Instant", "Smooth", "Neural")
            .selected("Instant");

    SelectSetting mlSource = new SelectSetting("ML Source", "Neural model or recorded dataset playback")
            .value("Auto", "Model", "Dataset")
            .selected("Auto")
            .visible(() -> rotationMode.isSelected("Neural"));

    SliderSettings mlSpeed = new SliderSettings("ML Speed", "Urgency bias (1.00 = pure recorded model)")
            .setValue(1.0F)
            .range(0.5F, 1.5F)
            .visible(() -> rotationMode.isSelected("Neural"));

    SliderSettings mlVariance = new SliderSettings("ML Variance", "Sampling temperature (1.00 = pure recorded spread)")
            .setValue(1.0F)
            .range(0.35F, 1.4F)
            .visible(() -> rotationMode.isSelected("Neural"));

    BooleanSetting mlReaction = new BooleanSetting("ML Reaction", "Use reaction distribution from trained neural profile")
            .setValue(true)
            .visible(() -> rotationMode.isSelected("Neural"));

    BooleanSetting silentAim = new BooleanSetting("Silent Aim", "Don't change camera rotation")
            .setValue(true);

    SliderSettings holdTicks = new SliderSettings("Hold Ticks", "Ticks to hold rotation after shooting")
            .setValue(3)
            .range(1, 10)
            .visible(() -> silentAim.isValue());

    SliderSettings smoothSpeed = new SliderSettings("Speed", "Speed of smooth aiming")
            .setValue(0.24F)
            .range(0.05F, 1.0F)
            .visible(() -> rotationMode.isSelected("Smooth"));

    SliderSettings smoothCenterStrength = new SliderSettings("Center Strength", "How strongly crosshair is pulled to the aim point")
            .setValue(0.78F)
            .range(0.0F, 1.0F)
            .visible(() -> rotationMode.isSelected("Smooth") && !silentAim.isValue());

    BooleanSetting smoothHumanize = new BooleanSetting("Humanization", "Add natural human-like noise to rotation")
            .setValue(true)
            .visible(() -> rotationMode.isSelected("Smooth"));

    SliderSettings smoothCurveArc = new SliderSettings("Curve Arc", "Trajectory curvature intensity")
            .setValue(0.15F)
            .range(0.0F, 0.50F)
            .visible(() -> rotationMode.isSelected("Smooth") && smoothHumanize.isValue());

    BooleanSetting smoothCurveEasing = new BooleanSetting("Curve Easing", "Smooth acceleration and deceleration")
            .setValue(true)
            .visible(() -> rotationMode.isSelected("Smooth") && smoothHumanize.isValue());

    SliderSettings smoothSpeedVariance = new SliderSettings("Speed Variance", "Random speed fluctuations")
            .setValue(0.09F)
            .range(0.0F, 0.25F)
            .visible(() -> rotationMode.isSelected("Smooth") && smoothHumanize.isValue());

    SliderSettings smoothJitter = new SliderSettings("Micro-Jitter", "Natural hand tremor intensity")
            .setValue(0.10F)
            .range(0.0F, 0.30F)
            .visible(() -> rotationMode.isSelected("Smooth") && smoothHumanize.isValue());

    SliderSettings smoothDrift = new SliderSettings("Drift", "Slow organic hand drift")
            .setValue(0.06F)
            .range(0.0F, 0.20F)
            .visible(() -> rotationMode.isSelected("Smooth") && smoothHumanize.isValue());

    SliderSettings smoothTargetOffset = new SliderSettings("Target Offset", "Random point displacement on target")
            .setValue(0.03F)
            .range(0.0F, 0.10F)
            .visible(() -> rotationMode.isSelected("Smooth") && smoothHumanize.isValue());

    BooleanSetting smoothOvershoot = new BooleanSetting("Overshoot", "Simulate natural aim overshoot on fast flicks")
            .setValue(true)
            .visible(() -> rotationMode.isSelected("Smooth") && smoothHumanize.isValue());

    SliderSettings smoothOvershootAmount = new SliderSettings("Overshoot Amount", "Overshoot strength on fast movements")
            .setValue(0.10F)
            .range(0.02F, 0.40F)
            .visible(() -> rotationMode.isSelected("Smooth") && smoothHumanize.isValue() && smoothOvershoot.isValue());

    SliderSettings smoothOvershootPause = new SliderSettings("Overshoot Pause", "Hold duration at overshoot peak (ms)")
            .setValue(40.0F)
            .range(0.0F, 150.0F)
            .visible(() -> rotationMode.isSelected("Smooth") && smoothHumanize.isValue() && smoothOvershoot.isValue());

    BooleanSetting smoothSwitchDelay = new BooleanSetting("Switch Delay", "Pause briefly before switching to a new target")
            .setValue(true)
            .visible(() -> (rotationMode.isSelected("Smooth") && smoothHumanize.isValue()) || rotationMode.isSelected("Neural"));

    SliderSettings smoothSwitchDelayMs = new SliderSettings("Switch Delay Time", "Target switch hesitation delay (ms)")
            .setValue(65.0F)
            .range(0.0F, 250.0F)
            .visible(() -> ((rotationMode.isSelected("Smooth") && smoothHumanize.isValue()) || rotationMode.isSelected("Neural")) && smoothSwitchDelay.isValue());

    BooleanSetting autoScope = new BooleanSetting("Auto Scope", "Automatically scope on sniper rifles")
            .setValue(false);

    BooleanSetting autoUnScope = new BooleanSetting("Auto UnScope", "Automatically remove scope")
            .setValue(true)
            .visible(autoScope::isValue);

    BooleanSetting autoStop = new BooleanSetting("Use AutoStop", "Stop movement before/during shooting (or wait for low speed if weapon AutoStop is Off)")
            .setValue(true);

    BooleanSetting checkSmoke = new BooleanSetting("Check Smoke", "Don't shoot if target is in smoke")
            .setValue(false);

    BooleanSetting checkFlash = new BooleanSetting("Check Flash", "Don't shoot while flashed")
            .setValue(false);

    BooleanSetting shiftShoot = new BooleanSetting("Shift Shoot", "Sneak when shooting")
            .setValue(false);

    BooleanSetting autoWall = new BooleanSetting("Auto Wall", "Shoot through walls")
            .setValue(true);

    BooleanSetting avoidEdgePeek = new BooleanSetting("Avoid Edge Peek", "Ignore tiny edge pixels barely peeking from cover")
            .setValue(false);

    BooleanSetting bodyAim = new BooleanSetting("Body Aim", "Shoot only at body");

    MultiSelectSetting bodyAimPoints = new MultiSelectSetting("Body Aim Points", "Points to target when Body Aim is enabled")
            .value("Body", "Arms", "Legs")
            .selected("Body")
            .visible(bodyAim::isValue);

    SliderSettings delaysBetweenKills = new SliderSettings("Delays between kills", "Delay between kills (sec)")
            .setValue(0.0F)
            .range(0.0F, 15.0F);

    RangeSetting reactionDelayRange = new RangeSetting("Reaction Delay", "Reaction delay range (ms)")
            .range(0, 500)
            .rangeValues(0, 0)
            .visible(() -> !rotationMode.isSelected("Neural") || !mlReaction.isValue());

    RangeSetting abortDelay = new RangeSetting("Abort Delay", "Random hold ticks before aborting block break")
            .range(0, 5)
            .rangeValues(1, 2);

    BooleanSetting useFov = new BooleanSetting("Use FOV", "Limit target search by field of view")
            .setValue(true);

    SliderSettings fov = new SliderSettings("FOV", "Field of view for target search")
            .setValue(10.0F).range(1.0F, 180.0F)
            .visible(useFov::isValue);

    BooleanSetting fovVisible = new BooleanSetting("Render FOV", "Display FOV circle")
            .setValue(true)
            .visible(useFov::isValue);

    ColorSetting fovColor = new ColorSetting("FOV Color", "FOV outline color")
            .value(0xFFFFFFFF)
            .visible(() -> useFov.isValue() && fovVisible.isValue());

    BooleanSetting priorityToPotential = new BooleanSetting("Check Only Target", "Analyze only one player (better FPS)")
            .setValue(true);

    SelectSetting predictMode = new SelectSetting("Predict Mode", "Position prediction mode")
            .value("Off", "Backward Predict", "Forward Predict")
            .selected("Off");

    BooleanSetting dynamicTicks = new BooleanSetting("Dynamic Ticks", "Vary ticks based on ping")
            .setValue(true)
            .visible(() -> !predictMode.isSelected("Off"));

    SliderSettings predictTicks = new SliderSettings("Predict Ticks", "Ticks to predict backward/forward")
            .setValue(0.1F)
            .range(0.0F, 2.0F)
            .visible(() -> !predictMode.isSelected("Off") && !dynamicTicks.isValue());

    BooleanSetting usePredictForPenetration = new BooleanSetting("Use Predict Position", "Recommended for forward predict")
            .setValue(false)
            .visible(() -> !predictMode.isSelected("Off"));

    public StrikeRotationManager getRotationManager() {
        return Initialization.getInstance().getManager().getShootExecutor().getRotationManager();
    }

    public boolean isContinuousRotation() {
        return rotationMode.isSelected("Smooth") || rotationMode.isSelected("Neural");
    }

    public AutoShoot() {
        super("AutoShoot", "Automatically aims and fires at valid targets", ModuleCategory.RAGE);
        setUnregisterEvents(false);
        settings(
                new SeparatorSetting("Rotation"),
                rotationMode, mlSource, mlSpeed, mlVariance, mlReaction, silentAim, holdTicks, smoothSpeed, smoothCenterStrength, smoothHumanize, smoothCurveArc, smoothCurveEasing,
                smoothSpeedVariance, smoothJitter, smoothDrift, smoothTargetOffset,
                smoothOvershoot, smoothOvershootAmount, smoothOvershootPause, smoothSwitchDelay, smoothSwitchDelayMs,
                new SeparatorSetting("Automatic"),
                autoScope, autoUnScope, autoStop, checkSmoke, checkFlash,
                new SeparatorSetting("Shooting"),
                autoWall, avoidEdgePeek, bodyAim, bodyAimPoints, delaysBetweenKills, reactionDelayRange, abortDelay,
                new SeparatorSetting("FOV"),
                useFov, fov, fovVisible, fovColor, priorityToPotential,
                new SeparatorSetting("Prediction"),
                predictMode, dynamicTicks, predictTicks, usePredictForPenetration
        );

        this.cmData = Initialization.getInstance().getManager().getCmData();
        this.TargetSelector = new TargetSelector(this, cmData);
    }

    @EventHandler
    public void on(KillEvent e) {
        if (!isState() || e.target() == null) return;

        long now = System.currentTimeMillis();
        if (now - lastKillTime > 75) {
            DebugInfo.getInstance().success("AutoShoot - Kill!", 2500);
            lastKillTime = now;
            manualShootPending = false;
            stopSpray();
            potentialTarget = null;
            currentTarget = null;

            float delay = delaysBetweenKills.getValue();
            if (delay > 0.0f) {
                waitDelay = now;
                toWait = (long) (delay * 1000.0f);
                isKillDelayActive = true;
                getRotationManager().startReturning(silentAim.isValue());
            }
        }
    }

    @EventHandler
    public void on(HitEvent e) {
        if (!isState()) return;

        long now = System.currentTimeMillis();
        if (now - lastShootTime <= 250 && now - lastHitTime > 25) {
            DebugInfo.getInstance().success("AutoShoot - Hit", 5000);
            lastHitTime = now;
        }
    }

    public void stopSpray() {
        sprayStopStartTime = 0;
        sprayStopStartTick = 0;
        if (isSpraying && mc.options != null) {
            if (mc.currentScreen == null) {
                KeyBindUtil.setInputPressed(mc.options.attackKey);
            } else {
                mc.options.attackKey.setPressed(false);
            }
        }
        boolean wasSpraying = isSpraying;
        boolean wasAutoStopping = sprayAutoStopping;
        isSpraying = false;
        sprayAutoStopping = false;
        if ((wasSpraying || wasAutoStopping) && AutoStop.getInstance().isStop()) {
            AutoStop.getInstance().setSprayStopping(false);
            if (mc.currentScreen == null) {
                KeyBindUtil.updateMovementKeys();
            }
        }
        if (wasSpraying && silentAim.isValue()) {
            getRotationManager().startReturning(true);
        }
    }

    private void stopAndReturn(boolean clearTargets) {
        stopSpray();
        manualShootPending = false;
        getRotationManager().startReturning(silentAim.isValue());
        if (clearTargets) {
            potentialTarget = null;
            currentTarget = null;
        }
    }

    private void resetKillDelay() {
        isKillDelayActive = false;
        waitDelay = -1;
        toWait = -1;
    }

    private boolean isInvalidGun(@Nullable GunType gun) {
        return gun != null && (gun.isOther() || gun.isKnife() || gun.isGrenade());
    }

    private void updateVisibilityReaction(long now, @Nullable GunType currentGun) {
        double maxThickness = currentGun != null ? TargetSelector.getCurrentMaxBlocks(currentGun) : 0.0;
        reactionTracker.update(
                cmData, now, checkSmoke.isValue(), 150L,
                true, 0L,
                reactionDelayRange.getMinInt(), reactionDelayRange.getMaxInt(),
                maxThickness,
                rotationMode.isSelected("Neural") && mlReaction.isValue()
        );
    }

    private boolean isReactionReady(@Nullable CMPlayer target, long now) {
        return isReactionReady(target, now, 0L);
    }

    private boolean isReactionReady(@Nullable CMPlayer target, long now, long leadMs) {
        return reactionTracker.isReady(
                target, now, true, 0L,
                reactionDelayRange.getMinInt(), reactionDelayRange.getMaxInt(), leadMs,
                rotationMode.isSelected("Neural") && mlReaction.isValue()
        );
    }

    public boolean isReactionReadyForShot(@Nullable CMPlayer target, long now) {
        return isReactionReady(target, now, 0L);
    }

    public boolean hasReactionDelay() {
        if (rotationMode.isSelected("Neural") && mlReaction.isValue()) {
            ezdlc.countermine.combat.ml.NeuralModel model =
                    ezdlc.countermine.combat.ml.AimDatasetStore.getInstance().getNeuralModel();
            if (model != null && model.getReactionProfile() != null && model.getReactionProfile().sampleCount >= 8) {
                return true;
            }
        }
        return reactionDelayRange.getMaxInt() > 0;
    }

    public long getReactionElapsed(@Nullable CMPlayer target, long now) {
        return reactionTracker.getElapsed(target, now);
    }

    public int sampleAbortDelayTicks() {
        int minT = Math.max(0, abortDelay.getMinInt());
        int maxT = Math.max(minT, abortDelay.getMaxInt());
        return minT >= maxT ? minT : ThreadLocalRandom.current().nextInt(minT, maxT + 1);
    }

    private long getAutoStopLeadMs(ShootExecutor executor, @Nullable GunType gun, boolean spray) {
        if (mc.player == null) return 0L;
        AutoStop.Mode stopMode = getEffectiveAutoStopMode(gun);
        if (stopMode == AutoStop.Mode.OFF || !MoveUtil.isPlayerMoving()) return 0L;
        boolean isBigCraft = Initialization.getInstance().getManager().getServerManager().isBigCraft();
        int stopTicks = Settings.getInstance().getStopBeforeTicks(gun);
        if (spray) {
            boolean canAir = mc.player.isOnGround() || !isBigCraft;
            if (!canAir || (Settings.getInstance().isOnlyOnGround(gun) && !mc.player.isOnGround())) return 0L;
            return stopTicks > 0 ? stopTicks * 50L : 0L;
        }
        if (!executor.canAutoStop(gun)) return 0L;
        if (!mc.player.isOnGround() && isBigCraft) return 0L;
        if (shiftShoot.isValue()) stopTicks *= 2;
        return Math.max(1, stopTicks) * 50L;
    }

    @EventHandler
    public void scan(WorldRenderEvent e) {
        if (!isState()) {
            stopSpray();
            getRotationManager().trackIdleHand();
            return;
        }

        Manager manager = Initialization.getInstance().getManager();
        ShootExecutor executor = manager.getShootExecutor();
        if (executor.isSilentHolding()) {
            if (isSpraying) stopSpray();
            return;
        }

        pruneDeadTargets();

        if (mc.player == null || mc.world == null || !manager.getCmData().isRoundStarted()) {
            stopSpray();
            getRotationManager().reset();
            potentialTarget = null;
            currentTarget = null;
            reactionTracker.clear();
            return;
        }

        if (mc.player.getGameMode() == GameMode.SPECTATOR
                || !cmData.isHasBullets()
                || !cmData.isAnyEnemyAlive()
                || (checkFlash.isValue() && EffectTracker.getInstance() != null && EffectTracker.getInstance().isFlashed())) {
            stopAndReturn(true);
            reactionTracker.clear();
            return;
        }

        long now = System.currentTimeMillis();
        GunDetector gunDetector = manager.getGunDetector();
        GunType currentGun = gunDetector.getCurrentGun();
        updateVisibilityReaction(now, currentGun);

        if (isKillDelayActive && waitDelay != -1 && toWait != -1) {
            if (now - waitDelay < toWait) {
                stopAndReturn(true);
                return;
            }
            resetKillDelay();
        }

        if (isInvalidGun(currentGun) || gunDetector.isSwitchDelayActive(1000L)) {
            stopAndReturn(true);
            return;
        }
        if (isSpraying && !TargetSelector.shouldSpray(currentGun, currentTarget)) {
            stopSpray();
        }

        if (manualShootPending && (now - manualShootStartTime > 1500L || currentTarget == null || !currentTarget.isAlive() || currentTarget.isTeammate())) {
            manualShootPending = false;
        }

        if (executor.isShooting && currentTarget == null && executor.getShootTarget() != null) {
            currentTarget = executor.getShootTarget();
        }

        boolean keepTarget = isKeepTargetActive(executor);
        if (!keepTarget) {
            TargetSelector.TargetSelection selection = TargetSelector.selectBestTarget(currentGun);
            if (selection == null) {
                stopAndReturn(true);
                return;
            }
            potentialTarget = selection.potentialTarget();
            currentTarget = selection.currentTarget();
        }

        if (!TargetSelector.isScopeValid(currentGun) || (!keepTarget && !TargetSelector.isValidTarget(currentTarget, currentGun))) {
            stopAndReturn(false);
            currentTarget = null;
            return;
        }

        Vec3d aimPoint = TargetSelector.getBestAimPoint(currentTarget, keepTarget ? Double.MAX_VALUE : null);
        if (aimPoint == null) {
            if (!executor.isShooting && !executor.isRevolverCocking()) {
                stopAndReturn(false);
            }
            return;
        }

        boolean isAutoSpray = TargetSelector.shouldSpray(currentGun, currentTarget);
        if (!isAutoSpray && isSpraying) {
            stopSpray();
        }

        boolean isInstant = rotationMode.isSelected("Instant");
        if (isAutoSpray) {
            handleSpray(executor, currentGun, aimPoint, isInstant, now);
        } else {
            handleTap(executor, currentGun, aimPoint, isInstant, now);
        }
    }

    private void pruneDeadTargets() {
        if (currentTarget != null && (!currentTarget.isAlive() || currentTarget.isTeammate())) {
            currentTarget = null;
        }
        if (potentialTarget != null && (!potentialTarget.isAlive() || potentialTarget.isTeammate())) {
            potentialTarget = null;
        }
    }

    private boolean isKeepTargetActive(ShootExecutor executor) {
        if (currentTarget == null || !currentTarget.isAlive() || currentTarget.isTeammate()) {
            return false;
        }
        return manualShootPending || executor.isShooting || executor.isRevolverCocking();
    }

    private void handleSpray(ShootExecutor executor, GunType currentGun, Vec3d aimPoint, boolean isInstant, long now) {
        if (!TargetSelector.canShootInAir(currentGun)) {
            if (isSpraying) {
                stopSpray();
            } else if (!executor.isShooting && !executor.isSilentHolding()) {
                getRotationManager().startReturning(silentAim.isValue());
            }
            sprayStopStartTime = 0;
            sprayStopStartTick = 0;
            return;
        }

        if (!isSpraying) {
            long leadMs = isInstant ? getAutoStopLeadMs(executor, currentGun, true) : 0L;
            if (!isReactionReady(currentTarget, now, leadMs)) {
                if (!executor.isShooting && !executor.isSilentHolding()) {
                    getRotationManager().startReturning(silentAim.isValue());
                }
                getRotationManager().trackIdleHand();
                sprayStopStartTime = 0;
                sprayStopStartTick = 0;
                return;
            }
        }

        if (!isInstant) {
            getRotationManager().update(rotationMode.getSelected(), currentTarget, aimPoint, silentAim.isValue());
        }

        BackTrack bt = BackTrack.getInstance();
        boolean btActive = bt != null && bt.isState() && bt.getAutoShootTarget().isValue();
        if (btActive) {
            bt.evaluateTarget(currentTarget, TargetSelector.getRayPoints(currentTarget, currentGun), TargetSelector.getCurrentMaxBlocks(currentGun));
        }

        if (!isSpraying) {
            boolean deferVisibleInstant = isInstant && !silentAim.isValue() && !isReactionReady(currentTarget, now, 0L);
            if (isInstant && !deferVisibleInstant) {
                getRotationManager().update(rotationMode.getSelected(), currentTarget, aimPoint, silentAim.isValue());
            }

            if (!deferVisibleInstant && sprayStopStartTime == 0 && !getRotationManager().isReadyToShoot(rotationMode.getSelected(), currentTarget, aimPoint, TargetSelector.isBodyTarget(currentGun, currentTarget), silentAim.isValue())) {
                return;
            }

            if (waitForSprayAutoStop(executor, currentGun, now)) {
                return;
            }
            if (!isReactionReady(currentTarget, now, 0L)) {
                AutoStop.Mode waitStopMode = getEffectiveAutoStopMode(currentGun);
                if (waitStopMode != AutoStop.Mode.OFF && (mc.player.isOnGround() || !Settings.getInstance().isOnlyOnGround(currentGun))) {
                    sprayAutoStopping = true;
                    AutoStop.getInstance().setSprayStopping(true, waitStopMode, Settings.getInstance().getPartialSpeed(currentGun));
                }
                return;
            }
            if (isInstant && deferVisibleInstant) {
                getRotationManager().update(rotationMode.getSelected(), currentTarget, aimPoint, silentAim.isValue());
            }
            sprayStopStartTime = 0;
            sprayStopStartTick = 0;

            if (currentGun == GunType.REVOLVER_R8) {
                stopSpray();
                return;
            }

            isSpraying = true;
            AntiAim antiAim = AntiAim.getInstance();
            if (antiAim != null && antiAim.isState()) {
                antiAim.stopSpin(2);
            }
            getRotationManager().getNeuralRotation().notifyShot();
            if (mc.options != null) {
                mc.options.attackKey.setPressed(true);
                KeyBinding.onKeyPressed(KeyBindUtil.getBoundKey(mc.options.attackKey));
            }
        } else {
            if (isInstant) {
                getRotationManager().update(rotationMode.getSelected(), currentTarget, aimPoint, silentAim.isValue());
            }
            if (btActive && bt.isFlushed()) {
                bt.extendFlushPause(250L);
            }
        }

        AutoStop.Mode sprayStopMode = getEffectiveAutoStopMode(currentGun);
        if (sprayStopMode != AutoStop.Mode.OFF && (mc.player.isOnGround() || !Settings.getInstance().isOnlyOnGround(currentGun))) {
            sprayAutoStopping = true;
            AutoStop.getInstance().setSprayStopping(true, sprayStopMode, Settings.getInstance().getPartialSpeed(currentGun));
        }
        lastShootTime = now;
    }

    private boolean waitForSprayAutoStop(ShootExecutor executor, GunType currentGun, long now) {
        AutoStop.Mode stopMode = getEffectiveAutoStopMode(currentGun);
        if (!MoveUtil.isPlayerMoving() || stopMode == AutoStop.Mode.OFF
                || (!mc.player.isOnGround() && Settings.getInstance().isOnlyOnGround(currentGun))) {
            return false;
        }
        float partialSpeed = Settings.getInstance().getPartialSpeed(currentGun);
        boolean isBigCraft = Initialization.getInstance().getManager().getServerManager().isBigCraft();
        if (mc.player.isOnGround() || !isBigCraft) {
            int ticks = Settings.getInstance().getStopBeforeTicks(currentGun);
            if (ticks > 0) {
                if (sprayStopStartTime == 0) {
                    sprayStopStartTime = now;
                    sprayStopStartTick = AutoStop.getInstance().getTickCounter();
                    AutoStop.getInstance().stop(ticks, stopMode, partialSpeed);
                    executor.sendStopPacket();
                    return true;
                }
                int ticksElapsed = AutoStop.getInstance().getTickCounter() - sprayStopStartTick;
                long elapsed = now - sprayStopStartTime;
                boolean needLegitSettle = stopMode == AutoStop.Mode.LEGIT
                        && !AutoStop.getInstance().isLegitSettled()
                        && ticksElapsed < ticks + 2;
                if ((ticksElapsed < ticks || elapsed < ticks * 45L || needLegitSettle) && elapsed < (ticks + 3) * 60L) {
                    AutoStop.getInstance().stop(2, stopMode, partialSpeed);
                    return true;
                }
            }
        } else {
            AutoStop.getInstance().stop(2, stopMode, partialSpeed);
        }
        return false;
    }

    private void handleTap(ShootExecutor executor, GunType currentGun, Vec3d aimPoint, boolean isInstant, long now) {
        if (!manualShootPending) {
            long preLeadMs = isInstant ? getAutoStopLeadMs(executor, currentGun, false) : 0L;
            if (!isReactionReady(currentTarget, now, preLeadMs)) {
                if (!executor.isShooting && !executor.isSilentHolding()) {
                    getRotationManager().startReturning(silentAim.isValue());
                }
                getRotationManager().trackIdleHand();
                return;
            }
        }

        if (!isInstant) {
            getRotationManager().update(rotationMode.getSelected(), currentTarget, aimPoint, silentAim.isValue());
        }
        if (executor.isShooting) return;

        int shootDelay = TargetSelector.getEffectiveShootDelay(currentGun, currentTarget, currentTapDelay);
        boolean canAirShootNow = TargetSelector.canShootInAir(currentGun);
        boolean inBigCraftAirJump = mc.player != null
                && !mc.player.isOnGround()
                && !Settings.getInstance().isOnlyOnGround(currentGun)
                && Initialization.getInstance().getManager().getServerManager().isBigCraft();
        boolean approachingJumpPeak = !canAirShootNow
                && inBigCraftAirJump
                && mc.player.getVelocity().y > 0.0
                && mc.player.getVelocity().y <= 0.42;

        if (approachingJumpPeak) {
            handleApproachingJumpPeak(currentGun, shootDelay, now);
        }

        if (canAirShootNow || approachingJumpPeak) {
            preFlushBacktrack(currentGun, shootDelay, approachingJumpPeak, now);
        }

        if (!canAirShootNow || now - lastShootTime < shootDelay) {
            if (isInstant && !executor.isSilentHolding()) {
                getRotationManager().startReturning(silentAim.isValue());
            }
            return;
        }

        if (currentGun == GunType.REVOLVER_R8) {
            stopSpray();
            if (isInstant && !executor.isSilentHolding()) {
                getRotationManager().startReturning(silentAim.isValue());
            }
            return;
        }

        boolean deferVisibleInstant = isInstant && !silentAim.isValue() && !manualShootPending && !isReactionReady(currentTarget, now, 0L);
        if (isInstant && !deferVisibleInstant) {
            getRotationManager().update(rotationMode.getSelected(), currentTarget, aimPoint, silentAim.isValue());
        }
        if (!deferVisibleInstant && !getRotationManager().isReadyToShoot(rotationMode.getSelected(), currentTarget, aimPoint, TargetSelector.isBodyTarget(currentGun, currentTarget), silentAim.isValue())) {
            return;
        }

        boolean wasManual = manualShootPending;
        performShoot(wasManual ? Double.MAX_VALUE : null, !wasManual);
    }

    private void handleApproachingJumpPeak(GunType currentGun, int shootDelay, long now) {
        if (!manualShootPending) {
            isReactionReady(currentTarget, now);
        }
        if (TargetSelector.isScopeValid(currentGun) && now - lastShootTime >= shootDelay) {
            AutoStop.Mode airStopMode = getEffectiveAutoStopMode(currentGun);
            int airStopTicks = Settings.getInstance().getStopBeforeTicks(currentGun);
            if (airStopMode != AutoStop.Mode.OFF && airStopTicks > 0) {
                double maxEarlyVy = Math.min(0.26, 0.09 * airStopTicks);
                if (mc.player.getVelocity().y <= maxEarlyVy) {
                    AutoStop.getInstance().stop(2, airStopMode, Settings.getInstance().getPartialSpeed(currentGun));
                }
            }
        }
    }

    private void preFlushBacktrack(GunType currentGun, int shootDelay, boolean approachingJumpPeak, long now) {
        BackTrack btPre = BackTrack.getInstance();
        if (btPre == null || !btPre.isState() || !btPre.getAutoShootTarget().isValue() || btPre.isFlushing()) {
            return;
        }
        long preFlushWindow = approachingJumpPeak ? 250L : btPre.getFlushWaitTicksInt() * 50L;
        if (now - lastShootTime >= Math.max(0L, shootDelay - preFlushWindow)) {
            BackTrack.TargetSelection preSel = btPre.evaluateTarget(
                    currentTarget, TargetSelector.getRayPoints(currentTarget, currentGun), TargetSelector.getCurrentMaxBlocks(currentGun)
            );
            if (preSel != null && preSel.requiresFlush() && (preSel.flushToDelayMs() > 0L || btPre.getFlushForLive().isValue())) {
                btPre.startFlush(preSel.flushToDelayMs(), btPre.getRecommendedFlushPauseMs());
            }
        }
    }

    @EventHandler(value = Priority.HIGH)
    public void on(PacketEvent e) {
        if (!isState() || mc.player == null) return;
        if (checkFlash.isValue() && EffectTracker.getInstance() != null && EffectTracker.getInstance().isFlashed()) return;
        if (!(e.getPacket() instanceof PlayerActionC2SPacket p) || p.getAction() != PlayerActionC2SPacket.Action.START_DESTROY_BLOCK) {
            return;
        }
        ShootExecutor exec = Initialization.getInstance().getManager().getShootExecutor();
        TriggerBot tb = TriggerBot.getInstance();
        if ((exec != null && exec.isSyntheticTapActive()) || (tb != null && tb.isSyntheticTapActive())) {
            return;
        }

        GunDetector gd = Initialization.getInstance().getManager().getGunDetector();
        GunType currentGun = gd.getCurrentGun();
        if (currentGun == GunType.REVOLVER_R8 || isInvalidGun(currentGun) || gd.isSwitchDelayActive(1000L)) return;

        CMPlayer target = getAnyTarget();
        if (target == null || target.isTeammate() || !target.isAlive() || TargetSelector.shouldSpray(currentGun, target)) return;

        int shootDelay = TargetSelector.getEffectiveShootDelay(currentGun, target, currentTapDelay);
        if (System.currentTimeMillis() - lastShootTime < shootDelay) return;

        e.cancel();
        currentTarget = target;
        potentialTarget = target;

        BackTrack bt = BackTrack.getInstance();
        if (bt != null && bt.isState() && bt.getAutoShootTarget().isValue() && bt.getFlushForLive().isValue() && !bt.isFlushing()) {
            BackTrack.TargetSelection btSel = bt.evaluateTarget(target, TargetSelector.getRayPoints(target, currentGun), Double.MAX_VALUE);
            if (btSel != null && btSel.requiresFlush() && btSel.flushToDelayMs() <= 0L) {
                bt.startFlush(0L, bt.getRecommendedFlushPauseMs());
                manualShootPending = true;
                manualShootStartTime = System.currentTimeMillis();
                return;
            }
        }

        if (isContinuousRotation()) {
            Vec3d aimPoint = TargetSelector.getBestAimPoint(target, Double.MAX_VALUE);
            if (aimPoint != null) {
                manualShootPending = true;
                manualShootStartTime = System.currentTimeMillis();
                if (TargetSelector.canShootInAir(currentGun) && getRotationManager().isReadyToShoot(rotationMode.getSelected(), target, aimPoint, TargetSelector.isBodyTarget(currentGun, target), silentAim.isValue())) {
                    performShoot(Double.MAX_VALUE, false);
                } else {
                    getRotationManager().update(rotationMode.getSelected(), currentTarget, aimPoint, silentAim.isValue());
                }
            }
        } else if (TargetSelector.canShootInAir(currentGun)) {
            performShoot(Double.MAX_VALUE, false);
        } else {
            manualShootPending = true;
            manualShootStartTime = System.currentTimeMillis();
        }
    }

    @EventHandler
    public void on(GameLeftEvent e) {
        stopSpray();
        manualShootPending = false;
        reactionTracker.clear();
        setState(false);
    }

    @EventHandler
    public void on(WorldChangeEvent e) {
        stopSpray();
        manualShootPending = false;
        potentialTarget = null;
        currentTarget = null;
        reactionTracker.clear();
    }

    @EventHandler
    public void on(DeathEvent e) {
        stopSpray();
        manualShootPending = false;
        potentialTarget = null;
        currentTarget = null;
        reactionTracker.clear();
    }

    @Override
    public void deactivate() {
        stopSpray();
        manualShootPending = false;
        sprayStopStartTime = 0;
        sprayStopStartTick = 0;
        sprayAutoStopping = false;
        if (shiftShoot.isValue() && mc.options != null) {
            KeyBindUtil.setInputPressed(mc.options.sneakKey);
        }
        getRotationManager().startReturning(silentAim.isValue());
        Initialization.getInstance().getManager().getShootExecutor().resetRevolver();
        potentialTarget = null;
        currentTarget = null;
        lastShootTime = 0;
        lastKillTime = 0;
        lastHitTime = 0;
        reactionTracker.clear();
        resetKillDelay();
        fovHelper.reset();
    }

    private void performShoot(@Nullable Double maxThickness, boolean auto) {
        CMPlayer target = getAnyTarget();
        if (target == null) return;

        GunType currentGun = Initialization.getInstance().getManager().getGunDetector().getCurrentGun();
        if (!TargetSelector.canShootInAir(currentGun)) return;

        currentTarget = target;
        Vec3d aimPoint = TargetSelector.getBestAimPoint(target, maxThickness);
        if (aimPoint == null) return;

        if (!TargetSelector.shouldSpray(currentGun, target)) {
            stopSpray();
            if (TargetSelector.isFarTap(currentGun, target)) {
                lastShootTime = System.currentTimeMillis();
                currentTapDelay = ThreadLocalRandom.current().nextLong(FAR_TAP_MIN_DELAY_MS, FAR_TAP_MAX_DELAY_MS + 1L);
            }
        } else {
            lastShootTime = System.currentTimeMillis();
            if (!isSpraying && mc.options != null) {
                mc.options.attackKey.setPressed(true);
            }
            isSpraying = true;
            AutoStop.Mode sprayStopMode = getEffectiveAutoStopMode(currentGun);
            if (sprayStopMode != AutoStop.Mode.OFF && (mc.player.isOnGround() || !Settings.getInstance().isOnlyOnGround(currentGun))) {
                sprayAutoStopping = true;
                AutoStop.getInstance().setSprayStopping(true, sprayStopMode, Settings.getInstance().getPartialSpeed(currentGun));
            }
        }
        Initialization.getInstance().getManager().getShootExecutor().shoot(target, aimPoint, silentAim.isValue(), auto);
    }

    public AutoStop.Mode getEffectiveAutoStopMode(@Nullable GunType gun) {
        if (!autoStop.isValue()) return AutoStop.Mode.OFF;
        AutoStop.Mode mode = Settings.getInstance().getAutoStopType(gun);
        if (mode == AutoStop.Mode.LEGIT && mc.player != null && mc.player.isSneaking()) {
            return AutoStop.Mode.OFF;
        }
        return mode;
    }

    @EventHandler
    public void onDraw(DrawEvent e) {
        if (!isState()) return;
        renderKillDelay();
        renderFov();
    }

    private void renderKillDelay() {
        if (!isKillDelayActive || waitDelay == -1 || toWait == -1) return;

        long elapsed = System.currentTimeMillis() - waitDelay;
        long remaining = toWait - elapsed;
        if (remaining <= 0) return;

        float progress = 1.0f - ((float) elapsed / (float) toWait);
        float remainingSeconds = remaining / 1000.0f;

        float screenWidth = Render2D.getFixedScaledWidth();
        float screenHeight = Render2D.getFixedScaledHeight();
        int barWidth = 120;
        int barHeight = 4;
        float barX = screenWidth / 2 - (float) barWidth / 2;
        float barY = screenHeight / 2 + 45;

        Render2D.rect(barX, barY, barWidth, barHeight, 0xFF333333);
        Render2D.rect(barX, barY, (int) (barWidth * progress), barHeight, 0xFFFF5555);
        String barText = String.format(Locale.US, "Delay: %.1fs", remainingSeconds);
        float textWidth = Fonts.DEFAULT.getWidth(barText, 7f);
        Fonts.DEFAULT.draw(barText, barX + barWidth / 2f - textWidth / 2f, barY - 10, 7f, 0xFFFFFFFF);
    }

    private void renderFov() {
        boolean targetVisible = useFov.isValue() && fovVisible.isValue() && mc.player != null && mc.player.getGameMode() != GameMode.SPECTATOR;
        GunType currentGun = Initialization.getInstance().getManager().getGunDetector().getCurrentGun();
        if (targetVisible && isInvalidGun(currentGun)) targetVisible = false;
        fovHelper.render(targetVisible, fov.getValue(), fovColor.getColor());
    }

    public @Nullable CMPlayer getAnyTarget() {
        return currentTarget != null ? currentTarget : potentialTarget;
    }

    public double getCurrentMaxBlocks(GunType gun) {
        return TargetSelector.getCurrentMaxBlocks(gun);
    }

    public Set<String> getRayPoints(CMPlayer target, GunType gun) {
        return TargetSelector.getRayPoints(target, gun);
    }

    public @Nullable Vec3d getBestAimPoint(CMPlayer target, @Nullable Double maxThickness) {
        return TargetSelector.getBestAimPoint(target, maxThickness);
    }

    public boolean isBodyTarget(@Nullable GunType gun, @Nullable CMPlayer target) {
        return TargetSelector.isBodyTarget(gun, target);
    }

    public boolean isBodyTarget(@Nullable GunType gun) {
        return TargetSelector.isBodyTarget(gun, currentTarget);
    }

    public boolean shouldSpray(@Nullable GunType gun, @Nullable CMPlayer target) {
        return TargetSelector.shouldSpray(gun, target);
    }

    public boolean canShootInAir(@Nullable GunType gun) {
        return TargetSelector.canShootInAir(gun);
    }

    public boolean isPlayerInFov(CMPlayer player) {
        return FovHelper.isPlayerInFov(player, fov.getValue());
    }

    public double getPredictTicks() {
        return TargetSelector.getPredictTicks();
    }

    float getPredictTicksSettingValue() {
        return predictTicks.getValue();
    }

    public boolean isRevolverReady() {
        if (!isState()) return false;

        GunDetector gd = Initialization.getInstance().getManager().getGunDetector();
        GunType gun = gd.getCurrentGun();
        if (gun != GunType.REVOLVER_R8 || gd.isSwitchDelayActive(1000L)
                || !TargetSelector.isValidTarget(currentTarget, gun)
                || !TargetSelector.canShootInAir(gun)) {
            return false;
        }
        long now = System.currentTimeMillis();
        updateVisibilityReaction(now, gun);
        if (!isReactionReady(currentTarget, now)) return false;

        Vec3d aimPoint = TargetSelector.getBestAimPoint(currentTarget, null);
        if (aimPoint == null) return false;
        if (rotationMode.isSelected("Instant")) return true;
        return getRotationManager().isReadyToShoot(
                rotationMode.getSelected(), currentTarget, aimPoint, TargetSelector.isBodyTarget(gun, currentTarget), silentAim.isValue()
        );
    }
}
