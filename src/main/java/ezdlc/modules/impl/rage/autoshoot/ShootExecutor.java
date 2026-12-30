package ezdlc.modules.impl.rage.autoshoot;

import ezdlc.IMinecraft;
import ezdlc.Initialization;
import ezdlc.countermine.combat.PenetrationUtil;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.countermine.trackers.gun.GunDetector;
import ezdlc.countermine.trackers.gun.GunType;
import ezdlc.events.api.EventHandler;
import ezdlc.events.api.EventManager;
import ezdlc.events.api.types.Listener;
import ezdlc.events.impl.*;
import ezdlc.modules.impl.legit.NoRecoil;
import ezdlc.modules.impl.misc.Settings;
import ezdlc.modules.impl.rage.AntiAim;
import ezdlc.modules.impl.rage.BackTrack;
import ezdlc.modules.impl.rage.FakeLag;
import ezdlc.modules.impl.rage.autoshoot.rotations.SmoothRotation;
import ezdlc.modules.impl.rage.autoshoot.rotations.StrikeRotationManager;
import ezdlc.modules.impl.rage.autoshoot.rotations.ToleranceBoxUtil;
import ezdlc.screens.hud.DebugInfo;
import ezdlc.util.math.TaskPriority;
import ezdlc.util.move.AutoStop;
import ezdlc.util.move.KeyBindUtil;
import ezdlc.util.move.MoveUtil;
import ezdlc.util.ray.Angle;
import ezdlc.util.ray.AngleConfig;
import ezdlc.util.ray.AngleConnection;
import ezdlc.util.ray.MathAngle;
import ezdlc.util.ray.impl.IdentityConstructor;
import ezdlc.util.string.PlayerInteractionHelper;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.network.packet.c2s.play.ClientTickEndC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInputC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

public class ShootExecutor implements IMinecraft, Listener {

    private static final float MIN_AIM_SPREAD = 0.01f;
    private static final float MAX_AIM_SPREAD = 0.05f;

    private final CMData cmData;
    @Getter
    private final StrikeRotationManager rotationManager = new StrikeRotationManager();
    private final RevolverController revolverController;

    private GunType shootGun = null;
    @Getter
    private CMPlayer shootTarget = null;
    public boolean isShooting = false;

    private int toShoot = 0;
    private int pendingStopTicks = 0;
    private int pendingStopDuration = 0;
    private AutoStop.Mode pendingStopMode = AutoStop.Mode.OFF;
    private boolean usedLegitAutoStop = false;
    private int extraLegitStopTicks = 0;
    private boolean silentAim = false;
    private boolean auto = false;

    private float aimOffsetYaw = 0f;
    private float aimOffsetPitch = 0f;
    @Getter
    private float targetYaw = 0;
    @Getter
    private float targetPitch = 0;
    private Vec3d currentAimPoint = null;
    private long strikeTime = -1;
    @Getter
    @Setter
    private int lastShootBtTick = -1;
    private long lockedShootBtDepthMs = -1L;
    private boolean waitingForBtFlushSync = false;
    private boolean lastShootFlushed = false;

    private int toUnScope = -1;
    private int currentSlot = -1;
    private boolean needUnScope = false;
    private boolean pendingUnScopeSwitch = false;
    private int syntheticTapTicks = 0;
    @Setter
    private int unShiftTicks = -1;

    private int silentHoldTicks = 0;
    private Angle holdAngle = null;
    private boolean holdSilent = false;

    public ShootExecutor() {
        EventManager.register(this);
        this.cmData = Initialization.getInstance().getManager().getCmData();
        this.revolverController = new RevolverController(this, cmData);
    }

    public boolean isSilentHolding() {
        return silentHoldTicks > 0;
    }

    public boolean isSyntheticTapActive() {
        return syntheticTapTicks > 0 || revolverController.isSyntheticAttackActive();
    }

    public boolean isRevolverCocking() {
        return revolverController.isCocking();
    }

    public void resetRevolver() {
        revolverController.reset();
    }

    public void resetSilentHold() {
        silentHoldTicks = 0;
        holdAngle = null;
        holdSilent = false;
        rotationManager.forceReset();
    }

    void setSilentHold(int ticks, Angle angle, boolean silent) {
        this.silentHoldTicks = ticks;
        this.holdAngle = angle;
        this.holdSilent = silent;
    }

    void setTargetAngles(float yaw, float pitch) {
        this.targetYaw = yaw;
        this.targetPitch = pitch;
    }

    public void shutdown() {
    }

    @EventHandler
    public void on(WorldRenderEvent e) {
        if (silentHoldTicks > 0 && !holdSilent && holdAngle != null && mc.player != null) {
            mc.player.setYaw(holdAngle.getYaw());
            mc.player.setPitch(holdAngle.getPitch());
        }
        rotationManager.updateReturning();
        TargetPredictor.recordPositions(cmData);
    }

    @EventHandler
    public void on(WorldChangeEvent e) {
        TargetPredictor.clear();
        MoveUtil.resetStationaryState();
        releaseSyntheticTap();
        resetHoldAndRevolver();
    }

    @EventHandler
    public void on(GameLeftEvent e) {
        MoveUtil.resetStationaryState();
        releaseSyntheticTap();
        clear();
        resetHoldAndRevolver();
    }

    @EventHandler
    public void on(HeldItemUpdateEvent e) {
        resetRevolver();
    }

    @EventHandler
    public void on(DeathEvent e) {
        releaseSyntheticTap();
        resetHoldAndRevolver();
    }

    private void resetHoldAndRevolver() {
        silentHoldTicks = 0;
        holdAngle = null;
        holdSilent = false;
        resetRevolver();
        rotationManager.forceReset();
    }

    @EventHandler
    public void on(TickEvent e) {
        MoveUtil.updateStationaryState();
        handleUnShift();
        handleUnScope();

        if (silentHoldTicks > 0) {
            if (!holdSilent && holdAngle != null && mc.player != null) {
                mc.player.setYaw(holdAngle.getYaw());
                mc.player.setPitch(holdAngle.getPitch());
            }
            if (--silentHoldTicks <= 0) {
                finishSilentHold();
            }
        }

        maintainAutoStopWhileWaiting();
    }

    private void handleUnShift() {
        if (unShiftTicks <= 0 || --unShiftTicks > 0) return;
        if (mc.options != null) {
            KeyBindUtil.setInputPressed(mc.options.sneakKey);
        }
        if (mc.player != null) {
            mc.player.setSneaking(false);
            PlayerInput currentInput = mc.player.input != null ? mc.player.input.playerInput : null;
            PlayerInput unSneakInput = new PlayerInput(
                    currentInput != null && currentInput.forward(),
                    currentInput != null && currentInput.backward(),
                    currentInput != null && currentInput.left(),
                    currentInput != null && currentInput.right(),
                    currentInput != null && currentInput.jump(),
                    false,
                    currentInput != null && currentInput.sprint()
            );
            PlayerInteractionHelper.sendPacketWithOutEvent(new PlayerInputC2SPacket(unSneakInput));
        }
    }

    private void handleUnScope() {
        if (!needUnScope || pendingUnScopeSwitch || --toUnScope > 0 || currentSlot == -1 || mc.player == null) return;
        mc.player.getInventory().setSelectedSlot(currentSlot);
        needUnScope = false;
        toUnScope = -1;
        currentSlot = -1;
        PlayerInteractionHelper.interactItem(Hand.MAIN_HAND, AngleConnection.INSTANCE.getRotation());
    }

    private boolean isBigCraftAirJump(GunType gun) {
        return mc.player != null
                && !mc.player.isOnGround()
                && gun != GunType.ZEUS_X27
                && !Settings.getInstance().isOnlyOnGround(gun)
                && Initialization.getInstance().getManager().getServerManager().isBigCraft();
    }

    boolean canAutoStop(GunType gun) {
        if (mc.player == null) return false;
        return mc.player.isOnGround() || !Settings.getInstance().isOnlyOnGround(gun);
    }

    private void maintainAutoStopWhileWaiting() {
        if (!isShooting || pendingStopTicks > 0 || mc.player == null) return;
        AutoShoot as = AutoShoot.getInstance();
        GunType currentGun = Initialization.getInstance().getManager().getGunDetector().getCurrentGun();
        if (!MoveUtil.isPlayerMoving() || !canAutoStop(currentGun)) return;
        AutoStop.Mode stopMode = as != null ? as.getEffectiveAutoStopMode(currentGun) : Settings.getInstance().getAutoStopType(currentGun);
        if (as != null && as.isState() && stopMode != AutoStop.Mode.OFF) {
            AutoStop.getInstance().stop(2, stopMode, Settings.getInstance().getPartialSpeed(currentGun));
        }
    }

    @EventHandler
    public void on(PostMovementEvent e) {
        revolverController.update();
        handleSyntheticTap();

        if (!isShooting) return;

        if (pendingStopTicks > 0 && --pendingStopTicks <= 0) {
            startPendingStop();
        }
        if (toShoot > 0) {
            toShoot--;
        }

        if (toShoot > 0) {
            maintainAutoStopWhileWaiting();
            return;
        }

        if (usedLegitAutoStop && extraLegitStopTicks < 2 && canAutoStop(shootGun) && !AutoStop.getInstance().isLegitSettled()) {
            extraLegitStopTicks++;
            autoStop(2, AutoStop.Mode.LEGIT);
            sendStopPacket();
            return;
        }

        if (auto) {
            if (shootTarget == null || !shootTarget.isAlive() || shootTarget.isTeammate()) {
                clear();
                return;
            }
            AutoShoot as = AutoShoot.getInstance();
            if (as != null && as.isState() && !as.isReactionReadyForShot(shootTarget, System.currentTimeMillis())) {
                maintainAutoStopWhileWaiting();
                return;
            }
        }

        if (waitingForBtFlushSync) {
            BackTrack bt = BackTrack.getInstance();
            if (bt != null && bt.isState() && !bt.isFlushSynced()) {
                if (strikeTime > 0 && System.currentTimeMillis() - strikeTime > 500L) {
                    clear();
                    return;
                }
                maintainAutoStopWhileWaiting();
                return;
            }
            waitingForBtFlushSync = false;
        }
        handleShoot();
    }

    private void finishSilentHold() {
        boolean wasSilent = holdSilent;
        silentHoldTicks = 0;
        holdAngle = null;
        holdSilent = false;

        AutoShoot as = AutoShoot.getInstance();
        boolean isInstant = as != null && as.isState() && as.getRotationMode().isSelected("Instant");
        if (as != null && as.isState() && as.getCurrentTarget() != null && (!isInstant || as.isSpraying())) {
            return;
        }

        if (wasSilent && as != null && as.isContinuousRotation()) {
            rotationManager.startReturning(true);
        } else if (wasSilent && isInstant && (AntiAim.getInstance() == null || !AntiAim.getInstance().isState())) {
            rotationManager.getInstantRotation().returnWithRandomization();
        } else {
            AngleConnection.INSTANCE.removeRotations(TaskPriority.AUTO_SHOOT);
            rotationManager.reset();
        }
    }

    @EventHandler
    public void onRotationUpdate(DrawEvent e) {
        if (!isShooting || shootTarget == null) return;
        AutoShoot as = AutoShoot.getInstance();
        if (as != null && as.isState() && as.isContinuousRotation()) {
            return;
        }
        if (auto && !silentAim && as != null && as.isState() && !as.isReactionReadyForShot(shootTarget, System.currentTimeMillis())) {
            return;
        }
        updateAim(silentAim);
    }

    public void shoot(CMPlayer player, Vec3d aimPoint, boolean silentAim, boolean auto) {
        if (isShooting) return;

        AutoShoot as = AutoShoot.getInstance();
        GunDetector gunDetector = Initialization.getInstance().getManager().getGunDetector();
        GunType currentGun = gunDetector.getCurrentGun();
        if (currentGun == GunType.REVOLVER_R8) return;

        BackTrack bt = BackTrack.getInstance();
        boolean btActive = bt != null && bt.isState() && bt.getAutoShootTarget().isValue();
        BackTrack.TargetSelection btSelection = null;
        if (btActive) {
            double maxThick = as != null ? (auto ? as.getCurrentMaxBlocks(currentGun) : Double.MAX_VALUE) : 0;
            Set<String> rayPoints = as != null ? as.getRayPoints(player, currentGun) : PenetrationUtil.ALL_POINTS;
            btSelection = bt.evaluateTarget(player, rayPoints, maxThick);
            if (btSelection == null) return;
            aimPoint = btSelection.point();
        }

        if (as != null && as.getShiftShoot().isValue() && mc.player != null) {
            sendShiftSneakPacket();
        }

        float spread = MIN_AIM_SPREAD + (float) Math.random() * (MAX_AIM_SPREAD - MIN_AIM_SPREAD);
        aimOffsetYaw = (float) (Math.random() * 2.0 - 1.0) * spread;
        aimOffsetPitch = (float) (Math.random() * 2.0 - 1.0) * spread;

        this.auto = auto;
        this.silentAim = silentAim;
        this.shootGun = currentGun;

        FakeLag.getInstance().flushAllImmediately();
        FakeLag.getInstance().setStopTicks(10);

        int flushTicks = configureBacktrackFlush(bt, btActive, btSelection, currentGun);

        strikeTime = System.currentTimeMillis();
        shootTarget = player;
        currentAimPoint = aimPoint;
        isShooting = true;

        syncInitialAim(as, player, aimPoint, silentAim);

        AntiAim antiAim = AntiAim.getInstance();
        if (antiAim != null && antiAim.isState()) {
            antiAim.stopSpin(2);
        }

        if (as != null && as.getAutoScope().isValue() && shootGun != null && shootGun.isSniper()
                && !gunDetector.getScopeType().inScope() && mc.player != null) {
            mc.player.networkHandler.sendPacket(
                    new PlayerInteractItemC2SPacket(Hand.MAIN_HAND, 0, targetYaw, targetPitch)
            );
        }

        configureStopAndShootTiming(as, bt, flushTicks);
    }

    private void sendShiftSneakPacket() {
        mc.options.sneakKey.setPressed(true);
        mc.player.setSneaking(true);
        PlayerInput currentInput = mc.player.input != null ? mc.player.input.playerInput : null;
        PlayerInput sneakInput = new PlayerInput(
                currentInput != null && currentInput.forward(),
                currentInput != null && currentInput.backward(),
                currentInput != null && currentInput.left(),
                currentInput != null && currentInput.right(),
                currentInput != null && currentInput.jump(),
                true,
                false
        );
        PlayerInteractionHelper.sendPacketWithOutEvent(new PlayerInputC2SPacket(sneakInput));
    }

    private int configureBacktrackFlush(BackTrack bt, boolean btActive, BackTrack.TargetSelection btSelection, GunType currentGun) {
        lockedShootBtDepthMs = -1L;
        waitingForBtFlushSync = false;
        lastShootFlushed = false;
        boolean bigCraftAirJump = isBigCraftAirJump(currentGun);

        if (!btActive || btSelection == null) {
            lastShootBtTick = -1;
            return 0;
        }

        if (btSelection.requiresFlush()) {
            int waitTicks = bt.getFlushWaitTicksInt();
            long targetFlushDelay = btSelection.flushToDelayMs();
            long pause = Math.max(bt.getRecommendedFlushPauseMs(), waitTicks * 50L + 350L);
            bt.startFlush(targetFlushDelay, pause);
            waitingForBtFlushSync = !bigCraftAirJump;
            lastShootFlushed = true;
            lockedShootBtDepthMs = targetFlushDelay;
            lastShootBtTick = (int) Math.round(targetFlushDelay / 50.0);
            return bigCraftAirJump ? 0 : waitTicks;
        }

        lockedShootBtDepthMs = btSelection.depthMs();
        lastShootBtTick = (int) Math.round(btSelection.depthMs() / 50.0);
        lastShootFlushed = bt.isFlushed();
        if (bt.isFlushing()) {
            waitingForBtFlushSync = !bigCraftAirJump;
            lastShootFlushed = true;
            lockedShootBtDepthMs = bt.getFlushTargetDelayMs();
            lastShootBtTick = (int) Math.round(lockedShootBtDepthMs / 50.0);
            return bigCraftAirJump ? 0 : Math.max(1, bt.getFlushWaitTicksInt() - bt.getFlushTicksElapsed());
        }
        return 0;
    }

    private void syncInitialAim(AutoShoot as, CMPlayer player, Vec3d aimPoint, boolean silentAim) {
        if (auto && !silentAim && as != null && as.isState() && !as.isReactionReadyForShot(player, System.currentTimeMillis())) {
            if (mc.player != null) {
                this.targetYaw = mc.player.getYaw();
                this.targetPitch = mc.player.getPitch();
            }
            return;
        }
        Angle current = getModeAngleIfReady(as, silentAim);
        if (current != null && ToleranceBoxUtil.isAngleWithinTolerance(player, aimPoint, current, as != null && as.isBodyTarget(shootGun, player))) {
            this.targetYaw = current.getYaw();
            this.targetPitch = current.getPitch();
        } else {
            updateAim(silentAim);
        }
    }

    private void configureStopAndShootTiming(AutoShoot as, BackTrack bt, int flushTicks) {
        pendingStopTicks = 0;
        pendingStopDuration = 0;
        pendingStopMode = AutoStop.Mode.OFF;
        extraLegitStopTicks = 0;

        AutoStop.Mode stopMode = as != null ? as.getEffectiveAutoStopMode(shootGun) : Settings.getInstance().getAutoStopType(shootGun);
        int stopTicks = Settings.getInstance().getStopBeforeTicks(shootGun);
        if (as != null && as.getShiftShoot().isValue()) {
            stopTicks *= 2;
        }
        int afterTicks = Math.max(1, stopTicks);

        boolean parallelFlush = bt == null || bt.getParallelAutoStop().isValue();
        boolean onGround = mc.player != null && mc.player.isOnGround();
        boolean isBigCraft = Initialization.getInstance().getManager().getServerManager().isBigCraft();
        boolean delayBeforeShoot = onGround || !isBigCraft;
        boolean autoStopping = MoveUtil.isPlayerMoving() && canAutoStop(shootGun) && stopMode != AutoStop.Mode.OFF;
        usedLegitAutoStop = autoStopping && stopMode == AutoStop.Mode.LEGIT && stopTicks > 0;
        boolean shiftShoot = as != null && as.getShiftShoot().isValue();
        boolean spraying = as != null && as.isSpraying();

        if (parallelFlush) {
            if (autoStopping) {
                int stopDuration = (delayBeforeShoot ? Math.max(afterTicks, flushTicks) : Math.max(1, flushTicks)) + 1;
                autoStop(stopDuration, stopMode);
                sendStopPacket();
                toShoot = (delayBeforeShoot && !spraying) ? afterTicks : 0;
            } else {
                toShoot = (onGround && shiftShoot) ? 2 : 0;
            }
            toShoot = Math.max(toShoot, flushTicks);
        } else if (autoStopping) {
            pendingStopTicks = flushTicks;
            pendingStopDuration = (delayBeforeShoot ? afterTicks : 0) + 1;
            pendingStopMode = stopMode;
            toShoot = flushTicks + ((delayBeforeShoot && !spraying) ? afterTicks : 0);
            if (pendingStopTicks <= 0) {
                startPendingStop();
            }
        } else if (onGround && shiftShoot) {
            toShoot = flushTicks + 2;
        } else {
            toShoot = flushTicks;
        }
    }

    private Angle getModeAngleIfReady(AutoShoot as, boolean silent) {
        if (as != null && as.isState() && as.getRotationMode().isSelected("Smooth")) {
            SmoothRotation smooth = as.getRotationManager().getSmoothRotation();
            if (smooth != null && smooth.isInitialized() && !smooth.isReturning()) {
                return smooth.getCurrentAngle(silent);
            }
            return null;
        }
        if (as != null && as.isState() && as.getRotationMode().isSelected("Neural")) {
            ezdlc.modules.impl.rage.autoshoot.rotations.NeuralRotation neural = as.getRotationManager().getNeuralRotation();
            if (neural != null && neural.isInitialized() && !neural.isReturning()) {
                return neural.getCurrentAngle(silent);
            }
            return null;
        }
        if (as != null && as.isState()) {
            return rotationManager.getCurrentAngle(as.getRotationMode().getSelected(), silent);
        }
        return null;
    }

    void calculateAngle(Vec3d targetPos) {
        if (mc.player == null) return;
        Vec3d eye = mc.player.getEyePos();
        double dx = targetPos.x - eye.x;
        double dy = targetPos.y - eye.y;
        double dz = targetPos.z - eye.z;

        float yaw = MathHelper.wrapDegrees((float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0f);
        float pitch = MathHelper.clamp((float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))), -90.0f, 90.0f);

        NoRecoil nr = NoRecoil.getInstance();
        if (nr != null && nr.isState() && nr.getAdjustAutoShoot().isValue()) {
            float[] adj = NoRecoil.adjust(yaw, pitch);
            yaw = adj[0];
            pitch = adj[1];
        }

        Angle ref = this.silentAim ? AngleConnection.INSTANCE.getSafeServerAngle() : MathAngle.cameraAngle();
        Angle adj = Angle.adjustSensitivity(yaw + aimOffsetYaw, pitch + aimOffsetPitch, ref.getYaw(), ref.getPitch());
        this.targetYaw = adj.getYaw();
        this.targetPitch = adj.getPitch();
    }

    void applyRotation(Angle angle, boolean silent) {
        this.targetYaw = angle.getYaw();
        this.targetPitch = angle.getPitch();

        if (silent) {
            AngleConfig identityConfig = new AngleConfig(new IdentityConstructor(), false, false, false);
            AngleConnection.INSTANCE.rotateTo(angle, identityConfig, Integer.MAX_VALUE, TaskPriority.AUTO_SHOOT);
            AngleConnection.INSTANCE.setRotation(angle);
        } else if (mc.player != null) {
            AutoShoot as = AutoShoot.getInstance();
            if (as == null || !as.isContinuousRotation()) {
                Angle adj = Angle.adjustSensitivity(angle.getYaw(), angle.getPitch(), mc.player.getYaw(), mc.player.getPitch());
                mc.player.setYaw(adj.getYaw());
                mc.player.setPitch(adj.getPitch());
            }
        }
    }

    private void updateAim(boolean silent) {
        if (shootTarget != null && shootTarget.isAlive() && !shootTarget.isTeammate()) {
            AutoShoot as = AutoShoot.getInstance();
            BackTrack bt = BackTrack.getInstance();
            if (as != null && lockedShootBtDepthMs >= 0L && bt != null && bt.isState() && bt.getAutoShootTarget().isValue()) {
                double maxThick = this.auto ? as.getCurrentMaxBlocks(shootGun) : Double.MAX_VALUE;
                long queryDepth = (lockedShootBtDepthMs > 0L && bt.isFlushing()) ? bt.getCurrentFlushingTrackDepthMs() : lockedShootBtDepthMs;
                Vec3d best = bt.getAimPointAtDepth(shootTarget, queryDepth, as.getRayPoints(shootTarget, shootGun), maxThick);
                if (best != null) {
                    currentAimPoint = best;
                }
            } else if (as != null) {
                Vec3d best = as.getBestAimPoint(shootTarget, null);
                if (best != null) {
                    currentAimPoint = best;
                }
            }
        }
        if (currentAimPoint == null) return;
        calculateAngle(currentAimPoint);
        applyRotation(new Angle(targetYaw, targetPitch), silent);
    }

    private void handleShoot() {
        if (shootTarget == null || !shootTarget.isAlive() || shootTarget.isTeammate() || mc.player == null) {
            clear();
            return;
        }
        if (isBigCraftAirJump(shootGun) && mc.player.getVelocity().y < -0.09) {
            clear();
            return;
        }

        AutoShoot as = AutoShoot.getInstance();
        BackTrack bt = BackTrack.getInstance();
        boolean btLocked = lockedShootBtDepthMs >= 0L && bt != null && bt.isState() && bt.getAutoShootTarget().isValue();

        if (!resolveFinalAimPoint(as, bt, btLocked)) {
            clear();
            return;
        }

        Angle modeAngle = getModeAngleIfReady(as, silentAim);
        if (modeAngle != null && ToleranceBoxUtil.isAngleWithinTolerance(shootTarget, currentAimPoint, modeAngle, as != null && as.isBodyTarget(shootGun, shootTarget))) {
            this.targetYaw = modeAngle.getYaw();
            this.targetPitch = modeAngle.getPitch();
        } else {
            calculateAngle(currentAimPoint);
        }
        applyRotation(new Angle(targetYaw, targetPitch), silentAim);

        Initialization.getInstance().getManager().getGunDetector().preShoot();
        rotationManager.getNeuralRotation().notifyShot();
        sendShootPackets();

        EventManager.callEvent(new ShootEvent(targetYaw, targetPitch));
        EventManager.callEvent(new AutoShootEvent(
                shootTarget, shootTarget.getRealHeadBox(), shootTarget.getLerpedBodyBox(), auto
        ));

        logShootDebug(bt, btLocked);
        applyPostShootActions(as);
        clear();
    }

    private boolean resolveFinalAimPoint(AutoShoot as, BackTrack bt, boolean btLocked) {
        if (btLocked) {
            if (as == null || (bt.isFlushing() && !isBigCraftAirJump(shootGun))) {
                return false;
            }
            double maxThick = this.auto ? as.getCurrentMaxBlocks(shootGun) : Double.MAX_VALUE;
            long queryDepth = bt.isFlushing() ? bt.getCurrentFlushingTrackDepthMs() : lockedShootBtDepthMs;
            Vec3d verified = bt.getAimPointAtDepth(shootTarget, queryDepth, as.getRayPoints(shootTarget, shootGun), maxThick);
            if (verified == null && bt.isFlushing()) {
                verified = as.getBestAimPoint(shootTarget, this.auto ? null : Double.MAX_VALUE);
            }
            if (verified == null) return false;
            currentAimPoint = verified;
        } else if (as != null) {
            Vec3d best = as.getBestAimPoint(shootTarget, this.auto ? null : Double.MAX_VALUE);
            if (best != null) {
                currentAimPoint = best;
            }
        }
        return currentAimPoint != null;
    }

    private void sendShootPackets() {
        if (mc.options == null) return;
        AutoShoot as = AutoShoot.getInstance();
        int abortTicks = as != null ? as.sampleAbortDelayTicks() : 1;
        if (abortTicks <= 0) {
            boolean spraying = as != null && as.isState() && as.isSpraying();
            if (!spraying) {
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
    }

    private void handleSyntheticTap() {
        if (syntheticTapTicks <= 0 || --syntheticTapTicks > 0) {
            return;
        }
        releaseSyntheticTap();
    }

    private void releaseSyntheticTap() {
        syntheticTapTicks = 0;
        AutoShoot as = AutoShoot.getInstance();
        boolean spraying = as != null && as.isState() && as.isSpraying();
        if (!spraying && mc.options != null) {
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

    private void logShootDebug(BackTrack bt, boolean btLocked) {
        long now = System.currentTimeMillis();
        long elapsed = now - strikeTime;
        AutoShoot as = AutoShoot.getInstance();
        if (auto && as != null && as.hasReactionDelay() && shootTarget != null) {
            long reactionElapsed = as.getReactionElapsed(shootTarget, now);
            if (reactionElapsed > 0L) {
                elapsed = Math.max(elapsed, reactionElapsed);
            }
        }
        String debugText = "AutoShoot - Shoot for " + elapsed + " ms.";
        if (btLocked) {
            if (lastShootFlushed) {
                debugText += " (BackTrack: " + lastShootBtTick + " tick, flushed " + bt.getFlushTicksElapsed() + "t/" + bt.getPostFlushTargetPongs() + "p)";
            } else {
                debugText += " (BackTrack: " + lastShootBtTick + " tick)";
            }
        }
        DebugInfo.getInstance().info(debugText, 5000);
        lastShootBtTick = -1;
    }

    private void applyPostShootActions(AutoShoot as) {
        if (as != null) {
            as.setLastShootTime(System.currentTimeMillis());
            if (as.getShiftShoot().isValue()) {
                unShiftTicks = 1;
            }
        }

        if (shootGun != null && shootGun.isSniper()
                && shootGun != GunType.SCAR_20 && shootGun != GunType.G3SG1
                && as != null && as.getAutoScope().isValue() && as.getAutoUnScope().isValue()) {
            currentSlot = shootGun.isPistol() ? 1 : 0;
            pendingUnScopeSwitch = true;
            toUnScope = ThreadLocalRandom.current().nextInt(6, 10);
            needUnScope = true;
        }

        int holdCount = (silentAim && as != null && as.isState() && !as.isSpraying()) ? Math.max(1, as.getHoldTicks().getInt()) : 0;
        AntiAim antiAim = AntiAim.getInstance();
        if (antiAim != null && antiAim.isState() && holdCount > 0) {
            holdCount = 2;
        }
        if (holdCount > 0) {
            setSilentHold(holdCount, new Angle(targetYaw, targetPitch), silentAim);
        } else {
            setSilentHold(0, null, false);
        }

        if (silentAim) {
            Angle shootAngle = new Angle(targetYaw, targetPitch);

            AngleConfig identityConfig = new AngleConfig(new IdentityConstructor(), false, false, false);
            int resetTicks = (as != null && as.isState() && as.isSpraying()) ? Integer.MAX_VALUE : (holdCount > 0 ? holdCount : 2);

            AngleConnection.INSTANCE.rotateTo(shootAngle, identityConfig, resetTicks, TaskPriority.AUTO_SHOOT);
            AngleConnection.INSTANCE.setRotation(shootAngle);
        } else if (mc.player != null && (as == null || !as.isContinuousRotation())) {
            mc.player.setYaw(targetYaw);
            mc.player.setPitch(targetPitch);
        }

        if (antiAim != null && antiAim.isState()) {
            antiAim.stopSpin(2);
        }

        GunType currentGun = Initialization.getInstance().getManager().getGunDetector().getCurrentGun();
        AutoStop.Mode stopMode = as != null ? as.getEffectiveAutoStopMode(currentGun) : Settings.getInstance().getAutoStopType(currentGun);
        if (as != null && (MoveUtil.isPlayerMoving() || AutoStop.getInstance().isStop()) && canAutoStop(currentGun) && stopMode != AutoStop.Mode.OFF) {
            int afterTicks = Settings.getInstance().getStopAfterTicks(currentGun);
            if (afterTicks > 0) {
                autoStop(afterTicks, stopMode);
            } else if ((stopMode == AutoStop.Mode.LEGIT || stopMode == AutoStop.Mode.LEGIT_PARTIAL) && AutoStop.getInstance().isStop()) {
                AutoStop.getInstance().clear();
            }
        }
    }

    public void sendStopPacket() {
        if (mc.player == null) return;

        if (Initialization.getInstance().getManager().getServerManager().isBigCraft()) return;

        AutoShoot as = AutoShoot.getInstance();
        boolean useSilent = isShooting ? silentAim : (as != null && as.isState() && as.getSilentAim().isValue());
        Angle angle = useSilent ? AngleConnection.INSTANCE.getRotation() : MathAngle.cameraAngle();

        float yaw = (isShooting && (targetYaw != 0 || targetPitch != 0)) ? targetYaw : (angle != null ? angle.getYaw() : mc.player.getYaw());
        float pitch = (isShooting && (targetYaw != 0 || targetPitch != 0)) ? targetPitch : (angle != null ? angle.getPitch() : mc.player.getPitch());

        Angle ref = useSilent ? AngleConnection.INSTANCE.getSafeServerAngle() : MathAngle.cameraAngle();
        Angle adj = Angle.adjustSensitivity(yaw, pitch, ref.getYaw(), ref.getPitch());
        AngleConnection.INSTANCE.updateServerAngle(adj.getYaw(), adj.getPitch());

        PlayerInteractionHelper.sendPacketWithOutEvent(new PlayerMoveC2SPacket.Full(
                mc.player.getEntityPos(),
                adj.getYaw(), adj.getPitch(),
                mc.player.isOnGround(),
                mc.player.horizontalCollision
        ));
        PlayerInteractionHelper.sendPacketWithOutEvent(ClientTickEndC2SPacket.INSTANCE);
    }

    private void startPendingStop() {
        pendingStopTicks = 0;
        int ticks = pendingStopDuration;
        AutoShoot as = AutoShoot.getInstance();
        AutoStop.Mode mode = pendingStopMode;
        pendingStopDuration = 0;
        pendingStopMode = AutoStop.Mode.OFF;

        if ((as == null || as.getAutoStop().isValue()) && mode != AutoStop.Mode.OFF && ticks > 0) {
            GunType currentGun = Initialization.getInstance().getManager().getGunDetector().getCurrentGun();
            AutoStop.getInstance().stop(ticks, mode, Settings.getInstance().getPartialSpeed(currentGun));
        }

        sendStopPacket();
    }

    public void clear() {
        resetRevolver();

        aimOffsetYaw = 0f;
        aimOffsetPitch = 0f;

        AutoShoot as = AutoShoot.getInstance();
        if (as != null) {
            as.setManualShootPending(false);
        }

        isShooting = false;
        lastShootBtTick = -1;
        lockedShootBtDepthMs = -1L;
        waitingForBtFlushSync = false;
        lastShootFlushed = false;
        toShoot = 0;
        pendingStopTicks = 0;
        pendingStopDuration = 0;
        pendingStopMode = AutoStop.Mode.OFF;
        usedLegitAutoStop = false;
        extraLegitStopTicks = 0;
        silentAim = false;
        auto = false;
        shootTarget = null;
        currentAimPoint = null;
        targetYaw = 0;
        targetPitch = 0;
        strikeTime = -1;
        shootGun = null;

        if (unShiftTicks > 0) {
            unShiftTicks = -1;
            if (mc.options != null) {
                KeyBindUtil.setInputPressed(mc.options.sneakKey);
            }
        }

        if (silentHoldTicks <= 0) {
            boolean isInstant = as != null && as.isState() && as.getRotationMode().isSelected("Instant");
            if (as == null || !as.isState() || as.getCurrentTarget() == null || (isInstant && !as.isSpraying())) {
                AntiAim aa = AntiAim.getInstance();
                if (aa == null || !aa.isState()) {
                    boolean isContinuous = as != null && as.isContinuousRotation();
                    boolean silent = as != null && as.getSilentAim().isValue();
                    if (isInstant && silent) {
                        rotationManager.getInstantRotation().returnWithRandomization();
                    } else {
                        rotationManager.startReturning(silent);
                    }
                    if (!isContinuous) {
                        AngleConnection.INSTANCE.startReturning();
                    }
                } else {
                    rotationManager.reset();
                    AngleConnection.INSTANCE.removeRotations(TaskPriority.AUTO_SHOOT);
                }
            }
        }
    }

    void autoStop(int stopTicks, AutoStop.Mode mode) {
        GunType currentGun = Initialization.getInstance().getManager().getGunDetector().getCurrentGun();
        if (currentGun != GunType.ZEUS_X27) {
            AutoStop.getInstance().stop(stopTicks, mode, Settings.getInstance().getPartialSpeed(currentGun));
        }
    }

    public static Vec3d getEffectiveHeadCenter(CMPlayer player) {
        return TargetPredictor.getEffectiveHeadCenter(player);
    }

    public static Box getEffectiveHeadBox(CMPlayer player) {
        return TargetPredictor.getEffectiveHeadBox(player);
    }

    public static Vec3d predictBasePos(CMPlayer player, double seconds) {
        return TargetPredictor.predictBasePos(player, seconds);
    }
}
