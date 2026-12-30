package ezdlc.countermine.combat.ml;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;

public final class MotionMatchEngine {
    public static final int MIN_EPISODES = 12;

    private static final class Candidate {
        final AimEpisode episode;
        final boolean mirrorYaw;
        final float score;

        Candidate(AimEpisode episode, boolean mirrorYaw, float score) {
            this.episode = episode;
            this.mirrorYaw = mirrorYaw;
            this.score = score;
        }
    }

    private AimEpisode activeEpisode = null;
    private boolean activeMirror = false;
    private int tickCursor = 0;
    private float warpCos = 1.0f;
    private float warpSin = 0.0f;
    private float warpScale = 1.0f;

    public boolean isAvailable(List<AimEpisode> episodes) {
        return episodes != null && episodes.size() >= MIN_EPISODES;
    }

    public boolean hasActiveClip() {
        return activeEpisode != null && tickCursor < activeEpisode.ticks.size();
    }

    public void reset() {
        activeEpisode = null;
        activeMirror = false;
        tickCursor = 0;
        warpCos = 1.0f;
        warpSin = 0.0f;
        warpScale = 1.0f;
    }

    public boolean selectClip(List<AimEpisode> episodes, float yawDiff, float pitchDiff, boolean scoped, boolean tailOnly) {
        return selectClip(episodes, yawDiff, pitchDiff, scoped, tailOnly, ThreadLocalRandom.current());
    }

    public boolean selectClip(List<AimEpisode> episodes, float yawDiff, float pitchDiff, boolean scoped, boolean tailOnly, Random rng) {
        if (!isAvailable(episodes)) {
            reset();
            return false;
        }

        float curMag = (float) Math.hypot(yawDiff, pitchDiff);
        List<Candidate> pool = new ArrayList<>();

        for (AimEpisode ep : episodes) {
            if (ep == null || ep.ticks == null || ep.ticks.size() < 8) continue;

            if (tailOnly) {
                int tailStart = findPostShotStart(ep);
                if (tailStart < 0 || ep.ticks.size() - tailStart < 6) continue;
                float s = (ep.scoped == scoped ? 0.0f : 1.5f) + rng.nextFloat() * 0.5f;
                pool.add(new Candidate(ep, rng.nextBoolean(), s));
                continue;
            }

            float epMag = (float) Math.hypot(ep.startYawDiff, ep.startPitchDiff);
            if (epMag < 0.8f && curMag > 3.5f) continue;

            for (int m = 0; m < 2; m++) {
                boolean mirror = (m == 1);
                float sy = mirror ? -ep.startYawDiff : ep.startYawDiff;
                float sp = ep.startPitchDiff;
                float magDiff = Math.abs(epMag - curMag) / Math.max(2.5f, curMag);
                float dirPenalty = 0.0f;
                if (epMag > 0.5f && curMag > 0.5f) {
                    float dot = (sy * yawDiff + sp * pitchDiff) / (epMag * curMag);
                    dirPenalty = (1.0f - dot) * 0.65f;
                }
                float scopePenalty = (ep.scoped == scoped) ? 0.0f : 0.8f;
                float score = magDiff + dirPenalty + scopePenalty;
                pool.add(new Candidate(ep, mirror, score));
            }
        }

        if (pool.isEmpty()) {
            reset();
            return false;
        }

        pool.sort(Comparator.comparingDouble(c -> c.score));
        int topK = Math.min(6, pool.size());
        Candidate chosen = pool.get(rng.nextInt(topK));

        this.activeEpisode = chosen.episode;
        this.activeMirror = chosen.mirrorYaw;

        if (tailOnly) {
            this.tickCursor = Math.max(0, findPostShotStart(chosen.episode));
            this.warpCos = 1.0f;
            this.warpSin = 0.0f;
            this.warpScale = 1.0f;
            return true;
        }

        this.tickCursor = findFlickStart(chosen.episode);
        float sy = activeMirror ? -chosen.episode.startYawDiff : chosen.episode.startYawDiff;
        float sp = chosen.episode.startPitchDiff;
        float epMag = (float) Math.hypot(sy, sp);

        if (epMag > 0.6f && curMag > 0.6f) {
            float epAng = (float) Math.atan2(sp, sy);
            float curAng = (float) Math.atan2(pitchDiff, yawDiff);
            float dAng = curAng - epAng;
            float maxRot = (float) Math.toRadians(35.0);
            dAng = Math.max(-maxRot, Math.min(maxRot, (float) Math.atan2(Math.sin(dAng), Math.cos(dAng))));
            this.warpCos = (float) Math.cos(dAng);
            this.warpSin = (float) Math.sin(dAng);
            this.warpScale = Math.max(0.55f, Math.min(1.65f, curMag / epMag));
        } else {
            this.warpCos = 1.0f;
            this.warpSin = 0.0f;
            this.warpScale = 1.0f;
        }
        return true;
    }

    public float[] stepTick(List<AimEpisode> episodes, float yawDiff, float pitchDiff, boolean scoped, float phase, float speedScale, float variance) {
        return stepTick(episodes, yawDiff, pitchDiff, scoped, phase, speedScale, variance, ThreadLocalRandom.current());
    }

    public float[] stepTick(List<AimEpisode> episodes, float yawDiff, float pitchDiff, boolean scoped, float phase, float speedScale, float variance, Random rng) {
        boolean isPost = phase >= 0.9f;
        if (!hasActiveClip()) {
            if (!selectClip(episodes, yawDiff, pitchDiff, scoped, isPost, rng)) {
                return null;
            }
        }

        if (isPost && activeEpisode.ticks.get(tickCursor).phase < 0.9f) {
            int tailStart = findPostShotStart(activeEpisode);
            if (tailStart >= 0 && tailStart < activeEpisode.ticks.size()) {
                tickCursor = tailStart;
            } else if (!selectClip(episodes, yawDiff, pitchDiff, scoped, true, rng)) {
                return null;
            }
        }

        AimEpisode.TickSample sample = activeEpisode.ticks.get(tickCursor++);
        float rawDYaw = activeMirror ? -sample.dYaw : sample.dYaw;
        float rawDPitch = sample.dPitch;

        float outYaw;
        float outPitch;
        if (isPost) {
            float jitter = 1.0f + (float) rng.nextGaussian() * 0.12f * variance;
            outYaw = rawDYaw * jitter;
            outPitch = rawDPitch * jitter;
        } else {
            float rotY = (rawDYaw * warpCos - rawDPitch * warpSin) * warpScale;
            float rotP = (rawDYaw * warpSin + rawDPitch * warpCos) * warpScale;
            if (Math.abs(yawDiff) > 6.0f && rotY * yawDiff < -0.5f) {
                reset();
                if (selectClip(episodes, yawDiff, pitchDiff, scoped, false, rng)) {
                    AimEpisode.TickSample fresh = activeEpisode.ticks.get(tickCursor++);
                    rawDYaw = activeMirror ? -fresh.dYaw : fresh.dYaw;
                    rawDPitch = fresh.dPitch;
                    rotY = (rawDYaw * warpCos - rawDPitch * warpSin) * warpScale;
                    rotP = (rawDYaw * warpSin + rawDPitch * warpCos) * warpScale;
                }
            }

            float blend = Math.max(0.14f, Math.min(0.45f, 0.24f * speedScale));
            float livePullY = yawDiff * blend;
            float livePullP = pitchDiff * blend;

            float clipWeight = Math.max(0.65f, Math.min(0.90f, 0.82f / Math.max(0.65f, speedScale)));
            outYaw = rotY * clipWeight + livePullY * (1.0f - clipWeight);
            outPitch = rotP * clipWeight + livePullP * (1.0f - clipWeight);

            float noiseAmp = 0.08f * variance;
            outYaw += (float) rng.nextGaussian() * noiseAmp;
            outPitch += (float) rng.nextGaussian() * noiseAmp * 0.7f;
        }

        return new float[]{
                Math.max(-NeuralModel.MAX_YAW_STEP, Math.min(NeuralModel.MAX_YAW_STEP, outYaw)),
                Math.max(-NeuralModel.MAX_PITCH_STEP, Math.min(NeuralModel.MAX_PITCH_STEP, outPitch))
        };
    }

    private static int findFlickStart(AimEpisode ep) {
        for (int i = 0; i < ep.ticks.size(); i++) {
            AimEpisode.TickSample t = ep.ticks.get(i);
            if (Math.hypot(t.dYaw, t.dPitch) >= 0.45f) {
                return Math.max(0, i - 1);
            }
        }
        return 0;
    }

    private static int findPostShotStart(AimEpisode ep) {
        for (int i = 0; i < ep.ticks.size(); i++) {
            if (ep.ticks.get(i).phase >= 0.9f) {
                return i;
            }
        }
        return -1;
    }
}
