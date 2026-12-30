package ezdlc.countermine.combat.ml;

import ezdlc.IMinecraft;
import ezdlc.Initialization;
import ezdlc.countermine.combat.HumanizedAimEngine;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.countermine.model.ModelHitbox;
import ezdlc.util.math.MathUtils;
import ezdlc.util.ray.Angle;
import ezdlc.util.ray.AngleConnection;
import lombok.Getter;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class NeuralAimEngine implements IMinecraft {
    public record Params(
            String sourceMode,
            boolean silent,
            boolean spraying,
            float speedScale,
            float variance,
            boolean switchDelayEnabled,
            float switchDelayMs,
            boolean controlRecoil,
            float targetRecoilYaw,
            float targetRecoilPitch,
            HumanizedAimEngine.Params fallbackParams
    ) {
    }

    private final MotionMatchEngine motionMatch = new MotionMatchEngine();
    private final HumanizedAimEngine fallbackEngine = new HumanizedAimEngine();

    private NeuralModel boundModel = null;
    private NeuralModel.State modelState = null;

    @Getter
    private float currentYaw = 0.0f;
    @Getter
    private float currentPitch = 0.0f;
    @Getter
    private boolean initialized = false;
    @Getter
    private boolean postShotActive = false;
    @Getter
    private boolean returningSilent = false;

    private long lastFrameNs = 0L;
    private int lastClientTick = Integer.MIN_VALUE;
    private float lastTickProgress = 0.0f;
    private float tickStepYaw = 0.0f;
    private float tickStepPitch = 0.0f;
    private float tickAppliedYaw = 0.0f;
    private float tickAppliedPitch = 0.0f;

    private float lastAppliedYaw = 0.0f;
    private float lastAppliedPitch = 0.0f;
    private float prevDYaw = 0.0f;
    private float prevDPitch = 0.0f;
    private float prevPrevDYaw = 0.0f;
    private float prevPrevDPitch = 0.0f;
    private int consecutiveIdleTicks = 0;

    private static final int ENEMY_LAG_MAX_TICKS = 5;

    private Vec3d lastEyePos = null;
    private Vec3d lastAimPos = null;
    private final float[] enemyVelYawBuf = new float[ENEMY_LAG_MAX_TICKS];
    private final float[] enemyVelPitchBuf = new float[ENEMY_LAG_MAX_TICKS];
    private int enemyVelBufIdx = 0;
    private int enemyVelBufCount = 0;
    private int activeEnemyLagTicks = 3;
    private long nextEnemyLagShiftMs = 0L;
    private float lastRawEnemyVelYaw = 0.0f;
    private float smoothEnemyVelYaw = 0.0f;
    private float smoothEnemyVelPitch = 0.0f;
    private float assistGainYaw = 0.90f;
    private float assistGainPitch = 0.85f;
    private float targetAssistGainYaw = 0.90f;
    private float targetAssistGainPitch = 0.85f;
    private long nextAssistShiftMs = 0L;
    private float lastAssistYaw = 0.0f;
    private float lastAssistPitch = 0.0f;
    private float prevAssistYaw = 0.0f;
    private float prevAssistPitch = 0.0f;
    private static final int RECOIL_LAG_MAX_TICKS = 2;

    private float appliedRecoilYaw = 0.0f;
    private float appliedRecoilPitch = 0.0f;
    private float lastKnownRecoilYaw = 0.0f;
    private float lastKnownRecoilPitch = 0.0f;
    private float prevTickRecYaw = 0.0f;
    private float lastRecStepYaw = 0.0f;
    private float delayedRecYaw = 0.0f;
    private float delayedRecPitch = 0.0f;
    private final float[] recTargetYawBuf = new float[RECOIL_LAG_MAX_TICKS];
    private final float[] recTargetPitchBuf = new float[RECOIL_LAG_MAX_TICKS];
    private int recBufIdx = 0;
    private int recBufCount = 0;
    private int activeRecoilLagTicks = 1;
    private float recFollowRateYaw = 15.0f;
    private float recFollowRatePitch = 17.0f;
    private long nextRecTuneShiftMs = 0L;
    private float pendingRecYaw = 0.0f;
    private float pendingRecPitch = 0.0f;

    private UUID currentTargetUuid = null;
    private UUID lastActiveTargetUuid = null;
    private long lastActiveTargetMs = 0L;
    private long switchHoldUntilMs = 0L;
    private long lastShotMs = 0L;

    private int postShotTicksLeft = 0;
    private float postLastDist = 15.0f;
    private float postLastAngSize = 1.0f;
    private float postLastVelYaw = 0.0f;
    private float postLastVelPitch = 0.0f;
    private boolean postLastScoped = false;
    private boolean usingFallback = false;

    private double aimOffsetX = 0.0;
    private double aimOffsetY = 0.0;
    private double aimOffsetZ = 0.0;
    private double aimOffsetTargetX = 0.0;
    private double aimOffsetTargetY = 0.0;
    private double aimOffsetTargetZ = 0.0;
    private long nextOffsetShiftMs = 0L;

    public void markFrameNow() {
        lastFrameNs = System.nanoTime();
        fallbackEngine.markFrameNow();
    }

    public void trackIdleHandMotion() {
        fallbackEngine.trackIdleHandMotion();
    }

    public boolean isSwitchHolding() {
        return switchHoldUntilMs > 0L && System.currentTimeMillis() < switchHoldUntilMs;
    }

    public void notifyShot() {
        lastShotMs = System.currentTimeMillis();
    }

    public void resetAll() {
        initialized = false;
        postShotActive = false;
        returningSilent = false;
        lastFrameNs = 0L;
        lastClientTick = Integer.MIN_VALUE;
        lastTickProgress = 0.0f;
        tickStepYaw = 0.0f;
        tickStepPitch = 0.0f;
        tickAppliedYaw = 0.0f;
        tickAppliedPitch = 0.0f;
        prevDYaw = 0.0f;
        prevDPitch = 0.0f;
        prevPrevDYaw = 0.0f;
        prevPrevDPitch = 0.0f;
        consecutiveIdleTicks = 1;
        resetVelocityTracking();
        lastAssistYaw = 0.0f;
        lastAssistPitch = 0.0f;
        prevAssistYaw = 0.0f;
        prevAssistPitch = 0.0f;
        appliedRecoilYaw = 0.0f;
        appliedRecoilPitch = 0.0f;
        lastKnownRecoilYaw = 0.0f;
        lastKnownRecoilPitch = 0.0f;
        resetRecoilLag();
        pendingRecYaw = 0.0f;
        pendingRecPitch = 0.0f;
        assistGainYaw = 0.90f;
        assistGainPitch = 0.85f;
        targetAssistGainYaw = 0.90f;
        targetAssistGainPitch = 0.85f;
        nextAssistShiftMs = 0L;
        currentTargetUuid = null;
        lastActiveTargetUuid = null;
        lastActiveTargetMs = 0L;
        switchHoldUntilMs = 0L;
        postShotTicksLeft = 0;
        postLastVelYaw = 0.0f;
        postLastVelPitch = 0.0f;
        usingFallback = false;
        resetAimOffset();
        motionMatch.reset();
        if (modelState != null) {
            modelState.reset();
        }
        fallbackEngine.resetAll();
    }

    public void beginPostShot(boolean silent) {
        if (usingFallback) {
            if (silent) {
                fallbackEngine.beginReturning(true);
            } else {
                fallbackEngine.beginCoasting(true);
            }
            return;
        }
        if (!initialized || mc.player == null) {
            resetAll();
            return;
        }
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        if (silent) {
            float remDeg = (float) Math.hypot(
                    MathHelper.wrapDegrees(mc.player.getYaw() - currentYaw),
                    mc.player.getPitch() - currentPitch
            );
            float rate = 2.6f + rng.nextFloat() * 1.9f;
            int tail = 3 + (int) Math.round(Math.abs(rng.nextGaussian()) * 3.0);
            returningSilent = true;
            postShotActive = false;
            postShotTicksLeft = MathHelper.clamp((int) Math.ceil(remDeg / rate) + tail, 6, 26);
            currentTargetUuid = null;
            return;
        }
        if (!postShotActive) {
            postShotActive = true;
            returningSilent = false;
            postShotTicksLeft = MathHelper.clamp(4 + (int) Math.round(Math.abs(rng.nextGaussian()) * 2.8), 3, 12);
            currentTargetUuid = null;
            switchHoldUntilMs = 0L;
        }
    }

    public boolean isReturning() {
        if (usingFallback) {
            return fallbackEngine.isReturning() || fallbackEngine.isCoasting();
        }
        return postShotActive || returningSilent;
    }

    public boolean stepPostShot(Params p) {
        if (usingFallback) {
            if (p.silent()) {
                return fallbackEngine.stepSilentReturn(p.fallbackParams(), 0.4f, 1.5f, false) != null;
            }
            return fallbackEngine.stepCoast();
        }
        if ((!postShotActive && !returningSilent) || !initialized || mc.player == null) {
            resetAll();
            return false;
        }

        if (!p.silent()) {
            float mouseDeltaYaw = MathHelper.wrapDegrees(mc.player.getYaw() - lastAppliedYaw);
            float mouseDeltaPitch = mc.player.getPitch() - lastAppliedPitch;
            float gcd = (float) MathUtils.computeGcd();
            if (Math.hypot(mouseDeltaYaw, mouseDeltaPitch) > Math.max(gcd * 1.3f, 0.14f)) {
                resetAll();
                return false;
            }
        }

        int curTick = mc.player.age;
        if (curTick != lastClientTick) {
            finishCurrentTickRemainder();
            if (postShotTicksLeft <= 0) {
                resetAll();
                return false;
            }
            lastClientTick = curTick;
            lastTickProgress = 0.0f;
            postShotTicksLeft--;

            float yd = returningSilent ? MathHelper.wrapDegrees(mc.player.getYaw() - currentYaw) : 0.0f;
            float pd = returningSilent ? (mc.player.getPitch() - currentPitch) : 0.0f;

            if (returningSilent) {
                float rem = (float) Math.hypot(yd, pd);
                if (rem <= Math.max(0.8f, (float) MathUtils.computeGcd() * 2.5f)) {
                    resetAll();
                    return false;
                }
            }

            postLastVelYaw *= 0.55f;
            postLastVelPitch *= 0.55f;
            float phase = returningSilent ? 0.0f : (0.92f + ThreadLocalRandom.current().nextFloat() * 0.08f);
            float[] step = predictTickStep(
                    p, yd, pd,
                    returningSilent ? 0.0f : postLastVelYaw,
                    returningSilent ? 0.0f : postLastVelPitch,
                    postLastDist, postLastAngSize,
                    0.0f, 0.0f,
                    postLastScoped, phase
            );
            prevAssistYaw = lastAssistYaw;
            prevAssistPitch = lastAssistPitch;
            lastAssistYaw = 0.0f;
            lastAssistPitch = 0.0f;

            if (step == null) {
                resetAll();
                return false;
            }

            if (returningSilent) {
                step[0] = MathHelper.clamp(step[0], -NeuralModel.MAX_YAW_STEP, NeuralModel.MAX_YAW_STEP);
                step[1] = MathHelper.clamp(step[1], -NeuralModel.MAX_PITCH_STEP, NeuralModel.MAX_PITCH_STEP);
                startNewTickStep(step[0], step[1]);
                finishCurrentTickRemainder();
            } else {
                startNewTickStep(step[0], step[1]);
            }
        }

        if (returningSilent) {
            return true;
        }
        applySubTick(false);
        return true;
    }

    public Angle getSilentReturnAngle(Params p) {
        if (usingFallback) {
            return fallbackEngine.stepSilentReturn(p.fallbackParams(), 0.4f, 1.5f, false);
        }
        if (!stepPostShot(p)) {
            return null;
        }
        Angle ref = AngleConnection.INSTANCE.getSafeServerAngle();
        return Angle.adjustSensitivity(currentYaw, currentPitch, ref.getYaw(), ref.getPitch());
    }

    public Angle stepAim(CMPlayer target, Vec3d aimPos, Params p, boolean silentChanged) {
        AimDatasetStore store = AimDatasetStore.getInstance();
        store.ensureLoaded();

        NeuralModel model = resolveModel(store, p.sourceMode());
        List<AimEpisode> episodes = resolveDataset(store, p.sourceMode());

        if (model == null && !motionMatch.isAvailable(episodes)) {
            if (!usingFallback) {
                resetAll();
                usingFallback = true;
            }
            Angle res = fallbackEngine.stepAim(target, aimPos, p.fallbackParams(), silentChanged);
            currentYaw = fallbackEngine.getCurrentYaw();
            currentPitch = fallbackEngine.getCurrentPitch();
            initialized = fallbackEngine.isInitialized();
            return res;
        }

        if (usingFallback) {
            resetAll();
            usingFallback = false;
        }

        long nowNs = System.nanoTime();
        float dt = computeDeltaTime(nowNs);
        long nowMs = System.currentTimeMillis();

        postShotActive = false;
        returningSilent = false;

        boolean newTarget = currentTargetUuid == null || !currentTargetUuid.equals(target.getUuid());
        long gapMs = Math.max(0L, nowMs - lastActiveTargetMs);
        float recency = (float) Math.exp(-gapMs / 950.0);
        if (newTarget && lastActiveTargetUuid != null && !lastActiveTargetUuid.equals(target.getUuid())
                && recency > 0.08f
                && p.switchDelayEnabled() && p.switchDelayMs() > 1.0f) {
            double z = MathHelper.clamp(ThreadLocalRandom.current().nextGaussian(), -1.8, 2.4);
            float skewed = (float) Math.exp(z * 0.22);
            float delay = p.switchDelayMs() * skewed * (0.45f + 0.55f * recency);
            switchHoldUntilMs = nowMs + (long) MathHelper.clamp(delay, 0.0f, 360.0f);
        }
        lastActiveTargetUuid = target.getUuid();
        lastActiveTargetMs = nowMs;

        if (isSwitchHolding()) {
            currentTargetUuid = target.getUuid();
            initIfNeeded(p.silent());
            syncMouseDelta(p.silent(), silentChanged);
            if (p.silent()) {
                Angle ref = AngleConnection.INSTANCE.getSafeServerAngle();
                return Angle.adjustSensitivity(currentYaw, currentPitch, ref.getYaw(), ref.getPitch());
            }
            lastAppliedYaw = mc.player.getYaw();
            lastAppliedPitch = mc.player.getPitch();
            return new Angle(mc.player.getYaw(), mc.player.getPitch());
        }

        initIfNeeded(p.silent());
        syncMouseDelta(p.silent(), silentChanged);

        if (newTarget) {
            currentTargetUuid = target.getUuid();
            resetVelocityTracking();
            lastAssistYaw = 0.0f;
            lastAssistPitch = 0.0f;
            prevAssistYaw = 0.0f;
            prevAssistPitch = 0.0f;
            consecutiveIdleTicks = Math.max(1, consecutiveIdleTicks);
            sampleAimOffset(target, aimPos, nowMs, true);
            sampleAssistGains(nowMs, true);
            motionMatch.reset();
        } else {
            updateAimOffset(target, aimPos, nowMs, dt);
            updateAssistGains(nowMs, dt);
        }

        float desiredRecYaw = p.controlRecoil() ? p.targetRecoilYaw() : 0.0f;
        float desiredRecPitch = p.controlRecoil() ? p.targetRecoilPitch() : 0.0f;
        pendingRecYaw += desiredRecYaw - lastKnownRecoilYaw;
        pendingRecPitch += desiredRecPitch - lastKnownRecoilPitch;
        lastKnownRecoilYaw = desiredRecYaw;
        lastKnownRecoilPitch = desiredRecPitch;

        float prevAppliedRecYaw = appliedRecoilYaw;
        float prevAppliedRecPitch = appliedRecoilPitch;
        float recAlphaYaw = 1.0f - (float) Math.exp(-dt * recFollowRateYaw);
        float recAlphaPitch = 1.0f - (float) Math.exp(-dt * recFollowRatePitch);
        appliedRecoilYaw += (delayedRecYaw - appliedRecoilYaw) * recAlphaYaw;
        appliedRecoilPitch += (delayedRecPitch - appliedRecoilPitch) * recAlphaPitch;
        float dRecYaw = appliedRecoilYaw - prevAppliedRecYaw;
        float dRecPitch = appliedRecoilPitch - prevAppliedRecPitch;
        if (Math.abs(dRecYaw) > 1e-6f || Math.abs(dRecPitch) > 1e-6f) {
            currentYaw = MathHelper.wrapDegrees(currentYaw - dRecYaw);
            currentPitch = MathHelper.clamp(currentPitch - dRecPitch, -89.9f, 89.9f);
        }

        int curTick = mc.player.age;
        if (curTick != lastClientTick) {
            int tickGap = lastClientTick >= 0 ? (curTick - lastClientTick) : 1;
            lastClientTick = curTick;
            lastTickProgress = 0.0f;
            finishCurrentTickRemainder();

            float tickRecStepYaw = desiredRecYaw - prevTickRecYaw;
            prevTickRecYaw = desiredRecYaw;
            boolean recYawFlip = Math.abs(lastRecStepYaw) > 0.05f
                    && Math.abs(tickRecStepYaw) > 0.05f
                    && lastRecStepYaw * tickRecStepYaw < 0.0f;
            if (Math.abs(tickRecStepYaw) > 0.05f) {
                lastRecStepYaw = tickRecStepYaw;
            }
            if (recYawFlip) {
                ThreadLocalRandom rng = ThreadLocalRandom.current();
                activeRecoilLagTicks = rng.nextDouble() < 0.55 ? 2 : 1;
                recFollowRateYaw = MathHelper.clamp(10.5f + (float) rng.nextGaussian() * 1.8f, 8.0f, 13.5f);
                nextRecTuneShiftMs = nowMs + rng.nextLong(220L, 480L);
            } else if (nextRecTuneShiftMs == 0L || nowMs >= nextRecTuneShiftMs) {
                sampleRecoilTuning(nowMs);
            }
            delayedRecYaw = readDelayedFrom(recTargetYawBuf, recBufIdx, recBufCount, activeRecoilLagTicks, RECOIL_LAG_MAX_TICKS);
            delayedRecPitch = readDelayedFrom(recTargetPitchBuf, recBufIdx, recBufCount, activeRecoilLagTicks, RECOIL_LAG_MAX_TICKS);
            recTargetYawBuf[recBufIdx] = desiredRecYaw;
            recTargetPitchBuf[recBufIdx] = desiredRecPitch;
            recBufIdx = (recBufIdx + 1) % RECOIL_LAG_MAX_TICKS;
            if (recBufCount < RECOIL_LAG_MAX_TICKS) {
                recBufCount++;
            }

            Vec3d eye = mc.player.getEyePos();
            Vec3d effectiveAimPos = applyAimOffset(target, aimPos);
            Vec3d toTarget = effectiveAimPos.subtract(eye);
            float dist = MathHelper.clamp((float) toTarget.length(), 0.5f, 120.0f);
            float angSize = (float) Math.toDegrees(Math.atan2(0.28, Math.max(0.5, dist)));
            float targetYaw = MathHelper.wrapDegrees((float) Math.toDegrees(Math.atan2(toTarget.z, toTarget.x)) - 90.0f);
            float targetPitch = MathHelper.clamp((float) -Math.toDegrees(Math.atan2(toTarget.y, Math.hypot(toTarget.x, toTarget.z))), -89.9f, 89.9f);

            boolean scoped = isScoped();
            postLastDist = dist;
            postLastAngSize = angSize;
            postLastScoped = scoped;

            float pureYaw = MathHelper.wrapDegrees(currentYaw + appliedRecoilYaw);
            float purePitch = MathHelper.clamp(currentPitch + appliedRecoilPitch, -89.9f, 89.9f);
            float yawDiff = MathHelper.wrapDegrees(targetYaw - pureYaw);
            float pitchDiff = targetPitch - purePitch;

            float selfVelYaw = 0.0f;
            float selfVelPitch = 0.0f;
            float enemyVelYaw = 0.0f;
            float enemyVelPitch = 0.0f;
            if (lastEyePos != null && lastAimPos != null && tickGap >= 1 && tickGap <= 3) {
                float[] prevAng = computeAngles(lastEyePos, lastAimPos);
                float[] selfAng = computeAngles(eye, lastAimPos);
                float[] curAng = computeAngles(eye, aimPos);
                selfVelYaw = MathHelper.clamp(MathHelper.wrapDegrees(selfAng[0] - prevAng[0]) / tickGap, -12.0f, 12.0f);
                selfVelPitch = MathHelper.clamp((selfAng[1] - prevAng[1]) / tickGap, -6.0f, 6.0f);
                enemyVelYaw = MathHelper.clamp(MathHelper.wrapDegrees(curAng[0] - selfAng[0]) / tickGap, -12.0f, 12.0f);
                enemyVelPitch = MathHelper.clamp((curAng[1] - selfAng[1]) / tickGap, -6.0f, 6.0f);
            } else if (tickGap > 3) {
                resetVelocityTracking();
            }
            lastEyePos = eye;
            lastAimPos = aimPos;

            boolean enemyReversal = lastRawEnemyVelYaw * enemyVelYaw < -0.35f;
            lastRawEnemyVelYaw = enemyVelYaw;
            if (enemyReversal || nextEnemyLagShiftMs == 0L || nowMs >= nextEnemyLagShiftMs) {
                activeEnemyLagTicks = sampleEnemyLagTicks();
                nextEnemyLagShiftMs = nowMs + ThreadLocalRandom.current().nextLong(900L, 2200L);
            }

            float delayedEnemyYaw = readDelayed(enemyVelYawBuf, activeEnemyLagTicks);
            float delayedEnemyPitch = readDelayed(enemyVelPitchBuf, activeEnemyLagTicks);
            enemyVelYawBuf[enemyVelBufIdx] = enemyVelYaw;
            enemyVelPitchBuf[enemyVelBufIdx] = enemyVelPitch;
            enemyVelBufIdx = (enemyVelBufIdx + 1) % ENEMY_LAG_MAX_TICKS;
            if (enemyVelBufCount < ENEMY_LAG_MAX_TICKS) {
                enemyVelBufCount++;
            }

            smoothEnemyVelYaw = updateTrackVelocity(smoothEnemyVelYaw, delayedEnemyYaw);
            smoothEnemyVelPitch = updateTrackVelocity(smoothEnemyVelPitch, delayedEnemyPitch);

            boolean verticalMove = Math.abs(enemyVelPitch) > 0.45f || Math.abs(smoothEnemyVelPitch) > 0.45f;
            float effPitchGain = assistGainPitch * (verticalMove ? 0.78f : 1.0f);
            float assistYaw = model != null
                    ? MathHelper.clamp(computeTrackAssist(yawDiff, selfVelYaw + smoothEnemyVelYaw, assistGainYaw), -12.0f, 12.0f)
                    : 0.0f;
            float assistPitch = model != null
                    ? MathHelper.clamp(computeTrackAssist(pitchDiff, selfVelPitch + smoothEnemyVelPitch, effPitchGain), -6.0f, 6.0f)
                    : 0.0f;

            float perceivedVelYaw = selfVelYaw + delayedEnemyYaw;
            float perceivedVelPitch = selfVelPitch + delayedEnemyPitch;
            postLastVelYaw = MathHelper.clamp(perceivedVelYaw - assistYaw, -25.0f, 25.0f);
            postLastVelPitch = MathHelper.clamp(perceivedVelPitch - assistPitch, -25.0f, 25.0f);

            boolean recentShot = p.spraying() || (nowMs - lastShotMs) < 220L;
            float phase = recentShot ? 0.5f : 0.0f;

            float[] step = predictTickStep(
                    p, yawDiff, pitchDiff,
                    postLastVelYaw,
                    postLastVelPitch,
                    dist, angSize,
                    MathHelper.clamp(pendingRecYaw, -15.0f, 15.0f),
                    MathHelper.clamp(pendingRecPitch, -15.0f, 15.0f),
                    scoped, phase
            );

            if (step == null) {
                step = new float[]{0.0f, 0.0f};
            }

            step[0] = MathHelper.clamp(step[0] + assistYaw, -NeuralModel.MAX_YAW_STEP, NeuralModel.MAX_YAW_STEP);
            step[1] = MathHelper.clamp(step[1] + assistPitch, -NeuralModel.MAX_PITCH_STEP, NeuralModel.MAX_PITCH_STEP);

            prevAssistYaw = lastAssistYaw;
            prevAssistPitch = lastAssistPitch;
            lastAssistYaw = assistYaw;
            lastAssistPitch = assistPitch;

            startNewTickStep(step[0], step[1]);
            if (p.silent()) {
                finishCurrentTickRemainder();
            }
            pendingRecYaw = 0.0f;
            pendingRecPitch = 0.0f;
        }

        return applySubTick(p.silent());
    }

    private float[] predictTickStep(
            Params p,
            float yawDiff, float pitchDiff,
            float tVelYaw, float tVelPitch,
            float dist, float angSize,
            float recYaw, float recPitch,
            boolean scoped, float phase
    ) {
        AimDatasetStore store = AimDatasetStore.getInstance();
        NeuralModel model = resolveModel(store, p.sourceMode());
        List<AimEpisode> episodes = resolveDataset(store, p.sourceMode());

        if (model != null) {
            if (boundModel != model || modelState == null) {
                boundModel = model;
                modelState = model.createState();
            }
            float relPrevDYaw = prevDYaw - lastAssistYaw;
            float relPrevDPitch = prevDPitch - lastAssistPitch;
            float relPrevPrevDYaw = prevPrevDYaw - prevAssistYaw;
            float relPrevPrevDPitch = prevPrevDPitch - prevAssistPitch;
            float effRecYaw = model.hasRecoilSupport() ? recYaw : 0.0f;
            float effRecPitch = model.hasRecoilSupport() ? recPitch : 0.0f;
            float effScoped = (scoped && model.hasScopedSupport()) ? 1.0f : 0.0f;
            double[] features = NeuralModel.encodeFeatures(
                    yawDiff, pitchDiff,
                    tVelYaw, tVelPitch,
                    dist, angSize,
                    relPrevDYaw, relPrevDPitch,
                    relPrevDYaw - relPrevPrevDYaw, relPrevDPitch - relPrevPrevDPitch,
                    consecutiveIdleTicks,
                    effRecYaw, effRecPitch,
                    effScoped, phase
            );
            NeuralModel.DrawResult draw = model.sampleStep(features, modelState, p.variance(), p.speedScale());
            return new float[]{draw.dYaw(), draw.dPitch()};
        }

        if (motionMatch.isAvailable(episodes)) {
            return motionMatch.stepTick(episodes, yawDiff, pitchDiff, scoped, phase, p.speedScale(), p.variance());
        }
        return null;
    }

    private NeuralModel resolveModel(AimDatasetStore store, String sourceMode) {
        if ("Dataset".equalsIgnoreCase(sourceMode)) {
            return null;
        }
        return store.getNeuralModel();
    }

    private List<AimEpisode> resolveDataset(AimDatasetStore store, String sourceMode) {
        if ("Model".equalsIgnoreCase(sourceMode)) {
            return null;
        }
        return store.getMotionMatchEpisodes();
    }

    private void startNewTickStep(float stepYaw, float stepPitch) {
        prevPrevDYaw = prevDYaw;
        prevPrevDPitch = prevDPitch;
        prevDYaw = stepYaw;
        prevDPitch = stepPitch;
        if (Math.hypot(stepYaw, stepPitch) < 0.01f) {
            consecutiveIdleTicks = Math.min(12, consecutiveIdleTicks + 1);
        } else {
            consecutiveIdleTicks = 0;
        }
        tickStepYaw = stepYaw;
        tickStepPitch = stepPitch;
        tickAppliedYaw = 0.0f;
        tickAppliedPitch = 0.0f;
    }

    private void finishCurrentTickRemainder() {
        float remY = tickStepYaw - tickAppliedYaw;
        float remP = tickStepPitch - tickAppliedPitch;
        if (Math.abs(remY) > 1e-5f || Math.abs(remP) > 1e-5f) {
            currentYaw = MathHelper.wrapDegrees(currentYaw + remY);
            currentPitch = MathHelper.clamp(currentPitch + remP, -89.9f, 89.9f);
            tickAppliedYaw = tickStepYaw;
            tickAppliedPitch = tickStepPitch;
        }
    }

    private Angle applySubTick(boolean silent) {
        if (silent) {
            Angle ref = AngleConnection.INSTANCE.getSafeServerAngle();
            return Angle.adjustSensitivity(currentYaw, currentPitch, ref.getYaw(), ref.getPitch());
        }

        float rawProgress = mc.getRenderTickCounter() != null
                ? MathHelper.clamp(mc.getRenderTickCounter().getTickProgress(false), 0.0f, 1.0f)
                : 1.0f;
        lastTickProgress = Math.max(lastTickProgress, rawProgress);
        float desiredY = evalSubTickCurve(prevPrevDYaw, tickStepYaw, lastTickProgress);
        float desiredP = evalSubTickCurve(prevPrevDPitch, tickStepPitch, lastTickProgress);
        float deltaY = desiredY - tickAppliedYaw;
        float deltaP = desiredP - tickAppliedPitch;
        tickAppliedYaw = desiredY;
        tickAppliedPitch = desiredP;

        currentYaw = MathHelper.wrapDegrees(currentYaw + deltaY);
        currentPitch = MathHelper.clamp(currentPitch + deltaP, -89.9f, 89.9f);

        Angle adjusted = Angle.adjustSensitivity(currentYaw, currentPitch, mc.player.getYaw(), mc.player.getPitch());
        mc.player.setYaw(adjusted.getYaw());
        mc.player.setPitch(adjusted.getPitch());
        lastAppliedYaw = adjusted.getYaw();
        lastAppliedPitch = adjusted.getPitch();
        return adjusted;
    }

    static float evalSubTickCurve(float prevStep, float step, float p) {
        if (Math.abs(step) < 1e-6f || p <= 0.0f) {
            return 0.0f;
        }
        if (p >= 1.0f) {
            return step;
        }
        float absStep = Math.abs(step);
        float rawM0 = (prevStep * step > 0.0f)
                ? (0.65f * prevStep + 0.35f * step)
                : (0.45f * step);
        float m0Mag = Math.max(0.25f * absStep, Math.min(1.75f * absStep, Math.abs(rawM0)));
        float m0 = Math.copySign(m0Mag, step);
        float p2 = p * p;
        float p3 = p2 * p;
        return (p3 - 2.0f * p2 + p) * m0 + (-2.0f * p3 + 3.0f * p2) * step + (p3 - p2) * step;
    }

    private void initIfNeeded(boolean silent) {
        if (initialized) return;
        if (silent) {
            Angle start = AngleConnection.INSTANCE.getCurrentAngle() != null
                    ? AngleConnection.INSTANCE.getCurrentAngle()
                    : AngleConnection.INSTANCE.getSafeServerAngle();
            currentYaw = start.getYaw();
            currentPitch = start.getPitch();
        } else {
            currentYaw = mc.player.getYaw();
            currentPitch = mc.player.getPitch();
            lastAppliedYaw = currentYaw;
            lastAppliedPitch = currentPitch;
        }
        appliedRecoilYaw = 0.0f;
        appliedRecoilPitch = 0.0f;
        lastKnownRecoilYaw = 0.0f;
        lastKnownRecoilPitch = 0.0f;
        resetRecoilLag();
        initialized = true;
    }

    private void syncMouseDelta(boolean silent, boolean silentChanged) {
        if (silent) return;
        if (silentChanged) {
            lastAppliedYaw = mc.player.getYaw();
            lastAppliedPitch = mc.player.getPitch();
            return;
        }
        float mouseDeltaYaw = MathHelper.wrapDegrees(mc.player.getYaw() - lastAppliedYaw);
        float mouseDeltaPitch = mc.player.getPitch() - lastAppliedPitch;
        if (Math.abs(mouseDeltaYaw) > 0.001f || Math.abs(mouseDeltaPitch) > 0.001f) {
            currentYaw = MathHelper.wrapDegrees(currentYaw + mouseDeltaYaw);
            currentPitch = MathHelper.clamp(currentPitch + mouseDeltaPitch, -89.9f, 89.9f);
            float remY = tickStepYaw - tickAppliedYaw;
            if (mouseDeltaYaw * remY > 0.0f) {
                float absorbY = Math.min(Math.abs(mouseDeltaYaw), Math.abs(remY));
                tickAppliedYaw += Math.copySign(absorbY, remY);
            }
            float remP = tickStepPitch - tickAppliedPitch;
            if (mouseDeltaPitch * remP > 0.0f) {
                float absorbP = Math.min(Math.abs(mouseDeltaPitch), Math.abs(remP));
                tickAppliedPitch += Math.copySign(absorbP, remP);
            }
            lastAppliedYaw = mc.player.getYaw();
            lastAppliedPitch = mc.player.getPitch();
        }
    }

    private void resetAimOffset() {
        aimOffsetX = 0.0;
        aimOffsetY = 0.0;
        aimOffsetZ = 0.0;
        aimOffsetTargetX = 0.0;
        aimOffsetTargetY = 0.0;
        aimOffsetTargetZ = 0.0;
        nextOffsetShiftMs = 0L;
    }

    private void sampleAimOffset(CMPlayer target, Vec3d aimPos, long nowMs, boolean snap) {
        double[] lim = resolveAimOffsetLimits(target, aimPos);
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        double tx = MathHelper.clamp(rng.nextGaussian() * lim[0] * 0.55, -lim[0], lim[0]);
        double ty = MathHelper.clamp(rng.nextGaussian() * lim[1] * 0.55, -lim[1], lim[1]);
        double tz = MathHelper.clamp(rng.nextGaussian() * lim[2] * 0.55, -lim[2], lim[2]);
        aimOffsetTargetX = tx;
        aimOffsetTargetY = ty;
        aimOffsetTargetZ = tz;
        if (snap) {
            aimOffsetX = tx;
            aimOffsetY = ty;
            aimOffsetZ = tz;
        }
        nextOffsetShiftMs = nowMs + rng.nextLong(380L, 760L);
    }

    private void updateAimOffset(CMPlayer target, Vec3d aimPos, long nowMs, float dt) {
        if (nextOffsetShiftMs == 0L || nowMs >= nextOffsetShiftMs) {
            sampleAimOffset(target, aimPos, nowMs, false);
        }
        double alpha = MathHelper.clamp(dt * 3.2, 0.0, 1.0);
        aimOffsetX += (aimOffsetTargetX - aimOffsetX) * alpha;
        aimOffsetY += (aimOffsetTargetY - aimOffsetY) * alpha;
        aimOffsetZ += (aimOffsetTargetZ - aimOffsetZ) * alpha;
    }

    private Vec3d applyAimOffset(CMPlayer target, Vec3d aimPos) {
        double[] lim = resolveAimOffsetLimits(target, aimPos);
        double ox = MathHelper.clamp(aimOffsetX, -lim[0], lim[0]);
        double oy = MathHelper.clamp(aimOffsetY, -lim[1], lim[1]);
        double oz = MathHelper.clamp(aimOffsetZ, -lim[2], lim[2]);
        return aimPos.add(ox, oy, oz);
    }

    static double[] resolveAimOffsetLimits(CMPlayer target, Vec3d aimPos) {
        double maxH = 0.085;
        double maxV = 0.075;
        if (target == null || aimPos == null) {
            return new double[]{maxH, maxV, maxH};
        }
        List<ModelHitbox> hitboxes = target.getHitboxes(true);
        if (hitboxes != null) {
            for (ModelHitbox hb : hitboxes) {
                if (hb != null && hb.getAabb() != null && hb.contains(aimPos)) {
                    Box b = hb.getAabb();
                    double mx = Math.min(aimPos.x - b.minX, b.maxX - aimPos.x);
                    double my = Math.min(aimPos.y - b.minY, b.maxY - aimPos.y);
                    double mz = Math.min(aimPos.z - b.minZ, b.maxZ - aimPos.z);
                    return new double[]{
                            Math.max(0.0, Math.min(maxH, mx * 0.45)),
                            Math.max(0.0, Math.min(maxV, my * 0.45)),
                            Math.max(0.0, Math.min(maxH, mz * 0.45))
                    };
                }
            }
        }
        return new double[]{maxH, maxV, maxH};
    }

    private void sampleAssistGains(long nowMs, boolean snap) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        targetAssistGainYaw = MathHelper.clamp(0.88f + (float) rng.nextGaussian() * 0.08f, 0.72f, 1.02f);
        targetAssistGainPitch = MathHelper.clamp(0.80f + (float) rng.nextGaussian() * 0.08f, 0.65f, 0.95f);
        if (snap) {
            assistGainYaw = targetAssistGainYaw;
            assistGainPitch = targetAssistGainPitch;
        }
        nextAssistShiftMs = nowMs + rng.nextLong(650L, 1650L);
    }

    private void updateAssistGains(long nowMs, float dt) {
        if (nextAssistShiftMs == 0L || nowMs >= nextAssistShiftMs) {
            sampleAssistGains(nowMs, false);
        }
        float alpha = MathHelper.clamp(dt * 2.2f, 0.0f, 1.0f);
        assistGainYaw += (targetAssistGainYaw - assistGainYaw) * alpha;
        assistGainPitch += (targetAssistGainPitch - assistGainPitch) * alpha;
    }

    private void sampleRecoilTuning(long nowMs) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        activeRecoilLagTicks = rng.nextDouble() < 0.72 ? 1 : 2;
        recFollowRateYaw = MathHelper.clamp(14.5f + (float) rng.nextGaussian() * 2.5f, 10.5f, 20.0f);
        recFollowRatePitch = MathHelper.clamp(17.5f + (float) rng.nextGaussian() * 2.8f, 12.5f, 23.0f);
        nextRecTuneShiftMs = nowMs + rng.nextLong(500L, 1100L);
    }

    private void resetRecoilLag() {
        prevTickRecYaw = 0.0f;
        lastRecStepYaw = 0.0f;
        delayedRecYaw = 0.0f;
        delayedRecPitch = 0.0f;
        recBufIdx = 0;
        recBufCount = 0;
        activeRecoilLagTicks = 1;
        recFollowRateYaw = 15.0f;
        recFollowRatePitch = 17.0f;
        nextRecTuneShiftMs = 0L;
        for (int i = 0; i < RECOIL_LAG_MAX_TICKS; i++) {
            recTargetYawBuf[i] = 0.0f;
            recTargetPitchBuf[i] = 0.0f;
        }
    }

    private static float readDelayedFrom(float[] buf, int idx, int count, int lagTicks, int cap) {
        int clampedLag = MathHelper.clamp(lagTicks, 1, cap);
        if (count < clampedLag) {
            return 0.0f;
        }
        return buf[(idx - clampedLag + cap) % cap];
    }

    private static int sampleEnemyLagTicks() {
        double u = ThreadLocalRandom.current().nextDouble();
        if (u < 0.18) return 2;
        if (u < 0.62) return 3;
        if (u < 0.88) return 4;
        return 5;
    }

    private void resetVelocityTracking() {
        lastEyePos = null;
        lastAimPos = null;
        enemyVelBufIdx = 0;
        enemyVelBufCount = 0;
        activeEnemyLagTicks = sampleEnemyLagTicks();
        nextEnemyLagShiftMs = 0L;
        lastRawEnemyVelYaw = 0.0f;
        smoothEnemyVelYaw = 0.0f;
        smoothEnemyVelPitch = 0.0f;
        for (int i = 0; i < ENEMY_LAG_MAX_TICKS; i++) {
            enemyVelYawBuf[i] = 0.0f;
            enemyVelPitchBuf[i] = 0.0f;
        }
    }

    private float readDelayed(float[] buf, int lagTicks) {
        int clampedLag = MathHelper.clamp(lagTicks, 1, ENEMY_LAG_MAX_TICKS);
        if (enemyVelBufCount < clampedLag) {
            return 0.0f;
        }
        int idx = (enemyVelBufIdx - clampedLag + ENEMY_LAG_MAX_TICKS) % ENEMY_LAG_MAX_TICKS;
        return buf[idx];
    }

    private static float[] computeAngles(Vec3d from, Vec3d to) {
        double dx = to.x - from.x;
        double dy = to.y - from.y;
        double dz = to.z - from.z;
        float yaw = MathHelper.wrapDegrees((float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0f);
        float pitch = MathHelper.clamp((float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))), -89.9f, 89.9f);
        return new float[]{yaw, pitch};
    }

    private static float updateTrackVelocity(float current, float target) {
        float alpha = (current * target < 0.0f)
                ? 0.50f
                : (Math.abs(target) < Math.abs(current) ? 0.55f : 0.38f);
        float next = current + (target - current) * alpha;
        if (Math.abs(target) < 0.05f && Math.abs(next) < 0.25f) {
            return 0.0f;
        }
        return next;
    }

    private static float computeTrackAssist(float diff, float smoothVel, float baseGain) {
        if (Math.abs(smoothVel) < 0.12f) {
            return 0.0f;
        }
        float scale = 1.0f;
        if (diff * smoothVel < 0.0f && Math.abs(diff) > 8.0f) {
            scale = MathHelper.clamp(1.0f - (Math.abs(diff) - 8.0f) / 14.0f, 0.0f, 1.0f);
        }
        return smoothVel * baseGain * scale;
    }

    private float computeDeltaTime(long nowNs) {
        float dt = lastFrameNs > 0L ? (nowNs - lastFrameNs) / 1_000_000_000.0f : (1.0f / 60.0f);
        lastFrameNs = nowNs;
        return MathHelper.clamp(dt, 0.001f, 0.05f);
    }

    private boolean isScoped() {
        if (mc.player != null && mc.player.isUsingSpyglass()) {
            return true;
        }
        var inst = Initialization.getInstance();
        return inst != null && inst.getManager() != null && inst.getManager().getGunDetector() != null
                && inst.getManager().getGunDetector().getScopeType().inScope();
    }
}
