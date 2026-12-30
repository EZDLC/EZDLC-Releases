package ezdlc.modules.impl.rage.resolver;

import ezdlc.IMinecraft;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.screens.hud.DebugInfo;
import lombok.Setter;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ResolverEngine implements IMinecraft {

    private static final double STATE_DIST = 0.08;
    private static final int    MAX_STATES = 24;
    private static final double EMA_ALPHA  = 0.15;

    private static final int MAX_SAMPLES     = 100;
    private static final int ANALYSIS_WINDOW = 50;

    private static final int MIN_PATTERN_LEN = 1;
    private static final int MAX_PATTERN_LEN = 16;
    private static final int MIN_REPEATS     = 3;

    private static final double CONF_LOCK         = 0.65;
    private static final double CONF_LOST         = 0.35;
    private static final double CONF_CHAOTIC      = 0.25;
    private static final int    MIN_SAMPLES_CHAOS = 24;

    private static final int    SUSTAINED_CHECK_LEN    = 8;
    private static final double SUSTAINED_BREAK_THRESH = 0.30;

    private static final int    VOTE_DEPTH = 5;
    private static final double VOTE_DECAY = 0.75;

    private static final double MIN_VARIANCE = 0.04;

    private static final class PlayerData {
        final List<Integer> states       = new ArrayList<>();
        final List<Vec3d>   stateCenters = new ArrayList<>();
        final List<Integer> stateCounts  = new ArrayList<>();

        int    patternLen        = -1;
        double confidence        = 0.0;
        int    totalSamples      = 0;
        int    lastAnalyzedTotal = -1;

        boolean lockNotified    = false;
        boolean chaoticNotified = false;

        void reset() {
            states.clear();
            stateCenters.clear();
            stateCounts.clear();
            patternLen        = -1;
            confidence        = 0.0;
            totalSamples      = 0;
            lastAnalyzedTotal = -1;
            lockNotified      = false;
            chaoticNotified   = false;
        }
    }

    private final Map<UUID, PlayerData> dataMap = new ConcurrentHashMap<>();
    @Setter
    private boolean notificationsEnabled = true;

    public void clear() {
        dataMap.clear();
    }

    public void tick(CMData cmData) {
        if (cmData == null) return;

        Set<UUID> present = new HashSet<>();
        for (CMPlayer player : cmData.getPlayers()) {
            if (player == null || player.isTeammate() || !player.isAlive()) continue;
            present.add(player.getUuid());
            recordSample(player);
            analyze(player);
        }
        dataMap.keySet().retainAll(present);
    }

    private void recordSample(CMPlayer player) {
        Vec3d headCenter = player.getRealHeadBox().getCenter();
        Vec3d basePos    = player.getPos();
        if (headCenter == null || basePos == null) return;

        Vec3d offset = headCenter.subtract(basePos);
        PlayerData data = dataMap.computeIfAbsent(player.getUuid(), k -> new PlayerData());

        if (data.stateCenters.size() >= MAX_STATES) {
            evictLeastUsedState(data);
        }

        int    stateId  = -1;
        double bestDist = STATE_DIST;
        for (int i = 0; i < data.stateCenters.size(); i++) {
            double d = data.stateCenters.get(i).distanceTo(offset);
            if (d < bestDist) {
                bestDist = d;
                stateId  = i;
            }
        }

        if (stateId == -1) {
            stateId = data.stateCenters.size();
            data.stateCenters.add(offset);
            data.stateCounts.add(1);
        } else {
            Vec3d c   = data.stateCenters.get(stateId);
            Vec3d ema = new Vec3d(
                    EMA_ALPHA * offset.x + (1.0 - EMA_ALPHA) * c.x,
                    EMA_ALPHA * offset.y + (1.0 - EMA_ALPHA) * c.y,
                    EMA_ALPHA * offset.z + (1.0 - EMA_ALPHA) * c.z
            );
            data.stateCenters.set(stateId, ema);
            data.stateCounts.set(stateId, data.stateCounts.get(stateId) + 1);
        }

        data.states.add(stateId);
        while (data.states.size() > MAX_SAMPLES) data.states.remove(0);
        data.totalSamples++;
    }

    private void evictLeastUsedState(PlayerData data) {
        int minCount = Integer.MAX_VALUE;
        int minIdx   = -1;
        for (int i = 0; i < data.stateCounts.size(); i++) {
            if (data.stateCounts.get(i) < minCount) {
                minCount = data.stateCounts.get(i);
                minIdx   = i;
            }
        }
        if (minIdx == -1) return;

        final int removed = minIdx;
        data.stateCenters.remove(removed);
        data.stateCounts.remove(removed);

        for (int i = 0; i < data.states.size(); i++) {
            int s = data.states.get(i);
            if (s == removed)     data.states.set(i, -1);
            else if (s > removed) data.states.set(i, s - 1);
        }
    }

    private void analyze(CMPlayer player) {
        PlayerData data = dataMap.get(player.getUuid());
        if (data == null) return;

        List<Integer> seq = data.states;
        if (seq.size() < 6) return;

        if (data.totalSamples == data.lastAnalyzedTotal) return;
        data.lastAnalyzedTotal = data.totalSamples;

        if (!hasMeaningfulVariance(data)) {
            if (!data.chaoticNotified && data.totalSamples >= MIN_SAMPLES_CHAOS) {
                data.chaoticNotified = true;
                UUID uuid = player.getUuid();
                notify("Resolver - " + uuid.toString().substring(0, 8) + " no move", 2000L);
            }
            return;
        }

        int    bestLen  = -1;
        double bestConf = 0.0;

        int n     = seq.size();
        int span  = Math.min(n, ANALYSIS_WINDOW);
        int start = n - span;
        int maxL  = Math.min(MAX_PATTERN_LEN, span / (MIN_REPEATS + 1));

        for (int L = MIN_PATTERN_LEN; L <= maxL; L++) {
            int total   = 0;
            int matched = 0;
            for (int i = start + L; i < n; i++) {
                int cur  = seq.get(i);
                int prev = seq.get(i - L);
                if (cur == -1 || prev == -1) continue;
                total++;
                if (cur == prev) matched++;
            }
            if (total == 0) continue;

            double conf = (double) matched / total;
            if (conf > bestConf || (conf == bestConf && L < bestLen)) {
                bestConf = conf;
                bestLen  = L;
            }
        }

        data.confidence = bestConf;

        UUID   uuid    = player.getUuid();
        String shortId = uuid.toString().substring(0, 8);

        if (data.lockNotified && data.patternLen > 0) {
            if (isSustainedBreak(seq, data.patternLen)) {
                data.reset();
                notify("Resolver - pattern lost (" + shortId + ")", 2500L);
                return;
            }
            if (bestConf >= CONF_LOST) return;
            data.reset();
            notify("Resolver - pattern lost (" + shortId + ")", 2500L);
            return;
        }

        if (bestLen > 0 && bestConf >= CONF_LOCK) {
            data.patternLen      = bestLen;
            data.lockNotified    = true;
            data.chaoticNotified = false;
            String tag = bestConf < 0.80 ? " ~noisy" : "";
            notify("Resolver - pattern locked (" + shortId + ", L=" + bestLen + tag + ")", 2500L);
            return;
        }

        if (!data.chaoticNotified
                && seq.size() >= MIN_SAMPLES_CHAOS
                && bestConf < CONF_CHAOTIC) {
            data.chaoticNotified = true;
            notify("Resolver - " + shortId + " is unpredictable", 2000L);
        }
    }

    private boolean hasMeaningfulVariance(PlayerData data) {
        List<Vec3d> centers = data.stateCenters;
        for (int i = 0; i < centers.size(); i++) {
            for (int j = i + 1; j < centers.size(); j++) {
                if (centers.get(i).distanceTo(centers.get(j)) > MIN_VARIANCE) return true;
            }
        }
        return false;
    }

    private boolean isSustainedBreak(List<Integer> seq, int L) {
        int n = seq.size();
        if (n < L + SUSTAINED_CHECK_LEN) return false;

        int total   = 0;
        int matched = 0;
        for (int i = n - SUSTAINED_CHECK_LEN; i < n; i++) {
            int cur  = seq.get(i);
            int prev = seq.get(i - L);
            if (cur == -1 || prev == -1) continue;
            total++;
            if (cur == prev) matched++;
        }
        if (total == 0) return false;
        return (double) matched / total < SUSTAINED_BREAK_THRESH;
    }

    private Vec3d predictedOffset(PlayerData data) {
        int L    = data.patternLen;
        int size = data.states.size();

        Map<Integer, Double> votes = new HashMap<>();
        double weight = 1.0;
        int    depth  = Math.min(VOTE_DEPTH, size / Math.max(L, 1));

        for (int k = 1; k <= depth; k++) {
            int idx = size - k * L;
            if (idx >= 0 && idx < size) {
                int state = data.states.get(idx);
                if (state >= 0 && state < data.stateCenters.size()) {
                    votes.merge(state, weight, Double::sum);
                }
            }
            weight *= VOTE_DECAY;
        }

        int    bestState = -1;
        double bestScore = 0.0;
        for (Map.Entry<Integer, Double> e : votes.entrySet()) {
            if (e.getValue() > bestScore) {
                bestScore = e.getValue();
                bestState = e.getKey();
            }
        }

        if (bestState < 0 || bestState >= data.stateCenters.size()) return null;
        return data.stateCenters.get(bestState);
    }

    public Vec3d getPredictedHeadCenter(CMPlayer player) {
        if (player == null) return null;

        Box realHeadBox = player.getRealHeadBox();
        Vec3d fallback = realHeadBox != null ? realHeadBox.getCenter() : null;

        PlayerData data = dataMap.get(player.getUuid());
        if (data == null || data.patternLen <= 0 || !data.lockNotified) return fallback;

        Vec3d offset = predictedOffset(data);
        if (offset == null) return fallback;

        Vec3d pos  = player.getPos();
        Vec3d prev = player.getPrevPos();
        Vec3d base = (pos != null && prev != null) ? pos.add(pos.subtract(prev)) : pos;
        if (base == null) return fallback;

        return base.add(offset);
    }

    public Box getPredictedHeadBox(CMPlayer player) {
        if (player == null) return null;
        Vec3d c = getPredictedHeadCenter(player);
        if (c == null) return player.getRealHeadBox();

        Box realHead = player.getRealHeadBox();
        double halfX = realHead != null ? (realHead.maxX - realHead.minX) * 0.5 : 0.25;
        double halfY = realHead != null ? (realHead.maxY - realHead.minY) * 0.5 : 0.25;
        double halfZ = realHead != null ? (realHead.maxZ - realHead.minZ) * 0.5 : 0.25;

        return new Box(
                c.x - halfX, c.y - halfY, c.z - halfZ,
                c.x + halfX, c.y + halfY, c.z + halfZ
        );
    }

    public boolean hasPattern(CMPlayer player) {
        if (player == null) return false;
        PlayerData d = dataMap.get(player.getUuid());
        return d != null && d.patternLen > 0 && d.lockNotified;
    }

    public double getConfidence(CMPlayer player) {
        if (player == null) return 0.0;
        PlayerData d = dataMap.get(player.getUuid());
        return d == null ? 0.0 : d.confidence;
    }

    public int getPatternLength(CMPlayer player) {
        if (player == null) return -1;
        PlayerData d = dataMap.get(player.getUuid());
        return d == null ? -1 : d.patternLen;
    }

    private void notify(String text, long durationMs) {
        if (!notificationsEnabled) return;
        DebugInfo n = DebugInfo.getInstance();
        if (n != null) n.addNotification(text, durationMs);
    }
}
