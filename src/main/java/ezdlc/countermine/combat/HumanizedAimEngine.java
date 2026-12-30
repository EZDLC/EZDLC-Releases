package ezdlc.countermine.combat;

import ezdlc.IMinecraft;
import ezdlc.Initialization;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.util.math.MathUtils;
import ezdlc.util.ray.Angle;
import ezdlc.util.ray.AngleConnection;
import lombok.Getter;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class HumanizedAimEngine implements IMinecraft {
    public record Params(
            boolean humanize,
            boolean silent,
            boolean spraying,
            float speed,
            float centerStrength,
            float curveArc,
            boolean curveEasing,
            float speedVariance,
            float jitter,
            float drift,
            float boneScale,
            boolean overshootEnabled,
            float overshootAmount,
            float overshootPauseMs,
            boolean switchDelayEnabled,
            float switchDelayMs,
            boolean controlRecoil,
            float targetRecoilYaw,
            float targetRecoilPitch,
            float maxStepMultiplier
    ) {
    }

    @Getter
    private float currentYaw = 0.0f;
    @Getter
    private float currentPitch = 0.0f;
    @Getter
    private boolean initialized = false;
    @Getter
    private boolean returning = false;
    @Getter
    private boolean coasting = false;
    @Getter
    private boolean overshootActive = false;
    @Getter
    private boolean overshootHolding = false;
    @Getter
    private boolean overshootRecovering = false;

    private long lastFrameNs = 0L;
    private float lastAppliedYaw = 0.0f;
    private float lastAppliedPitch = 0.0f;
    private float lastMouseDeltaYaw = 0.0f;
    private float lastMouseDeltaPitch = 0.0f;
    private float angularVelYaw = 0.0f;
    private float angularVelPitch = 0.0f;
    private float handVelYaw = 0.0f;
    private float handVelPitch = 0.0f;
    private float lastHandYaw = 0.0f;
    private float lastHandPitch = 0.0f;
    private long lastHandSampleNs = 0L;
    private boolean handSampleInit = false;
    private long coastUntilMs = 0L;
    private float coastDecayRate = 11.0f;
    private float coastDriftYaw = 0.0f;
    private float coastDriftPitch = 0.0f;
    private float appliedRecoilYaw = 0.0f;
    private float appliedRecoilPitch = 0.0f;

    private UUID currentTargetUuid = null;
    private UUID lastActiveTargetUuid = null;
    private long lastActiveTargetMs = 0L;
    private long switchHoldUntilMs = 0L;
    private long returnHoldUntilMs = 0L;
    private float initialTotalDiff = 0.0f;
    private float curveSeed = 1.0f;
    private float curveSkew = 1.0f;
    private int flickCurveType = 0;
    private float flickAxisLead = 0.0f;
    private float flickSpeedBias = 1.0f;
    private float flickPeakPos = 0.28f;
    private float flickAccelTimeMs = 38.0f;
    private float flickStartFrac = 0.48f;
    private float flickNearSpeed = 0.54f;
    private float flickPeakBoost = 1.62f;
    private long flickStartMs = 0L;
    private float smoothedProfileMult = 1.0f;

    private float overshootYawOffset = 0.0f;
    private float overshootPitchOffset = 0.0f;
    private float overshootMag = 0.0f;
    private long overshootStartMs = 0L;
    private long overshootHoldUntilMs = 0L;
    private long overshootRecoverStartMs = 0L;
    private long postOvershootSettleUntilMs = 0L;

    private float returnArcSeed = 1.0f;
    private float returnArcSkew = 1.0f;
    private float returnInitialDiff = 0.0f;

    private float ouSpeedMod = 1.0f;
    private float ouDriftYaw = 0.0f;
    private float ouDriftPitch = 0.0f;
    private float ouJitterYaw = 0.0f;
    private float ouJitterPitch = 0.0f;
    private float ouBoneX = 0.0f;
    private float ouBoneY = 0.0f;
    private float ouBoneZ = 0.0f;

    private float trackFloatYaw = 0.0f;
    private float trackFloatPitch = 0.0f;
    private float trackFloatTargetYaw = 0.0f;
    private float trackFloatTargetPitch = 0.0f;
    private long nextTrackFloatMs = 0L;

    private Vec3d perceivedAimPos = null;
    private Vec3d lastRawAimPos = null;
    private Vec3d smoothedAimPos = null;
    private Vec3d smoothedTargetVel = Vec3d.ZERO;
    private long lastPerceptionNs = 0L;
    private long strafeLagUntilMs = 0L;
    private long nextMicroStepMs = 0L;
    private long nextCrossAxisMs = 0L;

    public void markFrameNow() {
        lastFrameNs = System.nanoTime();
    }

    public void trackIdleHandMotion() {
        if (mc.player == null) {
            handSampleInit = false;
            handVelYaw = 0.0f;
            handVelPitch = 0.0f;
            return;
        }
        long nowNs = System.nanoTime();
        float py = mc.player.getYaw();
        float pp = mc.player.getPitch();
        if (!handSampleInit) {
            lastHandYaw = py;
            lastHandPitch = pp;
            lastHandSampleNs = nowNs;
            handSampleInit = true;
            handVelYaw = 0.0f;
            handVelPitch = 0.0f;
            return;
        }
        float dt = lastHandSampleNs > 0L ? MathHelper.clamp((nowNs - lastHandSampleNs) / 1_000_000_000.0f, 0.001f, 0.05f) : (1.0f / 60.0f);
        lastHandSampleNs = nowNs;
        float dy = MathHelper.wrapDegrees(py - lastHandYaw);
        float dp = pp - lastHandPitch;
        lastHandYaw = py;
        lastHandPitch = pp;
        float alpha = 1.0f - (float) Math.exp(-dt * 24.0f);
        float iy = MathHelper.clamp(dy / dt, -260.0f, 260.0f);
        float ip = MathHelper.clamp(dp / dt, -260.0f, 260.0f);
        handVelYaw += (iy - handVelYaw) * alpha;
        handVelPitch += (ip - handVelPitch) * alpha;
    }

    public void onDeactivate() {
        if (!returning) {
            lastFrameNs = 0L;
        }
    }

    public boolean isSwitchHolding() {
        return switchHoldUntilMs > 0L && System.currentTimeMillis() < switchHoldUntilMs;
    }

    public void resetTarget() {
        currentTargetUuid = null;
        initialTotalDiff = 0.0f;
        switchHoldUntilMs = 0L;
        resetOvershootState();
        resetPerceptionState();
    }

    public void resetPerceptionState() {
        perceivedAimPos = null;
        lastRawAimPos = null;
        smoothedAimPos = null;
        smoothedTargetVel = Vec3d.ZERO;
        lastPerceptionNs = 0L;
        strafeLagUntilMs = 0L;
    }

    public boolean isPostOvershootSettling() {
        return postOvershootSettleUntilMs > 0L && System.currentTimeMillis() < postOvershootSettleUntilMs;
    }

    public void resetOvershootState() {
        overshootActive = false;
        overshootHolding = false;
        overshootRecovering = false;
        overshootYawOffset = 0.0f;
        overshootPitchOffset = 0.0f;
        overshootMag = 0.0f;
        overshootStartMs = 0L;
        overshootHoldUntilMs = 0L;
        overshootRecoverStartMs = 0L;
        postOvershootSettleUntilMs = 0L;
    }

    public void resetAll() {
        lastFrameNs = 0L;
        initialized = false;
        returning = false;
        coasting = false;
        currentTargetUuid = null;
        lastActiveTargetUuid = null;
        lastActiveTargetMs = 0L;
        switchHoldUntilMs = 0L;
        returnHoldUntilMs = 0L;
        coastUntilMs = 0L;
        coastDecayRate = 11.0f;
        coastDriftYaw = 0.0f;
        coastDriftPitch = 0.0f;
        initialTotalDiff = 0.0f;
        lastAppliedYaw = 0.0f;
        lastAppliedPitch = 0.0f;
        lastMouseDeltaYaw = 0.0f;
        lastMouseDeltaPitch = 0.0f;
        angularVelYaw = 0.0f;
        angularVelPitch = 0.0f;
        appliedRecoilYaw = 0.0f;
        appliedRecoilPitch = 0.0f;
        ouSpeedMod = 1.0f;
        ouDriftYaw = 0.0f;
        ouDriftPitch = 0.0f;
        ouJitterYaw = 0.0f;
        ouJitterPitch = 0.0f;
        ouBoneX = 0.0f;
        ouBoneY = 0.0f;
        ouBoneZ = 0.0f;
        trackFloatYaw = 0.0f;
        trackFloatPitch = 0.0f;
        trackFloatTargetYaw = 0.0f;
        trackFloatTargetPitch = 0.0f;
        nextTrackFloatMs = 0L;
        smoothedProfileMult = 1.0f;
        resetOvershootState();
        resetPerceptionState();
    }

    public void beginReturning(boolean humanize) {
        if (!returning && mc.player != null) {
            ThreadLocalRandom rng = ThreadLocalRandom.current();
            returnArcSeed = (rng.nextBoolean() ? 1.0f : -1.0f) * rng.nextFloat(0.6f, 1.25f);
            returnArcSkew = rng.nextFloat(0.65f, 1.55f);
            float yd = MathHelper.wrapDegrees(mc.player.getYaw() - currentYaw);
            float pd = mc.player.getPitch() - currentPitch;
            returnInitialDiff = Math.max((float) Math.hypot(yd, pd), 0.5f);
            long nowMs = System.currentTimeMillis();
            flickStartMs = nowMs;
            returnHoldUntilMs = humanize ? nowMs + rng.nextLong(85L, 165L) : 0L;
        }
        returning = true;
        coasting = false;
        coastUntilMs = 0L;
        ouDriftYaw = 0.0f;
        ouDriftPitch = 0.0f;
        ouJitterYaw = 0.0f;
        ouJitterPitch = 0.0f;
        currentTargetUuid = null;
        switchHoldUntilMs = 0L;
        resetOvershootState();
        resetPerceptionState();
    }

    public void beginCoasting(boolean humanize) {
        if (!humanize || !initialized || mc.player == null
                || Math.hypot(angularVelYaw, angularVelPitch) < 1.2f) {
            resetAll();
            return;
        }
        if (!coasting) {
            ThreadLocalRandom rng = ThreadLocalRandom.current();
            coastUntilMs = System.currentTimeMillis() + rng.nextLong(160L, 340L);
            coastDecayRate = rng.nextFloat(8.0f, 14.5f);
            coastDriftYaw = rng.nextFloat(-1.4f, 1.4f);
            coastDriftPitch = rng.nextFloat(-1.0f, 1.0f);
        }
        coasting = true;
        returning = false;
        currentTargetUuid = null;
        switchHoldUntilMs = 0L;
        resetOvershootState();
        resetPerceptionState();
    }

    public boolean stepCoast() {
        if (!coasting || !initialized || mc.player == null) {
            resetAll();
            return false;
        }
        long nowMs = System.currentTimeMillis();
        if (nowMs >= coastUntilMs) {
            resetAll();
            return false;
        }

        float dt = computeDeltaTime(System.nanoTime());
        float sqrtDt = (float) Math.sqrt(dt);
        float mouseDeltaYaw = MathHelper.wrapDegrees(mc.player.getYaw() - lastAppliedYaw);
        float mouseDeltaPitch = mc.player.getPitch() - lastAppliedPitch;
        float gcd = (float) MathUtils.computeGcd();
        if (Math.hypot(mouseDeltaYaw, mouseDeltaPitch) > Math.max(gcd * 1.3f, 0.12f)) {
            resetAll();
            return false;
        }

        float decay = (float) Math.exp(-dt * coastDecayRate);
        angularVelYaw *= decay;
        angularVelPitch *= decay;

        float zoomScale = getZoomNoiseScale();
        coastDriftYaw = MathHelper.clamp(stepOu(coastDriftYaw, 0.0f, 4.5f, 3.2f, dt, sqrtDt), -2.4f, 2.4f);
        coastDriftPitch = MathHelper.clamp(stepOu(coastDriftPitch, 0.0f, 4.5f, 2.4f, dt, sqrtDt), -1.8f, 1.8f);

        float stepYaw = (angularVelYaw + coastDriftYaw * zoomScale) * dt;
        float stepPitch = (angularVelPitch + coastDriftPitch * zoomScale) * dt;
        if (Math.hypot(angularVelYaw, angularVelPitch) < 0.8f && Math.hypot(stepYaw, stepPitch) < gcd * 0.25f) {
            resetAll();
            return false;
        }

        currentYaw = MathHelper.wrapDegrees(currentYaw + stepYaw);
        currentPitch = MathHelper.clamp(currentPitch + stepPitch, -89.9f, 89.9f);

        Angle adjusted = Angle.adjustSensitivity(currentYaw, currentPitch, mc.player.getYaw(), mc.player.getPitch());
        mc.player.setYaw(adjusted.getYaw());
        mc.player.setPitch(adjusted.getPitch());
        lastAppliedYaw = adjusted.getYaw();
        lastAppliedPitch = adjusted.getPitch();
        return true;
    }

    public Angle stepAim(CMPlayer target, Vec3d aimPos, Params p, boolean silentChanged) {
        long nowNs = System.nanoTime();
        float dt = computeDeltaTime(nowNs);
        float sqrtDt = (float) Math.sqrt(dt);

        returning = false;
        coasting = false;
        coastUntilMs = 0L;
        returnHoldUntilMs = 0L;
        long nowMs = System.currentTimeMillis();
        float zoomScale = getZoomNoiseScale();

        boolean newTarget = currentTargetUuid == null || !currentTargetUuid.equals(target.getUuid());
        if (newTarget && lastActiveTargetUuid != null && !lastActiveTargetUuid.equals(target.getUuid())
                && (nowMs - lastActiveTargetMs) < 700L
                && p.humanize() && p.switchDelayEnabled() && p.switchDelayMs() > 1.0f) {
            float jitter = ThreadLocalRandom.current().nextFloat(0.75f, 1.25f);
            switchHoldUntilMs = nowMs + (long) MathHelper.clamp(p.switchDelayMs() * jitter, 0.0f, 320.0f);
        }
        lastActiveTargetUuid = target.getUuid();
        lastActiveTargetMs = nowMs;

        if (isSwitchHolding()) {
            currentTargetUuid = target.getUuid();
            initIfNeeded(p.silent());
            syncMouseDelta(p.silent(), silentChanged);
            flickStartMs = nowMs;
            if (p.silent()) {
                Angle ref = AngleConnection.INSTANCE.getSafeServerAngle();
                return Angle.adjustSensitivity(currentYaw, currentPitch, ref.getYaw(), ref.getPitch());
            }
            lastAppliedYaw = mc.player.getYaw();
            lastAppliedPitch = mc.player.getPitch();
            return new Angle(mc.player.getYaw(), mc.player.getPitch());
        }

        Vec3d eye = getEyePosForAim(p.silent());
        float targetDist = (float) eye.distanceTo(aimPos);
        Vec3d stablePos = stabilizeAimPos(aimPos, dt, newTarget, p.silent(), targetDist);
        Vec3d adjustedPos = applyHumanizePointOffset(target, stablePos, targetDist, nowNs, dt, sqrtDt, p, zoomScale, newTarget);
        Vec3d toTarget = adjustedPos.subtract(eye);
        float targetYaw = MathHelper.wrapDegrees((float) Math.toDegrees(Math.atan2(toTarget.z, toTarget.x)) - 90.0f);
        float targetPitch = MathHelper.clamp((float) -Math.toDegrees(Math.atan2(toTarget.y, Math.hypot(toTarget.x, toTarget.z))), -89.9f, 89.9f);

        boolean wasInitialized = initialized;
        initIfNeeded(p.silent());
        syncMouseDelta(p.silent(), silentChanged);
        if (!wasInitialized && !p.silent()) {
            float initYawDiff = MathHelper.wrapDegrees(targetYaw - currentYaw);
            float initPitchDiff = targetPitch - currentPitch;
            float initDist = (float) Math.hypot(initYawDiff, initPitchDiff);
            if (initDist > 1e-4f) {
                float dirY = initYawDiff / initDist;
                float dirP = initPitchDiff / initDist;
                float proj = angularVelYaw * dirY + angularVelPitch * dirP;
                float maxSeed = Math.min(180.0f, initDist * 14.0f);
                float clampedProj = MathHelper.clamp(proj, 0.0f, maxSeed);
                angularVelYaw = dirY * clampedProj;
                angularVelPitch = dirP * clampedProj;
            } else {
                angularVelYaw = 0.0f;
                angularVelPitch = 0.0f;
            }
        }

        float pureYaw = MathHelper.wrapDegrees(currentYaw + appliedRecoilYaw);
        float purePitch = MathHelper.clamp(currentPitch + appliedRecoilPitch, -89.9f, 89.9f);
        updateRecoilTracking(dt, p);

        if (p.humanize()) {
            updateTrackingFloat(dt, p, zoomScale);
            targetYaw = MathHelper.wrapDegrees(targetYaw + trackFloatYaw);
            targetPitch = MathHelper.clamp(targetPitch + trackFloatPitch, -89.9f, 89.9f);
        } else {
            trackFloatYaw = 0.0f;
            trackFloatPitch = 0.0f;
        }

        float rawYawDiff = MathHelper.wrapDegrees(targetYaw - pureYaw);
        float rawPitchDiff = targetPitch - purePitch;
        float totalDiff = (float) Math.hypot(rawYawDiff, rawPitchDiff);
        updateFlickSeed(target, newTarget, rawYawDiff, rawPitchDiff, totalDiff, p);

        float aimYawDiff = rawYawDiff;
        float aimPitchDiff = rawPitchDiff;
        if (overshootActive || overshootHolding) {
            if (p.spraying()) {
                resetOvershootState();
            } else {
                updateOvershootState(pureYaw, purePitch, targetYaw, targetPitch, p);
                if (overshootActive || overshootHolding) {
                    aimYawDiff = MathHelper.wrapDegrees((targetYaw + overshootYawOffset) - pureYaw);
                    aimPitchDiff = MathHelper.clamp(targetPitch + overshootPitchOffset, -89.9f, 89.9f) - purePitch;
                }
            }
        }
        float aimTotalDiff = (float) Math.hypot(aimYawDiff, aimPitchDiff);
        float progress = MathHelper.clamp(1.0f - (aimTotalDiff / Math.max(initialTotalDiff, 0.5f)), 0.0f, 1.0f);

        float effectiveSpeed = computeEffectiveSpeed(progress, dt, sqrtDt, p, false);
        float factor = 1.0f - (float) Math.pow(1.0f - MathHelper.clamp(effectiveSpeed, 0.001f, 0.999f), dt * 20.0f);
        if (overshootHolding) {
            factor *= 0.14f;
        }

        if (overshootRecovering && (aimTotalDiff < 0.40f || (overshootRecoverStartMs > 0L && System.currentTimeMillis() - overshootRecoverStartMs > 280L))) {
            overshootRecovering = false;
            postOvershootSettleUntilMs = System.currentTimeMillis() + ThreadLocalRandom.current().nextLong(25L, 50L);
        }

        if (p.humanize() && !p.spraying() && !overshootActive && !overshootHolding) {
            float comfortRadius = 0.18f;
            if (aimTotalDiff < comfortRadius) {
                factor *= MathHelper.lerp(aimTotalDiff / comfortRadius, 0.78f, 1.0f);
            }
        }

        float[] step = computeAimStep(aimYawDiff, aimPitchDiff, aimTotalDiff, progress, effectiveSpeed, factor, dt, p);
        float handBlend = computeHandBlend(aimYawDiff, aimPitchDiff, aimTotalDiff, dt, p);
        step[0] *= handBlend;
        step[1] *= handBlend;
        if (p.humanize() && !p.spraying() && !overshootHolding) {
            step = applyMinimumJerkLimit(step[0], step[1], aimTotalDiff, dt, p);
        }
        float newYaw = MathHelper.wrapDegrees(pureYaw + step[0]);
        float newPitch = MathHelper.clamp(purePitch + step[1], -89.9f, 89.9f);

        float[] noised = applyHumanizeNoise(newYaw, newPitch, factor, aimTotalDiff, dt, sqrtDt, p, zoomScale);
        newYaw = noised[0];
        newPitch = noised[1];

        float effTargetYaw = (overshootActive || overshootHolding) ? MathHelper.wrapDegrees(targetYaw + overshootYawOffset) : targetYaw;
        float effTargetPitch = (overshootActive || overshootHolding) ? MathHelper.clamp(targetPitch + overshootPitchOffset, -89.9f, 89.9f) : targetPitch;
        float[] gcdAdjusted = applyGcdSteps(newYaw, newPitch, pureYaw, purePitch, aimYawDiff, aimPitchDiff, aimTotalDiff, p, effTargetYaw, effTargetPitch);

        float prevYaw = currentYaw;
        float prevPitch = currentPitch;
        currentYaw = MathHelper.wrapDegrees(gcdAdjusted[0] - appliedRecoilYaw);
        currentPitch = MathHelper.clamp(gcdAdjusted[1] - appliedRecoilPitch, -89.9f, 89.9f);

        float velAlpha = 1.0f - (float) Math.exp(-dt * 32.0f);
        float instVelYaw = MathHelper.clamp(MathHelper.wrapDegrees(currentYaw - prevYaw) / dt, -650.0f, 650.0f);
        float instVelPitch = MathHelper.clamp((currentPitch - prevPitch) / dt, -650.0f, 650.0f);
        angularVelYaw += (instVelYaw - angularVelYaw) * velAlpha;
        angularVelPitch += (instVelPitch - angularVelPitch) * velAlpha;

        if (p.silent()) {
            Angle ref = AngleConnection.INSTANCE.getSafeServerAngle();
            return Angle.adjustSensitivity(currentYaw, currentPitch, ref.getYaw(), ref.getPitch());
        }
        Angle adjusted = Angle.adjustSensitivity(currentYaw, currentPitch, mc.player.getYaw(), mc.player.getPitch());
        mc.player.setYaw(adjusted.getYaw());
        mc.player.setPitch(adjusted.getPitch());
        lastAppliedYaw = adjusted.getYaw();
        lastAppliedPitch = adjusted.getPitch();
        lastHandYaw = lastAppliedYaw;
        lastHandPitch = lastAppliedPitch;
        lastHandSampleNs = System.nanoTime();
        handSampleInit = true;
        handVelYaw = angularVelYaw;
        handVelPitch = angularVelPitch;
        return adjusted;
    }

    public Angle stepSilentReturn(Params p, float finishThresholdMin, float finishGcdMult, boolean applyGcdMicro) {
        if (mc.player == null || !initialized) {
            resetAll();
            return null;
        }

        float dt = computeDeltaTime(System.nanoTime());
        if (returnHoldUntilMs > 0L && System.currentTimeMillis() < returnHoldUntilMs) {
            flickStartMs = System.currentTimeMillis();
            if (Math.hypot(angularVelYaw, angularVelPitch) > 1.0f) {
                float decay = (float) Math.exp(-dt * 12.0f);
                angularVelYaw *= decay;
                angularVelPitch *= decay;
                currentYaw = MathHelper.wrapDegrees(currentYaw + angularVelYaw * dt);
                currentPitch = MathHelper.clamp(currentPitch + angularVelPitch * dt, -89.9f, 89.9f);
            }
            Angle ref = AngleConnection.INSTANCE.getSafeServerAngle();
            return Angle.adjustSensitivity(currentYaw, currentPitch, ref.getYaw(), ref.getPitch());
        }
        returnHoldUntilMs = 0L;
        angularVelYaw = 0.0f;
        angularVelPitch = 0.0f;
        float sqrtDt = (float) Math.sqrt(dt);

        float yawDiff = MathHelper.wrapDegrees(mc.player.getYaw() - currentYaw);
        float pitchDiff = mc.player.getPitch() - currentPitch;
        float totalDiff = (float) Math.hypot(yawDiff, pitchDiff);

        float gcd = (float) MathUtils.computeGcd();
        if (totalDiff <= Math.max(finishThresholdMin, gcd * finishGcdMult)) {
            resetAll();
            return null;
        }
        if (totalDiff > returnInitialDiff) {
            returnInitialDiff = totalDiff;
        }

        float progress = MathHelper.clamp(1.0f - (totalDiff / Math.max(returnInitialDiff, 0.5f)), 0.0f, 1.0f);
        float effectiveSpeed = computeEffectiveSpeed(progress, dt, sqrtDt, p, true);

        if (p.humanize() && p.curveArc() > 0.001f && totalDiff > 0.4f) {
            float skewedProgress = (float) Math.pow(progress, returnArcSkew);
            float arc = (float) Math.sin(skewedProgress * Math.PI) * Math.min(totalDiff / 2.0f, 1.0f);
            float perpYaw = -pitchDiff / totalDiff;
            float perpPitch = yawDiff / totalDiff;
            float curveScale = arc * Math.min(returnInitialDiff * 0.06f, 0.8f) * returnArcSeed * p.curveArc() * 8.0f;
            yawDiff += perpYaw * curveScale;
            pitchDiff += perpPitch * curveScale;
        }

        float perTick = MathHelper.clamp(effectiveSpeed, 0.001f, 0.999f);
        float factor = 1.0f - (float) Math.pow(1.0f - perTick, dt * 20.0f);

        float nextYaw = MathHelper.wrapDegrees(currentYaw + yawDiff * factor);
        float nextPitch = MathHelper.clamp(currentPitch + pitchDiff * factor, -89.9f, 89.9f);

        if (p.humanize() && p.jitter() > 0.001f && totalDiff > 0.3f) {
            ouJitterYaw = MathHelper.clamp(stepOu(ouJitterYaw, 0.0f, 12.0f, 4.0f, dt, sqrtDt), -2.0f, 2.0f);
            ouJitterPitch = MathHelper.clamp(stepOu(ouJitterPitch, 0.0f, 12.0f, 4.0f, dt, sqrtDt), -2.0f, 2.0f);
            float scale = Math.min(1.0f, totalDiff / 3.0f) * p.jitter() * 0.5f;
            nextYaw = MathHelper.wrapDegrees(nextYaw + ouJitterYaw * scale * factor);
            nextPitch = MathHelper.clamp(nextPitch + ouJitterPitch * scale * factor, -89.9f, 89.9f);
        }

        if (applyGcdMicro && gcd > 1e-7f) {
            long nowMs = System.currentTimeMillis();
            if (nowMs >= nextMicroStepMs) {
                ThreadLocalRandom rng = ThreadLocalRandom.current();
                nextMicroStepMs = nowMs + rng.nextLong(35L, 80L);
                if (Math.abs(yawDiff) >= gcd * 1.05f && Math.abs(MathHelper.wrapDegrees(nextYaw - currentYaw)) < gcd * 0.51f && rng.nextFloat() < 0.75f) {
                    long counts = (Math.abs(yawDiff) >= gcd * 2.15f && rng.nextFloat() < 0.25f) ? 2L : 1L;
                    nextYaw = MathHelper.wrapDegrees(currentYaw + Math.signum(yawDiff) * MathUtils.gcdStepFromCounts(counts));
                }
                if (Math.abs(pitchDiff) >= gcd * 1.05f && Math.abs(nextPitch - currentPitch) < gcd * 0.51f && rng.nextFloat() < 0.75f) {
                    long counts = (Math.abs(pitchDiff) >= gcd * 2.15f && rng.nextFloat() < 0.25f) ? 2L : 1L;
                    nextPitch = MathHelper.clamp(currentPitch + Math.signum(pitchDiff) * MathUtils.gcdStepFromCounts(counts), -89.9f, 89.9f);
                }
            }
            if (p.humanize() && nowMs >= nextCrossAxisMs) {
                nextCrossAxisMs = nowMs + ThreadLocalRandom.current().nextLong(50L, 110L);
                boolean yawMoved = Math.abs(MathHelper.wrapDegrees(nextYaw - currentYaw)) >= gcd * 1.8f;
                boolean pitchIdle = Math.abs(nextPitch - currentPitch) < gcd * 0.5f;
                if (yawMoved && pitchIdle && ThreadLocalRandom.current().nextFloat() < 0.35f) {
                    long sign = ThreadLocalRandom.current().nextBoolean() ? 1L : -1L;
                    nextPitch = MathHelper.clamp(nextPitch + MathUtils.gcdStepFromCounts(sign), -89.9f, 89.9f);
                }
            }
        }

        currentYaw = nextYaw;
        currentPitch = nextPitch;

        Angle ref = AngleConnection.INSTANCE.getSafeServerAngle();
        return Angle.adjustSensitivity(currentYaw, currentPitch, ref.getYaw(), ref.getPitch());
    }

    private float computeDeltaTime(long nowNs) {
        float dt = lastFrameNs > 0 ? (nowNs - lastFrameNs) / 1_000_000_000.0f : 1.0f / 60.0f;
        lastFrameNs = nowNs;
        return MathHelper.clamp(dt, 0.001f, 0.05f);
    }

    private Vec3d getEyePosForAim(boolean silent) {
        if (silent || mc.getRenderTickCounter() == null) {
            return mc.player.getEyePos();
        }
        return mc.player.getCameraPosVec(mc.getRenderTickCounter().getTickProgress(false));
    }

    private float getZoomNoiseScale() {
        if (mc.player != null && mc.player.isUsingSpyglass()) {
            return 0.25f;
        }
        if (Initialization.getInstance() != null && Initialization.getInstance().getManager() != null
                && Initialization.getInstance().getManager().getGunDetector().getScopeType().inScope()) {
            return 0.25f;
        }
        return 1.0f;
    }

    private Vec3d stabilizeAimPos(Vec3d rawPos, float dt, boolean reset, boolean silent, float targetDist) {
        if (silent || reset || smoothedAimPos == null || rawPos.squaredDistanceTo(smoothedAimPos) > 0.36) {
            smoothedAimPos = rawPos;
            return rawPos;
        }
        float rate = targetDist < 5.5f
                ? MathHelper.lerp(MathHelper.clamp((targetDist - 1.5f) / 4.0f, 0.0f, 1.0f), 52.0f, 28.0f)
                : 28.0f;
        float alpha = 1.0f - (float) Math.exp(-dt * rate);
        smoothedAimPos = smoothedAimPos.lerp(rawPos, alpha);
        return smoothedAimPos;
    }

    private void updateTrackingFloat(float dt, Params p, float zoomScale) {
        long nowMs = System.currentTimeMillis();
        if (nowMs >= nextTrackFloatMs) {
            ThreadLocalRandom rng = ThreadLocalRandom.current();
            nextTrackFloatMs = nowMs + rng.nextLong(260L, 520L);
            float centerScale = MathHelper.lerp(p.centerStrength(), 1.0f, 0.35f);
            float sprayScale = p.spraying() ? 0.5f : 1.0f;
            float maxAmp = 0.26f * centerScale * sprayScale * zoomScale;
            trackFloatTargetYaw = rng.nextFloat(-maxAmp, maxAmp);
            trackFloatTargetPitch = rng.nextFloat(-maxAmp * 0.65f, maxAmp * 0.65f);
        }
        float alpha = 1.0f - (float) Math.exp(-dt * 4.5f);
        trackFloatYaw += (trackFloatTargetYaw - trackFloatYaw) * alpha;
        trackFloatPitch += (trackFloatTargetPitch - trackFloatPitch) * alpha;
    }

    private Vec3d applyHumanizePointOffset(CMPlayer target, Vec3d aimPos, float targetDist,
                                           long nowNs, float dt, float sqrtDt, Params p, float zoomScale, boolean newTarget) {
        if (!p.humanize()) {
            resetPerceptionState();
            return aimPos;
        }
        float closeLagScale = MathHelper.clamp((targetDist - 1.0f) / 5.0f, 0.25f, 1.0f);
        Vec3d out = aimPos;
        Vec3d entityPos = target.getLerpedPos() != null ? target.getLerpedPos() : target.getPos();
        if (entityPos != null) {
            out = out.add(updatePerceptionOffset(entityPos, nowNs, dt, newTarget, p.spraying()).multiply(closeLagScale));
        }
        ouBoneX = MathHelper.clamp(stepOu(ouBoneX, 0.0f, 1.8f, 0.014f, dt, sqrtDt), -0.025f, 0.025f);
        ouBoneY = MathHelper.clamp(stepOu(ouBoneY, 0.0f, 1.8f, 0.014f, dt, sqrtDt), -0.025f, 0.025f);
        ouBoneZ = MathHelper.clamp(stepOu(ouBoneZ, 0.0f, 1.8f, 0.014f, dt, sqrtDt), -0.025f, 0.025f);
        float scale = p.boneScale() * zoomScale * MathHelper.lerp(closeLagScale, 0.5f, 1.0f);
        return out.add(ouBoneX * scale, ouBoneY * scale, ouBoneZ * scale);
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
            angularVelYaw = handVelYaw;
            angularVelPitch = handVelPitch;
        }
        appliedRecoilYaw = 0.0f;
        appliedRecoilPitch = 0.0f;
        initialized = true;
    }

    private void syncMouseDelta(boolean silent, boolean silentChanged) {
        lastMouseDeltaYaw = 0.0f;
        lastMouseDeltaPitch = 0.0f;
        if (silent) return;
        if (silentChanged) {
            lastAppliedYaw = mc.player.getYaw();
            lastAppliedPitch = mc.player.getPitch();
            return;
        }
        float mouseDeltaYaw = MathHelper.wrapDegrees(mc.player.getYaw() - lastAppliedYaw);
        float mouseDeltaPitch = mc.player.getPitch() - lastAppliedPitch;
        lastMouseDeltaYaw = mouseDeltaYaw;
        lastMouseDeltaPitch = mouseDeltaPitch;
        if (Math.abs(mouseDeltaYaw) > 0.001f || Math.abs(mouseDeltaPitch) > 0.001f) {
            currentYaw = MathHelper.wrapDegrees(currentYaw + mouseDeltaYaw);
            currentPitch = MathHelper.clamp(currentPitch + mouseDeltaPitch, -89.9f, 89.9f);
        }
    }

    private float computeHandBlend(float aimYawDiff, float aimPitchDiff, float aimTotalDiff, float dt, Params p) {
        if (p.silent() || aimTotalDiff < 1e-4f) {
            return 1.0f;
        }
        float handMag = (float) Math.hypot(lastMouseDeltaYaw, lastMouseDeltaPitch);
        float handSpeed = handMag / Math.max(dt, 0.001f);
        if (handSpeed < 12.0f) {
            return 1.0f;
        }
        float dot = (lastMouseDeltaYaw * aimYawDiff + lastMouseDeltaPitch * aimPitchDiff) / (handMag * aimTotalDiff);
        if (dot < -0.35f && handSpeed > 55.0f) {
            return 0.15f;
        }
        if (dot > 0.2f) {
            float t = MathHelper.clamp((handSpeed - 12.0f) / 140.0f, 0.0f, 1.0f);
            return MathHelper.lerp(t, 1.0f, 0.38f);
        }
        return 1.0f;
    }

    private float[] applyMinimumJerkLimit(float stepYaw, float stepPitch, float aimTotalDiff, float dt, Params p) {
        float safeDt = Math.max(dt, 0.001f);
        float desVelYaw = stepYaw / safeDt;
        float desVelPitch = stepPitch / safeDt;
        float dvYaw = desVelYaw - angularVelYaw;
        float dvPitch = desVelPitch - angularVelPitch;
        float dvMag = (float) Math.hypot(dvYaw, dvPitch);

        float baseAccel = MathHelper.lerp(p.speed(), 1300.0f, 3800.0f);
        float angleBoost = 1.0f + MathHelper.clamp((aimTotalDiff - 4.0f) / 30.0f, 0.0f, 0.85f);
        boolean reversing = (desVelYaw * angularVelYaw + desVelPitch * angularVelPitch) < 0.0f;
        float mult = reversing ? 3.5f : (aimTotalDiff < 2.6f ? Math.max(angleBoost, 1.85f) : angleBoost);
        float maxAccel = baseAccel * mult;
        float maxDv = maxAccel * safeDt;

        float outYaw = stepYaw;
        float outPitch = stepPitch;
        if (dvMag > maxDv && dvMag > 1e-4f) {
            float scale = maxDv / dvMag;
            outYaw = (angularVelYaw + dvYaw * scale) * safeDt;
            outPitch = (angularVelPitch + dvPitch * scale) * safeDt;
        }
        if (!overshootActive && !overshootHolding && aimTotalDiff > 1e-4f) {
            float outMag = (float) Math.hypot(outYaw, outPitch);
            if (outMag > aimTotalDiff) {
                float clampScale = aimTotalDiff / outMag;
                outYaw *= clampScale;
                outPitch *= clampScale;
            }
        }
        return new float[]{outYaw, outPitch};
    }

    private void updateRecoilTracking(float dt, Params p) {
        float targetYaw = p.controlRecoil() ? p.targetRecoilYaw() : 0.0f;
        float targetPitch = p.controlRecoil() ? p.targetRecoilPitch() : 0.0f;
        float recoilFactor = MathHelper.clamp(dt * 20.0f, 0.0f, 1.0f);
        appliedRecoilYaw += (targetYaw - appliedRecoilYaw) * recoilFactor;
        appliedRecoilPitch += (targetPitch - appliedRecoilPitch) * recoilFactor;
    }

    private void updateFlickSeed(CMPlayer target, boolean newTarget, float rawYawDiff, float rawPitchDiff, float totalDiff, Params p) {
        boolean newFlick = newTarget || initialTotalDiff <= 0.1f
                || (!overshootActive && !overshootHolding && !overshootRecovering && totalDiff > initialTotalDiff * 1.85f && totalDiff > 8.5f);
        if (newFlick) {
            currentTargetUuid = target.getUuid();
            initialTotalDiff = Math.max(totalDiff, 0.5f);
            long nowMs = System.currentTimeMillis();
            flickStartMs = (newTarget || totalDiff > 12.0f) ? nowMs : nowMs - 45L;
            ThreadLocalRandom rng = ThreadLocalRandom.current();
            curveSeed = (rng.nextBoolean() ? 1.0f : -1.0f) * rng.nextFloat(0.65f, 1.30f);
            curveSkew = rng.nextFloat(0.65f, 1.50f);
            float varSpread = 0.16f + p.speedVariance() * 2.2f;
            flickCurveType = rng.nextInt(4);
            flickAxisLead = rng.nextFloat(-0.22f, 0.22f);
            flickSpeedBias = MathHelper.clamp(1.0f + rng.nextFloat(-varSpread, varSpread), 0.78f, 1.38f);
            flickNearSpeed = rng.nextFloat(0.65f, 0.78f);
            flickAccelTimeMs = rng.nextFloat(26.0f, 54.0f);
            flickStartFrac = rng.nextFloat(0.42f, 0.58f);
            flickPeakPos = switch (flickCurveType) {
                case 0 -> rng.nextFloat(0.16f, 0.26f);
                case 1 -> rng.nextFloat(0.25f, 0.36f);
                case 2 -> rng.nextFloat(0.18f, 0.28f);
                default -> rng.nextFloat(0.32f, 0.44f);
            };
            flickPeakBoost = switch (flickCurveType) {
                case 0 -> rng.nextFloat(1.55f, 1.85f);
                case 1 -> rng.nextFloat(1.45f, 1.72f);
                case 2 -> rng.nextFloat(1.50f, 1.76f);
                default -> rng.nextFloat(1.36f, 1.60f);
            };
            resetOvershootState();
            if (!p.spraying()) {
                initOvershootIfNeeded(rawYawDiff, rawPitchDiff, totalDiff, p, nowMs);
            }
        } else if (!overshootActive && !overshootHolding && totalDiff > initialTotalDiff) {
            initialTotalDiff = totalDiff;
        }
    }

    private void initOvershootIfNeeded(float rawYawDiff, float rawPitchDiff, float totalDiff, Params p, long nowMs) {
        float amt = MathHelper.clamp(p.overshootAmount(), 0.0f, 1.0f);
        if (!p.humanize() || !p.overshootEnabled() || amt <= 0.001f || totalDiff < 2.8f) {
            return;
        }
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        float triggerProb = MathHelper.clamp(0.28f + amt * 0.90f + (totalDiff - 2.8f) * 0.015f, 0.28f, 0.85f);
        if (rng.nextFloat() > triggerProb) {
            return;
        }
        float dirYaw = rawYawDiff / totalDiff;
        float dirPitch = rawPitchDiff / totalDiff;
        float perpYaw = -dirPitch;
        float perpPitch = dirYaw;
        float angleScaled = (float) Math.pow(totalDiff, 0.72) * (amt * 1.45f);
        float noiseMult = MathHelper.clamp(
                0.45f + rng.nextFloat() * 0.90f + (float) rng.nextGaussian() * 0.14f,
                0.35f, 1.45f
        );
        float minOver = 0.08f + amt * 1.0f;
        float maxOver = MathHelper.clamp(0.45f + amt * 21.0f, 0.50f, 8.5f);
        float overDeg = MathHelper.clamp(angleScaled * noiseMult, minOver, maxOver);
        float sideJitter = overDeg * rng.nextFloat(-0.14f, 0.14f);

        overshootYawOffset = dirYaw * overDeg + perpYaw * sideJitter;
        overshootPitchOffset = (dirPitch * overDeg + perpPitch * sideJitter) * rng.nextFloat(0.60f, 0.90f);
        overshootMag = (float) Math.hypot(overshootYawOffset, overshootPitchOffset);
        overshootActive = overshootMag > 0.08f;
        overshootHolding = false;
        overshootRecovering = false;
        overshootStartMs = nowMs;
        if (overshootActive) {
            initialTotalDiff = totalDiff + overshootMag;
        }
    }

    private void updateOvershootState(float pureYaw, float purePitch, float targetYaw, float targetPitch, Params p) {
        if (!p.humanize() || !p.overshootEnabled() || overshootMag <= 0.1f) {
            resetOvershootState();
            return;
        }
        long nowMs = System.currentTimeMillis();
        if (overshootHolding) {
            if (nowMs >= overshootHoldUntilMs) {
                finishOvershootIntoReturn(pureYaw, purePitch, targetYaw, targetPitch, nowMs);
            }
            return;
        }

        long elapsed = nowMs - overshootStartMs;
        float overTargetYaw = MathHelper.wrapDegrees(targetYaw + overshootYawOffset);
        float overTargetPitch = MathHelper.clamp(targetPitch + overshootPitchOffset, -89.9f, 89.9f);
        float distToOver = (float) Math.hypot(MathHelper.wrapDegrees(overTargetYaw - pureYaw), overTargetPitch - purePitch);

        float pastYaw = MathHelper.wrapDegrees(pureYaw - targetYaw);
        float pastPitch = purePitch - targetPitch;
        float pastProj = (pastYaw * overshootYawOffset + pastPitch * overshootPitchOffset) / Math.max(overshootMag, 0.01f);

        if (distToOver <= Math.max(0.12f, overshootMag * 0.25f)
                || pastProj >= overshootMag * 0.70f
                || elapsed > 320L) {
            overshootActive = false;
            if (p.overshootPauseMs() > 1.0f) {
                float pauseNoise = ThreadLocalRandom.current().nextFloat(0.82f, 1.25f);
                float effectivePause = Math.max(48.0f, p.overshootPauseMs());
                long holdDuration = (long) MathHelper.clamp(effectivePause * pauseNoise, 40.0f, 190.0f);
                if (holdDuration > 4L) {
                    overshootHolding = true;
                    overshootHoldUntilMs = nowMs + holdDuration;
                    return;
                }
            }
            finishOvershootIntoReturn(pureYaw, purePitch, targetYaw, targetPitch, nowMs);
        }
    }

    private void finishOvershootIntoReturn(float pureYaw, float purePitch, float targetYaw, float targetPitch, long nowMs) {
        overshootActive = false;
        overshootHolding = false;
        overshootRecovering = true;
        overshootRecoverStartMs = nowMs;
        overshootYawOffset = 0.0f;
        overshootPitchOffset = 0.0f;
        overshootMag = 0.0f;
        angularVelYaw *= 0.25f;
        angularVelPitch *= 0.25f;
        float backDist = (float) Math.hypot(MathHelper.wrapDegrees(targetYaw - pureYaw), targetPitch - purePitch);
        initialTotalDiff = Math.max(backDist, 0.5f);
        flickStartMs = nowMs;
    }

    private float computeBellVelocityProfile(float progress, Params p, boolean isReturn) {
        float refInit = isReturn ? returnInitialDiff : initialTotalDiff;
        if (!p.humanize() || !p.curveEasing() || refInit <= 1.2f) {
            return 1.0f;
        }
        float t = MathHelper.clamp(progress, 0.0f, 1.0f);
        float peak = isReturn ? 0.28f : flickPeakPos;
        float curveVal;

        if (t <= peak) {
            float u = MathHelper.clamp(t / Math.max(peak, 0.04f), 0.0f, 1.0f);
            float easeUp = (float) Math.sin(u * Math.PI * 0.5);
            curveVal = MathHelper.lerp(easeUp, flickStartFrac, 1.0f);
        } else {
            float u = MathHelper.clamp((t - peak) / Math.max(1.0f - peak, 0.04f), 0.0f, 1.0f);
            int type = isReturn ? 1 : flickCurveType;
            curveVal = switch (type) {
                case 0 -> (float) Math.pow(1.0f - u, 1.55);
                case 1 -> (float) Math.pow(Math.cos(u * Math.PI * 0.5), 1.35);
                case 2 -> {
                    float base = (float) Math.pow(1.0f - u, 1.50);
                    float bump = (float) Math.exp(-Math.pow((u - 0.68f) / 0.16f, 2.0)) * 0.22f;
                    yield MathHelper.clamp(base + bump, 0.0f, 1.0f);
                }
                default -> 0.5f * (1.0f + (float) Math.cos(u * Math.PI));
            };
        }

        float profile = MathHelper.lerp(curveVal, flickNearSpeed, flickPeakBoost);

        long elapsedMs = System.currentTimeMillis() - flickStartMs;
        float rampT = MathHelper.clamp(elapsedMs / Math.max(flickAccelTimeMs, 10.0f), 0.0f, 1.0f);
        float smoothRamp = rampT * rampT * (3.0f - 2.0f * rampT);
        profile *= MathHelper.lerp(smoothRamp, flickStartFrac, 1.0f);

        if (!isReturn && !overshootActive && !overshootHolding && elapsedMs > 220L) {
            float trackBoost = MathHelper.clamp((elapsedMs - 220L) / 140.0f, 0.0f, 1.0f);
            profile = MathHelper.lerp(trackBoost, profile, Math.max(profile, 0.92f));
        }

        if (!isReturn) {
            if (overshootActive) {
                profile *= 1.12f;
            } else if (overshootRecovering) {
                profile = MathHelper.clamp(profile * 0.95f, 0.55f, 1.15f);
            }
        }
        return profile;
    }

    private float computeEffectiveSpeed(float progress, float dt, float sqrtDt, Params p, boolean isReturn) {
        float speed = MathHelper.clamp(p.speed(), 0.05f, 1.0f);
        if (p.humanize()) {
            float theta = isReturn ? 3.2f : 2.6f;
            float ouSigma = isReturn ? (0.30f + p.speedVariance() * 2.2f) : (0.25f + p.speedVariance() * 2.0f);
            float minMod = isReturn ? 0.72f : 0.80f;
            float maxMod = isReturn ? 1.35f : 1.32f;
            ouSpeedMod = MathHelper.clamp(stepOu(ouSpeedMod, 1.0f, theta, ouSigma, dt, sqrtDt), minMod, maxMod);
            float bias = isReturn ? 1.0f : flickSpeedBias;
            float targetMult = computeBellVelocityProfile(progress, p, isReturn) * bias * ouSpeedMod;
            float smoothAlpha = 1.0f - (float) Math.exp(-dt * 18.0f);
            smoothedProfileMult += (targetMult - smoothedProfileMult) * smoothAlpha;
            speed = MathHelper.clamp(speed * smoothedProfileMult, 0.015f, 0.995f);
        }
        return speed;
    }

    private float[] computeAimStep(float yawDiff, float pitchDiff, float totalDiff, float progress,
                                   float effectiveSpeed, float factor, float dt, Params p) {
        float skewedProgress = (float) Math.pow(progress, curveSkew);
        float arc = (float) Math.sin(skewedProgress * Math.PI);
        if (totalDiff < 3.5f) {
            arc *= MathHelper.clamp((totalDiff - 0.85f) / 2.65f, 0.0f, 1.0f);
        }
        float perpYaw = totalDiff > 0.1f ? -pitchDiff / totalDiff : 0.0f;
        float perpPitch = totalDiff > 0.1f ? yawDiff / totalDiff : 0.0f;
        float curveIntensity = p.humanize() ? p.curveArc() * 6.0f : 0.0f;
        if (overshootRecovering) {
            curveIntensity *= 0.20f;
        }
        float maxArc = totalDiff * 0.14f;
        float curveScale = (p.spraying() || totalDiff <= 0.85f || initialTotalDiff <= 3.5f || curveIntensity <= 0.001f)
                ? 0.0f
                : MathHelper.clamp(arc * Math.min(initialTotalDiff * 0.14f, 2.2f) * curveSeed * curveIntensity, -maxArc, maxArc);

        float leadWeight = (p.humanize() && !p.spraying() && totalDiff > 2.5f) ? (1.0f - progress) : 0.0f;
        float yawFactor = MathHelper.clamp(factor * (1.0f + flickAxisLead * leadWeight), 0.001f, 0.999f);
        float pitchFactor = MathHelper.clamp(factor * (1.0f - flickAxisLead * leadWeight), 0.001f, 0.999f);

        float stepYaw = (yawDiff + perpYaw * curveScale) * yawFactor;
        float stepPitch = (pitchDiff + perpPitch * curveScale) * pitchFactor;
        if (p.maxStepMultiplier() > 0.0f && effectiveSpeed < 0.99f) {
            float maxStep = effectiveSpeed * p.maxStepMultiplier() * (dt * 20.0f);
            float stepMag = (float) Math.hypot(stepYaw, stepPitch);
            if (stepMag > maxStep && stepMag > 0.0001f) {
                float scale = maxStep / stepMag;
                stepYaw *= scale;
                stepPitch *= scale;
            }
        }
        return new float[]{stepYaw, stepPitch};
    }

    private float[] applyHumanizeNoise(float newYaw, float newPitch, float factor, float totalDiff,
                                       float dt, float sqrtDt, Params p, float zoomScale) {
        if (!p.humanize()) {
            ouDriftYaw = 0.0f;
            ouDriftPitch = 0.0f;
            ouJitterYaw = 0.0f;
            ouJitterPitch = 0.0f;
            return new float[]{newYaw, newPitch};
        }
        float noiseYaw = 0.0f;
        float noisePitch = 0.0f;
        if (p.drift() > 0.001f) {
            ouDriftYaw = MathHelper.clamp(stepOu(ouDriftYaw, 0.0f, 3.0f, 1.4f, dt, sqrtDt), -1.4f, 1.4f);
            ouDriftPitch = MathHelper.clamp(stepOu(ouDriftPitch, 0.0f, 3.0f, 1.4f, dt, sqrtDt), -1.4f, 1.4f);
            noiseYaw += ouDriftYaw * p.drift() * 0.5f;
            noisePitch += ouDriftPitch * p.drift() * 0.5f;
        }
        if (p.jitter() > 0.001f) {
            ouJitterYaw = MathHelper.clamp(stepOu(ouJitterYaw, 0.0f, 14.0f, 3.2f, dt, sqrtDt), -1.6f, 1.6f);
            ouJitterPitch = MathHelper.clamp(stepOu(ouJitterPitch, 0.0f, 14.0f, 3.2f, dt, sqrtDt), -1.6f, 1.6f);
            noiseYaw += ouJitterYaw * p.jitter() * 0.40f;
            noisePitch += ouJitterPitch * p.jitter() * 0.40f;
        }
        float distRamp = MathHelper.lerp(MathHelper.clamp((totalDiff - 0.10f) / 2.40f, 0.0f, 1.0f), 0.22f, 1.0f);
        float jitterScale = MathHelper.lerp(p.centerStrength(), 1.0f, distRamp) * distRamp * zoomScale;

        return new float[]{
                MathHelper.wrapDegrees(newYaw + noiseYaw * factor * jitterScale),
                MathHelper.clamp(newPitch + noisePitch * factor * jitterScale, -89.9f, 89.9f)
        };
    }

    private float[] applyGcdSteps(float newYaw, float newPitch, float pureYaw, float purePitch,
                                  float rawYawDiff, float rawPitchDiff, float totalDiff, Params p,
                                  float targetYaw, float targetPitch) {
        double gcd = MathUtils.computeGcd();
        if (gcd <= 1e-7) return new float[]{newYaw, newPitch};

        float actualYawDiff = p.silent() ? rawYawDiff : MathHelper.wrapDegrees(targetYaw - (mc.player.getYaw() + appliedRecoilYaw));
        float actualPitchDiff = p.silent() ? rawPitchDiff : (targetPitch - (mc.player.getPitch() + appliedRecoilPitch));

        long nowMs = System.currentTimeMillis();
        if (nowMs >= nextMicroStepMs) {
            ThreadLocalRandom rng = ThreadLocalRandom.current();
            nextMicroStepMs = nowMs + rng.nextLong(42L, 125L);
            float snapThreshold = (float) gcd * 1.05f;
            float stepProb = 0.42f + 0.30f * p.centerStrength();

            if (Math.abs(actualYawDiff) >= snapThreshold && Math.abs(MathHelper.wrapDegrees(newYaw - pureYaw)) < (float) gcd * 0.51f && rng.nextFloat() < stepProb) {
                long counts = (Math.abs(actualYawDiff) >= gcd * 2.15 && p.centerStrength() > 0.6f && rng.nextFloat() < 0.25f) ? 2L : 1L;
                newYaw = MathHelper.wrapDegrees(pureYaw + Math.signum(actualYawDiff) * MathUtils.gcdStepFromCounts(counts));
            }
            if (Math.abs(actualPitchDiff) >= snapThreshold && Math.abs(newPitch - purePitch) < (float) gcd * 0.51f && rng.nextFloat() < stepProb) {
                long counts = (Math.abs(actualPitchDiff) >= gcd * 2.15 && p.centerStrength() > 0.6f && rng.nextFloat() < 0.25f) ? 2L : 1L;
                newPitch = MathHelper.clamp(purePitch + Math.signum(actualPitchDiff) * MathUtils.gcdStepFromCounts(counts), -89.9f, 89.9f);
            }
        }

        if (p.humanize() && totalDiff > 1.8f && nowMs >= nextCrossAxisMs) {
            nextCrossAxisMs = nowMs + ThreadLocalRandom.current().nextLong(50L, 110L);
            boolean yawMoved = Math.abs(MathHelper.wrapDegrees(newYaw - pureYaw)) >= gcd * 1.8;
            boolean pitchIdle = Math.abs(newPitch - purePitch) < gcd * 0.5;
            if (yawMoved && pitchIdle && ThreadLocalRandom.current().nextFloat() < 0.30f) {
                long sign = ThreadLocalRandom.current().nextBoolean() ? 1L : -1L;
                newPitch = MathHelper.clamp(newPitch + MathUtils.gcdStepFromCounts(sign), -89.9f, 89.9f);
            }
        }
        return new float[]{newYaw, newPitch};
    }

    private Vec3d updatePerceptionOffset(Vec3d rawEntityPos, long nowNs, float dt, boolean reset, boolean spraying) {
        if (reset || perceivedAimPos == null || lastRawAimPos == null) {
            perceivedAimPos = rawEntityPos;
            lastRawAimPos = rawEntityPos;
            smoothedTargetVel = Vec3d.ZERO;
            lastPerceptionNs = nowNs;
            strafeLagUntilMs = 0L;
            return Vec3d.ZERO;
        }

        float pDt = lastPerceptionNs > 0L ? MathHelper.clamp((nowNs - lastPerceptionNs) / 1_000_000_000.0f, 0.001f, 0.05f) : dt;
        lastPerceptionNs = nowNs;

        Vec3d instVel = rawEntityPos.subtract(lastRawAimPos).multiply(1.0 / pDt);
        lastRawAimPos = rawEntityPos;
        double instSpeedSq = instVel.lengthSquared();
        if (instSpeedSq > 196.0) {
            perceivedAimPos = rawEntityPos;
            smoothedTargetVel = Vec3d.ZERO;
            strafeLagUntilMs = 0L;
            return Vec3d.ZERO;
        }

        long nowMs = System.currentTimeMillis();
        if (smoothedTargetVel.lengthSquared() > 3.0 && instSpeedSq > 3.0) {
            double cos = smoothedTargetVel.normalize().dotProduct(instVel.normalize());
            if (cos < 0.0 && nowMs >= strafeLagUntilMs) {
                strafeLagUntilMs = nowMs + ThreadLocalRandom.current().nextLong(45L, 85L);
            }
        }

        boolean inLag = nowMs < strafeLagUntilMs;
        float velAlphaXZ = MathHelper.clamp(pDt / (inLag ? 0.085f : 0.045f), 0.0f, 1.0f);
        float velAlphaY = MathHelper.clamp(pDt / (inLag ? 0.125f : 0.085f), 0.0f, 1.0f);
        smoothedTargetVel = new Vec3d(
                MathHelper.lerp(velAlphaXZ, smoothedTargetVel.x, instVel.x),
                MathHelper.lerp(velAlphaY, smoothedTargetVel.y, instVel.y),
                MathHelper.lerp(velAlphaXZ, smoothedTargetVel.z, instVel.z)
        );

        perceivedAimPos = perceivedAimPos.add(smoothedTargetVel.multiply(pDt));
        float basePosTimeXZ = spraying ? 0.015f : 0.020f;
        float basePosTimeY = spraying ? 0.040f : 0.055f;
        float posAlphaXZ = MathHelper.clamp(pDt / (inLag ? 0.065f : basePosTimeXZ), 0.0f, 1.0f);
        float posAlphaY = MathHelper.clamp(pDt / (inLag ? 0.110f : basePosTimeY), 0.0f, 1.0f);
        perceivedAimPos = new Vec3d(
                MathHelper.lerp(posAlphaXZ, perceivedAimPos.x, rawEntityPos.x),
                MathHelper.lerp(posAlphaY, perceivedAimPos.y, rawEntityPos.y),
                MathHelper.lerp(posAlphaXZ, perceivedAimPos.z, rawEntityPos.z)
        );

        Vec3d offset = perceivedAimPos.subtract(rawEntityPos);
        double maxLag = inLag ? 0.16 : (spraying ? 0.07 : 0.09);
        if (offset.lengthSquared() > maxLag * maxLag) {
            offset = offset.normalize().multiply(maxLag);
            perceivedAimPos = rawEntityPos.add(offset);
        }
        return offset;
    }

    private static float stepOu(float current, float target, float theta, float sigma, float dt, float sqrtDt) {
        float g = (float) MathHelper.clamp(ThreadLocalRandom.current().nextGaussian(), -2.8, 2.8);
        return current + theta * (target - current) * dt + sigma * sqrtDt * g;
    }
}
