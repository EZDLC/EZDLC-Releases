package ezdlc.modules.impl.rage.autoshoot;

import ezdlc.countermine.core.CMData;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.modules.impl.rage.resolver.Resolver;
import ezdlc.modules.impl.rage.resolver.ResolverEngine;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class TargetPredictor {
    private static final int MAX_HISTORY_SIZE = 150;
    private static final Map<UUID, Deque<PositionSample>> POSITION_MAP = new HashMap<>();

    private record PositionSample(Vec3d pos, long timestamp) {
    }

    public static void recordPositions(CMData cmData) {
        if (cmData == null) return;
        long now = System.nanoTime();
        for (CMPlayer player : cmData.getPlayers()) {
            if (player == null || !player.isAlive() || player.isTeammate()) continue;
            Vec3d headCenter = getEffectiveHeadCenter(player);
            if (headCenter == null) continue;

            Deque<PositionSample> history = POSITION_MAP.computeIfAbsent(player.getUuid(), k -> new ArrayDeque<>());
            synchronized (history) {
                history.addFirst(new PositionSample(headCenter, now));
                if (history.size() > MAX_HISTORY_SIZE) {
                    history.removeLast();
                }
            }
        }
    }

    public static void clear() {
        POSITION_MAP.clear();
    }

    public static Vec3d getEffectiveHeadCenter(CMPlayer player) {
        Box box = getEffectiveHeadBox(player);
        return box != null ? box.getCenter() : null;
    }

    public static Box getEffectiveHeadBox(CMPlayer player) {
        if (player == null) return null;

        ResolverEngine engine = getResolverEngine();
        if (engine != null && engine.hasPattern(player)) {
            Box predicted = engine.getPredictedHeadBox(player);
            if (predicted != null) return predicted;
        }

        return player.getRealHeadBox();
    }

    private static ResolverEngine getResolverEngine() {
        Resolver module = Resolver.getInstance();
        return (module != null && module.isState()) ? module.getEngine() : null;
    }

    public static Vec3d predictBasePos(CMPlayer player, double seconds) {
        if (player == null) return null;
        Vec3d currentBase = player.getLerpedPos() != null ? player.getLerpedPos() : player.getPos();
        if (seconds == 0 || currentBase == null) return currentBase;

        Vec3d predictedHead = predictPosition(player, seconds);
        Vec3d currentHead = getEffectiveHeadCenter(player);
        if (predictedHead == null || currentHead == null) return currentBase;

        return currentBase.add(predictedHead.subtract(currentHead));
    }

    private static Vec3d predictPosition(CMPlayer player, double seconds) {
        Vec3d effectiveNow = getEffectiveHeadCenter(player);
        if (seconds == 0.0) return effectiveNow;
        if (!isMoving(player)) return effectiveNow;

        Deque<PositionSample> history = POSITION_MAP.get(player.getUuid());
        if (history == null || history.isEmpty()) return effectiveNow;

        long now = System.nanoTime();
        List<PositionSample> samples = new ArrayList<>(history);

        if (seconds > 0) {
            if (samples.size() >= 2) {
                PositionSample newest = samples.get(0);
                PositionSample prev = samples.get(1);
                double dt = (newest.timestamp - prev.timestamp) / 1_000_000_000.0;
                if (dt > 0 && newest.pos != null && prev.pos != null && effectiveNow != null) {
                    Vec3d velocity = newest.pos.subtract(prev.pos).multiply(1.0 / dt);
                    return effectiveNow.add(velocity.multiply(seconds));
                }
            }
            return effectiveNow;
        }

        double backSec = -seconds;
        long targetNs = now - (long) (backSec * 1_000_000_000.0);

        PositionSample oldest = samples.getLast();
        if (targetNs <= oldest.timestamp) return oldest.pos;

        PositionSample newest = samples.getFirst();
        if (targetNs >= newest.timestamp) return newest.pos;

        for (int i = 0; i < samples.size() - 1; i++) {
            PositionSample newer = samples.get(i);
            PositionSample older = samples.get(i + 1);
            if (targetNs <= newer.timestamp && targetNs >= older.timestamp) {
                double t = (double) (newer.timestamp - targetNs) / (newer.timestamp - older.timestamp);
                return older.pos.lerp(newer.pos, t);
            }
        }
        return samples.getFirst().pos;
    }

    private static boolean isMoving(CMPlayer player) {
        Deque<PositionSample> history = POSITION_MAP.get(player.getUuid());
        if (history == null || history.size() < 5) return true;

        List<PositionSample> samples = new ArrayList<>(history);
        Vec3d first = samples.get(Math.min(4, samples.size() - 1)).pos;
        Vec3d last = samples.getFirst().pos;
        return first != null && last != null && first.squaredDistanceTo(last) > 0.001;
    }
}
