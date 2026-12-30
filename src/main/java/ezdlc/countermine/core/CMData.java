package ezdlc.countermine.core;

import ezdlc.IMinecraft;
import ezdlc.countermine.combat.CombatTracker;
import ezdlc.countermine.combat.PenetrationUtil;
import ezdlc.countermine.debuggers.HudExtraDebugger;
import ezdlc.countermine.hud.GlyphManager;
import ezdlc.countermine.server.ServerManager;
import ezdlc.countermine.trackers.MatchTracker;
import ezdlc.countermine.trackers.PlayerTracker;
import ezdlc.countermine.trackers.ShootHandler;
import ezdlc.events.api.EventHandler;
import ezdlc.events.api.EventManager;
import ezdlc.events.api.types.Listener;
import ezdlc.events.api.types.Priority;
import ezdlc.events.impl.AutoShootEvent;
import ezdlc.events.impl.BossBarEvent;
import ezdlc.events.impl.FovEvent;
import ezdlc.events.impl.GameLeftEvent;
import ezdlc.events.impl.HitEvent;
import ezdlc.events.impl.PacketEvent;
import ezdlc.events.impl.RoundEvent;
import ezdlc.events.impl.ShootEvent;
import ezdlc.events.impl.TickEvent;
import ezdlc.events.impl.WorldChangeEvent;
import ezdlc.events.impl.WorldRenderEvent;
import ezdlc.modules.impl.misc.NameProtect;
import lombok.Getter;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.network.packet.c2s.common.ResourcePackStatusC2SPacket;
import net.minecraft.util.math.Vec3d;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Getter
public final class CMData implements IMinecraft, Listener {
    private final Map<UUID, CMPlayer> playersMap = new ConcurrentHashMap<>();
    private final Map<UUID, Vec3d> lerpedPos = new ConcurrentHashMap<>();
    private final Map<UUID, List<DisplayEntity.ItemDisplayEntity>> playerParts = new ConcurrentHashMap<>();

    private final ServerManager serverManager = new ServerManager();
    private final GlyphManager glyphManager = new GlyphManager(serverManager);
    private final ShootHandler shootHandler = new ShootHandler();
    private final PlayerTracker playerTracker = new PlayerTracker(playersMap, playerParts, serverManager);
    private final MatchTracker matchState = new MatchTracker(serverManager, glyphManager, playerTracker);
    private final CombatTracker combatTracker = new CombatTracker(playersMap, serverManager, shootHandler);

    private volatile List<CMPlayer> cachedPlayers = Collections.emptyList();

    public CMData() {
        EventManager.register(this);
        glyphManager.preload();
    }

    public enum Team {
        CT,
        T
    }

    public List<CMPlayer> getPlayers() {
        return cachedPlayers;
    }

    public boolean isAnyEnemyAlive() {
        for (CMPlayer p : cachedPlayers) {
            if (p.isAlive() && !p.isTeammate()) {
                return true;
            }
        }
        return false;
    }

    public float getGameFov() {
        return matchState.getGameFov();
    }

    public int getCurrentSlot() {
        return matchState.getCurrentSlot();
    }

    public Team getTeam() {
        return matchState.getTeam();
    }

    public boolean isBombPlanted() {
        return matchState.isBombPlanted();
    }

    public boolean isBombDefused() {
        return matchState.isBombDefused();
    }

    public long getBombDate() {
        return matchState.getBombDate();
    }

    public long getLastRound() {
        return matchState.getLastRound();
    }

    public boolean isHasBullets() {
        return matchState.isHasBullets();
    }

    public boolean isHasZeroSpeed() {
        return matchState.isHasZeroSpeed();
    }

    public boolean isRoundStarted() {
        return matchState.isRoundStarted();
    }

    public long getLastHit() {
        return combatTracker.getLastHit();
    }

    public long getLastShootPress() {
        return combatTracker.getLastShootPress();
    }

    public void resetBomb() {
        matchState.resetBomb();
    }

    @EventHandler(value = Priority.LOWEST)
    public void on(FovEvent e) {
        matchState.onFov(e);
    }

    @EventHandler(value = Priority.HIGHEST)
    public void on(WorldRenderEvent e) {
        playerTracker.updateLerpedPositions(e.getPartialTicks());
    }

    @EventHandler
    public void on(RoundEvent e) {
        matchState.onRound(e);
    }

    @EventHandler(value = Priority.HIGHEST)
    public void on(TickEvent e) {
        matchState.onTick();
        playerTracker.refreshAll();
        cachedPlayers = List.copyOf(playersMap.values());
        combatTracker.onTick(cachedPlayers);
    }

    @EventHandler
    public void resourcePack(PacketEvent e) {
        if (e.getType() != PacketEvent.Type.SEND) return;
        if (!(e.getPacket() instanceof ResourcePackStatusC2SPacket st)) return;

        if (st.status() == ResourcePackStatusC2SPacket.Status.DOWNLOADED) {
            glyphManager.preload();
            HudExtraDebugger.getInstance().clearCaches();
            NameProtect.clearCustomCache();
        }
    }

    @EventHandler
    public void bossBarHud(BossBarEvent e) {
        matchState.onBossBar(e);
    }

    @EventHandler
    public void on(GameLeftEvent e) {
        reset();
    }

    @EventHandler
    public void on(WorldChangeEvent e) {
        reset();
    }

    @EventHandler(value = Priority.HIGHEST)
    public void on(HitEvent e) {
        combatTracker.onHit(e);
    }

    @EventHandler(value = Priority.HIGHEST)
    public void on(ShootEvent e) {
        combatTracker.onShoot(e);
    }

    @EventHandler(value = Priority.HIGHEST)
    public void on(AutoShootEvent e) {
        combatTracker.onAutoShoot(e);
    }

    @EventHandler
    public void on(PacketEvent e) {
        combatTracker.onPacket(e);
    }

    private void reset() {
        playerTracker.clear();
        cachedPlayers = Collections.emptyList();
        glyphManager.clear();
        PenetrationUtil.clearCache();
        combatTracker.reset();
        matchState.reset();
    }
}
