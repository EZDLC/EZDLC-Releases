package ezdlc.modules.impl.legit;

import ezdlc.Initialization;
import ezdlc.countermine.combat.PenetrationUtil;
import ezdlc.countermine.combat.ml.AimDatasetStore;
import ezdlc.countermine.combat.ml.AimEpisode;
import ezdlc.countermine.combat.ml.NeuralModel;
import ezdlc.countermine.combat.ml.NeuroTrainingSession;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.countermine.trackers.EffectTracker;
import ezdlc.countermine.trackers.gun.GunDetector;
import ezdlc.countermine.trackers.gun.GunType;
import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.DeathEvent;
import ezdlc.events.impl.GameLeftEvent;
import ezdlc.events.impl.KillEvent;
import ezdlc.events.impl.PacketEvent;
import ezdlc.events.impl.TickEvent;
import ezdlc.events.impl.WorldChangeEvent;
import ezdlc.modules.impl.legit.aimassist.AimAssist;
import ezdlc.modules.impl.rage.autoshoot.AutoShoot;
import ezdlc.modules.impl.rage.autoshoot.ShootExecutor;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.Instance;
import ezdlc.util.math.MathUtils;
import ezdlc.util.string.chat.ChatMessage;
import net.minecraft.entity.EntityPosition;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerRotationS2CPacket;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class AimRecorder extends ModuleStructure {
    public static AimRecorder getInstance() {
        return Instance.get(AimRecorder.class);
    }

    private static final int PRE_BUFFER_TICKS = 12;
    private static final int MAX_EPISODE_TICKS = 140;

    private final SliderSettings maxFov = new SliderSettings("Max FOV", "Maximum angle to associate flick with a visible enemy")
            .setValue(55.0f).range(15.0f, 180.0f);

    private final SliderSettings postShotTicks = new SliderSettings("Post-Shot Ticks", "Ticks recorded after shot or kill for post-aim behavior")
            .setValue(20.0f).range(10.0f, 35.0f);

    private final BooleanSetting chatStatus = new BooleanSetting("Chat Status", "Show dataset save progress in chat")
            .setValue(true);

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
        float recYaw;
        float recPitch;
        int idleTicks;
        float scoped;
        boolean attack;
        Map<UUID, TargetState> targets = new HashMap<>();
    }

    private static final class TargetState {
        float targetYaw;
        float targetPitch;
        float dist;
        boolean visible;
    }

    private final Deque<FrameSnapshot> ring = new ArrayDeque<>();
    private final Map<UUID, Long> firstVisibleMs = new HashMap<>();
    private final Map<UUID, Long> lastVisibleMs = new HashMap<>();

    private boolean hasPrevAngle = false;
    private float prevYaw = 0.0f;
    private float prevPitch = 0.0f;
    private float prevDYaw = 0.0f;
    private float prevDPitch = 0.0f;
    private float prevPrevDYaw = 0.0f;
    private float prevPrevDPitch = 0.0f;
    private int consecutiveIdleTicks = 0;
    private long currentSessionId = System.currentTimeMillis();
    private long lastSavedEpisodeMs = 0L;

    private float pendingRecYaw = 0.0f;
    private float pendingRecPitch = 0.0f;
    private boolean attackedThisTick = false;
    private boolean teleportedThisTick = false;

    private UUID activeTargetUuid = null;
    private AimEpisode activeEpisode = null;
    private float lastTargetYaw = 0.0f;
    private float lastTargetPitch = 0.0f;
    private boolean hasLastTargetAngle = false;
    private int ticksSinceAttack = 255;
    private int postShotRemaining = -1;
    private boolean hadShotInEpisode = false;
    private boolean hadMoveTowardTarget = false;
    private long activeFirstVisibleMs = 0L;
    private long activeFirstMoveMs = 0L;
    private int sessionSavedCount = 0;

    public AimRecorder() {
        super("AimRecorder", "Records clean human flicks and sprays for ML rotation", ModuleCategory.LEGIT);
        settings(maxFov, postShotTicks, chatStatus);
        setUnregisterEvents(false);
    }

    @Override
    public void activate() {
        resetState();
        currentSessionId = System.currentTimeMillis();
        AimDatasetStore store = AimDatasetStore.getInstance();
        store.ensureLoaded();
        if (chatStatus.isValue() && mc.player != null) {
            ChatMessage.brandmessage("Запись движений включена (датасет " + store.getActiveDatasetName()
                    + "): сейчас " + store.getEpisodeCount() + " эп., "
                    + store.getTotalTickCount() + " тиков. После игры введи .neuro fit или .neuro finetune.");
        }
    }

    @Override
    public void deactivate() {
        finalizeActiveEpisode(true);
        resetState();
        AimDatasetStore store = AimDatasetStore.getInstance();
        if (chatStatus.isValue() && mc.player != null) {
            ChatMessage.brandmessage("Запись остановлена (датасет " + store.getActiveDatasetName()
                    + "): за заход " + sessionSavedCount
                    + ", всего " + store.getEpisodeCount() + " эп., "
                    + store.getTotalTickCount() + " тиков. Обучить: .neuro fit или .neuro finetune.");
        }
        sessionSavedCount = 0;
    }

    @EventHandler
    public void onWorldChange(WorldChangeEvent e) {
        discardActive();
        resetState();
    }

    @EventHandler
    public void onGameLeft(GameLeftEvent e) {
        discardActive();
        resetState();
    }

    @EventHandler
    public void onDeath(DeathEvent e) {
        finalizeActiveEpisode(false);
    }

    @EventHandler
    public void onKill(KillEvent e) {
        if (!isState() || activeEpisode == null || e.target() == null) return;
        if (activeTargetUuid != null && activeTargetUuid.equals(e.target().getUuid())) {
            hadShotInEpisode = true;
            if (postShotRemaining < 0) {
                postShotRemaining = Math.max(10, postShotTicks.getInt());
            }
        }
    }

    @EventHandler
    public void onPacket(PacketEvent e) {
        if (!isState() || mc.player == null) return;

        if (e.isSend()) {
            if (e.getPacket() instanceof PlayerActionC2SPacket p
                    && p.getAction() == PlayerActionC2SPacket.Action.START_DESTROY_BLOCK) {
                attackedThisTick = true;
            }
            return;
        }

        if (e.getPacket() instanceof PlayerPositionLookS2CPacket packet) {
            if (NoRecoil.isRecoilPacket(packet)) {
                EntityPosition pos = packet.change();
                if (pos != null) {
                    pendingRecYaw += pos.yaw();
                    pendingRecPitch += pos.pitch();
                }
            } else {
                teleportedThisTick = true;
            }
        } else if (e.getPacket() instanceof PlayerRotationS2CPacket packet) {
            if (NoRecoil.isRecoilPacket(packet)) {
                pendingRecYaw += packet.yaw();
                pendingRecPitch += packet.pitch();
            } else {
                teleportedThisTick = true;
            }
        }
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (!isState() || mc.player == null || mc.world == null) {
            return;
        }

        if (isCheatAimActive() || mc.player.getGameMode() == GameMode.SPECTATOR || mc.currentScreen != null) {
            discardActive();
            resetTickDelta();
            clearFrameFlags();
            return;
        }

        if (teleportedThisTick) {
            discardActive();
            resetTickDelta();
            clearFrameFlags();
            return;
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
            clearFrameFlags();
            return;
        }

        float dYaw = MathHelper.wrapDegrees(curYaw - prevYaw);
        float dPitch = curPitch - prevPitch;
        float prevAccelYaw = prevDYaw - prevPrevDYaw;
        float prevAccelPitch = prevDPitch - prevPrevDPitch;

        float recYaw = pendingRecYaw;
        float recPitch = pendingRecPitch;
        boolean attackNow = attackedThisTick || (mc.options != null && mc.options.attackKey.isPressed());

        boolean scopedNow = isPlayerScoped();
        long nowMs = System.currentTimeMillis();
        int idleBeforeStep = consecutiveIdleTicks;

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
        snap.recYaw = recYaw;
        snap.recPitch = recPitch;
        snap.idleTicks = idleBeforeStep;
        snap.scoped = scopedNow ? 1.0f : 0.0f;
        snap.attack = attackNow;

        populateVisibleTargets(snap, nowMs);

        ring.addLast(snap);
        while (ring.size() > PRE_BUFFER_TICKS) {
            ring.removeFirst();
        }

        if (activeEpisode == null) {
            UUID candidate = findEpisodeTrigger(snap);
            if (candidate != null) {
                startEpisode(candidate, snap);
            }
        } else {
            stepActiveEpisode(snap);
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
        clearFrameFlags();
    }

    private boolean isCheatAimActive() {
        if (NeuroTrainingSession.getInstance().isActive()) return true;
        AutoShoot as = AutoShoot.getInstance();
        if (as != null && as.isState()) return true;
        AimAssist aa = AimAssist.getInstance();
        if (aa != null && aa.isState()) return true;
        TriggerBot tb = TriggerBot.getInstance();
        if (tb != null && tb.isState()) return true;
        NoRecoil nr = NoRecoil.getInstance();
        return nr != null && nr.isState() && nr.getSilentAim().isValue();
    }

    private boolean isPlayerScoped() {
        if (mc.player != null && mc.player.isUsingSpyglass()) {
            return true;
        }
        var inst = Initialization.getInstance();
        if (inst != null && inst.getManager() != null && inst.getManager().getGunDetector() != null) {
            return inst.getManager().getGunDetector().getScopeType().inScope();
        }
        return false;
    }

    private void populateVisibleTargets(FrameSnapshot snap, long nowMs) {
        var inst = Initialization.getInstance();
        if (inst == null || inst.getManager() == null) return;
        CMData cmData = inst.getManager().getCmData();
        if (cmData == null) return;

        Vec3d eye = mc.player.getEyePos();
        EffectTracker fx = EffectTracker.getInstance();
        float fovLimit = maxFov.getValue();

        for (CMPlayer player : cmData.getPlayers()) {
            if (player == null || !player.isAlive() || player.isTeammate()) continue;
            Vec3d head = ShootExecutor.getEffectiveHeadCenter(player);
            if (head == null) continue;

            Vec3d toTarget = head.subtract(eye);
            double dist = toTarget.length();
            if (dist < 0.5 || dist > 120.0) continue;

            float tYaw = MathHelper.wrapDegrees((float) Math.toDegrees(Math.atan2(toTarget.z, toTarget.x)) - 90.0f);
            float tPitch = MathHelper.clamp((float) -Math.toDegrees(Math.atan2(toTarget.y, Math.hypot(toTarget.x, toTarget.z))), -89.9f, 89.9f);
            float yd = MathHelper.wrapDegrees(tYaw - snap.playerYaw);
            float pd = tPitch - snap.playerPitch;
            float ang = (float) Math.hypot(yd, pd);

            boolean inSmoke = fx != null && fx.isEntityInSmoke(player);
            boolean visible = !inSmoke && ang <= fovLimit && PenetrationUtil.canSeeFast(player);

            TargetState st = new TargetState();
            st.targetYaw = tYaw;
            st.targetPitch = tPitch;
            st.dist = (float) dist;
            st.visible = visible;
            snap.targets.put(player.getUuid(), st);

            if (visible) {
                firstVisibleMs.putIfAbsent(player.getUuid(), nowMs);
                lastVisibleMs.put(player.getUuid(), nowMs);
            }
        }

        Iterator<Map.Entry<UUID, Long>> it = lastVisibleMs.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Long> entry = it.next();
            if (nowMs - entry.getValue() > 450L) {
                firstVisibleMs.remove(entry.getKey());
                it.remove();
            }
        }
    }

    private UUID findEpisodeTrigger(FrameSnapshot snap) {
        if (snap.targets.isEmpty()) return null;

        float moveMag = (float) Math.hypot(snap.dYaw, snap.dPitch);
        UUID bestUuid = null;
        float bestScore = Float.MAX_VALUE;

        for (Map.Entry<UUID, TargetState> entry : snap.targets.entrySet()) {
            TargetState st = entry.getValue();
            if (!st.visible) continue;

            float yd = MathHelper.wrapDegrees(st.targetYaw - snap.playerYaw);
            float pd = st.targetPitch - snap.playerPitch;
            float ang = (float) Math.hypot(yd, pd);

            boolean shotTrigger = snap.attack && ang <= 18.0f;
            boolean flickTrigger = moveMag >= 1.2f && ang >= 1.5f && ang <= maxFov.getValue()
                    && (yd * snap.dYaw + pd * snap.dPitch) / (Math.max(ang, 0.01f) * moveMag) > 0.55f;

            if ((shotTrigger || flickTrigger) && ang < bestScore) {
                bestScore = ang;
                bestUuid = entry.getKey();
            }
        }
        return bestUuid;
    }

    private void startEpisode(UUID targetUuid, FrameSnapshot triggerSnap) {
        activeTargetUuid = targetUuid;
        activeEpisode = new AimEpisode();
        if (lastSavedEpisodeMs > 0L && triggerSnap.timeMs - lastSavedEpisodeMs > 300_000L) {
            currentSessionId = triggerSnap.timeMs;
        }
        activeEpisode.ts = triggerSnap.timeMs;
        activeEpisode.sessionId = currentSessionId;

        var inst = Initialization.getInstance();
        GunDetector gd = (inst != null && inst.getManager() != null) ? inst.getManager().getGunDetector() : null;
        GunType gun = gd != null ? gd.getCurrentGun() : null;
        activeEpisode.gun = gun != null ? gun.name() : "UNKNOWN";
        activeEpisode.source = "LIVE";
        activeEpisode.sens = mc.options != null ? mc.options.getMouseSensitivity().getValue().floatValue() : 0.5f;
        activeEpisode.gcd = (float) MathUtils.computeGcd();
        activeEpisode.reactionMs = -1L;
        activeEpisode.shotReactionMs = -1L;
        activeEpisode.scoped = triggerSnap.scoped > 0.5f;

        activeFirstVisibleMs = firstVisibleMs.getOrDefault(targetUuid, triggerSnap.timeMs);
        activeFirstMoveMs = 0L;
        ticksSinceAttack = 255;
        postShotRemaining = -1;
        hadShotInEpisode = false;
        hadMoveTowardTarget = false;
        hasLastTargetAngle = false;

        List<FrameSnapshot> preSnaps = new ArrayList<>(ring);
        int startIdx = Math.max(0, preSnaps.size() - 2);
        boolean startRecorded = false;

        for (int i = startIdx; i < preSnaps.size(); i++) {
            FrameSnapshot s = preSnaps.get(i);
            TargetState ts = s.targets.get(targetUuid);
            if (ts == null) continue;
            if (!startRecorded) {
                activeEpisode.startYawDiff = MathHelper.wrapDegrees(ts.targetYaw - s.playerYaw);
                activeEpisode.startPitchDiff = ts.targetPitch - s.playerPitch;
                activeEpisode.startDist = ts.dist;
                startRecorded = true;
            }
            appendTickToActive(s, ts);
        }

        if (!startRecorded) {
            discardActive();
        }
    }

    private void stepActiveEpisode(FrameSnapshot snap) {
        TargetState ts = snap.targets.get(activeTargetUuid);
        appendTickToActive(snap, ts);

        if (snap.attack) {
            hadShotInEpisode = true;
            postShotRemaining = Math.max(10, postShotTicks.getInt());
        } else if (ts == null || !ts.visible) {
            if (postShotRemaining < 0) {
                postShotRemaining = Math.max(8, postShotTicks.getInt() / 2);
            }
        }

        if (postShotRemaining >= 0) {
            postShotRemaining--;
            if (postShotRemaining <= 0) {
                finalizeActiveEpisode(false);
                return;
            }
        }

        if (activeEpisode != null && activeEpisode.ticks.size() >= MAX_EPISODE_TICKS) {
            finalizeActiveEpisode(false);
        }
    }

    private void appendTickToActive(FrameSnapshot snap, TargetState ts) {
        if (activeEpisode == null) return;

        float tYaw = ts != null ? ts.targetYaw : (hasLastTargetAngle ? lastTargetYaw : snap.playerYaw);
        float tPitch = ts != null ? ts.targetPitch : (hasLastTargetAngle ? lastTargetPitch : snap.playerPitch);
        float dist = ts != null ? ts.dist : Math.max(1.0f, activeEpisode.startDist);

        float tVelYaw = hasLastTargetAngle ? MathHelper.wrapDegrees(tYaw - lastTargetYaw) : 0.0f;
        float tVelPitch = hasLastTargetAngle ? (tPitch - lastTargetPitch) : 0.0f;
        lastTargetYaw = tYaw;
        lastTargetPitch = tPitch;
        hasLastTargetAngle = true;

        float yawDiff = MathHelper.wrapDegrees(tYaw - snap.playerYaw);
        float pitchDiff = tPitch - snap.playerPitch;
        float angDist = (float) Math.hypot(yawDiff, pitchDiff);
        float moveMag = (float) Math.hypot(snap.dYaw, snap.dPitch);

        if (!hadMoveTowardTarget && moveMag >= 0.45f && angDist > 0.25f) {
            float dot = (yawDiff * snap.dYaw + pitchDiff * snap.dPitch) / (angDist * moveMag);
            if (dot > 0.45f) {
                hadMoveTowardTarget = true;
                activeFirstMoveMs = snap.timeMs;
                long rMs = activeFirstMoveMs - activeFirstVisibleMs;
                if (rMs >= 40L && rMs <= 1200L) {
                    activeEpisode.reactionMs = rMs;
                }
            }
        }

        if (snap.attack) {
            if (activeEpisode.shotReactionMs < 0L) {
                long sMs = snap.timeMs - activeFirstVisibleMs;
                if (sMs >= 50L && sMs <= 1500L) {
                    activeEpisode.shotReactionMs = sMs;
                }
                activeEpisode.shotErrYaw = yawDiff;
                activeEpisode.shotErrPitch = pitchDiff;
            }
            ticksSinceAttack = 0;
        } else if (ticksSinceAttack < 255) {
            ticksSinceAttack++;
        }

        float angSize = (float) Math.toDegrees(Math.atan2(0.28, Math.max(0.5, dist)));
        boolean targetVisible = ts != null && ts.visible;
        float phase;
        if (!targetVisible) {
            phase = 1.0f;
        } else if (snap.attack || (ticksSinceAttack <= 4 && hadShotInEpisode)) {
            phase = 0.5f;
        } else if (hadShotInEpisode) {
            boolean onTarget = angDist <= Math.max(2.2f, angSize * 1.4f);
            boolean aimingToward = moveMag >= 0.25f && angDist > 0.25f
                    && ((yawDiff * snap.dYaw + pitchDiff * snap.dPitch) / (angDist * moveMag)) > 0.35f;
            phase = (onTarget || aimingToward) ? 0.0f : 1.0f;
        } else {
            phase = 0.0f;
        }

        AimEpisode.TickSample sample = new AimEpisode.TickSample();
        sample.yawDiff = yawDiff;
        sample.pitchDiff = pitchDiff;
        sample.tVelYaw = MathHelper.clamp(tVelYaw, -25.0f, 25.0f);
        sample.tVelPitch = MathHelper.clamp(tVelPitch, -25.0f, 25.0f);
        sample.dist = MathHelper.clamp(dist, 0.5f, 120.0f);
        sample.angSize = angSize;
        sample.prevDYaw = MathHelper.clamp(snap.prevDYaw, -NeuralModel.MAX_RECORD_STEP, NeuralModel.MAX_RECORD_STEP);
        sample.prevDPitch = MathHelper.clamp(snap.prevDPitch, -NeuralModel.MAX_RECORD_STEP, NeuralModel.MAX_RECORD_STEP);
        sample.prevAccelYaw = MathHelper.clamp(snap.accelYaw, -NeuralModel.MAX_RECORD_ACCEL, NeuralModel.MAX_RECORD_ACCEL);
        sample.prevAccelPitch = MathHelper.clamp(snap.accelPitch, -NeuralModel.MAX_RECORD_ACCEL, NeuralModel.MAX_RECORD_ACCEL);
        sample.idleTicks = snap.idleTicks;
        sample.recYaw = MathHelper.clamp(snap.recYaw, -15.0f, 15.0f);
        sample.recPitch = MathHelper.clamp(snap.recPitch, -15.0f, 15.0f);
        sample.scoped = snap.scoped;
        sample.phase = phase;
        sample.attack = snap.attack ? 1 : 0;
        sample.ticksSinceAttack = ticksSinceAttack;
        sample.dYaw = MathHelper.clamp(snap.dYaw, -NeuralModel.MAX_RECORD_STEP, NeuralModel.MAX_RECORD_STEP);
        sample.dPitch = MathHelper.clamp(snap.dPitch, -NeuralModel.MAX_RECORD_STEP, NeuralModel.MAX_RECORD_STEP);

        activeEpisode.ticks.add(sample);
    }

    private void finalizeActiveEpisode(boolean silent) {
        AimEpisode ep = activeEpisode;
        boolean shot = hadShotInEpisode;
        boolean moved = hadMoveTowardTarget;
        discardActive();

        if (ep == null || ep.ticks.size() < 10) return;
        float startMag = (float) Math.hypot(ep.startYawDiff, ep.startPitchDiff);
        if (!shot && (!moved || startMag < 2.5f)) return;

        float totalMotion = 0.0f;
        for (AimEpisode.TickSample t : ep.ticks) {
            totalMotion += (float) Math.hypot(t.dYaw, t.dPitch);
        }
        if (totalMotion < 1.2f) return;

        AimDatasetStore store = AimDatasetStore.getInstance();
        store.appendEpisode(ep);
        lastSavedEpisodeMs = System.currentTimeMillis();
        sessionSavedCount++;
        if (!silent && chatStatus.isValue() && mc.inGameHud != null) {
            String reactPart = ep.reactionMs > 0L ? ", " + ep.reactionMs + " мс" : "";
            String msg = "Запись (" + store.getActiveDatasetName() + "): +1 " + ep.gun
                    + " (" + ep.ticks.size() + " т." + reactPart + "), сессия "
                    + sessionSavedCount + ", всего " + store.getEpisodeCount() + " эп.";
            mc.inGameHud.setOverlayMessage(Text.literal(msg), false);
        }
    }

    private void discardActive() {
        activeTargetUuid = null;
        activeEpisode = null;
        hasLastTargetAngle = false;
        ticksSinceAttack = 255;
        postShotRemaining = -1;
        hadShotInEpisode = false;
        hadMoveTowardTarget = false;
    }

    private void resetTickDelta() {
        hasPrevAngle = false;
        prevDYaw = 0.0f;
        prevDPitch = 0.0f;
        prevPrevDYaw = 0.0f;
        prevPrevDPitch = 0.0f;
        consecutiveIdleTicks = 0;
    }

    private void clearFrameFlags() {
        pendingRecYaw = 0.0f;
        pendingRecPitch = 0.0f;
        attackedThisTick = false;
        teleportedThisTick = false;
    }

    private void resetState() {
        ring.clear();
        firstVisibleMs.clear();
        lastVisibleMs.clear();
        discardActive();
        resetTickDelta();
        clearFrameFlags();
    }
}
