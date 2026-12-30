package ezdlc.countermine.combat.ml;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public final class NeuralTrainer {
    public static final int MIN_EPISODES = 16;
    public static final int RECOMMENDED_EPISODES = 120;
    public static final int DEFAULT_MAX_EPOCHS = 160;

    private static final int WINDOW_LEN = 24;
    private static final int WINDOW_STRIDE = 8;
    private static final int MAX_WINDOWS_PER_EPOCH = 2048;
    private static final int PATIENCE = 22;
    private static final double ADAM_LR = 0.004;
    private static final double BETA1 = 0.9;
    private static final double BETA2 = 0.999;
    private static final double EPS = 1.0e-8;
    private static final double FREE_RUNNING_SHARE = 0.45;
    private static final double HISTORY_NOISE = 0.10;
    private static final double ORDINAL_W1 = 0.08;
    private static final double ORDINAL_W2 = 0.025;
    private static final double WEIGHT_DECAY = 1.0e-4;
    private static final double FINE_TUNE_LR_SCALE = 0.35;
    private static final int MAX_BATCH_WINDOWS = 4;
    private static final double FREE_RUN_DRIFT_YAW_CAP = 8.0;
    private static final double FREE_RUN_DRIFT_PITCH_CAP = 6.0;
    private static final double FREE_RUN_DRIFT_DECAY = 0.85;
    private static final double FREE_RUN_CORRECTION_GAIN = 0.45;
    private static final int NOVELTY_CENTROIDS = 48;
    private static final int NOVELTY_ITERS = 10;
    private static final double[] REGIME_TARGET_MIX = {0.34, 0.22, 0.32, 0.12};

    public interface ProgressListener {
        void onEpoch(int epoch, int maxEpochs, double valLoss, double bestLoss);
    }

    public record DiagnosticReport(
            int score,
            String grade,
            double microHitPct,
            double flickHitPct,
            double flickMedTicks,
            double flickMedCurv,
            double wildPathPct,
            double trackHitPct,
            double turnHitPct,
            double movingDataPct,
            double wideDataPct,
            List<String> recommendations
    ) {
    }

    public record TrainSummary(
            NeuralModel model,
            int episodes,
            int ticks,
            int sessions,
            boolean splitBySession,
            int epochsUsed,
            double trainLoss,
            double valLoss,
            double baselineLoss,
            DiagnosticReport diagnostics
    ) {
    }

    private static final class Frame {
        final double[] x;
        final int yawBin;
        final int pitchBin;
        final int regime;
        final float rawYawDiff;
        final float rawPitchDiff;
        final float rawAngSize;
        final float rawDYaw;
        final float rawDPitch;
        double weight = 1.0;

        Frame(
                double[] x, int yawBin, int pitchBin, int regime,
                float rawYawDiff, float rawPitchDiff, float rawAngSize,
                float rawDYaw, float rawDPitch
        ) {
            this.x = x;
            this.yawBin = yawBin;
            this.pitchBin = pitchBin;
            this.regime = regime;
            this.rawYawDiff = rawYawDiff;
            this.rawPitchDiff = rawPitchDiff;
            this.rawAngSize = rawAngSize;
            this.rawDYaw = rawDYaw;
            this.rawDPitch = rawDPitch;
        }
    }

    private static final class StepCache {
        double[] x;
        double[] hPrev;
        double[] z;
        double[] r;
        double[] n;
        double[] nHid;
        double[] h;
        double[] probsYaw;
        double[] probsPitch;
        int yawBin;
        int pitchBin;
        int condYawBin;
        double weight;
    }

    private static final class Grad {
        final double[][] wZIn, wZHid, wRIn, wRHid, wNIn, wNHid, wOut, pitchOnYaw;
        final double[] bZ, bR, bN, bOut;

        Grad(int h) {
            this.wZIn = new double[h][NeuralModel.INPUTS];
            this.wZHid = new double[h][h];
            this.bZ = new double[h];
            this.wRIn = new double[h][NeuralModel.INPUTS];
            this.wRHid = new double[h][h];
            this.bR = new double[h];
            this.wNIn = new double[h][NeuralModel.INPUTS];
            this.wNHid = new double[h][h];
            this.bN = new double[h];
            this.wOut = new double[NeuralModel.OUTPUTS][h];
            this.pitchOnYaw = new double[NeuralModel.BINS][NeuralModel.BINS];
            this.bOut = new double[NeuralModel.OUTPUTS];
        }

        void scaleAll(double s) {
            scale(wZIn, s); scale(wZHid, s); scale(bZ, s);
            scale(wRIn, s); scale(wRHid, s); scale(bR, s);
            scale(wNIn, s); scale(wNHid, s); scale(bN, s);
            scale(wOut, s); scale(pitchOnYaw, s); scale(bOut, s);
        }

        void clip(double maxNorm) {
            double sq = normSq(wZIn) + normSq(wZHid) + normSq(bZ)
                    + normSq(wRIn) + normSq(wRHid) + normSq(bR)
                    + normSq(wNIn) + normSq(wNHid) + normSq(bN)
                    + normSq(wOut) + normSq(pitchOnYaw) + normSq(bOut);
            double norm = Math.sqrt(sq);
            if (norm > maxNorm && norm > 1e-12) {
                scaleAll(maxNorm / norm);
            }
        }
    }

    private static final class AdamState {
        final Grad m;
        final Grad v;

        AdamState(int h) {
            this.m = new Grad(h);
            this.v = new Grad(h);
        }

        void apply(NeuralModel.ModelData d, Grad g, double lr, int step) {
            g.clip(4.0);
            double b1c = 1.0 - Math.pow(BETA1, step);
            double b2c = 1.0 - Math.pow(BETA2, step);
            updateMat(d.wZIn, g.wZIn, m.wZIn, v.wZIn, lr, b1c, b2c);
            updateMat(d.wZHid, g.wZHid, m.wZHid, v.wZHid, lr, b1c, b2c);
            updateVec(d.bZ, g.bZ, m.bZ, v.bZ, lr, b1c, b2c, false);
            updateMat(d.wRIn, g.wRIn, m.wRIn, v.wRIn, lr, b1c, b2c);
            updateMat(d.wRHid, g.wRHid, m.wRHid, v.wRHid, lr, b1c, b2c);
            updateVec(d.bR, g.bR, m.bR, v.bR, lr, b1c, b2c, false);
            updateMat(d.wNIn, g.wNIn, m.wNIn, v.wNIn, lr, b1c, b2c);
            updateMat(d.wNHid, g.wNHid, m.wNHid, v.wNHid, lr, b1c, b2c);
            updateVec(d.bN, g.bN, m.bN, v.bN, lr, b1c, b2c, false);
            updateMat(d.wOut, g.wOut, m.wOut, v.wOut, lr, b1c, b2c);
            updateMat(d.pitchOnYaw, g.pitchOnYaw, m.pitchOnYaw, v.pitchOnYaw, lr, b1c, b2c);
            updateVec(d.bOut, g.bOut, m.bOut, v.bOut, lr, b1c, b2c, false);
        }

        private static void updateMat(double[][] w, double[][] g, double[][] m, double[][] v, double lr, double b1c, double b2c) {
            for (int r = 0; r < w.length; r++) {
                updateVec(w[r], g[r], m[r], v[r], lr, b1c, b2c, true);
            }
        }

        private static void updateVec(double[] w, double[] g, double[] m, double[] v, double lr, double b1c, double b2c, boolean decay) {
            for (int i = 0; i < w.length; i++) {
                double gi = g[i];
                double mi = BETA1 * m[i] + (1.0 - BETA1) * gi;
                double vi = BETA2 * v[i] + (1.0 - BETA2) * gi * gi;
                m[i] = mi;
                v[i] = vi;
                double mHat = mi / b1c;
                double vHat = vi / b2c;
                if (decay) {
                    w[i] *= (1.0 - lr * WEIGHT_DECAY);
                }
                w[i] -= lr * mHat / (Math.sqrt(vHat) + EPS);
            }
        }
    }

    public static TrainSummary train(List<AimEpisode> episodes, int maxEpochs, ProgressListener listener) {
        return trainInternal(null, episodes, maxEpochs, listener);
    }

    public static TrainSummary fineTune(NeuralModel baseModel, List<AimEpisode> episodes, int maxEpochs, ProgressListener listener) {
        if (baseModel == null || baseModel.getData() == null) {
            throw new IllegalStateException("Нет базовой модели для дообучения.");
        }
        NeuralModel.ModelData bd = baseModel.getData();
        if (bd.version != NeuralModel.VERSION
                || bd.inputs != NeuralModel.INPUTS
                || bd.hidden != NeuralModel.HIDDEN
                || bd.bins != NeuralModel.BINS) {
            throw new IllegalStateException("Базовая модель несовместима по версии или размерности (v"
                    + bd.version + " != v" + NeuralModel.VERSION + ").");
        }
        return trainInternal(baseModel, episodes, maxEpochs, listener);
    }

    private static TrainSummary trainInternal(
            NeuralModel baseModel,
            List<AimEpisode> episodes,
            int maxEpochs,
            ProgressListener listener
    ) {
        if (episodes == null || episodes.size() < MIN_EPISODES) {
            throw new IllegalStateException("Нужно минимум " + MIN_EPISODES + " записанных эпизодов (сейчас: "
                    + (episodes == null ? 0 : episodes.size()) + ")");
        }

        Map<Long, List<AimEpisode>> bySession = groupBySession(episodes);
        int sessionCount = bySession.size();
        boolean splitBySession = sessionCount >= 2;

        List<AimEpisode> trainEps = new ArrayList<>();
        List<AimEpisode> valEps = new ArrayList<>();
        if (splitBySession) {
            List<Long> keys = new ArrayList<>(bySession.keySet());
            int valSessions = Math.max(1, (int) Math.round(keys.size() * 0.18));
            for (int i = 0; i < keys.size(); i++) {
                if (i >= keys.size() - valSessions) {
                    valEps.addAll(bySession.get(keys.get(i)));
                } else {
                    trainEps.addAll(bySession.get(keys.get(i)));
                }
            }
        } else {
            List<AimEpisode> shuffled = new ArrayList<>(episodes);
            Collections.shuffle(shuffled, new Random(42L));
            int valCount = Math.max(2, (int) Math.round(shuffled.size() * 0.15));
            valEps.addAll(shuffled.subList(0, valCount));
            trainEps.addAll(shuffled.subList(valCount, shuffled.size()));
        }

        List<Frame[]> trainWindows = buildWindows(trainEps, true);
        List<Frame[]> valWindows = buildWindows(valEps, false);
        if (trainWindows.isEmpty()) {
            throw new IllegalStateException("Недостаточно валидных тиков для обучения.");
        }

        double[] regimeWeights = applyRegimeWeights(trainWindows);
        applyWeights(valWindows, regimeWeights);

        int totalTicks = 0;
        for (AimEpisode ep : episodes) {
            if (ep.ticks != null) totalTicks += ep.ticks.size();
        }

        Random rng = new Random(0x455A444C43L);
        boolean isFineTune = baseModel != null;
        NeuralModel.ModelData net = isFineTune
                ? copyModelData(baseModel.getData())
                : initModelData(NeuralModel.HIDDEN, rng);
        NeuralModel.ModelData best = copyModelData(net);
        AdamState adam = new AdamState(NeuralModel.HIDDEN);

        int targetEpochs = maxEpochs <= 0 ? DEFAULT_MAX_EPOCHS : Math.max(1, maxEpochs);
        double bestVal = Double.MAX_VALUE;
        if (isFineTune) {
            double startVal = valWindows.isEmpty() ? evaluate(best, trainWindows) : evaluate(best, valWindows);
            if (Double.isFinite(startVal)) {
                bestVal = startVal;
            }
        }
        double baseLr = isFineTune ? (ADAM_LR * FINE_TUNE_LR_SCALE) : ADAM_LR;
        int stale = 0;
        int usedEpochs = 0;
        int step = 0;
        List<Frame[]> order = new ArrayList<>(trainWindows);

        for (int epoch = 0; epoch < targetEpochs; epoch++) {
            Collections.shuffle(order, rng);
            int limit = Math.min(MAX_WINDOWS_PER_EPOCH, order.size());
            int batchSize = Math.max(1, Math.min(MAX_BATCH_WINDOWS, limit / 16));
            double batchLrScale = Math.min(1.8, Math.sqrt(batchSize));
            double lr = (baseLr * batchLrScale) * (1.0 - epoch / (double) (targetEpochs + 25)) + 0.0001;
            double freeRunShare = isFineTune
                    ? FREE_RUNNING_SHARE
                    : FREE_RUNNING_SHARE * Math.min(1.0, (epoch + 1) / 12.0);

            double epochLoss = 0.0;
            double epochWeight = 0.0;
            Grad grad = new Grad(NeuralModel.HIDDEN);
            int inBatch = 0;
            for (int i = 0; i < limit; i++) {
                double[] res = accumulateWindow(net, order.get(i), grad, rng, freeRunShare);
                epochLoss += res[0];
                epochWeight += res[1];
                inBatch++;
                if (inBatch >= batchSize || i == limit - 1) {
                    if (inBatch > 1) {
                        grad.scaleAll(1.0 / inBatch);
                    }
                    adam.apply(net, grad, lr, ++step);
                    grad = new Grad(NeuralModel.HIDDEN);
                    inBatch = 0;
                }
            }

            usedEpochs = epoch + 1;
            double valLoss = valWindows.isEmpty() ? (epochLoss / Math.max(1e-9, epochWeight)) : evaluate(net, valWindows);
            if (!Double.isFinite(valLoss)) {
                break;
            }
            if (valLoss < bestVal - 1e-6) {
                bestVal = valLoss;
                best = copyModelData(net);
                stale = 0;
            } else {
                stale++;
            }
            if (listener != null) {
                listener.onEpoch(usedEpochs, targetEpochs, valLoss, bestVal);
            }
            if (stale >= PATIENCE) {
                break;
            }
        }

        if (usedEpochs == 0 || !Double.isFinite(bestVal) || bestVal >= Double.MAX_VALUE * 0.5) {
            throw new IllegalStateException("Обучение разошлось, проверь качество датасета.");
        }

        double trainScore = evaluate(best, trainWindows);
        double baseline = computeMarginalBaseline(trainWindows, valWindows.isEmpty() ? trainWindows : valWindows);
        fitNoveltyAndEntropy(best, trainWindows, rng);
        best.reactionProfile = fitReactionProfile(episodes);

        best.episodesTrained = episodes.size();
        best.ticksTrained = totalTicks;
        best.sessionsTrained = sessionCount;
        best.splitBySession = splitBySession;
        best.epochsUsed = usedEpochs;
        best.trainLoss = trainScore;
        best.valLoss = bestVal;
        best.baselineLoss = baseline;

        NeuralModel trainedModel = new NeuralModel(best);
        DiagnosticReport diag = evaluateModel(trainedModel, episodes);
        return new TrainSummary(
                trainedModel,
                episodes.size(),
                totalTicks,
                sessionCount,
                splitBySession,
                usedEpochs,
                trainScore,
                bestVal,
                baseline,
                diag
        );
    }

    private static Map<Long, List<AimEpisode>> groupBySession(List<AimEpisode> episodes) {
        Map<Long, List<AimEpisode>> map = new LinkedHashMap<>();
        long syntheticSession = 1L;
        long lastTs = -1L;
        for (AimEpisode ep : episodes) {
            if (ep == null || ep.ticks == null || ep.ticks.size() < 6) continue;
            long sid = ep.sessionId;
            if (sid == 0L) {
                if (lastTs > 0L && Math.abs(ep.ts - lastTs) > 300_000L) {
                    syntheticSession++;
                }
                sid = syntheticSession;
                lastTs = ep.ts;
            }
            map.computeIfAbsent(sid, k -> new ArrayList<>()).add(ep);
        }
        return map;
    }

    private static List<Frame[]> buildWindows(List<AimEpisode> episodes, boolean augmentMirror) {
        List<Frame[]> windows = new ArrayList<>();
        for (AimEpisode ep : episodes) {
            if (ep == null || ep.ticks == null || ep.ticks.size() < 6) continue;
            addEpisodeWindows(ep, false, windows);
            if (augmentMirror) {
                addEpisodeWindows(ep, true, windows);
            }
        }
        return windows;
    }

    private static void addEpisodeWindows(AimEpisode ep, boolean mirror, List<Frame[]> out) {
        List<AimEpisode.TickSample> ticks = ep.ticks;
        int startOffset = 0;
        int searchLimit = Math.min(ticks.size(), 12);
        int zeroRunEnd = -1;
        int curZeroRun = 0;
        for (int i = 0; i < searchLimit; i++) {
            AimEpisode.TickSample t = ticks.get(i);
            boolean farZero = t.phase < 0.4f && t.attack == 0
                    && Math.hypot(t.yawDiff, t.pitchDiff) > Math.max(2.5f, t.angSize * 1.5f)
                    && Math.hypot(t.dYaw, t.dPitch) < 0.12f;
            if (farZero) {
                curZeroRun++;
            } else {
                if (curZeroRun >= 3) {
                    zeroRunEnd = i;
                }
                curZeroRun = 0;
            }
        }
        if (zeroRunEnd > 1 && ticks.size() - (zeroRunEnd - 1) >= 6) {
            startOffset = zeroRunEnd - 1;
        } else {
            for (int i = 0; i < ticks.size(); i++) {
                AimEpisode.TickSample t = ticks.get(i);
                if (Math.hypot(t.dYaw, t.dPitch) >= 0.35f || t.attack == 1) {
                    int candidate = Math.max(0, i - 1);
                    if (ticks.size() - candidate >= 6) {
                        startOffset = candidate;
                    }
                    break;
                }
            }
        }
        int len = ticks.size() - startOffset;
        Frame[] frames = new Frame[len];
        int idle = 0;
        for (int i = 0; i < len; i++) {
            AimEpisode.TickSample t = ticks.get(startOffset + i);
            float sign = mirror ? -1.0f : 1.0f;
            float yd = t.yawDiff * sign;
            float tvY = t.tVelYaw * sign;
            float pDY = t.prevDYaw * sign;
            float pAY = t.prevAccelYaw * sign;
            float rY = t.recYaw * sign;
            float targetDY = t.dYaw * sign;

            int effectiveIdle = t.idleTicks > 0 ? t.idleTicks : idle;
            if (Math.hypot(t.dYaw, t.dPitch) < 0.01f) {
                idle = Math.min(12, idle + 1);
            } else {
                idle = 0;
            }

            double[] x = NeuralModel.encodeFeatures(
                    yd, t.pitchDiff,
                    tvY, t.tVelPitch,
                    t.dist, t.angSize,
                    pDY, t.prevDPitch,
                    pAY, t.prevAccelPitch,
                    effectiveIdle,
                    rY, t.recPitch,
                    t.scoped, t.phase
            );
            int regime = classifyRegime(t.phase, (float) Math.hypot(yd, t.pitchDiff), (float) Math.hypot(tvY, t.tVelPitch));
            frames[i] = new Frame(
                    x, NeuralModel.binOf(targetDY), NeuralModel.binOf(t.dPitch), regime,
                    yd, t.pitchDiff, t.angSize, targetDY, t.dPitch
            );
        }

        if (frames.length <= WINDOW_LEN) {
            out.add(frames);
            return;
        }
        for (int start = 0; start + 8 <= frames.length; start += WINDOW_STRIDE) {
            int end = Math.min(frames.length, start + WINDOW_LEN);
            out.add(Arrays.copyOfRange(frames, start, end));
            if (end == frames.length) break;
        }
    }

    private static int classifyRegime(float phase, float errDeg, float tVelMag) {
        if (phase >= 0.9f) return 3;
        if (errDeg < 8.0f && tVelMag >= 0.25f) return 2;
        return errDeg >= 4.0f && phase < 0.4f ? 0 : 1;
    }

    private static double[] applyRegimeWeights(List<Frame[]> windows) {
        int[] counts = new int[4];
        int total = 0;
        for (Frame[] w : windows) {
            for (Frame f : w) {
                counts[f.regime]++;
                total++;
            }
        }
        double[] weights = {1.0, 1.0, 1.0, 1.0};
        if (total == 0) return weights;
        for (int r = 0; r < 4; r++) {
            double share = counts[r] / (double) total;
            weights[r] = share > 1e-6 ? Math.max(0.15, Math.min(6.0, REGIME_TARGET_MIX[r] / share)) : 1.0;
        }
        applyWeights(windows, weights);
        return weights;
    }

    private static void applyWeights(List<Frame[]> windows, double[] weights) {
        for (Frame[] w : windows) {
            for (Frame f : w) {
                f.weight = weights[f.regime];
            }
        }
    }

    private static double[] accumulateWindow(NeuralModel.ModelData d, Frame[] window, Grad g, Random rng, double freeRunShare) {
        int H = d.hidden;
        double[] state = new double[H];
        boolean freeRun = rng.nextDouble() < freeRunShare;
        double ownPrevDY = 0.0;
        double ownPrevDP = 0.0;
        double ownPrevPrevDY = 0.0;
        double ownPrevPrevDP = 0.0;
        double driftYaw = 0.0;
        double driftPitch = 0.0;
        int ownIdle = 0;
        boolean ownInit = false;

        List<StepCache> caches = new ArrayList<>(window.length);
        double lossSum = 0.0;
        double weightSum = 0.0;

        for (Frame f : window) {
            double[] x = f.x.clone();
            int targetYawBin = f.yawBin;
            int targetPitchBin = f.pitchBin;

            if (freeRun && ownInit) {
                x[8] = NeuralModel.compressStep(ownPrevDY);
                x[9] = NeuralModel.compressStep(ownPrevDP);
                x[10] = NeuralModel.compressStep(ownPrevDY - ownPrevPrevDY);
                x[11] = NeuralModel.compressStep(ownPrevDP - ownPrevPrevDP);
                x[12] = Math.max(0.0, Math.min(1.0, ownIdle / 6.0));
                if (f.regime != 3) {
                    double simYd = f.rawYawDiff - driftYaw;
                    double simPd = f.rawPitchDiff - driftPitch;
                    double safeAng = Math.max(0.25, f.rawAngSize);
                    x[0] = NeuralModel.compressAngle(simYd);
                    x[1] = NeuralModel.compressAngle(simPd);
                    x[2] = NeuralModel.clampUnit((simYd / safeAng) / 6.0);
                    x[3] = NeuralModel.clampUnit((simPd / safeAng) / 6.0);

                    double pauseTol = Math.max(0.6, safeAng * 0.5);
                    if (f.yawBin != 0 || Math.abs(driftYaw) >= pauseTol) {
                        double corrY = Math.max(-NeuralModel.MAX_YAW_STEP, Math.min(NeuralModel.MAX_YAW_STEP, f.rawDYaw - driftYaw * FREE_RUN_CORRECTION_GAIN));
                        targetYawBin = NeuralModel.binOf(corrY);
                    }
                    if (f.pitchBin != 0 || Math.abs(driftPitch) >= pauseTol) {
                        double corrP = Math.max(-NeuralModel.MAX_PITCH_STEP, Math.min(NeuralModel.MAX_PITCH_STEP, f.rawDPitch - driftPitch * FREE_RUN_CORRECTION_GAIN));
                        targetPitchBin = NeuralModel.binOf(corrP);
                    }
                }
            }
            for (int hi = 8; hi <= 12; hi++) {
                x[hi] = NeuralModel.clampUnit(x[hi] + rng.nextGaussian() * HISTORY_NOISE);
            }

            StepCache sc = forwardStep(d, x, state, targetYawBin, freeRun ? rng : null);
            sc.yawBin = targetYawBin;
            sc.pitchBin = targetPitchBin;
            sc.weight = f.weight;
            caches.add(sc);
            state = sc.h;

            lossSum += (-Math.log(Math.max(sc.probsYaw[targetYawBin], 1e-12))
                    - Math.log(Math.max(sc.probsPitch[targetPitchBin], 1e-12))) * f.weight;
            weightSum += 2.0 * f.weight;

            if (freeRun) {
                int drawnY = sc.condYawBin;
                int drawnP = sampleBin(sc.probsPitch, rng);
                double stepY = NeuralModel.decodeBin(drawnY, rng.nextDouble());
                double stepP = NeuralModel.decodeBin(drawnP, rng.nextDouble());
                ownPrevPrevDY = ownPrevDY;
                ownPrevPrevDP = ownPrevDP;
                ownPrevDY = stepY;
                ownPrevDP = stepP;
                ownIdle = (drawnY == 0 && drawnP == 0) ? Math.min(12, ownIdle + 1) : 0;
                if (f.regime != 3) {
                    driftYaw = Math.max(-FREE_RUN_DRIFT_YAW_CAP, Math.min(FREE_RUN_DRIFT_YAW_CAP, driftYaw * FREE_RUN_DRIFT_DECAY + (stepY - f.rawDYaw)));
                    driftPitch = Math.max(-FREE_RUN_DRIFT_PITCH_CAP, Math.min(FREE_RUN_DRIFT_PITCH_CAP, driftPitch * FREE_RUN_DRIFT_DECAY + (stepP - f.rawDPitch)));
                } else {
                    driftYaw *= 0.5;
                    driftPitch *= 0.5;
                }
                ownInit = true;
            }
        }

        double[] nextDh = new double[H];
        for (int t = caches.size() - 1; t >= 0; t--) {
            StepCache sc = caches.get(t);
            double[] dh = nextDh.clone();

            for (int b = 0; b < NeuralModel.BINS; b++) {
                double dLogitY = (sc.probsYaw[b] - smoothTarget(sc.yawBin, b)) * sc.weight;
                g.bOut[b] += dLogitY;
                double[] rowW = d.wOut[b];
                double[] rowG = g.wOut[b];
                for (int h = 0; h < H; h++) {
                    rowG[h] += dLogitY * sc.h[h];
                    dh[h] += dLogitY * rowW[h];
                }

                int pIdx = NeuralModel.BINS + b;
                double dLogitP = (sc.probsPitch[b] - smoothTarget(sc.pitchBin, b)) * sc.weight;
                g.bOut[pIdx] += dLogitP;
                g.pitchOnYaw[b][sc.condYawBin] += dLogitP;
                double[] rowPW = d.wOut[pIdx];
                double[] rowPG = g.wOut[pIdx];
                for (int h = 0; h < H; h++) {
                    rowPG[h] += dLogitP * sc.h[h];
                    dh[h] += dLogitP * rowPW[h];
                }
            }

            double[] dhPrev = new double[H];
            for (int i = 0; i < H; i++) {
                double dhi = dh[i];
                double zi = sc.z[i];
                double ri = sc.r[i];
                double ni = sc.n[i];
                double hp = sc.hPrev[i];

                dhPrev[i] += dhi * zi;
                double dnRaw = dhi * (1.0 - zi) * (1.0 - ni * ni);
                double dzRaw = dhi * (hp - ni) * zi * (1.0 - zi);
                double drRaw = dnRaw * sc.nHid[i] * ri * (1.0 - ri);

                g.bN[i] += dnRaw;
                g.bZ[i] += dzRaw;
                g.bR[i] += drRaw;

                double[] gNI = g.wNIn[i];
                double[] gZI = g.wZIn[i];
                double[] gRI = g.wRIn[i];
                for (int j = 0; j < NeuralModel.INPUTS; j++) {
                    double xj = sc.x[j];
                    gNI[j] += dnRaw * xj;
                    gZI[j] += dzRaw * xj;
                    gRI[j] += drRaw * xj;
                }

                double dnHid = dnRaw * ri;
                double[] gNH = g.wNHid[i];
                double[] gZH = g.wZHid[i];
                double[] gRH = g.wRHid[i];
                double[] wNH = d.wNHid[i];
                double[] wZH = d.wZHid[i];
                double[] wRH = d.wRHid[i];
                for (int j = 0; j < H; j++) {
                    double hpj = sc.hPrev[j];
                    gNH[j] += dnHid * hpj;
                    gZH[j] += dzRaw * hpj;
                    gRH[j] += drRaw * hpj;
                    dhPrev[j] += dnHid * wNH[j] + dzRaw * wZH[j] + drRaw * wRH[j];
                }
            }
            nextDh = dhPrev;
        }
        return new double[]{lossSum, weightSum};
    }

    private static StepCache forwardStep(NeuralModel.ModelData d, double[] x, double[] hPrev, int trueYawBin, Random condRng) {
        int H = d.hidden;
        StepCache sc = new StepCache();
        sc.x = x;
        sc.hPrev = hPrev;
        sc.z = new double[H];
        sc.r = new double[H];
        sc.n = new double[H];
        sc.nHid = new double[H];
        sc.h = new double[H];

        for (int i = 0; i < H; i++) {
            double zSum = d.bZ[i];
            double rSum = d.bR[i];
            double nIn = d.bN[i];
            double[] wZi = d.wZIn[i];
            double[] wRi = d.wRIn[i];
            double[] wNi = d.wNIn[i];
            for (int j = 0; j < NeuralModel.INPUTS; j++) {
                double xj = x[j];
                zSum += wZi[j] * xj;
                rSum += wRi[j] * xj;
                nIn += wNi[j] * xj;
            }
            double[] wZh = d.wZHid[i];
            double[] wRh = d.wRHid[i];
            double[] wNh = d.wNHid[i];
            double nHid = 0.0;
            for (int j = 0; j < H; j++) {
                double hp = hPrev[j];
                zSum += wZh[j] * hp;
                rSum += wRh[j] * hp;
                nHid += wNh[j] * hp;
            }
            double z = NeuralModel.sigmoid(zSum);
            double r = NeuralModel.sigmoid(rSum);
            double n = Math.tanh(nIn + r * nHid);
            sc.z[i] = z;
            sc.r[i] = r;
            sc.nHid[i] = nHid;
            sc.n[i] = n;
            sc.h[i] = (1.0 - z) * n + z * hPrev[i];
        }

        double[] rawY = new double[NeuralModel.BINS];
        for (int b = 0; b < NeuralModel.BINS; b++) {
            double sy = d.bOut[b];
            double[] wy = d.wOut[b];
            for (int j = 0; j < H; j++) {
                sy += wy[j] * sc.h[j];
            }
            rawY[b] = sy;
        }
        sc.probsYaw = softmax(rawY);
        int condYawBin = condRng != null ? sampleBin(sc.probsYaw, condRng) : trueYawBin;
        sc.condYawBin = condYawBin;

        double[] rawP = new double[NeuralModel.BINS];
        for (int b = 0; b < NeuralModel.BINS; b++) {
            int pi = NeuralModel.BINS + b;
            double sp = d.bOut[pi] + (condYawBin >= 0 ? d.pitchOnYaw[b][condYawBin] : 0.0);
            double[] wp = d.wOut[pi];
            for (int j = 0; j < H; j++) {
                sp += wp[j] * sc.h[j];
            }
            rawP[b] = sp;
        }
        sc.probsPitch = softmax(rawP);
        return sc;
    }

    private static double evaluate(NeuralModel.ModelData d, List<Frame[]> windows) {
        double loss = 0.0;
        double weightSum = 0.0;
        for (Frame[] w : windows) {
            double[] state = new double[d.hidden];
            for (Frame f : w) {
                StepCache sc = forwardStep(d, f.x, state, f.yawBin, null);
                state = sc.h;
                loss += (-Math.log(Math.max(sc.probsYaw[f.yawBin], 1e-12))
                        - Math.log(Math.max(sc.probsPitch[f.pitchBin], 1e-12))) * f.weight;
                weightSum += 2.0 * f.weight;
            }
        }
        return loss / Math.max(1e-9, weightSum);
    }

    private static double computeMarginalBaseline(List<Frame[]> train, List<Frame[]> val) {
        double[] cntY = new double[NeuralModel.BINS];
        double[] cntP = new double[NeuralModel.BINS];
        double total = 0.0;
        for (Frame[] w : train) {
            for (Frame f : w) {
                cntY[f.yawBin] += f.weight;
                cntP[f.pitchBin] += f.weight;
                total += f.weight;
            }
        }
        double loss = 0.0;
        double weightSum = 0.0;
        for (Frame[] w : val) {
            for (Frame f : w) {
                loss += (-Math.log((cntY[f.yawBin] + 1.0) / (total + NeuralModel.BINS))
                        - Math.log((cntP[f.pitchBin] + 1.0) / (total + NeuralModel.BINS))) * f.weight;
                weightSum += 2.0 * f.weight;
            }
        }
        return loss / Math.max(1e-9, weightSum);
    }

    private static void fitNoveltyAndEntropy(NeuralModel.ModelData d, List<Frame[]> windows, Random rng) {
        List<double[]> pool = new ArrayList<>();
        List<Double> entropies = new ArrayList<>();
        for (Frame[] w : windows) {
            double[] state = new double[d.hidden];
            for (Frame f : w) {
                StepCache sc = forwardStep(d, f.x, state, f.yawBin, null);
                state = sc.h;
                double ent = 0.0;
                for (double p : sc.probsYaw) {
                    if (p > 1e-12) ent -= p * Math.log(p);
                }
                entropies.add(ent);
                if (pool.size() < 12000) {
                    pool.add(f.x);
                }
            }
        }
        if (!entropies.isEmpty()) {
            Collections.sort(entropies);
            d.entropyCeiling = entropies.get(Math.min(entropies.size() - 1, (int) (entropies.size() * 0.95)));
        }

        if (pool.isEmpty()) return;
        int k = Math.min(NOVELTY_CENTROIDS, pool.size());
        double[][] centroids = new double[k][NeuralModel.INPUTS];
        for (int c = 0; c < k; c++) {
            centroids[c] = pool.get(rng.nextInt(pool.size())).clone();
        }
        int[] assign = new int[pool.size()];
        for (int it = 0; it < NOVELTY_ITERS; it++) {
            double[][] sums = new double[k][NeuralModel.INPUTS];
            int[] counts = new int[k];
            for (int idx = 0; idx < pool.size(); idx++) {
                double[] x = pool.get(idx);
                int bestC = nearestCentroid(x, centroids);
                assign[idx] = bestC;
                counts[bestC]++;
                for (int j = 0; j < NeuralModel.INPUTS; j++) {
                    sums[bestC][j] += x[j];
                }
            }
            for (int c = 0; c < k; c++) {
                if (counts[c] > 0) {
                    for (int j = 0; j < NeuralModel.INPUTS; j++) {
                        centroids[c][j] = sums[c][j] / counts[c];
                    }
                }
            }
        }
        double[] dists = new double[pool.size()];
        for (int idx = 0; idx < pool.size(); idx++) {
            double[] x = pool.get(idx);
            double[] c = centroids[assign[idx]];
            double sq = 0.0;
            for (int j = 0; j < NeuralModel.INPUTS; j++) {
                double diff = x[j] - c[j];
                sq += diff * diff;
            }
            dists[idx] = Math.sqrt(sq);
        }
        Arrays.sort(dists);
        d.centroids = centroids;
        d.noveltyRadius = Math.max(0.15, dists[Math.min(dists.length - 1, (int) (dists.length * 0.95))]);
    }

    private static int nearestCentroid(double[] x, double[][] centroids) {
        int best = 0;
        double bestSq = Double.MAX_VALUE;
        for (int c = 0; c < centroids.length; c++) {
            double sq = 0.0;
            double[] cc = centroids[c];
            for (int j = 0; j < NeuralModel.INPUTS; j++) {
                double diff = x[j] - cc[j];
                sq += diff * diff;
            }
            if (sq < bestSq) {
                bestSq = sq;
                best = c;
            }
        }
        return best;
    }

    private static double smoothTarget(int trueBin, int b) {
        if (trueBin == 0) {
            return b == 0 ? 1.0 : 0.0;
        }
        if (b == 0) return 0.0;
        int half = NeuralModel.CONTINUOUS_BINS / 2;
        int minB = trueBin <= half ? 1 : (half + 1);
        int maxB = trueBin <= half ? half : (NeuralModel.BINS - 1);
        if (b < minB || b > maxB) {
            return 0.0;
        }
        int dist = Math.abs(b - trueBin);
        if (dist == 1) {
            return ORDINAL_W1;
        }
        if (dist == 2) {
            return ORDINAL_W2;
        }
        if (dist == 0) {
            double spread = 0.0;
            if (trueBin - 1 >= minB) spread += ORDINAL_W1;
            if (trueBin + 1 <= maxB) spread += ORDINAL_W1;
            if (trueBin - 2 >= minB) spread += ORDINAL_W2;
            if (trueBin + 2 <= maxB) spread += ORDINAL_W2;
            return 1.0 - spread;
        }
        return 0.0;
    }

    private static int sampleBin(double[] probs, Random rng) {
        double r = rng.nextDouble();
        double acc = 0.0;
        for (int i = 0; i < probs.length; i++) {
            acc += probs[i];
            if (r <= acc) return i;
        }
        return probs.length - 1;
    }

    private static double[] softmax(double[] logits) {
        double max = -Double.MAX_VALUE;
        for (double v : logits) if (v > max) max = v;
        double[] out = new double[logits.length];
        double sum = 0.0;
        for (int i = 0; i < logits.length; i++) {
            out[i] = Math.exp(logits[i] - max);
            sum += out[i];
        }
        double inv = 1.0 / Math.max(1e-12, sum);
        for (int i = 0; i < logits.length; i++) out[i] *= inv;
        return out;
    }

    private static NeuralModel.ModelData initModelData(int h, Random rng) {
        NeuralModel.ModelData d = new NeuralModel.ModelData();
        d.version = NeuralModel.VERSION;
        d.inputs = NeuralModel.INPUTS;
        d.hidden = h;
        d.bins = NeuralModel.BINS;
        d.wZIn = randomMatrix(h, NeuralModel.INPUTS, rng);
        d.wZHid = randomMatrix(h, h, rng);
        d.bZ = new double[h];
        Arrays.fill(d.bZ, 0.4);
        d.wRIn = randomMatrix(h, NeuralModel.INPUTS, rng);
        d.wRHid = randomMatrix(h, h, rng);
        d.bR = new double[h];
        d.wNIn = randomMatrix(h, NeuralModel.INPUTS, rng);
        d.wNHid = randomMatrix(h, h, rng);
        d.bN = new double[h];
        d.wOut = randomMatrix(NeuralModel.OUTPUTS, h, rng);
        d.pitchOnYaw = new double[NeuralModel.BINS][NeuralModel.BINS];
        d.bOut = new double[NeuralModel.OUTPUTS];
        return d;
    }

    private static NeuralModel.ModelData copyModelData(NeuralModel.ModelData src) {
        NeuralModel.ModelData c = new NeuralModel.ModelData();
        c.version = src.version;
        c.inputs = src.inputs;
        c.hidden = src.hidden;
        c.bins = src.bins;
        c.wZIn = copyMat(src.wZIn);
        c.wZHid = copyMat(src.wZHid);
        c.bZ = src.bZ.clone();
        c.wRIn = copyMat(src.wRIn);
        c.wRHid = copyMat(src.wRHid);
        c.bR = src.bR.clone();
        c.wNIn = copyMat(src.wNIn);
        c.wNHid = copyMat(src.wNHid);
        c.bN = src.bN.clone();
        c.wOut = copyMat(src.wOut);
        c.pitchOnYaw = copyMat(src.pitchOnYaw);
        c.bOut = src.bOut.clone();
        if (src.reactionProfile != null) {
            c.reactionProfile = src.reactionProfile.copy();
        }
        if (src.trainedDatasets != null) {
            c.trainedDatasets = src.trainedDatasets.clone();
        }
        return c;
    }

    private static NeuralModel.ReactionProfile fitReactionProfile(List<AimEpisode> episodes) {
        List<Long> validMs = new ArrayList<>();
        List<Double> angles = new ArrayList<>();
        List<Long> confirmSamples = new ArrayList<>();
        List<Long> fallbackConfirmSamples = new ArrayList<>();
        for (AimEpisode ep : episodes) {
            if (ep.reactionMs >= 65L && ep.reactionMs <= 900L) {
                validMs.add(ep.reactionMs);
                angles.add(Math.hypot(ep.startYawDiff, ep.startPitchDiff));
            }
            if (ep.ticks != null && !ep.ticks.isEmpty()) {
                int atkIdx = -1;
                for (int i = 0; i < ep.ticks.size(); i++) {
                    if (ep.ticks.get(i).attack == 1) {
                        atkIdx = i;
                        break;
                    }
                }
                if (atkIdx >= 0) {
                    AimEpisode.TickSample atkSample = ep.ticks.get(atkIdx);
                    double hitRadius = Math.max(1.85, atkSample.angSize * 1.25);
                    if (Math.hypot(atkSample.yawDiff, atkSample.pitchDiff) <= hitRadius) {
                        int onTargetTicks = 1;
                        for (int j = atkIdx - 1; j >= 0; j--) {
                            AimEpisode.TickSample prev = ep.ticks.get(j);
                            double prevRadius = Math.max(1.85, prev.angSize * 1.25);
                            if (Math.hypot(prev.yawDiff, prev.pitchDiff) <= prevRadius) {
                                onTargetTicks++;
                            } else {
                                break;
                            }
                        }
                        long confirmMs = Math.max(25L, Math.min(260L, (onTargetTicks - 1L) * 50L + 35L));
                        if ("game".equalsIgnoreCase(ep.source)) {
                            confirmSamples.add(confirmMs);
                        } else {
                            fallbackConfirmSamples.add(Math.min(60L, confirmMs));
                        }
                    }
                }
            }
        }
        if (confirmSamples.size() < 8 && !fallbackConfirmSamples.isEmpty()) {
            confirmSamples.addAll(fallbackConfirmSamples);
        }
        if (validMs.isEmpty() && confirmSamples.isEmpty()) {
            return null;
        }

        NeuralModel.ReactionProfile profile = new NeuralModel.ReactionProfile();
        if (!validMs.isEmpty()) {
            long[] sorted = toSortedArray(validMs);
            profile.sampleCount = sorted.length;
            profile.quantilesMs = computeQuantiles(sorted);
            profile.medianMs = sorted[sorted.length / 2];

            double slope = 0.0;
            if (validMs.size() >= 4) {
                double sumA = 0.0;
                double sumR = 0.0;
                for (int i = 0; i < validMs.size(); i++) {
                    sumA += angles.get(i);
                    sumR += validMs.get(i);
                }
                double meanA = sumA / validMs.size();
                double meanR = sumR / validMs.size();
                double num = 0.0;
                double den = 0.0;
                for (int i = 0; i < validMs.size(); i++) {
                    double da = angles.get(i) - meanA;
                    num += da * (validMs.get(i) - meanR);
                    den += da * da;
                }
                if (den > 1.0) {
                    slope = Math.max(0.0, Math.min(4.0, num / den));
                }
            }
            profile.angleSlopeMsPerDeg = slope;
        }
        if (!confirmSamples.isEmpty()) {
            long[] sortedConfirm = toSortedArray(confirmSamples);
            profile.shotConfirmSampleCount = sortedConfirm.length;
            profile.shotConfirmQuantilesMs = computeQuantiles(sortedConfirm);
            profile.shotConfirmMedianMs = sortedConfirm[sortedConfirm.length / 2];
        }
        return profile;
    }

    private static long[] toSortedArray(List<Long> values) {
        long[] sorted = new long[values.size()];
        for (int i = 0; i < values.size(); i++) {
            sorted[i] = values.get(i);
        }
        Arrays.sort(sorted);
        return sorted;
    }

    private static long[] computeQuantiles(long[] sorted) {
        long[] quantiles = new long[9];
        for (int q = 0; q < 9; q++) {
            double frac = 0.10 * (q + 1);
            double pos = frac * (sorted.length - 1);
            int lo = (int) Math.floor(pos);
            int hi = Math.min(sorted.length - 1, lo + 1);
            double t = pos - lo;
            quantiles[q] = Math.round(sorted[lo] + (sorted[hi] - sorted[lo]) * t);
        }
        return quantiles;
    }

    private static double[][] randomMatrix(int rows, int cols, Random rng) {
        double scale = Math.sqrt(1.0 / cols);
        double[][] m = new double[rows][cols];
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                m[r][c] = rng.nextGaussian() * scale;
            }
        }
        return m;
    }

    private static double[][] copyMat(double[][] m) {
        double[][] out = new double[m.length][];
        for (int i = 0; i < m.length; i++) out[i] = m[i].clone();
        return out;
    }

    private static double normSq(double[][] m) {
        double s = 0.0;
        for (double[] r : m) s += normSq(r);
        return s;
    }

    private static double normSq(double[] v) {
        double s = 0.0;
        for (double x : v) s += x * x;
        return s;
    }

    private static void scale(double[][] m, double s) {
        for (double[] r : m) scale(r, s);
    }

    private static void scale(double[] v, double s) {
        for (int i = 0; i < v.length; i++) v[i] *= s;
    }

    public static DiagnosticReport evaluateModel(NeuralModel model, List<AimEpisode> episodes) {
        if (model == null) {
            return new DiagnosticReport(0, "Нет модели", 0, 0, 0, 0, 0, 0, 0, 0, 0, List.of("Сначала обучи модель через .neuro fit"));
        }
        Random rng = new Random(0x54455354L);

        int microTotal = 12;
        int microHits = 0;
        for (int i = 0; i < microTotal; i++) {
            float sign = (i % 2 == 0) ? 1.0f : -1.0f;
            float sy = sign * (3.0f + (i / 2) * 0.9f);
            float sp = ((i % 5) - 2) * 1.1f;
            if (rolloutStatic(model, rng, sy, sp, 12.0f, 24)[0] > 0.0) {
                microHits++;
            }
        }

        int flickTotal = 16;
        int flickHits = 0;
        int wildCount = 0;
        List<Double> flickTicks = new ArrayList<>();
        List<Double> flickCurvs = new ArrayList<>();
        for (int i = 0; i < flickTotal; i++) {
            float sign = (i % 2 == 0) ? 1.0f : -1.0f;
            float sy = sign * (12.0f + i * 1.6f);
            float sp = ((i % 5) - 2) * 3.0f;
            double[] r = rolloutStatic(model, rng, sy, sp, 11.0f + (i % 4) * 2.0f, 32);
            if (r[0] > 0.0) {
                flickHits++;
                flickTicks.add(r[0]);
            }
            flickCurvs.add(r[1]);
            if (r[1] > 1.70) {
                wildCount++;
            }
        }

        int trackTotal = 16;
        int trackHits = 0;
        for (int i = 0; i < trackTotal; i++) {
            float sign = (i % 2 == 0) ? 1.0f : -1.0f;
            float sy = sign * (9.0f + (i % 5) * 3.0f);
            float sp = ((i % 3) - 1) * 2.5f;
            float tvy = (i % 4 == 0 ? 0.65f : (i % 4 == 1 ? 1.15f : (i % 4 == 2 ? 1.50f : 0.95f))) * (-sign);
            float tvp = (i % 4 == 3) ? (((i / 4) % 2 == 0 ? 1.0f : -1.0f) * 0.30f) : 0.0f;
            boolean variableSpeed = (i % 2 == 1);
            if (rolloutTracking(model, rng, sy, sp, tvy, tvp, 10.0f, 42, variableSpeed)) {
                trackHits++;
            }
        }

        int turnTotal = 12;
        int turnHits = 0;
        for (int i = 0; i < turnTotal; i++) {
            float sign = (i % 2 == 0) ? 1.0f : -1.0f;
            float sy = sign * (75.0f + i * 7.8f);
            float sp = ((i % 5) - 2) * 2.5f;
            if (rolloutStatic(model, rng, sy, sp, 10.0f, 38)[0] > 0.0) {
                turnHits++;
            }
        }

        double microPct = 100.0 * microHits / microTotal;
        double flickPct = 100.0 * flickHits / flickTotal;
        double trackPct = 100.0 * trackHits / trackTotal;
        double turnPct = 100.0 * turnHits / turnTotal;
        double wildPct = 100.0 * wildCount / flickTotal;
        double medTicks = medianDouble(flickTicks);
        double medCurv = medianDouble(flickCurvs);

        int epCount = episodes != null ? episodes.size() : 0;
        int movingEps = 0;
        int wideEps = 0;
        int sessions = 0;
        if (episodes != null && !episodes.isEmpty()) {
            sessions = groupBySession(episodes).size();
            for (AimEpisode ep : episodes) {
                if (ep == null || ep.ticks == null) continue;
                if (Math.hypot(ep.startYawDiff, ep.startPitchDiff) >= 60.0) {
                    wideEps++;
                }
                for (AimEpisode.TickSample t : ep.ticks) {
                    if (Math.hypot(t.tVelYaw, t.tVelPitch) >= 0.25) {
                        movingEps++;
                        break;
                    }
                }
            }
        } else if (model.getData() != null) {
            epCount = model.getData().episodesTrained;
            sessions = model.getData().sessionsTrained;
        }
        double movingPct = epCount > 0 ? (100.0 * movingEps / epCount) : 0.0;
        double widePct = epCount > 0 ? (100.0 * wideEps / epCount) : 0.0;

        double rawScore = microPct * 0.22 + flickPct * 0.36 + trackPct * 0.30 + turnPct * 0.12 - wildPct * 0.35;
        int score = (int) Math.max(0L, Math.min(100L, Math.round(rawScore)));
        String grade = score >= 88 ? "Отлично" : (score >= 74 ? "Хорошо" : (score >= 58 ? "Средне" : "Слабо"));

        List<String> recs = new ArrayList<>();
        if (trackPct < 78.0) {
            recs.add("Слабый трекинг (" + Math.round(trackPct) + "%) -> дозапиши 40-60 эп. через .neuro train track");
        }
        if (flickPct < 85.0 || wildPct >= 15.0) {
            recs.add("Нестабильные флики (hit " + Math.round(flickPct) + "%, дуги>1.7: " + Math.round(wildPct) + "%) -> дозапиши чистые флики .neuro train flick 40");
        }
        if (microPct < 85.0) {
            recs.add("Слабая микро-доводка (" + Math.round(microPct) + "%) -> дозапиши .neuro train micro 30");
        }
        if (turnPct < 75.0 && (episodes == null || wideEps < 25)) {
            recs.add("Развороты 180° (" + Math.round(turnPct) + "%) -> для игры без FOV запиши .neuro train turn 50 wide");
        }
        if (sessions < 2 && epCount > 0) {
            recs.add("Всего " + sessions + " сессия -> сделай ещё 1-2 захода для честной проверки модели");
        } else if (epCount > 0 && epCount < RECOMMENDED_EPISODES && recs.size() < 3) {
            recs.add("Мало данных (" + epCount + " эп.) -> лучше добрать хотя бы до " + RECOMMENDED_EPISODES + " эп.");
        }
        if (recs.size() > 3) {
            recs = new ArrayList<>(recs.subList(0, 3));
        }

        return new DiagnosticReport(
                score, grade, microPct, flickPct, medTicks, medCurv, wildPct,
                trackPct, turnPct, movingPct, widePct, Collections.unmodifiableList(recs)
        );
    }

    private static double[] rolloutStatic(NeuralModel model, Random rng, float sy, float sp, float dist, int maxTicks) {
        NeuralModel.State st = model.createState();
        float yd = sy;
        float pd = sp;
        float prevDY = 0.0f;
        float prevDP = 0.0f;
        float prevPrevDY = 0.0f;
        float prevPrevDP = 0.0f;
        int idle = 1;
        float angSize = (float) Math.toDegrees(Math.atan2(0.28, dist));
        float hitRadius = Math.max(1.85f, angSize * 1.25f);
        double path = 0.0;
        double hitPath = 0.0;
        double hitTick = -1.0;
        int firstHitTick = -1;
        int settleTicks = 0;
        int settleHits = 0;

        for (int t = 0; t < maxTicks; t++) {
            double[] x = NeuralModel.encodeFeatures(
                    yd, pd, 0.0f, 0.0f, dist, angSize,
                    prevDY, prevDP, prevDY - prevPrevDY, prevDP - prevPrevDP,
                    idle, 0.0f, 0.0f, 0.0f, 0.0f
            );
            NeuralModel.DrawResult draw = model.sampleStep(x, st, 0.95f, 1.0f, rng);
            float dY = Math.max(-NeuralModel.MAX_YAW_STEP, Math.min(NeuralModel.MAX_YAW_STEP, draw.dYaw()));
            float dP = Math.max(-NeuralModel.MAX_PITCH_STEP, Math.min(NeuralModel.MAX_PITCH_STEP, draw.dPitch()));
            double step = Math.hypot(dY, dP);
            path += step;
            yd -= dY;
            pd -= dP;
            idle = step < 0.01 ? Math.min(12, idle + 1) : 0;
            prevPrevDY = prevDY;
            prevPrevDP = prevDP;
            prevDY = dY;
            prevDP = dP;

            double err = Math.hypot(yd, pd);
            if (firstHitTick < 0) {
                if (err <= hitRadius) {
                    firstHitTick = t + 1;
                    hitPath = path;
                    settleTicks = 1;
                    settleHits = 1;
                }
            } else {
                settleTicks++;
                if (err <= hitRadius * 1.25f) {
                    settleHits++;
                }
                if (err > hitRadius * 2.4f) {
                    firstHitTick = -1;
                    settleTicks = 0;
                    settleHits = 0;
                } else if (settleHits >= 2) {
                    hitTick = firstHitTick;
                    break;
                } else if (settleTicks >= 3) {
                    firstHitTick = -1;
                    settleTicks = 0;
                    settleHits = 0;
                }
            }
        }
        double straight = Math.max(0.5, Math.hypot(sy, sp));
        double measuredPath = hitTick > 0.0 ? hitPath : path;
        return new double[]{hitTick, measuredPath / straight};
    }

    private static boolean rolloutTracking(
            NeuralModel model, Random rng,
            float sy, float sp, float tvy, float tvp,
            float dist, int maxTicks, boolean variableSpeed
    ) {
        NeuralModel.State st = model.createState();
        float yd = sy;
        float pd = sp;
        float curTvy = tvy;
        float curTvp = tvp;
        float prevDY = 0.0f;
        float prevDP = 0.0f;
        float prevPrevDY = 0.0f;
        float prevPrevDP = 0.0f;
        int idle = 1;
        float angSize = (float) Math.toDegrees(Math.atan2(0.28, dist));
        float hitRadius = Math.max(2.6f, angSize * 1.6f);
        int onTarget = 0;

        for (int t = 0; t < maxTicks; t++) {
            if (variableSpeed) {
                if (t == 14) {
                    curTvy = tvy * 0.55f;
                } else if (t == 26) {
                    curTvy = tvy * 1.35f;
                }
            } else if (t == 16 || t == 32) {
                curTvy = -curTvy;
            }
            double[] x = NeuralModel.encodeFeatures(
                    yd, pd, curTvy, curTvp, dist, angSize,
                    prevDY, prevDP, prevDY - prevPrevDY, prevDP - prevPrevDP,
                    idle, 0.0f, 0.0f, 0.0f, 0.0f
            );
            NeuralModel.DrawResult draw = model.sampleStep(x, st, 0.95f, 1.0f, rng);
            float dY = Math.max(-NeuralModel.MAX_YAW_STEP, Math.min(NeuralModel.MAX_YAW_STEP, draw.dYaw()));
            float dP = Math.max(-NeuralModel.MAX_PITCH_STEP, Math.min(NeuralModel.MAX_PITCH_STEP, draw.dPitch()));
            yd += curTvy - dY;
            pd += curTvp - dP;
            idle = Math.hypot(dY, dP) < 0.01 ? Math.min(12, idle + 1) : 0;
            prevPrevDY = prevDY;
            prevPrevDP = prevDP;
            prevDY = dY;
            prevDP = dP;
            if (Math.hypot(yd, pd) <= hitRadius) {
                onTarget++;
            }
        }
        return onTarget >= 12;
    }

    private static double medianDouble(List<Double> values) {
        if (values == null || values.isEmpty()) {
            return 0.0;
        }
        List<Double> copy = new ArrayList<>(values);
        Collections.sort(copy);
        return copy.get(copy.size() / 2);
    }
}
