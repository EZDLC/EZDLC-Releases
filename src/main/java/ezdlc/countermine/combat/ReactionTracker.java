package ezdlc.countermine.combat;

import ezdlc.IMinecraft;
import ezdlc.countermine.combat.ml.AimDatasetStore;
import ezdlc.countermine.combat.ml.NeuralModel;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.countermine.model.ModelHitbox;
import ezdlc.countermine.trackers.EffectTracker;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class ReactionTracker implements IMinecraft {
    private static final long SHORT_OCCLUSION_MS = 650L;
    private static final long REPEEK_MEMORY_MS = 3500L;

    private static final class Entry {
        long firstSeenTime;
        long lastSeenTime;
        long reactionDelay;
        boolean currentlyVisible;
    }

    private final Map<UUID, Entry> entries = new HashMap<>();
    private long lastGraceMs = SHORT_OCCLUSION_MS;

    public void update(@Nullable CMData cmData, long now, boolean checkSmoke, long graceMs,
                       boolean humanize, long fixedDelay, long minDelay, long maxDelay) {
        update(cmData, now, checkSmoke, graceMs, humanize, fixedDelay, minDelay, maxDelay, 0.0);
    }

    public void update(@Nullable CMData cmData, long now, boolean checkSmoke, long graceMs,
                       boolean humanize, long fixedDelay, long minDelay, long maxDelay, double maxThickness) {
        update(cmData, now, checkSmoke, graceMs, humanize, fixedDelay, minDelay, maxDelay, maxThickness, false);
    }

    public void update(@Nullable CMData cmData, long now, boolean checkSmoke, long graceMs,
                       boolean humanize, long fixedDelay, long minDelay, long maxDelay, double maxThickness,
                       boolean useMlReaction) {
        if (cmData == null) {
            entries.clear();
            return;
        }

        this.lastGraceMs = Math.max(SHORT_OCCLUSION_MS, graceMs);
        double limit = Math.max(0.0, maxThickness);
        Map<UUID, CMPlayer> activeEnemies = new HashMap<>();
        EffectTracker effectTracker = EffectTracker.getInstance();
        for (CMPlayer player : cmData.getPlayers()) {
            if (player == null || !player.isAlive() || player.isTeammate()) continue;
            activeEnemies.put(player.getUuid(), player);

            boolean inSmoke = checkSmoke && effectTracker != null && effectTracker.isEntityInSmoke(player);
            if (!inSmoke && isPlayerVisible(player, limit)) {
                markVisible(player, now, humanize, fixedDelay, minDelay, maxDelay, useMlReaction);
            }
        }

        Iterator<Map.Entry<UUID, Entry>> it = entries.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Entry> mapEntry = it.next();
            if (!activeEnemies.containsKey(mapEntry.getKey())) {
                it.remove();
                continue;
            }
            Entry entry = mapEntry.getValue();
            if (entry.lastSeenTime != now) {
                entry.currentlyVisible = false;
                if (now - entry.lastSeenTime > REPEEK_MEMORY_MS) {
                    it.remove();
                }
            }
        }
    }

    private boolean isPlayerVisible(CMPlayer player, double maxThickness) {
        if (mc.player == null || mc.world == null) {
            return false;
        }
        Vec3d eyePos = mc.player.getEyePos();
        Vec3d targetPos = player.getLerpedPos() != null ? player.getLerpedPos() : player.getPos();
        if (targetPos != null) {
            Vec3d toTarget = targetPos.add(0.0, 1.0, 0.0).subtract(eyePos);
            double distSq = toTarget.lengthSquared();
            if (distSq > 0.25) {
                Vec3d look = mc.player.getRotationVec(1.0f);
                if (look.dotProduct(toTarget) / Math.sqrt(distSq) < 0.25) {
                    return false;
                }
            }
        }
        if (PenetrationUtil.canSeeFast(player)) {
            return true;
        }
        List<ModelHitbox> parts = player.getHitboxes(true);
        if (parts == null || parts.isEmpty()) {
            parts = ezdlc.countermine.model.ModelHitboxCalculator.calculateHitboxes(player, PenetrationUtil.ALL_POINTS, true);
        }
        if (parts == null || parts.isEmpty()) {
            return false;
        }

        for (ModelHitbox part : parts) {
            if (part != null && part.getCenter() != null
                    && PenetrationUtil.getThicknessFast(eyePos, part.getCenter(), maxThickness) <= maxThickness) {
                return true;
            }
        }
        for (ModelHitbox part : parts) {
            if (part == null) continue;
            String type = part.getHitboxType();
            if (!"Head".equals(type) && !"Body".equals(type) && !"Arms".equals(type) && !"Legs".equals(type)) continue;
            Vec3d[] corners = part.getCorners();
            if (corners == null) continue;
            for (Vec3d corner : corners) {
                if (corner != null
                        && PenetrationUtil.getThicknessFast(eyePos, corner, maxThickness) <= maxThickness) {
                    return true;
                }
            }
            if (("Head".equals(type) || "Body".equals(type)) && corners.length == 8) {
                int[] pairs = {0, 2, 1, 3, 4, 6, 5, 7};
                for (int i = 0; i < pairs.length; i += 2) {
                    Vec3d a = corners[pairs[i]];
                    Vec3d b = corners[pairs[i + 1]];
                    if (a != null && b != null) {
                        Vec3d mid = new Vec3d((a.x + b.x) * 0.5, (a.y + b.y) * 0.5, (a.z + b.z) * 0.5);
                        if (PenetrationUtil.getThicknessFast(eyePos, mid, maxThickness) <= maxThickness) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    public boolean isReady(@Nullable CMPlayer target, long now,
                           boolean humanize, long fixedDelay, long minDelay, long maxDelay) {
        return isReady(target, now, humanize, fixedDelay, minDelay, maxDelay, 0L);
    }

    public boolean isReady(@Nullable CMPlayer target, long now,
                           boolean humanize, long fixedDelay, long minDelay, long maxDelay, long leadMs) {
        return isReady(target, now, humanize, fixedDelay, minDelay, maxDelay, leadMs, false);
    }

    public boolean isReady(@Nullable CMPlayer target, long now,
                           boolean humanize, long fixedDelay, long minDelay, long maxDelay, long leadMs,
                           boolean useMlReaction) {
        if (target == null) return false;
        if (!humanize && fixedDelay <= 0 && !useMlReaction) return true;

        Entry entry = markVisible(target, now, humanize, fixedDelay, minDelay, maxDelay, useMlReaction);
        long delay = entry.reactionDelay;
        if (delay <= 0L) return true;
        long maxComp = delay / 2L;
        long effectiveDelay = Math.max(delay - maxComp, delay - Math.max(0L, leadMs));
        return now - entry.firstSeenTime >= effectiveDelay;
    }

    public long getElapsed(@Nullable CMPlayer target, long now) {
        if (target == null) return 0L;
        Entry entry = entries.get(target.getUuid());
        if (entry == null) return 0L;
        return Math.max(0L, now - entry.firstSeenTime);
    }

    public void remove(@Nullable UUID uuid) {
        if (uuid != null) {
            entries.remove(uuid);
        }
    }

    public void clear() {
        entries.clear();
    }

    private Entry markVisible(CMPlayer player, long now, boolean humanize, long fixedDelay, long minDelay, long maxDelay,
                              boolean useMlReaction) {
        UUID uuid = player.getUuid();
        Entry entry = entries.get(uuid);
        if (entry == null) {
            entry = new Entry();
            entry.firstSeenTime = now;
            entry.reactionDelay = computeDelay(player, humanize, fixedDelay, minDelay, maxDelay, useMlReaction, false);
            entries.put(uuid, entry);
        } else if (!entry.currentlyVisible) {
            long hiddenMs = now - entry.lastSeenTime;
            if (hiddenMs > lastGraceMs) {
                entry.firstSeenTime = now;
                entry.reactionDelay = computeDelay(player, humanize, fixedDelay, minDelay, maxDelay, useMlReaction, true);
            }
        }
        entry.lastSeenTime = now;
        entry.currentlyVisible = true;
        return entry;
    }

    private long computeDelay(CMPlayer player, boolean humanize, long fixedDelay, long minDelay, long maxDelay,
                              boolean useMlReaction, boolean repeek) {
        double angleDeg = 0.0;
        double dist = 0.0;
        if (mc.player != null && player != null) {
            Vec3d eye = mc.player.getEyePos();
            Vec3d pos = player.getLerpedPos() != null ? player.getLerpedPos() : player.getPos();
            if (pos != null) {
                Vec3d toTarget = pos.add(0.0, 1.0, 0.0).subtract(eye);
                dist = toTarget.length();
                if (dist > 0.25) {
                    Vec3d look = mc.player.getRotationVec(1.0f);
                    double dot = MathHelper.clamp(look.dotProduct(toTarget) / dist, -1.0, 1.0);
                    angleDeg = Math.toDegrees(Math.acos(dot));
                }
            }
        }

        long baseDelay;
        if (useMlReaction) {
            NeuralModel model = AimDatasetStore.getInstance().getNeuralModel();
            NeuralModel.ReactionProfile profile = model != null ? model.getReactionProfile() : null;
            if (profile != null && profile.sampleCount >= 8) {
                baseDelay = profile.sampleDelayMs(angleDeg, dist, ThreadLocalRandom.current());
            } else {
                baseDelay = computeFallbackDelay(angleDeg, dist, humanize, fixedDelay, minDelay, maxDelay);
            }
        } else {
            baseDelay = computeFallbackDelay(angleDeg, dist, humanize, fixedDelay, minDelay, maxDelay);
        }

        if (repeek && baseDelay > 0L) {
            ThreadLocalRandom rng = ThreadLocalRandom.current();
            double scale = angleDeg < 12.0 ? rng.nextDouble(0.24, 0.36) : rng.nextDouble(0.35, 0.48);
            return Math.max(30L, Math.round(baseDelay * scale));
        }
        return baseDelay;
    }

    private long computeFallbackDelay(double angleDeg, double dist, boolean humanize, long fixedDelay, long minDelay, long maxDelay) {
        if (!humanize) {
            return Math.max(0L, fixedDelay);
        }
        long minD = Math.max(0L, minDelay);
        long maxD = Math.max(minD, maxDelay);
        if (maxD <= minD) {
            return minD;
        }

        double angleWeight = angleDeg > 0.0 ? MathHelper.clamp((angleDeg - 3.0) / 30.0, 0.0, 1.0) : 0.0;
        double distWeight = dist > 0.25 ? MathHelper.clamp((dist - 10.0) / 25.0, 0.0, 1.0) : 0.0;

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        double gaussian = MathHelper.clamp(0.42 + rng.nextGaussian() * 0.22, 0.0, 1.0);
        if (rng.nextFloat() < 0.14f) {
            gaussian = Math.min(1.0, gaussian + rng.nextDouble(0.18, 0.36));
        }
        double contextBias = angleWeight * 0.18 + distWeight * 0.10;
        double t = MathHelper.clamp(gaussian + contextBias, 0.0, 1.0);
        return minD + Math.round((maxD - minD) * t);
    }
}
