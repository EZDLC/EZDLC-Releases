package ezdlc.modules.impl.rage;

import ezdlc.modules.impl.rage.autoshoot.AutoShoot;
import ezdlc.Initialization;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.countermine.trackers.gun.GunDetector;
import ezdlc.countermine.trackers.gun.GunType;
import ezdlc.events.api.EventHandler;
import ezdlc.events.api.types.Priority;
import ezdlc.events.impl.AutoShootEvent;
import ezdlc.events.impl.DeathEvent;
import ezdlc.events.impl.GameLeftEvent;
import ezdlc.events.impl.KeyEvent;
import ezdlc.events.impl.PacketEvent;
import ezdlc.events.impl.ShootEvent;
import ezdlc.events.impl.TickEvent;
import ezdlc.events.impl.WorldChangeEvent;
import ezdlc.events.impl.WorldRenderEvent;
import ezdlc.modules.impl.legit.TriggerBot;
import ezdlc.modules.impl.misc.Settings;
import ezdlc.util.move.AutoStop;
import ezdlc.modules.impl.movement.BunnyHop;
import ezdlc.modules.impl.movement.Timer;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BindSetting;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.MultiSelectSetting;
import ezdlc.modules.module.setting.implement.SeparatorSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.Instance;
import ezdlc.util.move.MoveUtil;
import ezdlc.util.player.PlayerSimulation;
import ezdlc.util.player.TimerUtil;
import lombok.Getter;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.network.packet.s2c.play.PositionFlag;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.minecraft.world.RaycastContext;

import java.util.Set;

@Getter
public final class TickBase extends ModuleStructure {
    public static TickBase getInstance() {
        return Instance.get(TickBase.class);
    }

    public enum Phase {
        IDLE,
        CHARGING,
        READY,
        RELEASING
    }

    private static final double MS_PER_TICK = 50.0;
    private static final double MIN_TRIGGER_BALANCE_MS = 75.0;
    private static final double SAFETY_RESERVE_MS = 35.0;
    private static final double READY_HYSTERESIS_MS = 65.0;

    private final SliderSettings maxBalanceTicks = new SliderSettings("Max Balance", "Maximum saved ticks")
            .range(1, 20)
            .setValue(4);

    private final SliderSettings chargeSpeed = new SliderSettings("Charge Speed", "Timer multiplier while charging balance")
            .range(0.10F, 0.98F)
            .setValue(0.88F);

    private final SliderSettings releaseSpeed = new SliderSettings("Release Speed", "Timer multiplier while releasing balance")
            .range(1.20F, 5.00F)
            .setValue(1.85F);

    private final SliderSettings cooldownTicks = new SliderSettings("Cooldown", "Ticks to wait after a burst")
            .range(0, 60)
            .setValue(20);

    private final MultiSelectSetting triggers = new MultiSelectSetting("Triggers", "Conditions to release saved ticks")
            .value("Peek Predict", "Target", "On Shoot", "Peek Return", "Keybind")
            .selected("Peek Predict", "Target", "Peek Return");

    private final BindSetting burstKey = new BindSetting("Burst Key", "Manual key to release saved ticks")
            .visible(() -> triggers.isSelected("Keybind"));

    private final SliderSettings predictTicks = new SliderSettings("Predict Ticks", "Ticks ahead to predict peek line of sight")
            .range(1, 8)
            .setValue(5)
            .visible(() -> triggers.isSelected("Peek Predict"));

    private final SliderSettings triggerRange = new SliderSettings("Trigger Range", "Maximum distance to enemy for auto release")
            .range(5, 120)
            .setValue(60)
            .visible(() -> triggers.isSelected("Peek Predict") || triggers.isSelected("Target"));

    private final BooleanSetting onlyMoving = new BooleanSetting("Only Moving", "Only charge and release while moving")
            .setValue(false);

    private final BooleanSetting onlyGround = new BooleanSetting("Only On Ground", "Pause TickBase while airborne")
            .setValue(false);

    private final BooleanSetting pauseOnSetback = new BooleanSetting("Setback Reset", "Reset balance and pause on server teleport")
            .setValue(true);

    private volatile Phase phase = Phase.IDLE;
    private volatile double balanceMs = 0.0;
    private volatile long lastMovePacketNs = 0L;
    private long lastFrameNs = 0L;
    private int pauseTicks = 0;
    private boolean sawEnemyLastTick = false;
    private boolean pendingKeyBurst = false;

    public TickBase() {
        super("TickBase", "Balances game ticks for peek and combat advantage", ModuleCategory.RAGE);
        settings(
                new SeparatorSetting("Balance"),
                maxBalanceTicks, chargeSpeed, releaseSpeed, cooldownTicks,
                new SeparatorSetting("Triggers"),
                triggers, burstKey, predictTicks, triggerRange,
                new SeparatorSetting("Safety"),
                onlyMoving, onlyGround, pauseOnSetback
        );
    }

    @Override
    public void activate() {
        resetState(0);
        lastFrameNs = System.nanoTime();
    }

    @Override
    public void deactivate() {
        resetState(0);
        TimerUtil.resetTimer();
    }

    private void resetState(int cooldown) {
        phase = Phase.IDLE;
        balanceMs = 0.0;
        pauseTicks = cooldown;
        sawEnemyLastTick = false;
        pendingKeyBurst = false;
        long now = System.nanoTime();
        lastFrameNs = now;
        lastMovePacketNs = now;
    }

    private boolean isEnvironmentBlocked() {
        if (onlyMoving.isValue() && !MoveUtil.hasPlayerMovement()) return true;
        return isEnvironmentBlockedIgnoreMoving();
    }

    private boolean isEnvironmentBlockedIgnoreMoving() {
        if (mc.player == null || mc.world == null) return true;
        if (mc.player.getGameMode() == GameMode.SPECTATOR) return true;
        if (Timer.getInstance() != null && Timer.getInstance().isState()) return true;
        if (FakeLag.getInstance() != null && FakeLag.getInstance().isState()) return true;
        if (AutoStop.getInstance() != null && AutoStop.getInstance().isStop()) return true;
        if (onlyGround.isValue() && !mc.player.isOnGround()) return true;

        CMData cmData = Initialization.getInstance().getManager().getCmData();
        return (Initialization.getInstance().getManager().getServerManager().isSupportedServer()
                && cmData != null && !cmData.isRoundStarted()) || mc.player.getGameMode() == GameMode.SPECTATOR;
    }

    public double getMaxBalanceMs() {
        return maxBalanceTicks.getInt() * MS_PER_TICK;
    }

    public double getDisplayBalanceMs(long nowNs) {
        double maxMs = getMaxBalanceMs();
        if (phase == Phase.READY) {
            return maxMs;
        }
        double subTickMs = lastMovePacketNs > 0L
                ? Math.min(MS_PER_TICK, Math.max(0.0, (nowNs - lastMovePacketNs) / 1_000_000.0))
                : 0.0;
        return Math.max(0.0, Math.min(maxMs, balanceMs - subTickMs));
    }

    @EventHandler
    public void on(GameLeftEvent e) {
        resetState(0);
        TimerUtil.resetTimer();
    }

    @EventHandler
    public void on(WorldChangeEvent e) {
        resetState(0);
        TimerUtil.resetTimer();
    }

    @EventHandler
    public void on(DeathEvent e) {
        resetState(20);
        TimerUtil.resetTimer();
    }

    @EventHandler
    public void on(KeyEvent e) {
        if (!isState() || mc.currentScreen != null) return;
        if (triggers.isSelected("Keybind") && e.isKeyDown(burstKey.getKey())) {
            if (MoveUtil.hasPlayerMovement()) {
                pendingKeyBurst = false;
                tryTriggerRelease();
            } else if (!isEnvironmentBlockedIgnoreMoving() && pauseTicks <= 0 && balanceMs >= MIN_TRIGGER_BALANCE_MS) {
                pendingKeyBurst = !pendingKeyBurst;
            }
        }
    }

    @EventHandler
    public void on(ShootEvent e) {
        if (!isState()) return;
        if (triggers.isSelected("On Shoot")) {
            tryTriggerRelease();
        }
    }

    @EventHandler
    public void on(AutoShootEvent e) {
        if (!isState()) return;
        if (triggers.isSelected("On Shoot") || triggers.isSelected("Target")) {
            tryTriggerRelease();
        }
    }

    private boolean hasPositionChanged(PlayerPositionLookS2CPacket packet) {
        if (mc.player == null) return true;
        Vec3d pktPos = packet.change().position();
        Set<PositionFlag> relatives = packet.relatives();
        double dx = relatives.contains(PositionFlag.X) ? pktPos.x : pktPos.x - mc.player.getX();
        double dy = relatives.contains(PositionFlag.Y) ? pktPos.y : pktPos.y - mc.player.getY();
        double dz = relatives.contains(PositionFlag.Z) ? pktPos.z : pktPos.z - mc.player.getZ();
        return (dx * dx + dy * dy + dz * dz) > 1e-4;
    }

    @EventHandler(Priority.LOWEST)
    public void on(PacketEvent e) {
        if (!isState()) return;

        if (e.getType() == PacketEvent.Type.RECEIVE) {
            if (pauseOnSetback.isValue()
                    && e.getPacket() instanceof PlayerPositionLookS2CPacket packet
                    && hasPositionChanged(packet)) {
                resetState(20);
                TimerUtil.resetTimer();
            }
            return;
        }

        if (e.getType() == PacketEvent.Type.SEND && !e.isCancelled()) {
            if (e.getPacket() instanceof PlayerMoveC2SPacket) {
                lastMovePacketNs = System.nanoTime();
                balanceMs = Math.max(-MS_PER_TICK, balanceMs - MS_PER_TICK);
                if (phase == Phase.RELEASING && balanceMs <= SAFETY_RESERVE_MS) {
                    finishRelease();
                }
            }
        }
    }

    @EventHandler
    public void on(WorldRenderEvent e) {
        if (!isState()) return;

        long nowNs = System.nanoTime();
        if (lastFrameNs == 0L) {
            lastFrameNs = nowNs;
            return;
        }

        double elapsedMs = (nowNs - lastFrameNs) / 1_000_000.0;
        lastFrameNs = nowNs;

        if (elapsedMs < 0.0 || elapsedMs > 100.0) {
            elapsedMs = 0.0;
        }

        CMData cmData = Initialization.getInstance().getManager().getCmData();
        if ((Initialization.getInstance().getManager().getServerManager().isSupportedServer()
                && cmData != null && !cmData.isRoundStarted()) || mc.player.getGameMode() == GameMode.SPECTATOR) {
            balanceMs = 0.0;
            if (phase != Phase.IDLE) {
                phase = Phase.IDLE;
                TimerUtil.resetTimer();
            }
            return;
        }

        boolean bhopLagging = BunnyHop.getInstance() != null && BunnyHop.getInstance().isLagging();
        if (!bhopLagging || phase == Phase.RELEASING) {
            balanceMs = Math.min(getMaxBalanceMs(), balanceMs + elapsedMs);
        }
        applyTimerSpeed();
    }

    @EventHandler
    public void on(TickEvent e) {
        if (!isState()) return;

        if (pauseTicks > 0) {
            pauseTicks--;
        }

        if (isEnvironmentBlocked()) {
            if (phase == Phase.RELEASING) {
                finishRelease();
            } else if (phase != Phase.IDLE) {
                phase = Phase.IDLE;
                TimerUtil.resetTimer();
            }
            sawEnemyLastTick = false;
            return;
        }

        if (pauseTicks > 0) {
            phase = Phase.IDLE;
            TimerUtil.resetTimer();
            sawEnemyLastTick = false;
            return;
        }

        if (phase == Phase.RELEASING) {
            if (balanceMs <= SAFETY_RESERVE_MS) {
                finishRelease();
            }
            return;
        }

        double maxMs = getMaxBalanceMs();
        if (phase == Phase.READY) {
            if (balanceMs < maxMs - READY_HYSTERESIS_MS) {
                phase = Phase.CHARGING;
            }
        } else if (balanceMs >= maxMs - 5.0) {
            phase = Phase.READY;
        } else {
            phase = Phase.CHARGING;
        }

        if (balanceMs >= MIN_TRIGGER_BALANCE_MS) {
            if (pendingKeyBurst && MoveUtil.hasPlayerMovement() && triggers.isSelected("Keybind")) {
                pendingKeyBurst = false;
                phase = Phase.RELEASING;
            } else if (shouldAutoRelease()) {
                pendingKeyBurst = false;
                phase = Phase.RELEASING;
            }
        }

        applyTimerSpeed();
    }

    private void applyTimerSpeed() {
        if (isEnvironmentBlocked() || pauseTicks > 0) {
            if (TimerUtil.getTimer() != 1.0f && (Timer.getInstance() == null || !Timer.getInstance().isState())) {
                TimerUtil.resetTimer();
            }
            return;
        }

        switch (phase) {
            case CHARGING -> {
                if (BunnyHop.getInstance() != null && BunnyHop.getInstance().isLagging()) {
                    TimerUtil.resetTimer();
                } else {
                    TimerUtil.setTimer(chargeSpeed.getValue());
                }
            }
            case RELEASING -> {
                if (balanceMs <= SAFETY_RESERVE_MS) {
                    finishRelease();
                } else {
                    TimerUtil.setTimer(releaseSpeed.getValue());
                }
            }
            case READY, IDLE -> TimerUtil.resetTimer();
        }
    }

    private void tryTriggerRelease() {
        if (isEnvironmentBlocked() || pauseTicks > 0) return;
        if (balanceMs >= MIN_TRIGGER_BALANCE_MS) {
            phase = Phase.RELEASING;
            TimerUtil.setTimer(releaseSpeed.getValue());
        }
    }

    private void finishRelease() {
        phase = Phase.IDLE;
        pendingKeyBurst = false;
        pauseTicks = cooldownTicks.getInt();
        TimerUtil.resetTimer();
    }

    private boolean canCurrentGunShoot() {
        CMData cmData = Initialization.getInstance().getManager().getCmData();
        if (cmData == null || !cmData.isHasBullets()) {
            return false;
        }
        GunDetector gunDetector = Initialization.getInstance().getManager().getGunDetector();
        GunType currentGun = gunDetector != null ? gunDetector.getCurrentGun() : null;
        if (currentGun == null || currentGun.isOther() || currentGun.isKnife() || currentGun.isGrenade()) {
            return false;
        }
        return !gunDetector.isSwitchDelayActive(1000L);
    }

    private boolean shouldAutoRelease() {
        if (triggers.isSelected("Peek Return")) {
            PeekAssist peekAssist = PeekAssist.getInstance();
            if (peekAssist != null && peekAssist.isState() && peekAssist.isReturning()) {
                return true;
            }
        }

        if (!canCurrentGunShoot()) {
            sawEnemyLastTick = false;
            return false;
        }
        if (triggers.isSelected("Target")) {
            AutoShoot autoShoot = AutoShoot.getInstance();
            if (autoShoot != null && autoShoot.isState() && autoShoot.getCurrentTarget() != null) {
                return true;
            }
            TriggerBot triggerBot = TriggerBot.getInstance();
            if (triggerBot != null && triggerBot.isState() && triggerBot.getLastTarget() != null) {
                return true;
            }
        }

        boolean checkTargetSight = triggers.isSelected("Target");
        boolean checkPeek = triggers.isSelected("Peek Predict") && MoveUtil.hasPlayerMovement();
        if (!checkTargetSight && !checkPeek) {
            sawEnemyLastTick = false;
            return false;
        }

        CMData cmData = Initialization.getInstance().getManager().getCmData();
        if (cmData == null || !cmData.isAnyEnemyAlive()) {
            sawEnemyLastTick = false;
            return false;
        }

        Vec3d currentEye = mc.player.getEyePos();
        double maxDist = triggerRange.getValue();
        GunDetector gunDetector = Initialization.getInstance().getManager().getGunDetector();
        GunType currentGun = gunDetector != null ? gunDetector.getCurrentGun() : null;
        if (currentGun != null && Settings.getInstance() != null) {
            float gunRange = Settings.getInstance().getRange(currentGun);
            if (gunRange > 0.0f) {
                maxDist = Math.min(maxDist, gunRange);
            }
        }
        BackTrack bt = BackTrack.getInstance();
        boolean btActive = bt != null && bt.isState();

        boolean currentlySeeingEnemy = false;
        for (CMPlayer enemy : cmData.getPlayers()) {
            if (enemy == null || !enemy.isAlive() || enemy.isTeammate()) continue;
            Vec3d enemyPos = enemy.getLerpedPos();
            if (enemyPos != null && currentEye.distanceTo(enemyPos) <= maxDist && hasEnemyEdgeSight(currentEye, enemyPos)) {
                currentlySeeingEnemy = true;
                break;
            }
            if (btActive) {
                BackTrack.InterpolatedSnapshot snap = bt.getInterpolatedSnapshot(enemy);
                if (snap != null && snap.pos() != null && currentEye.distanceTo(snap.pos()) <= maxDist
                        && hasEnemyEdgeSight(currentEye, snap.pos())) {
                    currentlySeeingEnemy = true;
                    break;
                }
            }
        }

        if (checkTargetSight && currentlySeeingEnemy && !sawEnemyLastTick) {
            sawEnemyLastTick = true;
            return true;
        }
        sawEnemyLastTick = currentlySeeingEnemy;

        if (checkPeek && !currentlySeeingEnemy) {
            int steps = predictTicks.getInt();
            double eyeHeight = mc.player.getEyeHeight(mc.player.getPose());
            PlayerSimulation sim = PlayerSimulation.fromClientPlayer(
                    PlayerSimulation.SimulatedPlayerInput.fromClientPlayer(mc.player.input.playerInput)
            );
            for (int tick = 1; tick <= steps; tick++) {
                sim.tick();
                Vec3d futureEye = sim.pos.add(0, eyeHeight, 0);
                for (CMPlayer enemy : cmData.getPlayers()) {
                    if (enemy == null || !enemy.isAlive() || enemy.isTeammate()) continue;
                    Vec3d basePos = enemy.getPos() != null ? enemy.getPos() : enemy.getLerpedPos();
                    if (basePos != null) {
                        Vec3d enemyVel = Vec3d.ZERO;
                        if (enemy.getPos() != null && enemy.getPrevPos() != null) {
                            Vec3d delta = enemy.getPos().subtract(enemy.getPrevPos());
                            if (delta.horizontalLengthSquared() <= 0.36) {
                                enemyVel = new Vec3d(delta.x, 0, delta.z);
                            }
                        }
                        Vec3d predictedEnemyPos = basePos.add(enemyVel.multiply(tick));
                        if (futureEye.distanceTo(predictedEnemyPos) <= maxDist
                                && hasEnemyEdgeSight(futureEye, predictedEnemyPos)) {
                            return true;
                        }
                    }
                    if (btActive) {
                        BackTrack.InterpolatedSnapshot snap = bt.getInterpolatedSnapshot(enemy);
                        if (snap != null && snap.pos() != null && futureEye.distanceTo(snap.pos()) <= maxDist
                                && hasEnemyEdgeSight(futureEye, snap.pos())) {
                            return true;
                        }
                    }
                }
            }
        }

        return false;
    }

    private boolean hasEnemyEdgeSight(Vec3d eye, Vec3d enemyPos) {
        Vec3d toEnemy = enemyPos.subtract(eye);
        double horizLen = Math.hypot(toEnemy.x, toEnemy.z);
        double sideX = horizLen > 1e-4 ? (-toEnemy.z / horizLen) * 0.28 : 0.28;
        double sideZ = horizLen > 1e-4 ? (toEnemy.x / horizLen) * 0.28 : 0.0;

        return hasLineOfSight(eye, enemyPos.add(0, 1.5, 0))
                || hasLineOfSight(eye, enemyPos.add(sideX, 1.5, sideZ))
                || hasLineOfSight(eye, enemyPos.add(-sideX, 1.5, -sideZ))
                || hasLineOfSight(eye, enemyPos.add(0, 0.95, 0))
                || hasLineOfSight(eye, enemyPos.add(sideX, 0.95, sideZ))
                || hasLineOfSight(eye, enemyPos.add(-sideX, 0.95, -sideZ));
    }

    private boolean hasLineOfSight(Vec3d start, Vec3d end) {
        if (mc.world == null || mc.player == null) return false;
        BlockHitResult hit = mc.world.raycast(new RaycastContext(
                start,
                end,
                RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE,
                mc.player
        ));
        return hit == null || hit.getType() == HitResult.Type.MISS;
    }
}
