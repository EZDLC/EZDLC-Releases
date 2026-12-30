package ezdlc.countermine.combat.ml;

import com.google.gson.Gson;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;

public final class NeuralModel {
    private static final Gson GSON = new Gson();

    public static final int VERSION = 5;
    public static final int INPUTS = AimEpisode.FEATURE_DIM;
    public static final int HIDDEN = 48;
    public static final int BINS = 61;
    public static final int CONTINUOUS_BINS = BINS - 1;
    public static final double BIN_WIDTH = 2.0 / CONTINUOUS_BINS;
    public static final int OUTPUTS = 2 * BINS;
    public static final double STEP_SCALE = 0.50;
    public static final double ANGLE_SCALE = 1.5;
    public static final double COMPRESSION_LIMIT = 5.5;
    public static final float MAX_YAW_STEP = 60.0f;
    public static final float MAX_PITCH_STEP = 28.0f;
    public static final float MAX_RECORD_STEP = 62.0f;
    public static final float MAX_RECORD_ACCEL = 80.0f;
    public static final double PAUSE_EPSILON = 1.0e-4;
    public static final double COPULA_MEMORY = 0.54;
    public static final double COPULA_Z_CLIP = 2.30;
    public static final double NUCLEUS_TOP_P = 0.88;
    public static final double NUCLEUS_NOVEL_TOP_P = 0.76;
    public static final double MIN_P_REL = 0.10;
    public static final double MIN_SIDE_MASS = 0.10;
    public static final double TAIL_MASS = 1.0 / (4.0 * BINS);

    public static final class ModelData {
        public int version;
        public int inputs;
        public int hidden;
        public int bins;
        public int episodesTrained;
        public int ticksTrained;
        public int sessionsTrained;
        public boolean splitBySession;
        public int epochsUsed;
        public double trainLoss;
        public double valLoss;
        public double baselineLoss;
        public double entropyCeiling;
        public double noveltyRadius;
        public double[][] centroids;
        public ReactionProfile reactionProfile;
        public String[] trainedDatasets;
        public double[][] wZIn;
        public double[][] wZHid;
        public double[] bZ;
        public double[][] wRIn;
        public double[][] wRHid;
        public double[] bR;
        public double[][] wNIn;
        public double[][] wNHid;
        public double[] bN;
        public double[][] wOut;
        public double[][] pitchOnYaw;
        public double[] bOut;
    }

    public static final class ReactionProfile {
        public int sampleCount;
        public long[] quantilesMs;
        public long medianMs;
        public double angleSlopeMsPerDeg;
        public int shotConfirmSampleCount;
        public long[] shotConfirmQuantilesMs;
        public long shotConfirmMedianMs;

        public long sampleDelayMs(double angleDeg, double distBlocks, Random rng) {
            if (quantilesMs == null || quantilesMs.length == 0) {
                long base = medianMs > 0L ? medianMs : 200L;
                return Math.max(65L, Math.min(900L, base));
            }
            Random r = rng != null ? rng : ThreadLocalRandom.current();
            double baseMs = interpolateQuantile(quantilesMs, r);
            double effectiveSlope = Math.max(0.0, angleSlopeMsPerDeg);
            double slopeAdj = Math.max(0.0, Math.min(140.0, (angleDeg - 18.0) * effectiveSlope));
            double crosshairScale = angleDeg < 18.0
                    ? (0.62 + 0.38 * Math.max(0.0, angleDeg / 18.0))
                    : 1.0;
            double closeScale = distBlocks > 0.0 && distBlocks < 6.0
                    ? (0.84 + 0.16 * Math.max(0.0, (distBlocks - 2.0) / 4.0))
                    : 1.0;
            double jitter = Math.max(-42.0, Math.min(52.0, r.nextGaussian() * 22.0));
            double tail = (distBlocks > 8.0 && angleDeg > 18.0 && r.nextDouble() < 0.08)
                    ? (25.0 + r.nextDouble() * 45.0)
                    : 0.0;
            long ceiling = Math.min(900L, Math.max(340L, Math.round(baseMs + slopeAdj + 95.0)));
            long result = Math.round((baseMs + slopeAdj) * crosshairScale * closeScale + jitter + tail);
            return Math.max(55L, Math.min(ceiling, result));
        }

        public long sampleShotConfirmMs(double distBlocks, Random rng) {
            if (shotConfirmQuantilesMs == null || shotConfirmQuantilesMs.length == 0) {
                long base = shotConfirmMedianMs > 0L ? Math.round(shotConfirmMedianMs * 0.45) : 32L;
                return Math.max(15L, Math.min(65L, base));
            }
            Random r = rng != null ? rng : ThreadLocalRandom.current();
            double baseMs = interpolateQuantile(shotConfirmQuantilesMs, r) * 0.45 + (r.nextDouble() - 0.5) * 18.0;
            double closeScale = distBlocks < 5.0
                    ? (0.55 + 0.45 * Math.max(0.0, (distBlocks - 2.0) / 3.0))
                    : 1.0;
            return Math.max(15L, Math.min(65L, Math.round(baseMs * closeScale)));
        }

        private static double interpolateQuantile(long[] quantiles, Random r) {
            if (quantiles.length == 1) {
                return quantiles[0];
            }
            double pos = r.nextDouble() * (quantiles.length - 1);
            int idx = Math.min(quantiles.length - 2, (int) pos);
            double frac = pos - idx;
            return quantiles[idx] + (quantiles[idx + 1] - quantiles[idx]) * frac;
        }

        public ReactionProfile copy() {
            ReactionProfile p = new ReactionProfile();
            p.sampleCount = sampleCount;
            p.quantilesMs = quantilesMs != null ? quantilesMs.clone() : null;
            p.medianMs = medianMs;
            p.angleSlopeMsPerDeg = angleSlopeMsPerDeg;
            p.shotConfirmSampleCount = shotConfirmSampleCount;
            p.shotConfirmQuantilesMs = shotConfirmQuantilesMs != null ? shotConfirmQuantilesMs.clone() : null;
            p.shotConfirmMedianMs = shotConfirmMedianMs;
            return p;
        }
    }

    public static final class State {
        final double[] h;
        double latentYaw;
        double latentPitch;

        State(int hidden) {
            this.h = new double[hidden];
        }

        public void reset() {
            Arrays.fill(h, 0.0);
            latentYaw = 0.0;
            latentPitch = 0.0;
        }
    }

    public record DrawResult(float dYaw, float dPitch, double noveltyRatio, double entropy, boolean highNovelty) {
    }

    public record InspectResult(
            float dYaw,
            float dPitch,
            int yawBin,
            int pitchBin,
            double[] yawProbs,
            double[] pitchProbs,
            double[] hidden,
            double noveltyRatio,
            double entropy,
            boolean highNovelty
    ) {
    }

    final ModelData data;
    private final boolean scopedSupported;
    private final boolean recoilSupported;
    private final double trainedMaxDist;
    private final double trainedMinAngDeg;

    public NeuralModel(ModelData data) {
        this.data = data;
        boolean hasSc = false;
        boolean hasRec = false;
        double maxDistNorm = 0.0;
        double minAngNorm = 1.0;
        boolean hasCentroids = data != null && data.centroids != null && data.centroids.length > 0;
        if (hasCentroids) {
            for (double[] c : data.centroids) {
                if (c != null && c.length >= INPUTS) {
                    if (c[15] >= 0.45) {
                        hasSc = true;
                    }
                    if (Math.hypot(c[13], c[14]) >= 0.08) {
                        hasRec = true;
                    }
                    if (c[6] > maxDistNorm) {
                        maxDistNorm = c[6];
                    }
                    if (c[7] > 0.0 && c[7] < minAngNorm) {
                        minAngNorm = c[7];
                    }
                }
            }
        }
        this.scopedSupported = hasSc;
        this.recoilSupported = hasRec;
        this.trainedMaxDist = hasCentroids
                ? Math.max(18.0, Math.min(120.0, Math.expm1(maxDistNorm * 4.8) * 1.4))
                : 120.0;
        this.trainedMinAngDeg = (hasCentroids && minAngNorm < 1.0)
                ? Math.max(0.25, Math.min(0.95, minAngNorm * 8.0 * 0.65))
                : 0.25;
    }

    public boolean hasScopedSupport() {
        return scopedSupported;
    }

    public boolean hasRecoilSupport() {
        return recoilSupported;
    }

    public static NeuralModel load(Path path) {
        if (path == null || !Files.exists(path)) {
            return null;
        }
        try {
            String json = Files.readString(path, StandardCharsets.UTF_8);
            return fromJson(json);
        } catch (Exception e) {
            return null;
        }
    }

    public static NeuralModel fromJson(String json) {
        try {
            ModelData d = GSON.fromJson(json, ModelData.class);
            if (!isValid(d)) {
                return null;
            }
            return new NeuralModel(d);
        } catch (Exception e) {
            return null;
        }
    }

    public String toJson() {
        return GSON.toJson(data);
    }

    public void save(Path path) throws Exception {
        Path parent = path.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.writeString(path, toJson(), StandardCharsets.UTF_8);
    }

    private static boolean isValid(ModelData d) {
        if (d == null || d.version != VERSION || d.inputs != INPUTS || d.hidden <= 0 || d.bins != BINS) {
            return false;
        }
        int h = d.hidden;
        if (!isMatrix(d.wZIn, h, INPUTS) || !isMatrix(d.wZHid, h, h) || d.bZ == null || d.bZ.length != h) return false;
        if (!isMatrix(d.wRIn, h, INPUTS) || !isMatrix(d.wRHid, h, h) || d.bR == null || d.bR.length != h) return false;
        if (!isMatrix(d.wNIn, h, INPUTS) || !isMatrix(d.wNHid, h, h) || d.bN == null || d.bN.length != h) return false;
        return isMatrix(d.wOut, OUTPUTS, h) && isMatrix(d.pitchOnYaw, BINS, BINS) && d.bOut != null && d.bOut.length == OUTPUTS;
    }

    private static boolean isMatrix(double[][] m, int rows, int cols) {
        if (m == null || m.length != rows) return false;
        for (double[] row : m) {
            if (row == null || row.length != cols) return false;
        }
        return true;
    }

    public State createState() {
        return new State(data.hidden);
    }

    public ModelData getData() {
        return data;
    }

    public ReactionProfile getReactionProfile() {
        return data != null ? data.reactionProfile : null;
    }

    public static double[] encodeFeatures(
            float yawDiff, float pitchDiff,
            float tVelYaw, float tVelPitch,
            float dist, float angSize,
            float prevDYaw, float prevDPitch,
            float prevAccelYaw, float prevAccelPitch,
            int idleTicks,
            float recYaw, float recPitch,
            float scoped, float phase
    ) {
        double safeAng = Math.max(0.25, angSize);
        return new double[]{
                compressAngle(yawDiff),
                compressAngle(pitchDiff),
                clampUnit((yawDiff / safeAng) / 6.0),
                clampUnit((pitchDiff / safeAng) / 6.0),
                compressStep(tVelYaw),
                compressStep(tVelPitch),
                Math.max(0.0, Math.min(1.0, Math.log1p(Math.max(0.0, dist)) / 4.8)),
                Math.max(0.0, Math.min(1.0, angSize / 8.0)),
                compressStep(prevDYaw),
                compressStep(prevDPitch),
                compressStep(prevAccelYaw),
                compressStep(prevAccelPitch),
                Math.max(0.0, Math.min(1.0, idleTicks / 6.0)),
                compressStep(recYaw),
                compressStep(recPitch),
                scoped > 0.5f ? 1.0 : 0.0,
                Math.max(0.0, Math.min(1.0, phase))
        };
    }

    public static double compressStep(double deg) {
        return clampUnit(asinh(deg / STEP_SCALE) / COMPRESSION_LIMIT);
    }

    public static double expandStep(double compressed) {
        return STEP_SCALE * Math.sinh(clampUnit(compressed) * COMPRESSION_LIMIT);
    }

    public static double compressAngle(double deg) {
        return clampUnit(asinh(deg / ANGLE_SCALE) / COMPRESSION_LIMIT);
    }

    public static double expandAngle(double compressed) {
        return ANGLE_SCALE * Math.sinh(clampUnit(compressed) * COMPRESSION_LIMIT);
    }

    public static int binOf(double stepDeg) {
        if (Math.abs(stepDeg) < PAUSE_EPSILON) {
            return 0;
        }
        double norm = compressStep(stepDeg);
        int idx = (int) Math.floor((norm + 1.0) / BIN_WIDTH);
        idx = Math.max(0, Math.min(CONTINUOUS_BINS - 1, idx));
        return idx + 1;
    }

    public static double decodeBin(int bin, double inside01) {
        if (bin <= 0) {
            return 0.0;
        }
        double norm = clampUnit(-1.0 + (bin - 1 + Math.max(0.0, Math.min(1.0, inside01))) * BIN_WIDTH);
        return expandStep(norm);
    }

    public double noveltyRatio(double[] input) {
        if (data.centroids == null || data.centroids.length == 0 || data.noveltyRadius <= 1e-6) {
            return 0.0;
        }
        double bestSq = Double.MAX_VALUE;
        for (double[] c : data.centroids) {
            double sq = 0.0;
            for (int i = 0; i < INPUTS; i++) {
                double d = input[i] - c[i];
                sq += d * d;
            }
            if (sq < bestSq) {
                bestSq = sq;
            }
        }
        return Math.sqrt(bestSq) / data.noveltyRadius;
    }

    public DrawResult sampleStep(double[] input, State state, float temperature, float urgency) {
        return sampleStep(input, state, temperature, urgency, ThreadLocalRandom.current());
    }

    public DrawResult sampleStep(double[] input, State state, float temperature, float urgency, Random rng) {
        InspectResult r = inspectStep(input, state, temperature, urgency, rng);
        return new DrawResult(r.dYaw(), r.dPitch(), r.noveltyRatio(), r.entropy(), r.highNovelty());
    }

    public InspectResult inspectStep(double[] input, State state, float temperature, float urgency, Random rng) {
        double yawDiffDeg = expandAngle(input[0]);
        double pitchDiffDeg = expandAngle(input[1]);
        double velYawDeg = expandStep(input[4]);
        double velPitchDeg = expandStep(input[5]);
        double trueDist = Math.expm1(Math.max(0.0, input[6]) * 4.8);
        double trueAngDeg = Math.max(0.25, input[7] * 8.0);
        double[] gruInput = sanitizeInputForGru(input, yawDiffDeg, pitchDiffDeg, trueDist, trueAngDeg);

        int H = data.hidden;
        double[] hNext = new double[H];
        for (int i = 0; i < H; i++) {
            double zSum = data.bZ[i];
            double rSum = data.bR[i];
            double nIn = data.bN[i];
            double[] wZi = data.wZIn[i];
            double[] wRi = data.wRIn[i];
            double[] wNi = data.wNIn[i];
            for (int j = 0; j < INPUTS; j++) {
                double x = gruInput[j];
                zSum += wZi[j] * x;
                rSum += wRi[j] * x;
                nIn += wNi[j] * x;
            }
            double[] wZh = data.wZHid[i];
            double[] wRh = data.wRHid[i];
            double[] wNh = data.wNHid[i];
            double nHid = 0.0;
            for (int j = 0; j < H; j++) {
                double hp = state.h[j];
                zSum += wZh[j] * hp;
                rSum += wRh[j] * hp;
                nHid += wNh[j] * hp;
            }
            double z = sigmoid(zSum);
            double r = sigmoid(rSum);
            double n = Math.tanh(nIn + r * nHid);
            hNext[i] = (1.0 - z) * n + z * state.h[i];
        }
        System.arraycopy(hNext, 0, state.h, 0, H);

        double nov = noveltyRatio(gruInput);
        double effTemp = Math.max(0.25, Math.min(1.6, temperature));
        if (nov > 1.0) {
            effTemp = Math.min(effTemp, 0.70);
        }

        double[] rawLogits = new double[OUTPUTS];
        for (int o = 0; o < OUTPUTS; o++) {
            double s = data.bOut[o];
            double[] row = data.wOut[o];
            for (int j = 0; j < H; j++) {
                s += row[j] * hNext[j];
            }
            rawLogits[o] = s;
        }

        double[] yawProbs = softmaxAxis(rawLogits, 0, -1, effTemp);
        double entropy = computeEntropy(yawProbs);
        if (data.entropyCeiling > 0.0 && entropy > data.entropyCeiling) {
            effTemp = Math.min(effTemp, 0.65);
            yawProbs = softmaxAxis(rawLogits, 0, -1, effTemp);
        }

        boolean outsideHitbox = Math.hypot(input[2], input[3]) > (1.0 / 6.0);
        double idleTicks = input[12] * 6.0;
        boolean stuckPaused = outsideHitbox && input[16] < 0.4 && idleTicks >= (1.0 - 1.0e-5);
        if (stuckPaused) {
            decayPauseBin(yawProbs, idleTicks);
        }

        double topP = nov > 1.0 ? NUCLEUS_NOVEL_TOP_P : NUCLEUS_TOP_P;
        double[] yawSampleProbs = filterSamplingProbs(yawProbs, topP);
        boolean closeTotal = Math.hypot(yawDiffDeg, pitchDiffDeg) <= 6.5;
        if (input[16] < 0.9) {
            maskCloseOvershoot(yawSampleProbs, yawDiffDeg, velYawDeg, trueAngDeg, closeTotal);
        }

        double uDistYaw = advanceCopula(state, true, rng);
        double uDistPitch = advanceCopula(state, false, rng);
        double clampedU = Math.max(0.4, Math.min(2.0, urgency));
        boolean hasUrgency = Math.abs(urgency - 1.0f) > 1e-3f;
        if (hasUrgency) {
            double pow = 1.0 / clampedU;
            uDistYaw = Math.pow(Math.max(1e-6, uDistYaw), pow);
            uDistPitch = Math.pow(Math.max(1e-6, uDistPitch), pow);
            if (outsideHitbox && input[16] < 0.9) {
                scalePauseBin(yawSampleProbs, 1.0 / (clampedU * clampedU));
            }
        }

        double dYaw = drawAxisStep(yawSampleProbs, rng.nextDouble(), uDistYaw);
        int yawBin = binOf(dYaw);
        if (yawProbs[yawBin] < TAIL_MASS && nov > 1.0) {
            yawBin = argmax(yawSampleProbs);
            dYaw = decodeBin(yawBin, 0.5);
        }

        double[] pitchProbs = softmaxAxis(rawLogits, 1, yawBin, effTemp);
        if (stuckPaused && Math.abs(input[3]) > (1.0 / 6.0) && Math.abs(input[2]) <= (1.0 / 6.0)) {
            decayPauseBin(pitchProbs, idleTicks);
        }
        double[] pitchSampleProbs = filterSamplingProbs(pitchProbs, topP);
        if (input[16] < 0.9) {
            maskCloseOvershoot(pitchSampleProbs, pitchDiffDeg, velPitchDeg, trueAngDeg, closeTotal);
        }
        if (hasUrgency && outsideHitbox && input[16] < 0.9) {
            scalePauseBin(pitchSampleProbs, 1.0 / (clampedU * clampedU));
        }
        double dPitch = drawAxisStep(pitchSampleProbs, rng.nextDouble(), uDistPitch);
        int pitchBin = binOf(dPitch);
        if (pitchProbs[pitchBin] < TAIL_MASS && nov > 1.0) {
            pitchBin = argmax(pitchSampleProbs);
            dPitch = decodeBin(pitchBin, 0.5);
        }

        return new InspectResult(
                (float) dYaw, (float) dPitch, yawBin, pitchBin,
                yawProbs, pitchProbs, hNext, nov, entropy, nov > 2.2
        );
    }

    private double[] softmaxAxis(double[] rawLogits, int axis, int conditionedYawBin, double temperature) {
        int base = axis * BINS;
        double[] probs = new double[BINS];
        double max = -Double.MAX_VALUE;
        for (int b = 0; b < BINS; b++) {
            double v = rawLogits[base + b];
            if (axis == 1 && conditionedYawBin >= 0) {
                v += data.pitchOnYaw[b][conditionedYawBin];
            }
            v /= temperature;
            probs[b] = v;
            if (v > max) max = v;
        }
        double sum = 0.0;
        for (int b = 0; b < BINS; b++) {
            double e = Math.exp(probs[b] - max);
            probs[b] = e;
            sum += e;
        }
        double inv = 1.0 / Math.max(1e-12, sum);
        for (int b = 0; b < BINS; b++) {
            probs[b] *= inv;
        }
        return probs;
    }

    private static void decayPauseBin(double[] probs, double idleTicks) {
        double rem = 1.0 - probs[0];
        if (rem <= 1.0e-6 || probs[0] <= 1.0e-6) {
            return;
        }
        if (idleTicks >= 2.99) {
            probs[0] = 0.0;
            double inv = 1.0 / rem;
            for (int b = 1; b < probs.length; b++) {
                probs[b] *= inv;
            }
            return;
        }
        double keepFactor = idleTicks < 1.5 ? 0.45 : 0.18;
        double cap = idleTicks < 1.5 ? 0.45 : 0.15;
        double scaled = probs[0] * keepFactor;
        double renormP0 = scaled / (scaled + rem);
        double targetP0 = Math.min(renormP0, cap);
        double scaleRest = (1.0 - targetP0) / rem;
        probs[0] = targetP0;
        for (int b = 1; b < probs.length; b++) {
            probs[b] *= scaleRest;
        }
    }

    private double[] sanitizeInputForGru(double[] input, double yawDiffDeg, double pitchDiffDeg, double trueDist, double trueAngDeg) {
        double safeDist = Math.min(trueDist, trainedMaxDist);
        double safeAng = Math.max(trueAngDeg, trainedMinAngDeg);
        if (safeAng <= trueAngDeg + 1.0e-4 && safeDist >= trueDist - 1.0e-2) {
            return input;
        }
        double[] out = input.clone();
        out[2] = clampUnit((yawDiffDeg / safeAng) / 6.0);
        out[3] = clampUnit((pitchDiffDeg / safeAng) / 6.0);
        out[6] = Math.max(0.0, Math.min(1.0, Math.log1p(Math.max(0.0, safeDist)) / 4.8));
        out[7] = Math.max(0.0, Math.min(1.0, safeAng / 8.0));
        return out;
    }

    private static void maskCloseOvershoot(double[] probs, double errDeg, double velDeg, double trueAngDeg, boolean suppressOpposite) {
        if (Math.abs(errDeg) > 10.0 || Math.abs(velDeg) >= 0.55) {
            return;
        }
        double tol = Math.max(0.16, Math.min(0.95, Math.max(trueAngDeg * 0.85, Math.abs(errDeg) * 0.14)));
        double expectedTarget = errDeg + velDeg;
        double maxForward = Math.abs(expectedTarget) + tol;
        double minOpp = Math.max(0.10, Math.abs(velDeg) + 0.06);

        double kept = 0.0;
        for (int b = 1; b < probs.length; b++) {
            double p = probs[b];
            if (p <= 0.0) {
                continue;
            }
            double step = decodeBin(b, 0.5);
            if ((suppressOpposite && errDeg * step < 0.0 && Math.abs(step) > minOpp)
                    || Math.abs(step) > maxForward) {
                continue;
            }
            kept += p;
        }
        if (kept <= 1.0e-6) {
            return;
        }
        double total = probs[0] + kept;
        double inv = 1.0 / total;
        probs[0] *= inv;
        for (int b = 1; b < probs.length; b++) {
            double step = decodeBin(b, 0.5);
            if ((suppressOpposite && errDeg * step < 0.0 && Math.abs(step) > minOpp)
                    || Math.abs(step) > maxForward) {
                probs[b] = 0.0;
            } else {
                probs[b] *= inv;
            }
        }
    }

    private static void scalePauseBin(double[] probs, double scale) {
        double p0 = probs[0];
        if (p0 <= 1.0e-6 || p0 >= 1.0 - 1.0e-6) {
            return;
        }
        double newP0 = p0 * scale;
        double total = newP0 + (1.0 - p0);
        if (total <= 1.0e-12) {
            return;
        }
        double inv = 1.0 / total;
        probs[0] = newP0 * inv;
        for (int b = 1; b < probs.length; b++) {
            probs[b] *= inv;
        }
    }

    private static double drawAxisStep(double[] probs, double sideUniform, double distUniform) {
        int half = CONTINUOUS_BINS / 2;
        double negative = 0.0;
        for (int b = 1; b <= half; b++) {
            negative += probs[b];
        }
        double atom = probs[0];
        double positive = 0.0;
        for (int b = half + 1; b <= CONTINUOUS_BINS; b++) {
            positive += probs[b];
        }
        double total = negative + atom + positive;
        if (total <= 1e-12) {
            return 0.0;
        }
        double pick = Math.max(0.0, Math.min(1.0, sideUniform)) * total;
        boolean downward = pick < negative;
        if (!downward && pick < negative + atom) {
            return 0.0;
        }
        double mass = downward ? negative : positive;
        double target = Math.max(0.0, Math.min(1.0, distUniform)) * mass;
        double acc = 0.0;
        int count = downward ? half : (CONTINUOUS_BINS - half);
        for (int idx = 0; idx < count; idx++) {
            int bin = downward ? (half - idx) : (half + 1 + idx);
            double w = probs[bin];
            if (target <= acc + w || idx == count - 1) {
                double inside = w <= 1e-12 ? 0.5 : Math.max(0.0, Math.min(1.0, (target - acc) / w));
                double orderedInside = downward ? (1.0 - inside) : inside;
                return decodeBin(bin, orderedInside);
            }
            acc += w;
        }
        return 0.0;
    }

    private static double[] filterSamplingProbs(double[] probs, double topP) {
        double maxP = 0.0;
        for (double p : probs) {
            if (p > maxP) maxP = p;
        }
        if (maxP <= 1e-12) {
            return probs;
        }
        double minThresh = maxP * MIN_P_REL;
        Integer[] order = new Integer[probs.length];
        for (int i = 0; i < probs.length; i++) {
            order[i] = i;
        }
        Arrays.sort(order, (a, b) -> Double.compare(probs[b], probs[a]));

        double[] out = new double[probs.length];
        double acc = 0.0;
        for (int idx : order) {
            double p = probs[idx];
            if (p < minThresh && acc > 0.0) {
                break;
            }
            out[idx] = p;
            acc += p;
            if (acc >= topP) {
                break;
            }
        }

        int half = CONTINUOUS_BINS / 2;
        double neg = 0.0;
        for (int b = 1; b <= half; b++) neg += out[b];
        double pos = 0.0;
        for (int b = half + 1; b <= CONTINUOUS_BINS; b++) pos += out[b];
        double total = neg + out[0] + pos;
        if (total > 1e-12) {
            if (neg > 0.0 && neg / total < MIN_SIDE_MASS && pos > neg) {
                for (int b = 1; b <= half; b++) out[b] = 0.0;
            } else if (pos > 0.0 && pos / total < MIN_SIDE_MASS && neg > pos) {
                for (int b = half + 1; b <= CONTINUOUS_BINS; b++) out[b] = 0.0;
            }
        }

        double sum = 0.0;
        for (double p : out) sum += p;
        if (sum <= 1e-12) {
            return probs;
        }
        double inv = 1.0 / sum;
        for (int i = 0; i < out.length; i++) {
            out[i] *= inv;
        }
        return out;
    }

    private static double advanceCopula(State state, boolean isYaw, Random rng) {
        double prev = isYaw ? state.latentYaw : state.latentPitch;
        double eps = Math.max(-COPULA_Z_CLIP, Math.min(COPULA_Z_CLIP, rng.nextGaussian()));
        double next = COPULA_MEMORY * prev + Math.sqrt(1.0 - COPULA_MEMORY * COPULA_MEMORY) * eps;
        next = Math.max(-COPULA_Z_CLIP, Math.min(COPULA_Z_CLIP, next));
        if (isYaw) {
            state.latentYaw = next;
        } else {
            state.latentPitch = next;
        }
        return normalCdf(next);
    }

    private static double normalCdf(double z) {
        return 0.5 * (1.0 + erf(z / Math.sqrt(2.0)));
    }

    private static double erf(double x) {
        double sign = x < 0.0 ? -1.0 : 1.0;
        double ax = Math.abs(x);
        double t = 1.0 / (1.0 + 0.3275911 * ax);
        double poly = (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t;
        return sign * (1.0 - poly * Math.exp(-ax * ax));
    }

    private static double computeEntropy(double[] probs) {
        double h = 0.0;
        for (double p : probs) {
            if (p > 1e-12) {
                h -= p * Math.log(p);
            }
        }
        return h;
    }

    private static int argmax(double[] probs) {
        int best = 0;
        for (int i = 1; i < probs.length; i++) {
            if (probs[i] > probs[best]) best = i;
        }
        return best;
    }

    public static double sigmoid(double x) {
        if (x >= 0.0) {
            double z = Math.exp(-x);
            return 1.0 / (1.0 + z);
        }
        double z = Math.exp(x);
        return z / (1.0 + z);
    }

    public static double asinh(double x) {
        return Math.log(x + Math.sqrt(x * x + 1.0));
    }

    public static double clampUnit(double v) {
        return Math.max(-1.0, Math.min(1.0, v));
    }
}
