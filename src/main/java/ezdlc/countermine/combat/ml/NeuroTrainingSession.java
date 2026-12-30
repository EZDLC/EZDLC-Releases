package ezdlc.countermine.combat.ml;

import ezdlc.IMinecraft;
import ezdlc.countermine.trackers.gun.GunDetector;
import ezdlc.countermine.trackers.gun.GunType;
import ezdlc.events.api.EventHandler;
import ezdlc.events.api.EventManager;
import ezdlc.events.api.types.Priority;
import ezdlc.events.impl.DeathEvent;
import ezdlc.events.impl.DrawEvent;
import ezdlc.events.impl.GameLeftEvent;
import ezdlc.events.impl.PacketEvent;
import ezdlc.events.impl.TickEvent;
import ezdlc.events.impl.WorldChangeEvent;
import ezdlc.events.impl.WorldRenderEvent;
import ezdlc.Initialization;
import ezdlc.modules.impl.legit.AimRecorder;
import ezdlc.modules.impl.legit.NoRecoil;
import ezdlc.modules.impl.legit.TriggerBot;
import ezdlc.modules.impl.legit.aimassist.AimAssist;
import ezdlc.modules.impl.rage.autoshoot.AutoShoot;
import ezdlc.screens.clickgui.ColorMath;
import ezdlc.screens.clickgui.UiColorUtils;
import ezdlc.screens.hud.HudStyle;
import ezdlc.util.math.MathUtils;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.Render3D;
import ezdlc.util.render.font.Fonts;
import ezdlc.util.string.chat.ChatMessage;
import net.minecraft.network.packet.c2s.play.HandSwingC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

public final class NeuroTrainingSession implements IMinecraft {
    private static final NeuroTrainingSession INSTANCE = new NeuroTrainingSession();

    private static final int DEFAULT_TARGET_COUNT = 0;
    private static final int MIN_TARGET_COUNT = 5;
    private static final int MAX_TARGET_COUNT = 2000;
    private static final int SETTLE_TICKS_MIN = 3;
    private static final int SETTLE_TICKS_MAX = 5;
    private static final long WAIT_MIN_MS = 350L;
    private static final long WAIT_MAX_MS = 950L;
    private static final long FLICK_TIMEOUT_MS = 2800L;
    private static final long TURN_TIMEOUT_MS = 3200L;
    private static final long STRAFE_TIMEOUT_MS = 10500L;
    private static final long TRACK_TIMEOUT_MS = 12000L;
    private static final double TARGET_RADIUS_BLOCKS = 0.33;
    private static final double FEATURE_ANG_RADIUS_BLOCKS = 0.28;

    private enum State {
        IDLE,
        WAIT,
        ACTIVE,
        SETTLE
    }

    public enum DrillFilter {
        MIX,
        FLICK,
        TURN,
        STRAFE,
        TRACK,
        MICRO,
        PEEK,
        VERTICAL,
        CLOSE
    }

    private enum Mode {
        FLICK,
        TURN,
        STRAFE,
        TRACK,
        MICRO,
        PEEK,
        VERTICAL,
        CLOSE
    }

    private static final class FrameSnapshot {
        long timeMs;
        float playerYaw;
        float playerPitch;
        float prevDYaw;
        float prevDPitch;
        float dYaw;
        float dPitch;
        float accelYaw;
        float accelPitch;
        int idleTicks;
        float scoped;
        boolean attack;
    }

    private boolean initialized;
    private State state = State.IDLE;
    private DrillFilter drillFilter = DrillFilter.MIX;
    private Mode mode = Mode.FLICK;
    private boolean paused;
    private long pauseStartedMs;
    private long screenPausedMs;

    private int totalTargets;
    private int completedCount;
    private int savedCount;
    private long sessionId;

    private long waitEndMs;
    private long targetSpawnMs;
    private int holdTicks;
    private int holdRequiredTicks = 2;
    private int settleTicksLeft;
    private int ticksSinceAttack = 255;

    private Vec3d anchorEye = Vec3d.ZERO;
    private Vec3d prevTargetPos = Vec3d.ZERO;
    private Vec3d targetPos = Vec3d.ZERO;
    private Vec3d targetBasePos = Vec3d.ZERO;
    private Vec3d strafeAxis = Vec3d.ZERO;
    private double strafeSpeedBpt;
    private double strafeOffset;
    private double strafeVel;
    private int strafeDir = 1;
    private int strafeTicksLeft;
    private int strafePauseTicks;
    private boolean strafeOneWay;
    private double strafeBound = 2.4;
    private double strafeYOffset;
    private double strafeTargetY;
    private Vec3d trackDirection = Vec3d.ZERO;
    private double trackTargetSpeedBpt;
    private int trackPhaseTicksLeft;
    private int trackSpeedState;
    private int offTargetGraceTicks;

    private long lastHudFrameNs;
    private float trainerHudAnim;
    private float fitHudAnim;
    private float animPillW;
    private float animHoldProgress;
    private float hitPulse;
    private float toastAnim;
    private String toastTag = "";
    private String toastBody = "";
    private int toastAccent = 0xFF38BDF8;
    private long toastExpireMs;

    private boolean hasPrevAngle;
    private float prevYaw;
    private float prevPitch;
    private float prevDYaw;
    private float prevDPitch;
    private float prevPrevDYaw;
    private float prevPrevDPitch;
    private int consecutiveIdleTicks;

    private boolean hasLastTargetAngle;
    private float lastTargetYaw;
    private float lastTargetPitch;

    private boolean attackedThisTick;
    private boolean hadMoveTowardTarget;
    private long lastReactionMs = -1L;
    private long reactionSumMs;
    private int reactionSamples;

    private AimEpisode activeEpisode;

    private boolean restoreAutoShoot;
    private boolean restoreAimAssist;
    private boolean restoreTriggerBot;
    private boolean restoreAimRecorder;
    private boolean restoreNoRecoilSilent;

    private NeuroTrainingSession() {
    }

    public static NeuroTrainingSession getInstance() {
        return INSTANCE;
    }

    public void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        EventManager.register(this);
    }

    public boolean isActive() {
        return state != State.IDLE;
    }

    public String getHudSummary() {
        if (state == State.IDLE) {
            return "IDLE";
        }
        String progress = totalTargets > 0 ? (completedCount + "/" + totalTargets) : String.valueOf(completedCount);
        String tag = paused ? "PAUSED" : mode.name();
        return tag + " " + progress + " (saved=" + savedCount + ")";
    }

    public boolean isPaused() {
        return paused;
    }

    public boolean togglePause() {
        if (state == State.IDLE) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (!paused) {
            paused = true;
            pauseStartedMs = now;
            hasPrevAngle = false;
            attackedThisTick = false;
            pushToast("PAUSED", "Тренажёр на паузе (.neuro pause)", 0xFFF59E0B, 2800L);
        } else {
            long pausedDur = Math.max(0L, now - pauseStartedMs);
            shiftTimers(pausedDur);
            paused = false;
            pauseStartedMs = 0L;
            hasPrevAngle = false;
            pushToast("RESUME", "Тренажёр продолжен", 0xFF38BDF8, 1800L);
        }
        return true;
    }

    private void shiftTimers(long deltaMs) {
        if (deltaMs <= 0L) {
            return;
        }
        if (waitEndMs > 0L) {
            waitEndMs += deltaMs;
        }
        if (targetSpawnMs > 0L) {
            targetSpawnMs += deltaMs;
        }
    }

    public static DrillFilter parseFilter(String raw) {
        if (raw == null) {
            return null;
        }
        return switch (raw.trim().toLowerCase(Locale.US)) {
            case "mix", "all" -> DrillFilter.MIX;
            case "flick", "flicks" -> DrillFilter.FLICK;
            case "turn", "180", "turn180", "hard", "wide" -> DrillFilter.TURN;
            case "strafe", "strafes" -> DrillFilter.STRAFE;
            case "track", "tracking", "glide", "follow" -> DrillFilter.TRACK;
            case "micro", "precision" -> DrillFilter.MICRO;
            case "peek", "counterstrafe" -> DrillFilter.PEEK;
            case "vertical", "vert", "height" -> DrillFilter.VERTICAL;
            case "close", "cqc", "fast" -> DrillFilter.CLOSE;
            default -> null;
        };
    }

    public boolean start(int requestedCount) {
        return start(requestedCount, DrillFilter.MIX);
    }

    public boolean start(int requestedCount, DrillFilter filter) {
        if (mc.player == null || mc.world == null) {
            return false;
        }
        if (state != State.IDLE) {
            stop(false);
        }

        captureAndDisableConflicts();
        AimDatasetStore store = AimDatasetStore.getInstance();
        store.ensureLoaded();

        this.drillFilter = filter != null ? filter : DrillFilter.MIX;
        totalTargets = requestedCount > 0 ? MathHelper.clamp(requestedCount, MIN_TARGET_COUNT, MAX_TARGET_COUNT) : DEFAULT_TARGET_COUNT;
        completedCount = 0;
        savedCount = 0;
        sessionId = System.currentTimeMillis();
        lastReactionMs = -1L;
        reactionSumMs = 0L;
        reactionSamples = 0;

        resetMotionHistory();
        activeEpisode = null;
        paused = false;
        pauseStartedMs = 0L;
        screenPausedMs = 0L;
        scheduleNextWait();

        String limitText = totalTargets > 0 ? (totalTargets + " целей") : "до .neuro stop";
        sendStyledChat(
                Text.empty()
                        .append(Text.literal("[TRAIN] ").formatted(Formatting.AQUA))
                        .append(Text.literal("Старт ").formatted(Formatting.WHITE))
                        .append(Text.literal(this.drillFilter.name()).formatted(Formatting.GOLD))
                        .append(Text.literal(" · база ").formatted(Formatting.GRAY))
                        .append(Text.literal(store.getActiveDatasetName()).formatted(Formatting.WHITE))
                        .append(Text.literal(" (" + store.getEpisodeCount() + " эп., " + limitText + ")").formatted(Formatting.GRAY))
        );
        pushToast(this.drillFilter.name(), "База " + store.getActiveDatasetName() + " · " + limitText, 0xFF38BDF8, 2600L);
        return true;
    }

    public void stop(boolean autoTrain) {
        if (state == State.IDLE) {
            return;
        }
        if (state == State.SETTLE) {
            tryCommitEpisode();
        }
        state = State.IDLE;
        paused = false;
        pauseStartedMs = 0L;
        screenPausedMs = 0L;
        activeEpisode = null;
        resetMotionHistory();
        restoreConflicts();

        if (mc.player != null) {
            long avgMs = reactionSamples > 0 ? Math.round(reactionSumMs / (double) reactionSamples) : -1L;
            String reactText = avgMs > 0L ? ", ср. реакция " + avgMs + " мс" : "";
            String countText = totalTargets > 0 ? (completedCount + "/" + totalTargets) : String.valueOf(completedCount);
            sendStyledChat(
                    Text.empty()
                            .append(Text.literal("[OK] ").formatted(Formatting.GREEN))
                            .append(Text.literal("Сессия завершена: ").formatted(Formatting.WHITE))
                            .append(Text.literal(countText + " целей, +" + savedCount + " эп.").formatted(Formatting.GREEN))
                            .append(Text.literal(reactText).formatted(Formatting.GRAY))
            );
            pushToast("DONE", "+" + savedCount + " эп. записано" + reactText, 0xFF4ADE80, 3200L);
        }

        if (autoTrain) {
            triggerAutoTraining();
        }
    }

    private void triggerAutoTraining() {
        AimDatasetStore store = AimDatasetStore.getInstance();
        store.ensureLoaded();
        int count = store.getEpisodeCount();
        int ticks = store.getTotalTickCount();
        String dsName = store.getActiveDatasetName();
        if (count < NeuralTrainer.MIN_EPISODES || store.isTraining()) {
            return;
        }
        boolean started = store.trainAsync(
                null,
                NeuralTrainer.DEFAULT_MAX_EPOCHS,
                false,
                null,
                summary -> mc.execute(() -> {
                    NeuralTrainer.DiagnosticReport diag = summary.diagnostics();
                    pushToast("READY", dsName + " · val " + String.format(Locale.US, "%.4f", summary.valLoss())
                            + (diag != null ? (" · " + diag.score() + "/100") : ""), 0xFF4ADE80, 4200L);
                    sendStyledChat(
                            Text.empty()
                                    .append(Text.literal("[OK] ").formatted(Formatting.GREEN))
                                    .append(Text.literal("Модель обучена ").formatted(Formatting.WHITE))
                                    .append(Text.literal("(" + dsName + ")").formatted(Formatting.GRAY))
                                    .append(Text.literal(String.format(Locale.US, " · val %.4f / base %.4f · %d эпх.",
                                            summary.valLoss(), summary.baselineLoss(), summary.epochsUsed())).formatted(Formatting.GREEN))
                    );
                    if (diag != null) {
                        sendDiagnosticSummary(diag);
                    }
                }),
                err -> mc.execute(() -> {
                    pushToast("ERR", err, 0xFFF43F5E, 4000L);
                    sendStyledChat(Text.empty()
                            .append(Text.literal("[ERR] ").formatted(Formatting.RED))
                            .append(Text.literal("Ошибка обучения: " + err).formatted(Formatting.RED)));
                })
        );
        if (started && mc.player != null) {
            sendStyledChat(
                    Text.empty()
                            .append(Text.literal("[ML] ").formatted(Formatting.AQUA))
                            .append(Text.literal("Запустил обучение ").formatted(Formatting.WHITE))
                            .append(Text.literal(dsName).formatted(Formatting.AQUA))
                            .append(Text.literal(" (" + count + " эп., " + ticks + " тиков)").formatted(Formatting.GRAY))
            );
        }
    }

    private void sendDiagnosticSummary(NeuralTrainer.DiagnosticReport diag) {
        Formatting scoreFmt = diag.score() >= 85 ? Formatting.GREEN : (diag.score() >= 70 ? Formatting.YELLOW : Formatting.RED);
        sendStyledChat(
                Text.empty()
                        .append(Text.literal("[TEST] ").formatted(Formatting.AQUA))
                        .append(Text.literal(diag.grade() + " (" + diag.score() + "/100) ").formatted(scoreFmt))
                        .append(Text.literal(String.format(Locale.US,
                                "микро %.0f%% · флики %.0f%% (%.0fт) · трек %.0f%% · 180° %.0f%%",
                                diag.microHitPct(), diag.flickHitPct(), diag.flickMedTicks(), diag.trackHitPct(), diag.turnHitPct()))
                                .formatted(Formatting.GRAY))
        );
        for (String rec : diag.recommendations()) {
            sendStyledChat(
                    Text.empty()
                            .append(Text.literal("[!] ").formatted(Formatting.GOLD))
                            .append(Text.literal(rec).formatted(Formatting.YELLOW))
            );
        }
    }

    @EventHandler
    public void onWorldChange(WorldChangeEvent e) {
        if (state != State.IDLE) {
            stop(false);
        }
    }

    @EventHandler
    public void onGameLeft(GameLeftEvent e) {
        if (state != State.IDLE) {
            stop(false);
        }
    }

    @EventHandler
    public void onDeath(DeathEvent e) {
        if (state != State.IDLE) {
            stop(false);
        }
    }

    @EventHandler(Priority.HIGHEST)
    public void onPacket(PacketEvent e) {
        if (state == State.IDLE || !e.isSend()) {
            return;
        }
        if (e.getPacket() instanceof PlayerActionC2SPacket p
                && p.getAction() == PlayerActionC2SPacket.Action.START_DESTROY_BLOCK) {
            attackedThisTick = true;
            e.cancel();
            return;
        }
        if (e.getPacket() instanceof HandSwingC2SPacket) {
            attackedThisTick = true;
            e.cancel();
        }
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (state == State.IDLE) {
            return;
        }
        if (mc.player == null || mc.world == null || paused || mc.currentScreen != null) {
            if (!paused && mc.currentScreen != null && screenPausedMs == 0L) {
                screenPausedMs = System.currentTimeMillis();
            }
            hasPrevAngle = false;
            attackedThisTick = false;
            return;
        }
        if (screenPausedMs > 0L) {
            shiftTimers(System.currentTimeMillis() - screenPausedMs);
            screenPausedMs = 0L;
        }

        float curYaw = mc.player.getYaw();
        float curPitch = mc.player.getPitch();
        if (!hasPrevAngle) {
            prevYaw = curYaw;
            prevPitch = curPitch;
            prevDYaw = 0.0f;
            prevDPitch = 0.0f;
            prevPrevDYaw = 0.0f;
            prevPrevDPitch = 0.0f;
            hasPrevAngle = true;
            attackedThisTick = false;
            return;
        }

        float dYaw = MathHelper.wrapDegrees(curYaw - prevYaw);
        float dPitch = curPitch - prevPitch;
        float prevAccelYaw = prevDYaw - prevPrevDYaw;
        float prevAccelPitch = prevDPitch - prevPrevDPitch;
        long nowMs = System.currentTimeMillis();
        boolean scoped = isPlayerScoped();
        boolean attackNow = attackedThisTick || (mc.options != null && mc.options.attackKey.isPressed());

        FrameSnapshot snap = new FrameSnapshot();
        snap.timeMs = nowMs;
        snap.playerYaw = prevYaw;
        snap.playerPitch = prevPitch;
        snap.prevDYaw = prevDYaw;
        snap.prevDPitch = prevDPitch;
        snap.dYaw = dYaw;
        snap.dPitch = dPitch;
        snap.accelYaw = prevAccelYaw;
        snap.accelPitch = prevAccelPitch;
        snap.idleTicks = consecutiveIdleTicks;
        snap.scoped = scoped ? 1.0f : 0.0f;
        snap.attack = attackNow;

        if (state == State.WAIT) {
            if (nowMs >= waitEndMs) {
                spawnNextTarget(curYaw, curPitch, nowMs);
            }
        } else if (state == State.ACTIVE) {
            updateTargetMotion();
            stepActiveTarget(snap);
        } else if (state == State.SETTLE) {
            updateTargetMotion();
            stepSettle(snap);
        }

        if (Math.hypot(dYaw, dPitch) < 0.01f) {
            consecutiveIdleTicks = Math.min(12, consecutiveIdleTicks + 1);
        } else {
            consecutiveIdleTicks = 0;
        }
        prevYaw = curYaw;
        prevPitch = curPitch;
        prevPrevDYaw = prevDYaw;
        prevPrevDPitch = prevDPitch;
        prevDYaw = dYaw;
        prevDPitch = dPitch;
        attackedThisTick = false;
    }

    @EventHandler
    public void onWorldRender(WorldRenderEvent e) {
        if (state != State.ACTIVE && state != State.SETTLE) {
            return;
        }
        if (mc.player == null || mc.world == null) {
            return;
        }

        float pt = e.getPartialTicks();
        Vec3d renderPos = new Vec3d(
                MathHelper.lerp(pt, prevTargetPos.x, targetPos.x),
                MathHelper.lerp(pt, prevTargetPos.y, targetPos.y),
                MathHelper.lerp(pt, prevTargetPos.z, targetPos.z)
        );

        int fillColor;
        int lineColor;
        if (state == State.SETTLE) {
            fillColor = 0x704ADE80;
            lineColor = 0xFF4ADE80;
        } else if (holdTicks > 0) {
            fillColor = 0x7022D3EE;
            lineColor = 0xFF38BDF8;
        } else {
            switch (mode) {
                case STRAFE -> {
                    fillColor = 0x604DA6FF;
                    lineColor = 0xFF7DD3FC;
                }
                case TRACK -> {
                    fillColor = 0x6034D399;
                    lineColor = 0xFF6EE7B7;
                }
                case MICRO -> {
                    fillColor = 0x60FBBF24;
                    lineColor = 0xFFFCD34D;
                }
                case PEEK -> {
                    fillColor = 0x60FB923C;
                    lineColor = 0xFFFDBA74;
                }
                case VERTICAL -> {
                    fillColor = 0x602DD4BF;
                    lineColor = 0xFF5EEAD4;
                }
                case CLOSE -> {
                    fillColor = 0x60A855F7;
                    lineColor = 0xFFC084FC;
                }
                case TURN -> {
                    fillColor = 0x60F43F5E;
                    lineColor = 0xFFFB7185;
                }
                default -> {
                    fillColor = 0x60FF5555;
                    lineColor = 0xFFFF6B6B;
                }
            }
        }

        double r = TARGET_RADIUS_BLOCKS;
        Box outer = new Box(
                renderPos.x - r, renderPos.y - r, renderPos.z - r,
                renderPos.x + r, renderPos.y + r, renderPos.z + r
        );
        Render3D.drawBox(outer, fillColor, lineColor, 2.4f, false);

        double innerR = 0.095;
        Box inner = new Box(
                renderPos.x - innerR, renderPos.y - innerR, renderPos.z - innerR,
                renderPos.x + innerR, renderPos.y + innerR, renderPos.z + innerR
        );
        Render3D.drawBox(inner, lineColor, 0xFFFFFFFF, 1.4f, false);

        if (state == State.ACTIVE) {
            Vec3d camPos = mc.player.getCameraPosVec(pt);
            Vec3d lookVec = mc.player.getRotationVec(pt);
            Vec3d tracerStart = camPos.add(lookVec.multiply(1.35));
            int tracerCol = (0xD8 << 24) | (lineColor & 0x00FFFFFF);
            Render3D.drawLineNoDepth(tracerStart, renderPos, tracerCol, 1.6f);
        }
    }

    @EventHandler
    public void onDraw(DrawEvent e) {
        if (mc.player == null) {
            return;
        }
        long nowNs = System.nanoTime();
        float dt = lastHudFrameNs > 0L ? MathHelper.clamp((nowNs - lastHudFrameNs) / 1_000_000_000.0f, 0.001f, 0.05f) : (1.0f / 60.0f);
        lastHudFrameNs = nowNs;
        long nowMs = System.currentTimeMillis();

        AimDatasetStore store = AimDatasetStore.getInstance();
        boolean trainerActive = state != State.IDLE;
        boolean fittingActive = store.isTraining();
        boolean toastActive = !toastBody.isEmpty() && nowMs < toastExpireMs;

        float ease = 1.0f - (float) Math.exp(-11.0 * dt);
        trainerHudAnim += ((trainerActive ? 1.0f : 0.0f) - trainerHudAnim) * ease;
        fitHudAnim += ((fittingActive ? 1.0f : 0.0f) - fitHudAnim) * ease;
        toastAnim += ((toastActive ? 1.0f : 0.0f) - toastAnim) * ease;
        hitPulse = Math.max(0.0f, hitPulse - dt * 2.8f);

        if (trainerHudAnim < 0.01f && fitHudAnim < 0.01f && toastAnim < 0.01f) {
            return;
        }

        float sw = Render2D.getFixedScaledWidth();
        float sh = Render2D.getFixedScaledHeight();
        float nextY = 40.0f;

        if (trainerHudAnim >= 0.01f) {
            nextY = drawTrainerPill(e, store, sw, nextY, trainerHudAnim, dt);
        }
        if (fitHudAnim >= 0.01f) {
            nextY = drawFitProgressPill(e, store, sw, nextY, fitHudAnim);
        }
        if (toastAnim >= 0.01f) {
            drawToastPill(e, sw, nextY, toastAnim);
        }

        if (trainerActive && mc.currentScreen == null && (state == State.ACTIVE || state == State.SETTLE)) {
            drawCrosshairOverlay(sw, sh, dt);
        } else {
            animHoldProgress += (0.0f - animHoldProgress) * ease;
        }
    }

    private float drawTrainerPill(DrawEvent e, AimDatasetStore store, float sw, float baseY, float alpha, float dt) {
        boolean isMenuPaused = paused || mc.currentScreen != null;
        String stateTag = isMenuPaused ? "PAUSED" : (state == State.WAIT ? "WAIT" : mode.name());
        int badgeColor = isMenuPaused ? 0xFFF59E0B : (state == State.WAIT ? 0xFF94A3B8 : getModeAccentColor(mode));

        String dsText = store.getActiveDatasetName();
        String progText = totalTargets > 0 ? (completedCount + "/" + totalTargets) : String.valueOf(completedCount);
        String savedText = "+" + savedCount;
        String totalText = "(" + store.getEpisodeCount() + ")";
        String reactText = "";
        int reactCol = UiColorUtils.getTextMuted();
        if (lastReactionMs > 0L) {
            long avg = reactionSamples > 0 ? Math.round(reactionSumMs / (double) reactionSamples) : lastReactionMs;
            reactText = lastReactionMs + "ms · avg " + avg + "ms";
            reactCol = lastReactionMs <= 260L ? 0xFF4ADE80 : (lastReactionMs <= 340L ? 0xFFE2E8F0 : 0xFFFBBF24);
        }
        String speedTag = (mode == Mode.TRACK && state == State.ACTIVE && trackSpeedState != 0)
                ? (trackSpeedState > 0 ? "FAST" : "SLOW")
                : "";
        int speedCol = trackSpeedState > 0 ? 0xFFFB7185 : 0xFF38BDF8;

        float fontSize = 6.0f;
        float badgeW = Fonts.INTER_SEMIBOLD.getWidth(stateTag, 5.5f) + 10.0f;
        float dsW = Fonts.INTER_MEDIUM.getWidth(dsText, fontSize);
        float progW = Fonts.INTER_SEMIBOLD.getWidth(progText, fontSize);
        float savedW = Fonts.INTER_SEMIBOLD.getWidth(savedText, fontSize);
        float totalW = Fonts.INTER_MEDIUM.getWidth(totalText, 5.5f);
        float reactW = reactText.isEmpty() ? 0.0f : Fonts.INTER_MEDIUM.getWidth(reactText, 5.8f);
        float speedW = speedTag.isEmpty() ? 0.0f : (Fonts.INTER_SEMIBOLD.getWidth(speedTag, 5.2f) + 8.0f);

        float targetW = 14.0f + badgeW + 8.0f + dsW + 10.0f + progW + 4.0f + savedW + 3.0f + totalW + 8.0f;
        if (!reactText.isEmpty()) {
            targetW += 10.0f + reactW;
        }
        if (!speedTag.isEmpty()) {
            targetW += 6.0f + speedW;
        }
        if (animPillW <= 1.0f) {
            animPillW = targetW;
        } else {
            animPillW += (targetW - animPillW) * Math.min(1.0f, dt * 14.0f);
        }

        float h = 17.5f;
        float slideY = (1.0f - alpha) * -8.0f;
        float x = (sw - animPillW) * 0.5f;
        float y = baseY + slideY;

        HudStyle.drawPill(e.getDrawContext(), x, y, animPillW, h, alpha, 5.5f, 0.78f);
        if (hitPulse > 0.01f) {
            int pulseCol = ColorMath.withAlpha(0xFF4ADE80, alpha * hitPulse * 0.85f);
            Render2D.outline(x, y, animPillW, h, 0.9f, pulseCol, 5.5f);
        }

        float pulseDot = 0.65f + 0.35f * (float) Math.sin(System.currentTimeMillis() * 0.006);
        int dotCol = ColorMath.withAlpha(badgeColor, alpha * (isMenuPaused ? 0.6f : pulseDot));
        Render2D.drawCircleFilled(x + 7.5f, y + h * 0.5f, 2.2f, dotCol);

        float curX = x + 13.5f;
        Render2D.rect(curX, y + 3.25f, badgeW, h - 6.5f, ColorMath.withAlpha(badgeColor, alpha * 0.18f), 3.2f);
        Render2D.outline(curX, y + 3.25f, badgeW, h - 6.5f, 0.5f, ColorMath.withAlpha(badgeColor, alpha * 0.45f), 3.2f);
        Fonts.INTER_SEMIBOLD.draw(stateTag, curX + 5.0f, y + 5.6f, 5.5f, ColorMath.withAlpha(badgeColor, alpha));
        curX += badgeW + 4.5f;

        HudStyle.drawDivider(curX, y + h * 0.5f, alpha);
        curX += 4.5f;

        Fonts.INTER_MEDIUM.draw(dsText, curX, y + 5.2f, fontSize, UiColorUtils.withAlpha(UiColorUtils.getText(), alpha));
        curX += dsW + 5.0f;

        HudStyle.drawDivider(curX, y + h * 0.5f, alpha);
        curX += 5.0f;

        Fonts.INTER_SEMIBOLD.draw(progText, curX, y + 5.2f, fontSize, UiColorUtils.withAlpha(UiColorUtils.getText(), alpha));
        curX += progW + 4.0f;

        Fonts.INTER_SEMIBOLD.draw(savedText, curX, y + 5.2f, fontSize, ColorMath.withAlpha(0xFF4ADE80, alpha));
        curX += savedW + 3.0f;

        Fonts.INTER_MEDIUM.draw(totalText, curX, y + 5.6f, 5.5f, UiColorUtils.withAlpha(UiColorUtils.getTextMuted(), alpha));
        curX += totalW;

        if (!reactText.isEmpty()) {
            curX += 5.0f;
            HudStyle.drawDivider(curX, y + h * 0.5f, alpha);
            curX += 5.0f;
            Fonts.INTER_MEDIUM.draw(reactText, curX, y + 5.4f, 5.8f, ColorMath.withAlpha(reactCol, alpha));
            curX += reactW;
        }
        if (!speedTag.isEmpty()) {
            curX += 6.0f;
            Render2D.rect(curX, y + 3.75f, speedW, h - 7.5f, ColorMath.withAlpha(speedCol, alpha * 0.18f), 2.8f);
            Fonts.INTER_SEMIBOLD.draw(speedTag, curX + 4.0f, y + 5.9f, 5.2f, ColorMath.withAlpha(speedCol, alpha));
        }

        return baseY + h + 4.0f;
    }

    private float drawFitProgressPill(DrawEvent e, AimDatasetStore store, float sw, float baseY, float alpha) {
        int ep = store.getTrainingEpoch();
        int maxEp = Math.max(1, store.getTrainingMaxEpochs());
        float frac = MathHelper.clamp(ep / (float) maxEp, 0.0f, 1.0f);
        String label = store.getTrainingLabel();
        if (label == null || label.isEmpty()) {
            label = "Обучение ML";
        }
        String right = ep > 0
                ? String.format(Locale.US, "%d/%d · val %.4f (best %.4f)", ep, maxEp, store.getTrainingValLoss(), store.getTrainingBestLoss())
                : store.getTrainingStatus();

        float w = Math.max(190.0f, Fonts.INTER_SEMIBOLD.getWidth(label, 5.8f) + Fonts.INTER_MEDIUM.getWidth(right, 5.6f) + 28.0f);
        float h = 21.0f;
        float x = (sw - w) * 0.5f;
        float y = baseY + (1.0f - alpha) * -6.0f;

        HudStyle.drawPill(e.getDrawContext(), x, y, w, h, alpha, 5.0f, 0.80f);
        int accent = UiColorUtils.getAccent();
        Fonts.INTER_SEMIBOLD.draw(label, x + 8.0f, y + 4.2f, 5.8f, ColorMath.withAlpha(accent, alpha));
        float rightW = Fonts.INTER_MEDIUM.getWidth(right, 5.6f);
        Fonts.INTER_MEDIUM.draw(right, x + w - rightW - 8.0f, y + 4.4f, 5.6f, UiColorUtils.withAlpha(UiColorUtils.getText(), alpha));

        float barX = x + 8.0f;
        float barY = y + h - 5.5f;
        float barW = w - 16.0f;
        Render2D.rect(barX, barY, barW, 2.5f, ColorMath.rgba(255, 255, 255, (int) (32 * alpha)), 1.25f);
        if (frac > 0.005f) {
            Render2D.rect(barX, barY, barW * frac, 2.5f, ColorMath.withAlpha(accent, alpha), 1.25f);
        }
        return baseY + h + 4.0f;
    }

    private void drawToastPill(DrawEvent e, float sw, float baseY, float alpha) {
        float tagW = toastTag.isEmpty() ? 0.0f : Fonts.INTER_SEMIBOLD.getWidth(toastTag, 5.4f);
        float bodyW = Fonts.INTER_MEDIUM.getWidth(toastBody, 5.8f);
        float w = 14.0f + (tagW > 0.0f ? (tagW + 9.0f) : 0.0f) + bodyW;
        float h = 14.5f;
        float x = (sw - w) * 0.5f;
        float y = baseY + (1.0f - alpha) * -5.0f;

        HudStyle.drawPill(e.getDrawContext(), x, y, w, h, alpha, 4.5f, 0.74f);
        Render2D.rect(x + 2.0f, y + 3.0f, 1.8f, h - 6.0f, ColorMath.withAlpha(toastAccent, alpha), 0.9f);

        float curX = x + 7.5f;
        if (!toastTag.isEmpty()) {
            Fonts.INTER_SEMIBOLD.draw(toastTag, curX, y + 4.3f, 5.4f, ColorMath.withAlpha(toastAccent, alpha));
            curX += tagW + 4.5f;
            HudStyle.drawDivider(curX, y + h * 0.5f, alpha);
            curX += 4.5f;
        }
        Fonts.INTER_MEDIUM.draw(toastBody, curX, y + 4.1f, 5.8f, UiColorUtils.withAlpha(UiColorUtils.getText(), alpha));
    }

    private void drawCrosshairOverlay(float sw, float sh, float dt) {
        float barW = 58.0f;
        float barH = 3.6f;
        float barX = (sw - barW) * 0.5f;
        float barY = sh * 0.5f + 16.0f;
        float targetProgress = state == State.SETTLE
                ? 1.0f
                : MathHelper.clamp(holdTicks / (float) Math.max(1, holdRequiredTicks), 0.0f, 1.0f);
        animHoldProgress += (targetProgress - animHoldProgress) * Math.min(1.0f, dt * 18.0f);

        int modeAccent = getModeAccentColor(mode);
        int barColor = state == State.SETTLE
                ? 0xFF4ADE80
                : ColorMath.interpolate(modeAccent, 0xFF4ADE80, animHoldProgress * 0.65f);
        Render2D.rect(barX, barY, barW, barH, 0xA00D131D, 1.8f);
        Render2D.outline(barX, barY, barW, barH, 0.5f, 0x38FFFFFF, 1.8f);
        if (animHoldProgress > 0.01f) {
            Render2D.rect(barX, barY, barW * animHoldProgress, barH, barColor, 1.8f);
        }

        Vec3d eye = mc.player.getEyePos();
        float[] needed = computeAngleTo(eye, targetPos);
        float yawDiff = MathHelper.wrapDegrees(needed[0] - mc.player.getYaw());
        float pitchDiff = needed[1] - mc.player.getPitch();
        if (Math.hypot(yawDiff, pitchDiff) > 6.5f) {
            String hDir = yawDiff > 5.0f ? "->" : (yawDiff < -5.0f ? "<-" : "");
            String vDir = pitchDiff < -5.0f ? "^" : (pitchDiff > 5.0f ? "v" : "");
            String dir = hDir.isEmpty() ? vDir : (vDir.isEmpty() ? hDir : hDir + " " + vDir);
            int dirColor = 0xFFFBBF24;
            if (Math.abs(yawDiff) > 55.0f) {
                int degAbs = Math.round(Math.abs(yawDiff));
                dir = yawDiff > 0.0f ? (degAbs + "° >>") : ("<< " + degAbs + "°");
                dirColor = 0xFFFB7185;
            }
            float dirW = Fonts.INTER_SEMIBOLD.getWidth(dir, 6.6f);
            float dirX = (sw - dirW) * 0.5f + MathHelper.clamp(yawDiff * 1.1f, -52.0f, 52.0f);
            float dirY = sh * 0.5f - 21.0f + MathHelper.clamp(pitchDiff * 0.6f, -24.0f, 24.0f);
            Fonts.INTER_SEMIBOLD.draw(dir, dirX, dirY, 6.6f, dirColor);
        }
    }

    private static int getModeAccentColor(Mode m) {
        return switch (m) {
            case STRAFE -> 0xFF60A5FA;
            case TRACK -> 0xFF34D399;
            case MICRO -> 0xFFFBBF24;
            case PEEK -> 0xFFFB923C;
            case VERTICAL -> 0xFF2DD4BF;
            case CLOSE -> 0xFFC084FC;
            case TURN -> 0xFFFB7185;
            default -> 0xFFE2E8F0;
        };
    }

    public void pushToast(String tag, String body, int accentColor, long durationMs) {
        this.toastTag = tag != null ? tag : "";
        this.toastBody = body != null ? body : "";
        this.toastAccent = accentColor;
        this.toastExpireMs = System.currentTimeMillis() + Math.max(800L, durationMs);
    }

    private static void sendStyledChat(MutableText body) {
        if (mc.player != null) {
            mc.player.sendMessage(
                    Text.empty()
                            .append(ChatMessage.brandmessage())
                            .append(Text.literal(" » ").formatted(Formatting.DARK_GRAY))
                            .append(body),
                    false
            );
        }
    }

    private void scheduleNextWait() {
        state = State.WAIT;
        waitEndMs = System.currentTimeMillis() + ThreadLocalRandom.current().nextLong(WAIT_MIN_MS, WAIT_MAX_MS + 1L);
    }

    private Mode pickNextMode(ThreadLocalRandom rng) {
        return switch (drillFilter) {
            case FLICK -> Mode.FLICK;
            case TURN -> Mode.TURN;
            case STRAFE -> Mode.STRAFE;
            case TRACK -> Mode.TRACK;
            case MICRO -> Mode.MICRO;
            case PEEK -> Mode.PEEK;
            case VERTICAL -> Mode.VERTICAL;
            case CLOSE -> Mode.CLOSE;
            case MIX -> {
                double p = rng.nextDouble();
                if (p < 0.28) yield Mode.FLICK;
                if (p < 0.44) yield Mode.STRAFE;
                if (p < 0.62) yield Mode.TRACK;
                if (p < 0.76) yield Mode.MICRO;
                if (p < 0.87) yield Mode.PEEK;
                if (p < 0.93) yield Mode.VERTICAL;
                yield Mode.CLOSE;
            }
        };
    }

    private void spawnNextTarget(float baseYaw, float basePitch, long nowMs) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        mode = pickNextMode(rng);
        holdRequiredTicks = switch (mode) {
            case MICRO -> 2;
            case FLICK, VERTICAL, TURN -> 3;
            case PEEK -> 5;
            case CLOSE -> 10;
            case STRAFE -> 44;
            case TRACK -> 56;
        };
        holdTicks = 0;
        offTargetGraceTicks = 0;
        trackSpeedState = 0;

        float yawOffset;
        float pitchOffset;
        double dist;
        switch (mode) {
            case MICRO -> {
                yawOffset = (rng.nextBoolean() ? 1.0f : -1.0f) * rng.nextFloat(2.5f, 8.0f);
                pitchOffset = (rng.nextBoolean() ? 1.0f : -1.0f) * rng.nextFloat(0.8f, 4.5f);
                dist = rng.nextDouble(6.0, 17.5);
            }
            case VERTICAL -> {
                yawOffset = (rng.nextBoolean() ? 1.0f : -1.0f) * rng.nextFloat(3.0f, 16.0f);
                pitchOffset = (rng.nextBoolean() ? 1.0f : -1.0f) * rng.nextFloat(14.0f, 26.0f);
                dist = rng.nextDouble(5.0, 13.0);
            }
            case PEEK -> {
                yawOffset = (rng.nextBoolean() ? 1.0f : -1.0f) * rng.nextFloat(10.0f, 28.0f);
                pitchOffset = (rng.nextBoolean() ? 1.0f : -1.0f) * rng.nextFloat(1.5f, 9.0f);
                dist = rng.nextDouble(7.0, 18.0);
            }
            case CLOSE -> {
                yawOffset = (rng.nextBoolean() ? 1.0f : -1.0f) * rng.nextFloat(14.0f, 42.0f);
                pitchOffset = (rng.nextBoolean() ? 1.0f : -1.0f) * rng.nextFloat(2.0f, 12.0f);
                dist = rng.nextDouble(3.0, 4.8);
            }
            case STRAFE -> {
                yawOffset = (rng.nextBoolean() ? 1.0f : -1.0f) * rng.nextFloat(8.0f, 24.0f);
                float maxP = rng.nextDouble() < 0.20 ? 14.0f : 7.5f;
                pitchOffset = (rng.nextBoolean() ? 1.0f : -1.0f) * rng.nextFloat(1.5f, maxP);
                dist = rng.nextDouble(6.5, 15.5);
            }
            case TRACK -> {
                yawOffset = (rng.nextBoolean() ? 1.0f : -1.0f) * rng.nextFloat(10.0f, 26.0f);
                pitchOffset = (rng.nextBoolean() ? 1.0f : -1.0f) * rng.nextFloat(2.0f, 10.0f);
                dist = rng.nextDouble(6.0, 14.5);
            }
            case TURN -> {
                float yawMag = rng.nextDouble() < 0.35 ? rng.nextFloat(65.0f, 115.0f) : rng.nextFloat(115.0f, 172.0f);
                yawOffset = (rng.nextBoolean() ? 1.0f : -1.0f) * yawMag;
                pitchOffset = (rng.nextBoolean() ? 1.0f : -1.0f) * rng.nextFloat(2.0f, 13.5f);
                dist = rng.nextDouble(5.0, 16.5);
            }
            default -> {
                yawOffset = (rng.nextBoolean() ? 1.0f : -1.0f)
                        * (rng.nextDouble() < 0.16 ? rng.nextFloat(38.0f, 58.0f) : rng.nextFloat(10.0f, 38.0f));
                float maxP = rng.nextDouble() < 0.22 ? 20.0f : 14.0f;
                pitchOffset = (rng.nextBoolean() ? 1.0f : -1.0f) * rng.nextFloat(2.5f, maxP);
                dist = rng.nextDouble(5.0, 18.5);
            }
        }
        if (pitchOffset > 0.0f && mode != Mode.VERTICAL) {
            pitchOffset *= 0.72f;
        }

        float spawnYaw = baseYaw + yawOffset;
        float spawnPitch = MathHelper.clamp(
                basePitch + pitchOffset,
                mode == Mode.VERTICAL ? -48.0f : -38.0f,
                mode == Mode.VERTICAL ? 36.0f : 26.0f
        );

        anchorEye = mc.player.getEyePos();
        Vec3d dir = directionFromAngles(spawnYaw, spawnPitch);
        targetBasePos = anchorEye.add(dir.multiply(dist));
        targetPos = targetBasePos;
        prevTargetPos = targetPos;

        Vec3d horizontalRight = new Vec3d(
                Math.cos(Math.toRadians(spawnYaw)),
                0.0,
                Math.sin(Math.toRadians(spawnYaw))
        );
        if (horizontalRight.lengthSquared() < 1e-6) {
            horizontalRight = new Vec3d(1.0, 0.0, 0.0);
        } else {
            horizontalRight = horizontalRight.normalize();
        }
        if (rng.nextBoolean()) {
            horizontalRight = horizontalRight.multiply(-1.0);
        }

        strafeTicksLeft = rng.nextInt(12, 24);
        strafePauseTicks = 0;
        strafeDir = 1;
        strafeOffset = 0.0;
        strafeVel = 0.0;
        strafeYOffset = 0.0;

        if (mode == Mode.STRAFE) {
            double roll = rng.nextDouble();
            strafeTicksLeft = rng.nextInt(16, 29);
            if (roll < 0.40) {
                strafeAxis = horizontalRight;
                strafeSpeedBpt = rng.nextDouble(0.18, 0.25);
                strafeOneWay = true;
                strafeBound = 5.4;
                strafeTargetY = rng.nextDouble() < 0.15 ? -rng.nextDouble(0.16, 0.26) : 0.0;
            } else if (roll < 0.78) {
                strafeAxis = horizontalRight;
                strafeSpeedBpt = rng.nextDouble(0.18, 0.25);
                strafeOneWay = false;
                strafeBound = 4.2;
                strafeTargetY = rng.nextDouble() < 0.15 ? -rng.nextDouble(0.16, 0.28) : 0.0;
            } else {
                double yComp = (rng.nextBoolean() ? 1.0 : -1.0) * rng.nextDouble(0.22, 0.45);
                strafeAxis = horizontalRight.add(0.0, yComp, 0.0).normalize();
                strafeSpeedBpt = rng.nextDouble(0.16, 0.22);
                strafeOneWay = rng.nextBoolean();
                strafeBound = 4.2;
                strafeTargetY = 0.0;
            }
        } else if (mode == Mode.TRACK) {
            Vec3d toPlayer = anchorEye.subtract(targetBasePos);
            Vec3d awayDir = toPlayer.lengthSquared() > 1e-6 ? toPlayer.normalize().multiply(-1.0) : dir;
            double awayWeight = rng.nextDouble(0.05, 0.45);
            double verticalWeight = rng.nextDouble() < 0.45 ? rng.nextDouble(-0.32, 0.32) : rng.nextDouble(-0.08, 0.08);
            Vec3d candidate = horizontalRight.add(awayDir.multiply(awayWeight)).add(0.0, verticalWeight, 0.0);
            trackDirection = sanitizeTrackDirection(candidate, targetBasePos, anchorEye, horizontalRight);
            strafeSpeedBpt = rng.nextDouble(0.10, 0.18);
            trackTargetSpeedBpt = strafeSpeedBpt;
            strafeVel = strafeSpeedBpt * 0.65;
            trackPhaseTicksLeft = rng.nextInt(10, 20);
            trackSpeedState = 0;
            strafeAxis = trackDirection;
            strafeOneWay = true;
            strafeBound = 18.0;
            strafeTargetY = 0.0;
        } else if (mode == Mode.PEEK) {
            strafeAxis = horizontalRight;
            strafeSpeedBpt = rng.nextDouble(0.24, 0.34);
            strafeOneWay = true;
            strafeBound = 4.2;
            strafeTicksLeft = rng.nextInt(9, 15);
            strafeTargetY = rng.nextDouble() < 0.2 ? -rng.nextDouble(0.18, 0.32) : 0.0;
        } else if (mode == Mode.CLOSE) {
            double yComp = rng.nextDouble() < 0.20 ? ((rng.nextBoolean() ? 1.0 : -1.0) * 0.20) : 0.0;
            strafeAxis = horizontalRight.add(0.0, yComp, 0.0).normalize();
            strafeSpeedBpt = rng.nextDouble(0.18, 0.25);
            strafeOneWay = rng.nextDouble() < 0.70;
            strafeBound = 3.2;
            strafeTicksLeft = rng.nextInt(10, 17);
            strafeTargetY = 0.0;
        } else {
            strafeAxis = horizontalRight;
            strafeSpeedBpt = 0.0;
            strafeOneWay = false;
            strafeBound = 2.4;
            strafeTargetY = 0.0;
        }

        activeEpisode = new AimEpisode();
        activeEpisode.ts = nowMs;
        activeEpisode.sessionId = sessionId;
        activeEpisode.gun = resolveTrainerGun();
        activeEpisode.source = "TRAINER";
        activeEpisode.sens = mc.options != null ? mc.options.getMouseSensitivity().getValue().floatValue() : 0.5f;
        activeEpisode.gcd = (float) MathUtils.computeGcd();
        activeEpisode.reactionMs = -1L;
        activeEpisode.shotReactionMs = -1L;
        activeEpisode.scoped = isPlayerScoped();

        ticksSinceAttack = 255;
        hadMoveTowardTarget = false;
        hasLastTargetAngle = false;
        targetSpawnMs = nowMs;

        Vec3d currentEye = mc.player.getEyePos();
        float[] startAngles = computeAngleTo(currentEye, targetPos);
        activeEpisode.startYawDiff = MathHelper.wrapDegrees(startAngles[0] - baseYaw);
        activeEpisode.startPitchDiff = startAngles[1] - basePitch;
        activeEpisode.startDist = (float) currentEye.distanceTo(targetPos);

        state = State.ACTIVE;
    }

    private void updateTargetMotion() {
        prevTargetPos = targetPos;
        if (mode == Mode.TRACK) {
            updateTrackMotion();
            return;
        }
        if ((mode != Mode.STRAFE && mode != Mode.PEEK && mode != Mode.CLOSE) || strafeSpeedBpt <= 0.0) {
            return;
        }
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        double desiredVel;
        if (mode == Mode.PEEK) {
            if (strafeTicksLeft > 0) {
                strafeTicksLeft--;
                desiredVel = Math.abs(strafeOffset + strafeDir * strafeSpeedBpt) >= strafeBound ? 0.0 : (strafeDir * strafeSpeedBpt);
            } else {
                desiredVel = 0.0;
            }
        } else if (strafeOneWay) {
            boolean hitBound = Math.abs(strafeOffset + strafeDir * strafeSpeedBpt) >= strafeBound;
            desiredVel = hitBound ? 0.0 : (strafeDir * strafeSpeedBpt);
            if (hitBound) {
                strafeDir = -strafeDir;
            }
        } else if (strafePauseTicks > 0) {
            strafePauseTicks--;
            desiredVel = 0.0;
            if (strafePauseTicks == 0) {
                strafeDir = -strafeDir;
                strafeTicksLeft = mode == Mode.CLOSE ? rng.nextInt(10, 17) : rng.nextInt(16, 29);
            }
        } else {
            desiredVel = strafeDir * strafeSpeedBpt;
            strafeTicksLeft--;
            boolean hitBound = Math.abs(strafeOffset + strafeDir * strafeSpeedBpt) >= strafeBound;
            if (strafeTicksLeft <= 0 || hitBound) {
                strafePauseTicks = mode == Mode.STRAFE ? rng.nextInt(2, 5) : rng.nextInt(1, 3);
            }
        }
        double velLerp = mode == Mode.STRAFE ? 0.35 : 0.5;
        strafeVel += (desiredVel - strafeVel) * velLerp;
        strafeOffset = MathHelper.clamp(strafeOffset + strafeVel, -strafeBound, strafeBound);
        strafeYOffset += (strafeTargetY - strafeYOffset) * 0.35;
        if (strafeTargetY != 0.0 && Math.abs(strafeTargetY - strafeYOffset) < 0.02 && rng.nextDouble() < 0.08) {
            strafeTargetY = strafeTargetY < -0.05 ? 0.0 : -rng.nextDouble(0.18, 0.35);
        }
        targetPos = targetBasePos.add(strafeAxis.multiply(strafeOffset)).add(0.0, strafeYOffset, 0.0);
    }

    private void updateTrackMotion() {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        if (--trackPhaseTicksLeft <= 0) {
            trackPhaseTicksLeft = rng.nextInt(10, 21);
            double roll = rng.nextDouble();
            if (roll < 0.35) {
                trackSpeedState = 0;
            } else if (roll < 0.68) {
                trackTargetSpeedBpt = MathHelper.clamp(trackTargetSpeedBpt * rng.nextDouble(1.25, 1.55), 0.07, 0.23);
                trackSpeedState = 1;
            } else {
                trackTargetSpeedBpt = MathHelper.clamp(trackTargetSpeedBpt * rng.nextDouble(0.45, 0.72), 0.07, 0.23);
                trackSpeedState = -1;
            }
            if (rng.nextDouble() < 0.35) {
                double turnRad = Math.toRadians(rng.nextDouble(-22.0, 22.0));
                double cos = Math.cos(turnRad);
                double sin = Math.sin(turnRad);
                double nx = trackDirection.x * cos - trackDirection.z * sin;
                double nz = trackDirection.x * sin + trackDirection.z * cos;
                double ny = MathHelper.clamp(trackDirection.y + rng.nextDouble(-0.12, 0.12), -0.35, 0.35);
                trackDirection = sanitizeTrackDirection(new Vec3d(nx, ny, nz), targetPos, anchorEye, trackDirection);
            }
        }

        Vec3d eye = mc.player != null ? mc.player.getEyePos() : anchorEye;
        Vec3d fromEye = targetPos.subtract(eye);
        double dist = fromEye.length();
        Vec3d dir = trackDirection;
        if (dist > 23.0 && dist > 1e-4) {
            Vec3d out = fromEye.multiply(1.0 / dist);
            double outward = dir.dotProduct(out);
            if (outward > 0.0) {
                dir = dir.subtract(out.multiply(outward));
            }
        }
        if ((fromEye.y > 7.5 && dir.y > 0.0) || (fromEye.y < -5.5 && dir.y < 0.0)) {
            dir = new Vec3d(dir.x, -dir.y * 0.5, dir.z);
        }
        trackDirection = sanitizeTrackDirection(dir, targetPos, eye, trackDirection);

        strafeVel += (trackTargetSpeedBpt - strafeVel) * 0.22;
        targetPos = targetPos.add(trackDirection.multiply(strafeVel));
    }

    private static Vec3d sanitizeTrackDirection(Vec3d candidate, Vec3d pos, Vec3d eye, Vec3d fallback) {
        Vec3d toPlayer = eye.subtract(pos);
        double distSq = toPlayer.lengthSquared();
        Vec3d d = candidate;
        if (distSq > 1e-6) {
            Vec3d toPlayerNorm = toPlayer.multiply(1.0 / Math.sqrt(distSq));
            double toward = d.dotProduct(toPlayerNorm);
            if (toward > 0.0) {
                d = d.subtract(toPlayerNorm.multiply(toward));
            }
        }
        if (d.lengthSquared() < 1e-6) {
            Vec3d horiz = new Vec3d(-toPlayer.z, 0.0, toPlayer.x);
            if (horiz.lengthSquared() < 1e-6) {
                return fallback.lengthSquared() > 1e-6 ? fallback.normalize() : new Vec3d(1.0, 0.0, 0.0);
            }
            return horiz.normalize();
        }
        return d.normalize();
    }

    private void stepActiveTarget(FrameSnapshot snap) {
        if (activeEpisode == null) {
            scheduleNextWait();
            return;
        }
        Vec3d eye = mc.player.getEyePos();
        float[] targetAngles = computeAngleTo(eye, targetPos);
        float curYawDiff = MathHelper.wrapDegrees(targetAngles[0] - mc.player.getYaw());
        float curPitchDiff = targetAngles[1] - mc.player.getPitch();
        float dist = (float) eye.distanceTo(targetPos);
        float angDist = (float) Math.hypot(curYawDiff, curPitchDiff);
        float angSize = (float) Math.toDegrees(Math.atan2(TARGET_RADIUS_BLOCKS, Math.max(0.5, dist)));
        boolean isMovingMode = mode == Mode.STRAFE || mode == Mode.TRACK || mode == Mode.CLOSE;
        float hitRadiusDeg = switch (mode) {
            case TRACK -> Math.max(2.3f, angSize * 1.55f);
            case STRAFE -> Math.max(2.4f, angSize * 1.60f);
            case CLOSE -> Math.max(3.2f, angSize * 1.55f);
            case PEEK -> Math.max(2.4f, angSize * 1.5f);
            case MICRO -> Math.max(1.9f, angSize * 1.25f);
            default -> Math.max(2.1f, angSize * 1.4f);
        };

        boolean onTarget = angDist <= hitRadiusDeg;
        if (onTarget) {
            holdTicks++;
            offTargetGraceTicks = 0;
        } else if (isMovingMode || mode == Mode.PEEK) {
            if (angDist > hitRadiusDeg * 1.35f) {
                offTargetGraceTicks++;
                if (offTargetGraceTicks >= 2) {
                    holdTicks = Math.max(0, holdTicks - 1);
                    offTargetGraceTicks = 0;
                }
            }
        } else {
            holdTicks = 0;
        }

        long timeoutMs = switch (mode) {
            case TRACK -> TRACK_TIMEOUT_MS;
            case TURN -> TURN_TIMEOUT_MS;
            case STRAFE, CLOSE, PEEK -> STRAFE_TIMEOUT_MS;
            default -> FLICK_TIMEOUT_MS;
        };
        boolean clickConfirm = snap.attack && onTarget && switch (mode) {
            case TRACK -> holdTicks >= 40;
            case STRAFE -> holdTicks >= 32;
            case CLOSE -> holdTicks >= 5;
            case PEEK -> holdTicks >= 3 || strafeTicksLeft == 0;
            default -> true;
        };
        boolean completed = holdTicks >= holdRequiredTicks || clickConfirm;

        if (completed) {
            long shotReact = snap.timeMs - targetSpawnMs;
            if (shotReact >= 50L && shotReact <= timeoutMs) {
                activeEpisode.shotReactionMs = shotReact;
            }
            activeEpisode.shotErrYaw = curYawDiff;
            activeEpisode.shotErrPitch = curPitchDiff;
            appendTickSample(snap, 0.5f, true, true);
            playHitSound();
            hitPulse = 1.0f;

            state = State.SETTLE;
            settleTicksLeft = ThreadLocalRandom.current().nextInt(SETTLE_TICKS_MIN, SETTLE_TICKS_MAX + 1);
            return;
        }

        appendTickSample(snap, 0.0f, snap.attack, true);

        if (snap.timeMs - targetSpawnMs >= timeoutMs) {
            activeEpisode = null;
            completedCount++;
            pushToast("SKIP", mode.name() + " · таймаут, пропуск", 0xFFF59E0B, 1400L);
            if (totalTargets > 0 && completedCount >= totalTargets) {
                stop(true);
            } else {
                scheduleNextWait();
            }
        }
    }

    private void stepSettle(FrameSnapshot snap) {
        appendTickSample(snap, 1.0f, false, false);
        settleTicksLeft--;
        if (settleTicksLeft <= 0) {
            tryCommitEpisode();
            completedCount++;
            if (totalTargets > 0 && completedCount >= totalTargets) {
                stop(true);
            } else {
                scheduleNextWait();
            }
        }
    }

    private void appendTickSample(FrameSnapshot snap, float phase, boolean attackFlag, boolean measureReaction) {
        if (activeEpisode == null || mc.player == null) {
            return;
        }
        Vec3d eye = mc.player.getEyePos();
        Vec3d samplePos = (prevTargetPos != null && prevTargetPos != Vec3d.ZERO) ? prevTargetPos : targetPos;
        float[] tAngles = computeAngleTo(eye, samplePos);
        float dist = Math.max(0.5f, (float) eye.distanceTo(samplePos));
        float tYaw = tAngles[0];
        float tPitch = tAngles[1];

        float tVelYaw = hasLastTargetAngle ? MathHelper.wrapDegrees(tYaw - lastTargetYaw) : 0.0f;
        float tVelPitch = hasLastTargetAngle ? (tPitch - lastTargetPitch) : 0.0f;
        lastTargetYaw = tYaw;
        lastTargetPitch = tPitch;
        hasLastTargetAngle = true;

        float yawDiff = MathHelper.wrapDegrees(tYaw - snap.playerYaw);
        float pitchDiff = tPitch - snap.playerPitch;
        float angDist = (float) Math.hypot(yawDiff, pitchDiff);
        float moveMag = (float) Math.hypot(snap.dYaw, snap.dPitch);

        if (measureReaction && !hadMoveTowardTarget && moveMag >= 0.45f && angDist > 0.25f) {
            float dot = (yawDiff * snap.dYaw + pitchDiff * snap.dPitch) / (angDist * moveMag);
            if (dot > 0.45f) {
                hadMoveTowardTarget = true;
                long rMs = snap.timeMs - targetSpawnMs;
                if (rMs >= 40L && rMs <= 1200L) {
                    activeEpisode.reactionMs = rMs;
                    lastReactionMs = rMs;
                    reactionSumMs += rMs;
                    reactionSamples++;
                }
            }
        }

        if (attackFlag) {
            ticksSinceAttack = 0;
        } else if (ticksSinceAttack < 255) {
            ticksSinceAttack++;
        }

        AimEpisode.TickSample sample = new AimEpisode.TickSample();
        sample.yawDiff = yawDiff;
        sample.pitchDiff = pitchDiff;
        sample.tVelYaw = MathHelper.clamp(tVelYaw, -25.0f, 25.0f);
        sample.tVelPitch = MathHelper.clamp(tVelPitch, -25.0f, 25.0f);
        sample.dist = MathHelper.clamp(dist, 0.5f, 120.0f);
        sample.angSize = (float) Math.toDegrees(Math.atan2(FEATURE_ANG_RADIUS_BLOCKS, dist));
        sample.prevDYaw = MathHelper.clamp(snap.prevDYaw, -NeuralModel.MAX_RECORD_STEP, NeuralModel.MAX_RECORD_STEP);
        sample.prevDPitch = MathHelper.clamp(snap.prevDPitch, -NeuralModel.MAX_RECORD_STEP, NeuralModel.MAX_RECORD_STEP);
        sample.prevAccelYaw = MathHelper.clamp(snap.accelYaw, -NeuralModel.MAX_RECORD_ACCEL, NeuralModel.MAX_RECORD_ACCEL);
        sample.prevAccelPitch = MathHelper.clamp(snap.accelPitch, -NeuralModel.MAX_RECORD_ACCEL, NeuralModel.MAX_RECORD_ACCEL);
        sample.idleTicks = snap.idleTicks;
        sample.recYaw = 0.0f;
        sample.recPitch = 0.0f;
        sample.scoped = snap.scoped;
        sample.phase = phase;
        sample.attack = attackFlag ? 1 : 0;
        sample.ticksSinceAttack = ticksSinceAttack;
        sample.dYaw = MathHelper.clamp(snap.dYaw, -NeuralModel.MAX_RECORD_STEP, NeuralModel.MAX_RECORD_STEP);
        sample.dPitch = MathHelper.clamp(snap.dPitch, -NeuralModel.MAX_RECORD_STEP, NeuralModel.MAX_RECORD_STEP);

        activeEpisode.ticks.add(sample);
    }

    private void tryCommitEpisode() {
        AimEpisode ep = activeEpisode;
        activeEpisode = null;
        if (ep == null || ep.ticks.size() < 6 || !hadMoveTowardTarget) {
            return;
        }
        int firstMove = -1;
        for (int i = 0; i < ep.ticks.size(); i++) {
            AimEpisode.TickSample t = ep.ticks.get(i);
            if (Math.hypot(t.dYaw, t.dPitch) >= 0.35f) {
                firstMove = i;
                break;
            }
        }
        if (firstMove > 1) {
            int keepFrom = firstMove - 1;
            if (ep.ticks.size() - keepFrom >= 6) {
                ep.ticks = new java.util.ArrayList<>(ep.ticks.subList(keepFrom, ep.ticks.size()));
                AimEpisode.TickSample head = ep.ticks.get(0);
                ep.startYawDiff = head.yawDiff;
                ep.startPitchDiff = head.pitchDiff;
                ep.startDist = head.dist;
            }
        }
        float totalMotion = 0.0f;
        for (AimEpisode.TickSample t : ep.ticks) {
            totalMotion += (float) Math.hypot(t.dYaw, t.dPitch);
        }
        float minMotion = mode == Mode.MICRO ? 0.7f : 1.2f;
        if (totalMotion < minMotion) {
            return;
        }
        AimDatasetStore store = AimDatasetStore.getInstance();
        store.appendEpisode(ep);
        savedCount++;
        if (mc.player != null) {
            String reactPart = ep.reactionMs > 0L ? (" · " + ep.reactionMs + "мс") : "";
            String sessionText = totalTargets > 0 ? (savedCount + "/" + totalTargets) : ("+" + savedCount);
            pushToast(
                    mode.name(),
                    sessionText + " (" + ep.ticks.size() + "т" + reactPart + ") · база " + store.getEpisodeCount(),
                    getModeAccentColor(mode),
                    1700L
            );
        }
    }

    private void showActionBar(String msg) {
        if (mc.inGameHud != null) {
            mc.inGameHud.setOverlayMessage(Text.literal(msg), false);
        }
    }

    private void playHitSound() {
        if (mc.player == null || mc.world == null) {
            return;
        }
        mc.world.playSoundClient(
                mc.player.getX(), mc.player.getY(), mc.player.getZ(),
                SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP,
                SoundCategory.PLAYERS,
                0.65F,
                mode == Mode.FLICK || mode == Mode.TURN ? 1.25F : 1.4F,
                false
        );
    }

    private String resolveTrainerGun() {
        var inst = Initialization.getInstance();
        GunDetector gd = inst != null && inst.getManager() != null ? inst.getManager().getGunDetector() : null;
        GunType gun = gd != null ? gd.getCurrentGun() : null;
        return gun != null ? gun.name() : "NEURO_TRAINER";
    }

    private boolean isPlayerScoped() {
        if (mc.player != null && mc.player.isUsingSpyglass()) {
            return true;
        }
        return mc.options != null && mc.options.useKey.isPressed();
    }

    private void captureAndDisableConflicts() {
        AutoShoot as = AutoShoot.getInstance();
        restoreAutoShoot = as != null && as.isState();
        if (restoreAutoShoot) as.setState(false);

        AimAssist aa = AimAssist.getInstance();
        restoreAimAssist = aa != null && aa.isState();
        if (restoreAimAssist) aa.setState(false);

        TriggerBot tb = TriggerBot.getInstance();
        restoreTriggerBot = tb != null && tb.isState();
        if (restoreTriggerBot) tb.setState(false);

        AimRecorder ar = AimRecorder.getInstance();
        restoreAimRecorder = ar != null && ar.isState();
        if (restoreAimRecorder) ar.setState(false);

        NoRecoil nr = NoRecoil.getInstance();
        restoreNoRecoilSilent = nr != null && nr.isState() && nr.getSilentAim().isValue();
        if (restoreNoRecoilSilent) nr.getSilentAim().setValue(false);
    }

    private void restoreConflicts() {
        if (restoreAutoShoot) {
            AutoShoot as = AutoShoot.getInstance();
            if (as != null) as.setState(true);
            restoreAutoShoot = false;
        }
        if (restoreAimAssist) {
            AimAssist aa = AimAssist.getInstance();
            if (aa != null) aa.setState(true);
            restoreAimAssist = false;
        }
        if (restoreTriggerBot) {
            TriggerBot tb = TriggerBot.getInstance();
            if (tb != null) tb.setState(true);
            restoreTriggerBot = false;
        }
        if (restoreAimRecorder) {
            AimRecorder ar = AimRecorder.getInstance();
            if (ar != null) ar.setState(true);
            restoreAimRecorder = false;
        }
        if (restoreNoRecoilSilent) {
            NoRecoil nr = NoRecoil.getInstance();
            if (nr != null) nr.getSilentAim().setValue(true);
            restoreNoRecoilSilent = false;
        }
    }

    private void resetMotionHistory() {
        hasPrevAngle = false;
        prevYaw = 0.0f;
        prevPitch = 0.0f;
        prevDYaw = 0.0f;
        prevDPitch = 0.0f;
        prevPrevDYaw = 0.0f;
        prevPrevDPitch = 0.0f;
        consecutiveIdleTicks = 0;
        hasLastTargetAngle = false;
        attackedThisTick = false;
        hadMoveTowardTarget = false;
    }

    private static Vec3d directionFromAngles(float yawDeg, float pitchDeg) {
        double yawRad = Math.toRadians(yawDeg);
        double pitchRad = Math.toRadians(pitchDeg);
        double cosPitch = Math.cos(pitchRad);
        return new Vec3d(
                -Math.sin(yawRad) * cosPitch,
                -Math.sin(pitchRad),
                Math.cos(yawRad) * cosPitch
        );
    }

    private static float[] computeAngleTo(Vec3d eye, Vec3d target) {
        double dx = target.x - eye.x;
        double dy = target.y - eye.y;
        double dz = target.z - eye.z;
        double horiz = Math.hypot(dx, dz);
        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0f;
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.max(1e-6, horiz)));
        return new float[]{MathHelper.wrapDegrees(yaw), MathHelper.clamp(pitch, -89.0f, 89.0f)};
    }
}
