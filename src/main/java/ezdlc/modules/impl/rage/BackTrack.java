package ezdlc.modules.impl.rage;

import ezdlc.modules.impl.rage.autoshoot.AutoShoot;
import ezdlc.Initialization;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.countermine.trackers.gun.GunType;
import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.GameLeftEvent;
import ezdlc.events.impl.PacketEvent;
import ezdlc.events.impl.TickEvent;
import ezdlc.events.impl.WorldChangeEvent;
import ezdlc.events.impl.WorldRenderEvent;
import ezdlc.modules.impl.misc.Settings;
import ezdlc.util.move.AutoStop;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.ColorSetting;
import ezdlc.modules.module.setting.implement.SelectSetting;
import ezdlc.modules.module.setting.implement.SeparatorSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.ColorUtil;
import ezdlc.util.Instance;
import ezdlc.countermine.model.ModelHitbox;
import ezdlc.countermine.model.ModelHitboxCalculator;
import ezdlc.countermine.combat.PenetrationUtil;
import ezdlc.util.render.CMModelCopyUtil;
import ezdlc.util.render.CMModelCopyUtil.SavedPart;
import ezdlc.util.render.Render3D;
import ezdlc.util.render.clientpipeline.ClientPipelines;
import ezdlc.util.render.fakeplayer.FakePlayerRenderer;
import ezdlc.util.render.shader.FlatColorVertexConsumerProvider;
import ezdlc.util.string.PlayerInteractionHelper;
import lombok.Getter;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.CommonPongC2SPacket;
import net.minecraft.network.packet.c2s.common.KeepAliveC2SPacket;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;

@Getter
public final class BackTrack extends ModuleStructure {
    private static final long MAX_RECORD_DIFF_MS = 75L;
    private static final long MAX_INTERP_GAP_MS = 150L;
    private static final long HISTORY_RETENTION_MS = 1400L;
    private static final long MIN_FLUSH_PAUSE_MS = 350L;

    public static BackTrack getInstance() {
        return Instance.get(BackTrack.class);
    }

    public enum SyncState {
        IDLE,
        RAMPING,
        HOLDING,
        FLUSHING,
        FLUSHED
    }

    private final Object queueLock = new Object();
    private final Queue<DelayedPacket> packetQueue = new ConcurrentLinkedQueue<>();
    private final Map<UUID, Deque<BacktrackRecord>> historyMap = new ConcurrentHashMap<>();
    private final Map<UUID, Float> renderFadeMap = new ConcurrentHashMap<>();
    private long lastFadeUpdateNs = 0L;
    private final Deque<SentSample> recentHoldingPongs = new ConcurrentLinkedDeque<>();
    private final AtomicBoolean sending = new AtomicBoolean(false);

    private final SliderSettings pingDelay = new SliderSettings("Ping Delay (Ticks)", "Delay for outgoing ping and pong packets in ticks")
            .range(0, 20)
            .setValue(4);

    private final BooleanSetting flushForLive = new BooleanSetting("Smart Flush", "Flush backtrack packets when live target is significantly better")
            .setValue(true);

    private final BooleanSetting dynamicWindow = new BooleanSetting("Dynamic Window", "Target intermediate backtrack ticks with synced partial flush")
            .setValue(true)
            .visible(flushForLive::isValue);

    private final SliderSettings flushWaitTicks = new SliderSettings("Flush Delay (Ticks)", "Minimum ticks to wait after flush before shooting")
            .range(1, 10)
            .setValue(4)
            .visible(flushForLive::isValue);

    private final BooleanSetting parallelAutoStop = new BooleanSetting("Parallel AutoStop",
            "Flush packets together with AutoStop. Off: flush first, wait Flush Delay, then stop")
            .setValue(true)
            .visible(flushForLive::isValue);

    private final BooleanSetting delayKeepAlive = new BooleanSetting("Delay KeepAlive", "Delay KeepAlive packets in addition to Pong packets")
            .setValue(true);

    private final BooleanSetting renderModel = new BooleanSetting("Render Model", "Render past player model")
            .setValue(true);

    private final SelectSetting chamsMode = new SelectSetting("Chams Mode", "Visual appearance of display parts")
            .value("Flat", "Textured", "Metallic", "Material")
            .selected("Flat");

    private final BooleanSetting interpolate = new BooleanSetting("Interpolate", "Smoothly interpolate past model position")
            .setValue(true);

    private final BooleanSetting renderHitbox = new BooleanSetting("Render Hitbox", "Render past player hitbox")
            .setValue(false);

    private final BooleanSetting throughWalls = new BooleanSetting("Through Walls", "Render past model through walls")
            .setValue(true);

    private final ColorSetting renderColor = new ColorSetting("Color", "Model color")
            .value(0x8833BBFF);

    private final SliderSettings renderAlpha = new SliderSettings("Alpha", "Model opacity")
            .range(0.05F, 1.0F)
            .setValue(0.4F);

    private final BooleanSetting autoShootTarget = new BooleanSetting("AutoShoot Backtrack", "Allow AutoShoot to target backtrack position")
            .setValue(true);

    private volatile SyncState syncState = SyncState.IDLE;
    private volatile long pauseUntil = 0L;
    private volatile long flushStartTime = 0L;
    private volatile long flushTargetDelayMs = 0L;
    private volatile long flushPlannedWaitMs = 0L;
    private volatile int flushTicksElapsed = 0;
    private volatile int postFlushTargetPongs = 0;
    private volatile long rampingStartTime = 0L;
    private volatile boolean seenPongPackets = false;
    private volatile long lastPongSentAt = 0L;
    private volatile long estimatedServerDelayMs = 0L;
    private volatile long lastConfiguredDelayMs = -1L;

    public BackTrack() {
        super("BackTrack", "Delays ping packets and visualizes past positions", ModuleCategory.RAGE);
        settings(
                new SeparatorSetting("Network"),
                pingDelay, flushForLive, dynamicWindow, flushWaitTicks, parallelAutoStop,
                new SeparatorSetting("Render"),
                renderModel, chamsMode, renderHitbox, throughWalls, renderColor, renderAlpha
        );
    }

    public long getPingDelayMs() {
        return Math.max(0L, (long) Math.round(pingDelay.getValue()) * 50L);
    }

    public int getFlushWaitTicksInt() {
        return Math.max(1, flushWaitTicks.getInt());
    }

    public long getRecommendedFlushPauseMs() {
        return Math.max(MIN_FLUSH_PAUSE_MS, getFlushWaitTicksInt() * 50L + 300L);
    }

    public long getEffectiveServerDelayMs() {
        long now = System.currentTimeMillis();
        synchronized (queueLock) {
            refreshStateLocked(now);
            return switch (syncState) {
                case HOLDING, RAMPING -> estimatedServerDelayMs;
                case FLUSHING, FLUSHED -> flushTargetDelayMs;
                case IDLE -> 0L;
            };
        }
    }

    public boolean isFlushing() {
        long now = System.currentTimeMillis();
        synchronized (queueLock) {
            refreshStateLocked(now);
            return syncState == SyncState.FLUSHING;
        }
    }

    public boolean isFlushed() {
        long now = System.currentTimeMillis();
        synchronized (queueLock) {
            refreshStateLocked(now);
            return syncState == SyncState.FLUSHED;
        }
    }

    public boolean isFlushSynced() {
        long now = System.currentTimeMillis();
        synchronized (queueLock) {
            refreshStateLocked(now);
            return syncState != SyncState.FLUSHING;
        }
    }

    public long getCurrentFlushingTrackDepthMs() {
        long now = System.currentTimeMillis();
        synchronized (queueLock) {
            if (syncState != SyncState.FLUSHING || flushTargetDelayMs <= 0L) {
                return flushTargetDelayMs;
            }
            long elapsed = Math.max(0L, now - flushStartTime);
            long initialAge = Math.max(0L, flushTargetDelayMs - flushPlannedWaitMs);
            return Math.min(flushTargetDelayMs, initialAge + elapsed);
        }
    }

    public long getEffectiveFlushWaitMs() {
        int waitTicks = getFlushWaitTicksInt();
        GunType gun = Initialization.getInstance() != null && Initialization.getInstance().getManager() != null
                && Initialization.getInstance().getManager().getGunDetector() != null
                ? Initialization.getInstance().getManager().getGunDetector().getCurrentGun()
                : null;
        if (gun == GunType.REVOLVER_R8) {
            return Math.max(waitTicks, 4) * 50L;
        }
        AutoShoot as = AutoShoot.getInstance();
        if (as != null && as.isState() && mc.player != null && mc.player.isOnGround()) {
            boolean spraying = as.shouldSpray(gun, as.getCurrentTarget());
            AutoStop.Mode stopMode = Settings.getInstance().getAutoStopType(gun);
            boolean autoStopping = stopMode != AutoStop.Mode.OFF;
            if (spraying) {
                if (!as.isSpraying() && autoStopping) {
                    int stopT = Math.max(0, Settings.getInstance().getStopBeforeTicks(gun));
                    if (stopT > 0) {
                        waitTicks = parallelAutoStop.isValue() ? Math.max(waitTicks, stopT) : (waitTicks + stopT);
                    }
                }
            } else if (autoStopping) {
                int stopT = Settings.getInstance().getStopBeforeTicks(gun);
                if (as.getShiftShoot().isValue()) {
                    stopT *= 2;
                }
                int afterT = Math.max(1, stopT);
                waitTicks = parallelAutoStop.isValue() ? Math.max(waitTicks, afterT) : (waitTicks + afterT);
            } else if (as.getShiftShoot().isValue()) {
                waitTicks = parallelAutoStop.isValue() ? Math.max(waitTicks, 2) : (waitTicks + 2);
            }
        }
        return waitTicks * 50L;
    }

    @Override
    public void activate() {
        clear();
        long now = System.currentTimeMillis();
        synchronized (queueLock) {
            long configured = getPingDelayMs();
            lastConfiguredDelayMs = configured;
            if (configured > 0L) {
                syncState = SyncState.RAMPING;
                rampingStartTime = now;
            } else {
                syncState = SyncState.IDLE;
            }
            estimatedServerDelayMs = 0L;
        }
    }

    @Override
    public void deactivate() {
        flushAll();
    }

    public void startFlush(long targetDelayMs, long pauseMs) {
        startFlush(targetDelayMs, getEffectiveFlushWaitMs(), pauseMs);
    }

    public void startFlush(long targetDelayMs, long plannedWaitMs, long pauseMs) {
        long now = System.currentTimeMillis();
        long effectivePause = Math.max(MIN_FLUSH_PAUSE_MS, Math.max(pauseMs, plannedWaitMs + 250L));
        synchronized (queueLock) {
            long clampedTarget = Math.max(0L, Math.min(targetDelayMs, getPingDelayMs()));
            if ((syncState == SyncState.FLUSHED || syncState == SyncState.FLUSHING)
                    && flushTargetDelayMs == clampedTarget
                    && now < pauseUntil) {
                pauseUntil = Math.max(pauseUntil, now + effectivePause);
                return;
            }
            if (clampedTarget <= 0L) {
                drainAllQueuedLocked(now);
            } else {
                rescheduleQueueLocked(clampedTarget, now);
            }
            flushTargetDelayMs = clampedTarget;
            flushPlannedWaitMs = Math.max(0L, plannedWaitMs);
            flushStartTime = now;
            flushTicksElapsed = 0;
            postFlushTargetPongs = 0;
            pauseUntil = now + effectivePause;
            syncState = SyncState.FLUSHING;
            recentHoldingPongs.clear();
        }
    }

    public void extendFlushPause(long extraMs) {
        long now = System.currentTimeMillis();
        synchronized (queueLock) {
            if (syncState == SyncState.FLUSHED || syncState == SyncState.FLUSHING) {
                pauseUntil = Math.max(pauseUntil, now + extraMs);
            }
        }
    }

    public void flushAll() {
        long now = System.currentTimeMillis();
        synchronized (queueLock) {
            drainAllQueuedLocked(now);
            packetQueue.clear();
            recentHoldingPongs.clear();
            syncState = SyncState.IDLE;
            pauseUntil = 0L;
            flushStartTime = 0L;
            flushTargetDelayMs = 0L;
            flushPlannedWaitMs = 0L;
            flushTicksElapsed = 0;
            postFlushTargetPongs = 0;
            rampingStartTime = 0L;
            estimatedServerDelayMs = 0L;
            lastConfiguredDelayMs = -1L;
        }
    }

    private void clear() {
        synchronized (queueLock) {
            packetQueue.clear();
            recentHoldingPongs.clear();
            sending.set(false);
            syncState = SyncState.IDLE;
            pauseUntil = 0L;
            flushStartTime = 0L;
            flushTargetDelayMs = 0L;
            flushPlannedWaitMs = 0L;
            flushTicksElapsed = 0;
            postFlushTargetPongs = 0;
            rampingStartTime = 0L;
            seenPongPackets = false;
            lastPongSentAt = 0L;
            estimatedServerDelayMs = 0L;
            lastConfiguredDelayMs = -1L;
        }
        historyMap.clear();
    }

    private void drainPacketQueue() {
        if (mc.getNetworkHandler() == null || mc.getNetworkHandler().getConnection() == null) return;
        long now = System.currentTimeMillis();
        synchronized (queueLock) {
            refreshStateLocked(now);
            while (true) {
                DelayedPacket dp = packetQueue.peek();
                if (dp == null || now < dp.sendTime) break;
                packetQueue.poll();
                if (dp.packet == null) continue;
                sendPacketDirectly(dp.packet);
                long addedDelay = Math.max(0L, now - dp.interceptTime);
                onPacketSentLocked(dp.packet, addedDelay, now, now > flushStartTime);
            }
        }
    }

    private void drainAllQueuedLocked(long now) {
        while (!packetQueue.isEmpty()) {
            DelayedPacket dp = packetQueue.poll();
            if (dp == null || dp.packet == null) continue;
            sendPacketDirectly(dp.packet);
            long addedDelay = Math.max(0L, now - dp.interceptTime);
            onPacketSentLocked(dp.packet, addedDelay, now, false);
        }
    }

    private void rescheduleQueueLocked(long newDelayMs, long now) {
        List<DelayedPacket> remaining = new ArrayList<>();
        while (!packetQueue.isEmpty()) {
            DelayedPacket dp = packetQueue.poll();
            if (dp == null || dp.packet == null) continue;
            long newSendTime = dp.interceptTime + newDelayMs;
            if (newDelayMs <= 0L || newSendTime <= now) {
                sendPacketDirectly(dp.packet);
                long addedDelay = Math.max(0L, now - dp.interceptTime);
                onPacketSentLocked(dp.packet, addedDelay, now, false);
            } else {
                remaining.add(new DelayedPacket(dp.packet, dp.interceptTime, newSendTime));
            }
        }
        packetQueue.addAll(remaining);
    }

    private void sendPacketDirectly(Packet<?> packet) {
        if (mc.getNetworkHandler() == null || mc.getNetworkHandler().getConnection() == null) return;
        sending.set(true);
        try {
            PlayerInteractionHelper.sendPacketWithOutEvent(packet);
        } finally {
            sending.set(false);
        }
    }

    private void refreshStateLocked(long now) {
        long configuredDelay = getPingDelayMs();

        if (configuredDelay <= 0L) {
            if (!packetQueue.isEmpty()) {
                drainAllQueuedLocked(now);
            }
            recentHoldingPongs.clear();
            syncState = SyncState.IDLE;
            pauseUntil = 0L;
            estimatedServerDelayMs = 0L;
            lastConfiguredDelayMs = 0L;
            return;
        }

        if (lastConfiguredDelayMs >= 0L && configuredDelay != lastConfiguredDelayMs) {
            if (configuredDelay < lastConfiguredDelayMs) {
                rescheduleQueueLocked(configuredDelay, now);
                recentHoldingPongs.clear();
                if (syncState == SyncState.HOLDING) {
                    estimatedServerDelayMs = configuredDelay;
                }
            } else if (lastConfiguredDelayMs == 0L) {
                syncState = SyncState.RAMPING;
                rampingStartTime = now;
                estimatedServerDelayMs = 0L;
                recentHoldingPongs.clear();
            } else if (syncState == SyncState.HOLDING) {
                rescheduleQueueLocked(configuredDelay, now);
                recentHoldingPongs.clear();
                syncState = SyncState.RAMPING;
                rampingStartTime = now;
            }
        }
        lastConfiguredDelayMs = configuredDelay;

        if (syncState == SyncState.FLUSHING) {
            checkFlushSyncLocked(now);
            return;
        }

        if (syncState == SyncState.FLUSHED) {
            if (now >= pauseUntil) {
                long prevDelay = flushTargetDelayMs;
                flushTargetDelayMs = 0L;
                if (prevDelay >= configuredDelay) {
                    syncState = SyncState.HOLDING;
                    estimatedServerDelayMs = configuredDelay;
                } else {
                    syncState = SyncState.RAMPING;
                    rampingStartTime = now;
                    estimatedServerDelayMs = prevDelay;
                }
                recentHoldingPongs.clear();
            }
            return;
        }

        if (syncState == SyncState.IDLE) {
            syncState = SyncState.RAMPING;
            rampingStartTime = now;
            estimatedServerDelayMs = 0L;
            return;
        }

        if (syncState == SyncState.RAMPING) {
            boolean noRecentPongs = !seenPongPackets || (lastPongSentAt > 0L && now - lastPongSentAt > 1500L);
            if (noRecentPongs && now - rampingStartTime >= configuredDelay) {
                syncState = SyncState.HOLDING;
                estimatedServerDelayMs = configuredDelay;
            }
        }
    }

    private void checkFlushSyncLocked(long now) {
        if (syncState != SyncState.FLUSHING) return;
        int minTicks = getFlushWaitTicksInt();
        boolean ticksDone = flushTicksElapsed >= minTicks;
        boolean pongActive = seenPongPackets && (lastPongSentAt == 0L || now - lastPongSentAt < 1000L || now - flushStartTime < 250L);
        int requiredPongs = flushTargetDelayMs <= 0L ? Math.min(2, minTicks) : 1;
        boolean pongsDone = !pongActive || postFlushTargetPongs >= requiredPongs || flushTicksElapsed >= minTicks + 2;
        if (ticksDone && pongsDone) {
            syncState = SyncState.FLUSHED;
            estimatedServerDelayMs = flushTargetDelayMs;
            if (pauseUntil < now + 200L) {
                pauseUntil = now + 200L;
            }
        }
    }

    private void onPacketSentLocked(Packet<?> packet, long addedDelayMs, long now, boolean postFlushSample) {
        if (!(packet instanceof CommonPongC2SPacket)) {
            return;
        }

        seenPongPackets = true;
        lastPongSentAt = now;

        if (syncState == SyncState.FLUSHING) {
            if (postFlushSample) {
                if (flushTargetDelayMs <= 0L) {
                    if (addedDelayMs <= 20L) {
                        postFlushTargetPongs++;
                    }
                } else if (Math.abs(addedDelayMs - flushTargetDelayMs) <= 30L) {
                    postFlushTargetPongs++;
                }
            }
            checkFlushSyncLocked(now);
            return;
        }

        if (syncState == SyncState.FLUSHED) {
            estimatedServerDelayMs = flushTargetDelayMs;
            return;
        }

        if (syncState == SyncState.IDLE) {
            estimatedServerDelayMs = 0L;
            return;
        }

        long configuredDelay = getPingDelayMs();
        if (configuredDelay <= 0L) {
            syncState = SyncState.IDLE;
            estimatedServerDelayMs = 0L;
            return;
        }

        if (syncState == SyncState.RAMPING) {
            if (addedDelayMs >= Math.max(25L, configuredDelay - 35L)) {
                syncState = SyncState.HOLDING;
                recentHoldingPongs.clear();
                recentHoldingPongs.addFirst(new SentSample(addedDelayMs, now));
                estimatedServerDelayMs = computeHoldingDelayLocked(configuredDelay);
            }
            return;
        }

        if (syncState == SyncState.HOLDING) {
            recentHoldingPongs.addFirst(new SentSample(addedDelayMs, now));
            while (recentHoldingPongs.size() > 6) {
                recentHoldingPongs.removeLast();
            }
            estimatedServerDelayMs = computeHoldingDelayLocked(configuredDelay);
        }
    }

    private long computeHoldingDelayLocked(long configuredDelay) {
        if (recentHoldingPongs.isEmpty()) {
            return configuredDelay;
        }
        long sum = 0L;
        int count = 0;
        for (SentSample sample : recentHoldingPongs) {
            sum += sample.addedDelayMs;
            count++;
        }
        if (count == 0) return configuredDelay;
        double avg = (double) sum / (double) count;
        long quantized = Math.round(avg / 50.0) * 50L;
        long minBound = Math.max(0L, configuredDelay - 50L);
        long maxBound = configuredDelay + 50L;
        return Math.max(minBound, Math.min(maxBound, quantized));
    }

    @EventHandler
    public void on(PacketEvent e) {
        if (e.getType() != PacketEvent.Type.SEND) return;
        if (!isState()) return;
        if (sending.get()) return;
        if (mc.player == null) return;

        Packet<?> packet = e.getPacket();
        boolean isPong = packet instanceof CommonPongC2SPacket;
        boolean isKeepAlive = packet instanceof KeepAliveC2SPacket;

        if (!isPong && !(isKeepAlive && delayKeepAlive.isValue())) return;

        long now = System.currentTimeMillis();
        synchronized (queueLock) {
            refreshStateLocked(now);
            long configuredDelay = getPingDelayMs();
            boolean paused = syncState == SyncState.FLUSHING || syncState == SyncState.FLUSHED || now < pauseUntil;
            long delay = paused ? flushTargetDelayMs : configuredDelay;

            if (delay > 0L) {
                e.cancel();
                packetQueue.add(new DelayedPacket(packet, now, now + delay));
                if (isPong) {
                    seenPongPackets = true;
                }
            } else {
                drainAllQueuedLocked(now);
                onPacketSentLocked(packet, 0L, now, now >= flushStartTime);
            }
        }
    }

    @EventHandler
    public void on(TickEvent e) {
        if (mc.player == null) return;

        long now = System.currentTimeMillis();
        synchronized (queueLock) {
            if (syncState == SyncState.FLUSHING) {
                flushTicksElapsed++;
            }
            refreshStateLocked(now);
        }
        drainPacketQueue();

        CMData cmData = Initialization.getInstance().getManager().getCmData();
        if (cmData == null) return;

        long retentionMs = Math.max(HISTORY_RETENTION_MS, getPingDelayMs() + 400L);
        boolean shouldCaptureParts = renderModel.isValue();

        for (CMPlayer player : cmData.getPlayers()) {
            if (player == null || !player.isAlive() || player.isTeammate()) continue;

            Vec3d pos = player.getCleanPos() != null ? player.getCleanPos() : player.getPos();
            if (pos == null) continue;

            Quaternionfc rawRot = player.getRotation();
            Quaternionfc rot = rawRot != null ? new Quaternionf(rawRot) : null;

            List<ModelHitbox> tickHitboxes = ModelHitboxCalculator.calculateHitboxes(player, PenetrationUtil.ALL_POINTS, false);
            Box head = computeBoundingBoxByType(tickHitboxes, "Head");
            Box body = computeBoundingBoxByType(tickHitboxes, "Body");

            List<SavedPart> parts = shouldCaptureParts ? CMModelCopyUtil.captureParts(player) : Collections.emptyList();

            Deque<BacktrackRecord> records = historyMap.computeIfAbsent(player.getUuid(), k -> new ConcurrentLinkedDeque<>());
            records.addFirst(new BacktrackRecord(pos, rot, head, body, tickHitboxes, parts, now));
            records.removeIf(r -> now - r.timestamp > retentionMs);
        }

        long delay = getEffectiveServerDelayMs();
        historyMap.entrySet().removeIf(entry -> {
            UUID uuid = entry.getKey();
            Deque<BacktrackRecord> recs = entry.getValue();
            if (recs == null || recs.isEmpty()) return true;
            boolean playerAlive = cmData.getPlayers().stream().anyMatch(p -> p.getUuid().equals(uuid) && p.isAlive());
            if (!playerAlive) {
                BacktrackRecord newest = recs.peekFirst();
                return newest == null || (now - delay > newest.timestamp() + MAX_RECORD_DIFF_MS) || (now - newest.timestamp() > retentionMs);
            }
            return false;
        });
    }

    private static @Nullable Box computeBoundingBoxByType(List<ModelHitbox> hitboxes, String type) {
        if (hitboxes == null || hitboxes.isEmpty()) return null;
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        boolean found = false;

        for (ModelHitbox h : hitboxes) {
            if (h == null || !type.equalsIgnoreCase(h.getHitboxType())) continue;
            Box aabb = h.getAabb();
            if (aabb != null) {
                minX = Math.min(minX, aabb.minX);
                minY = Math.min(minY, aabb.minY);
                minZ = Math.min(minZ, aabb.minZ);
                maxX = Math.max(maxX, aabb.maxX);
                maxY = Math.max(maxY, aabb.maxY);
                maxZ = Math.max(maxZ, aabb.maxZ);
                found = true;
            }
        }
        return found ? new Box(minX, minY, minZ, maxX, maxY, maxZ) : null;
    }

    @EventHandler
    public void on(WorldRenderEvent e) {
        if (!isState() || mc.player == null) return;

        drainPacketQueue();

        if (!renderModel.isValue() && !renderHitbox.isValue()) return;

        long renderDelay = getEffectiveServerDelayMs();
        if (renderDelay <= 0L) return;

        CMData cmData = Initialization.getInstance().getManager().getCmData();
        if (cmData == null) return;

        MatrixStack matrices = e.getStack();
        Vec3d camPos = Render3D.lastCameraPos != null ? Render3D.lastCameraPos : mc.gameRenderer.getCamera().getCameraPos();
        VertexConsumerProvider.Immediate immediate = mc.getBufferBuilders().getEntityVertexConsumers();

        long nowNs = System.nanoTime();
        float fadeDt = lastFadeUpdateNs > 0L
                ? (float) Math.min(0.05, Math.max(0.0, (nowNs - lastFadeUpdateNs) / 1_000_000_000.0))
                : 0.016f;
        lastFadeUpdateNs = nowNs;
        float fadeBlend = Math.min(1.0f, fadeDt * 12.0f);

        for (Map.Entry<UUID, Deque<BacktrackRecord>> entry : historyMap.entrySet()) {
            UUID uuid = entry.getKey();
            Deque<BacktrackRecord> records = entry.getValue();
            if (records == null || records.isEmpty()) {
                renderFadeMap.remove(uuid);
                continue;
            }

            InterpolatedSnapshot snapshot = getInterpolatedSnapshot(records, renderDelay);
            if (snapshot == null) {
                renderFadeMap.remove(uuid);
                continue;
            }

            CMPlayer livePlayer = cmData.getPlayers().stream()
                    .filter(p -> p.getUuid().equals(uuid))
                    .findFirst()
                    .orElse(null);

            if (livePlayer == null || !livePlayer.isAlive() || livePlayer.isTeammate()) {
                renderFadeMap.remove(uuid);
                continue;
            }

            boolean tooClose = false;
            Vec3d currentPos = livePlayer.getLerpedPos() != null ? livePlayer.getLerpedPos() : livePlayer.getPos();
            if (currentPos != null && snapshot.pos.squaredDistanceTo(currentPos) < 0.005) {
                tooClose = true;
            }

            float targetFade = tooClose ? 0.0f : 1.0f;
            float currentFade = renderFadeMap.getOrDefault(uuid, 0.0f);
            currentFade += (targetFade - currentFade) * fadeBlend;
            if (currentFade <= 0.01f && targetFade == 0.0f) {
                renderFadeMap.remove(uuid);
                continue;
            }
            renderFadeMap.put(uuid, currentFade);
            float effectiveAlpha = renderAlpha.getValue() * currentFade;

            if (renderModel.isValue()) {
                if (snapshot.parts != null && !snapshot.parts.isEmpty()) {
                    renderBacktrackChams(matrices, immediate, snapshot.parts, snapshot.partOffset, renderColor.getColorNoAlpha(), effectiveAlpha, camPos, throughWalls.isValue());
                } else if (snapshot.rotation != null) {
                    FakePlayerRenderer.render(snapshot.pos, snapshot.rotation, effectiveAlpha, renderColor.getColor(), throughWalls.isValue());
                }
            }

            if (renderHitbox.isValue()) {
                int col = renderColor.getColor();
                int a = (int) (effectiveAlpha * 255);
                int fill = (col & 0x00FFFFFF) | (a << 24);
                int outline = col | 0xFF000000;

                if (snapshot.headBox != null) {
                    Render3D.drawBox(snapshot.headBox, ColorUtil.multAlpha(fill, 0.3f), outline, 1.2f, !throughWalls.isValue());
                }
                if (snapshot.bodyBox != null) {
                    Render3D.drawBox(snapshot.bodyBox, ColorUtil.multAlpha(fill, 0.3f), outline, 1.2f, !throughWalls.isValue());
                }
            }
        }
    }

    private void renderBacktrackChams(MatrixStack matrices, VertexConsumerProvider.Immediate immediate, List<SavedPart> parts, Vec3d offset, int color, float alpha, Vec3d camPos, boolean throughWalls) {
        FlatColorVertexConsumerProvider visibleProv = new FlatColorVertexConsumerProvider(immediate, color, alpha);

        for (SavedPart part : parts) {
            Identifier tex = part.textureId() != null ? part.textureId() : SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE;
            RenderLayer layer = ClientPipelines.getChamsLayer(
                    chamsMode.getSelected(),
                    throughWalls ? ClientPipelines.ChamsDepthMode.NO_DEPTH : ClientPipelines.ChamsDepthMode.DEPTH,
                    tex
            );

            matrices.push();
            Vec3d renderPartPos = offset != null ? part.pos().add(offset) : part.pos();
            matrices.translate(renderPartPos.x - camPos.x, renderPartPos.y - camPos.y, renderPartPos.z - camPos.z);
            matrices.multiplyPositionMatrix(part.localMatrix());
            ItemRenderer.renderItem(
                    part.displayContext(),
                    matrices,
                    visibleProv,
                    15728880,
                    OverlayTexture.DEFAULT_UV,
                    new int[0],
                    part.quads(),
                    layer,
                    ItemRenderState.Glint.NONE
            );
            matrices.pop();
        }
        immediate.draw();
    }

    @EventHandler
    public void on(WorldChangeEvent e) {
        flushAll();
        historyMap.clear();
    }

    @EventHandler
    public void on(GameLeftEvent e) {
        flushAll();
        historyMap.clear();
    }

    public @Nullable BacktrackRecord getRecord(CMPlayer player) {
        return getRecord(player, getEffectiveServerDelayMs());
    }

    public @Nullable BacktrackRecord getRecord(CMPlayer player, long delay) {
        if (player == null) return null;
        return getRecord(historyMap.get(player.getUuid()), delay);
    }

    public @Nullable BacktrackRecord getRecord(Deque<BacktrackRecord> records, long delay) {
        if (records == null || records.isEmpty()) return null;

        long targetTime = System.currentTimeMillis() - Math.max(0L, delay);

        BacktrackRecord best = null;
        long bestDiff = Long.MAX_VALUE;

        for (BacktrackRecord r : records) {
            long diff = Math.abs(r.timestamp - targetTime);
            if (diff < bestDiff) {
                bestDiff = diff;
                best = r;
            }
        }

        if (best == null || bestDiff > MAX_RECORD_DIFF_MS) {
            return null;
        }

        return best;
    }

    public @Nullable InterpolatedSnapshot getInterpolatedSnapshot(CMPlayer player) {
        return getInterpolatedSnapshot(player, getEffectiveServerDelayMs());
    }

    public @Nullable InterpolatedSnapshot getInterpolatedSnapshot(CMPlayer player, long delay) {
        if (player == null) return null;
        return getInterpolatedSnapshot(historyMap.get(player.getUuid()), delay);
    }

    public @Nullable InterpolatedSnapshot getInterpolatedSnapshot(Deque<BacktrackRecord> records, long delay) {
        return getInterpolatedSnapshot(records, delay, interpolate.isValue());
    }

    public @Nullable InterpolatedSnapshot getInterpolatedSnapshot(Deque<BacktrackRecord> records, long delay, boolean shouldInterpolate) {
        if (records == null || records.isEmpty()) return null;

        long targetTime = System.currentTimeMillis() - Math.max(0L, delay);

        List<BacktrackRecord> list = new ArrayList<>(records);
        if (list.isEmpty()) return null;

        BacktrackRecord newest = list.get(0);
        if (targetTime > newest.timestamp + MAX_RECORD_DIFF_MS) {
            return null;
        }

        if (!shouldInterpolate || list.size() == 1) {
            BacktrackRecord best = getRecord(records, delay);
            if (best == null) return null;
            return new InterpolatedSnapshot(best.pos(), best.rotation(), best.headBox(), best.bodyBox(), best.hitboxes(), Vec3d.ZERO, best.parts(), Vec3d.ZERO);
        }

        if (targetTime >= newest.timestamp) {
            return new InterpolatedSnapshot(newest.pos(), newest.rotation(), newest.headBox(), newest.bodyBox(), newest.hitboxes(), Vec3d.ZERO, newest.parts(), Vec3d.ZERO);
        }

        BacktrackRecord oldest = list.get(list.size() - 1);
        if (targetTime < oldest.timestamp) {
            if (oldest.timestamp - targetTime <= MAX_RECORD_DIFF_MS) {
                return new InterpolatedSnapshot(oldest.pos(), oldest.rotation(), oldest.headBox(), oldest.bodyBox(), oldest.hitboxes(), Vec3d.ZERO, oldest.parts(), Vec3d.ZERO);
            }
            return null;
        }

        BacktrackRecord newer = null;
        BacktrackRecord older = null;

        for (int i = 0; i < list.size() - 1; i++) {
            BacktrackRecord n = list.get(i);
            BacktrackRecord o = list.get(i + 1);
            if (targetTime <= n.timestamp && targetTime >= o.timestamp) {
                newer = n;
                older = o;
                break;
            }
        }

        if (newer == null || older == null) {
            return null;
        }

        long timeSpan = newer.timestamp - older.timestamp;
        if (timeSpan > MAX_INTERP_GAP_MS) {
            long diffNewer = Math.abs(newer.timestamp - targetTime);
            long diffOlder = Math.abs(older.timestamp - targetTime);
            BacktrackRecord closer = diffNewer <= diffOlder ? newer : older;
            if (Math.min(diffNewer, diffOlder) <= MAX_RECORD_DIFF_MS) {
                return new InterpolatedSnapshot(closer.pos(), closer.rotation(), closer.headBox(), closer.bodyBox(), closer.hitboxes(), Vec3d.ZERO, closer.parts(), Vec3d.ZERO);
            }
            return null;
        }

        double factor = timeSpan > 0 ? (double) (targetTime - older.timestamp) / (double) timeSpan : 0.0;
        factor = MathHelper.clamp(factor, 0.0, 1.0);

        Vec3d interpPos = older.pos().lerp(newer.pos(), factor);
        Quaternionfc interpRot = (older.rotation() != null && newer.rotation() != null)
                ? new Quaternionf(older.rotation()).slerp(newer.rotation(), (float) factor)
                : (newer.rotation() != null ? newer.rotation() : older.rotation());

        Box interpHead = (older.headBox() != null && newer.headBox() != null)
                ? lerpBox(older.headBox(), newer.headBox(), factor)
                : (newer.headBox() != null ? newer.headBox() : older.headBox());

        Box interpBody = (older.bodyBox() != null && newer.bodyBox() != null)
                ? lerpBox(older.bodyBox(), newer.bodyBox(), factor)
                : (newer.bodyBox() != null ? newer.bodyBox() : older.bodyBox());

        boolean useNewerHitboxes = newer.hitboxes() != null && !newer.hitboxes().isEmpty();
        List<ModelHitbox> hitboxes = useNewerHitboxes ? newer.hitboxes() : older.hitboxes();
        Vec3d baseHitboxPos = useNewerHitboxes ? newer.pos() : older.pos();
        Vec3d hitboxOffset = baseHitboxPos != null ? interpPos.subtract(baseHitboxPos) : Vec3d.ZERO;

        List<SavedPart> parts = CMModelCopyUtil.interpolateParts(older.parts(), newer.parts(), factor);
        Vec3d partOffset;
        if (!parts.isEmpty()) {
            partOffset = Vec3d.ZERO;
        } else {
            parts = newer.parts() != null && !newer.parts().isEmpty() ? newer.parts() : older.parts();
            Vec3d basePartPos = newer.parts() != null && !newer.parts().isEmpty() ? newer.pos() : older.pos();
            partOffset = basePartPos != null ? interpPos.subtract(basePartPos) : Vec3d.ZERO;
        }

        return new InterpolatedSnapshot(interpPos, interpRot, interpHead, interpBody, hitboxes, hitboxOffset, parts, partOffset);
    }

    private static Box lerpBox(Box a, Box b, double factor) {
        return new Box(
                MathHelper.lerp(factor, a.minX, b.minX),
                MathHelper.lerp(factor, a.minY, b.minY),
                MathHelper.lerp(factor, a.minZ, b.minZ),
                MathHelper.lerp(factor, a.maxX, b.maxX),
                MathHelper.lerp(factor, a.maxY, b.maxY),
                MathHelper.lerp(factor, a.maxZ, b.maxZ)
        );
    }

    public @Nullable TargetSelection evaluateTarget(CMPlayer target, Set<String> rayPoints, double maxThickness) {
        if (target == null || mc.player == null) return null;

        long now = System.currentTimeMillis();
        SyncState currentState;
        long serverDelay;
        synchronized (queueLock) {
            refreshStateLocked(now);
            currentState = syncState;
            serverDelay = switch (currentState) {
                case HOLDING, RAMPING -> estimatedServerDelayMs;
                case FLUSHING, FLUSHED -> flushTargetDelayMs;
                case IDLE -> 0L;
            };
        }

        if (currentState == SyncState.FLUSHING) {
            long trackDepth = getCurrentFlushingTrackDepthMs();
            return evaluateAtDepth(target, trackDepth, serverDelay, rayPoints, maxThickness, false);
        }

        if (serverDelay <= 0L) {
            return evaluateAtDepth(target, 0L, 0L, rayPoints, maxThickness, false);
        }

        TargetSelection serverSelection = evaluateAtDepth(target, serverDelay, serverDelay, rayPoints, maxThickness, false);
        if (!flushForLive.isValue()) {
            return serverSelection;
        }

        if (serverSelection != null && serverSelection.thickness() <= 0.001) {
            return serverSelection;
        }

        TargetSelection windowBest = null;
        if (dynamicWindow.isValue() && serverDelay >= 100L) {
            long waitMs = getEffectiveFlushWaitMs();
            int maxTicks = (int) (serverDelay / 50L);
            for (int t = maxTicks - 1; t >= 1; t--) {
                long ageMs = t * 50L;
                long targetFlushDelay = ageMs + waitMs;
                if (targetFlushDelay >= serverDelay) continue;

                TargetSelection cand = evaluateAtDepth(target, ageMs, targetFlushDelay, rayPoints, maxThickness, true);
                if (cand == null) continue;

                if (serverSelection != null && cand.thickness() > 0.001) {
                    continue;
                }

                if (windowBest == null) {
                    windowBest = cand;
                    if (cand.thickness() <= 0.001 && cand.isHead()) {
                        break;
                    }
                    continue;
                }

                boolean cOpen = cand.thickness() <= 0.001;
                boolean bOpen = windowBest.thickness() <= 0.001;
                if (cOpen && !bOpen) {
                    windowBest = cand;
                    if (cand.isHead()) {
                        break;
                    }
                } else if (cOpen && bOpen && cand.isHead() && !windowBest.isHead()) {
                    windowBest = cand;
                    break;
                }
            }
        }

        TargetSelection liveSelection = evaluateAtDepth(target, 0L, 0L, rayPoints, maxThickness, true);

        if (serverSelection == null) {
            if (windowBest != null && windowBest.thickness() <= 0.001) {
                return windowBest;
            }
            if (liveSelection != null && liveSelection.thickness() <= 0.001) {
                return liveSelection;
            }
            return windowBest != null ? windowBest : liveSelection;
        }

        if (windowBest != null && windowBest.thickness() <= 0.001) {
            return windowBest;
        }

        if (liveSelection != null && liveSelection.thickness() <= 0.001) {
            return liveSelection;
        }

        return serverSelection;
    }

    public @Nullable Vec3d getAimPointAtDepth(CMPlayer target, long depthMs, Set<String> rayPoints, double maxThickness) {
        TargetSelection sel = evaluateAtDepth(target, depthMs, depthMs, rayPoints, maxThickness, false);
        return sel != null ? sel.point() : null;
    }

    private @Nullable TargetSelection evaluateAtDepth(CMPlayer target, long depthMs, long flushToDelayMs, Set<String> rayPoints, double maxThickness, boolean requiresFlush) {
        if (target == null || mc.player == null) return null;

        Vec3d eyePos = mc.player.getEyePos();
        PenetrationUtil.TargetPoint pt = null;

        if (depthMs <= 0L) {
            pt = PenetrationUtil.getBestTargetPointWithinMaxThickness(target, rayPoints, maxThickness, PenetrationUtil.DEFAULT_STEP);
        } else {
            InterpolatedSnapshot snap = getInterpolatedSnapshot(historyMap.get(target.getUuid()), depthMs, true);
            if (snap == null) return null;

            if (snap.hitboxes() != null && !snap.hitboxes().isEmpty()) {
                pt = PenetrationUtil.getBestTargetPointFromHitboxes(snap.hitboxes(), snap.hitboxOffset(), rayPoints, maxThickness);
            } else if (snap.pos() != null) {
                pt = PenetrationUtil.getBestTargetPointWithinMaxThickness(target, snap.pos(), rayPoints, maxThickness, PenetrationUtil.DEFAULT_STEP);
            }
        }

        if (pt == null) return null;

        double thick = PenetrationUtil.getThicknessFast(eyePos, pt.pos(), maxThickness);
        if (thick > maxThickness) return null;

        return new TargetSelection(pt.pos(), depthMs, flushToDelayMs, requiresFlush, thick, "Head".equalsIgnoreCase(pt.hitboxType()));
    }

    public @Nullable Vec3d getBestBacktrackPoint(CMPlayer target, Set<String> rayPoints, double maxThickness) {
        TargetSelection sel = evaluateTarget(target, rayPoints, maxThickness);
        return sel != null ? sel.point() : null;
    }

    public boolean canHitBacktrack(CMPlayer target, Set<String> rayPoints, double maxThickness) {
        return evaluateTarget(target, rayPoints, maxThickness) != null;
    }

    public record TargetSelection(
            Vec3d point,
            long depthMs,
            long flushToDelayMs,
            boolean requiresFlush,
            double thickness,
            boolean isHead
    ) {
    }

    public record InterpolatedSnapshot(
            Vec3d pos,
            Quaternionfc rotation,
            Box headBox,
            Box bodyBox,
            List<ModelHitbox> hitboxes,
            Vec3d hitboxOffset,
            List<SavedPart> parts,
            Vec3d partOffset
    ) {
    }

    public record BacktrackRecord(
            Vec3d pos,
            Quaternionfc rotation,
            Box headBox,
            Box bodyBox,
            List<ModelHitbox> hitboxes,
            List<SavedPart> parts,
            long timestamp
    ) {
    }

    private record SentSample(long addedDelayMs, long sentAtMs) {
    }

    private record DelayedPacket(Packet<?> packet, long interceptTime, long sendTime) {
    }
}
