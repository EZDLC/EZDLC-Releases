package ezdlc.countermine.combat;

import ezdlc.modules.impl.rage.autoshoot.ShootExecutor;
import ezdlc.IMinecraft;
import ezdlc.Initialization;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.countermine.server.ServerManager;
import ezdlc.countermine.trackers.ShootHandler;
import ezdlc.events.api.EventManager;
import ezdlc.events.impl.AutoShootEvent;
import ezdlc.events.impl.HitEvent;
import ezdlc.events.impl.KillEvent;
import ezdlc.events.impl.PacketEvent;
import ezdlc.events.impl.ShootEvent;
import ezdlc.util.ray.Angle;
import ezdlc.util.ray.AngleConnection;
import lombok.Getter;
import net.minecraft.block.Blocks;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.ParticleS2CPacket;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Getter
public final class CombatTracker implements IMinecraft {
    private static final long KILL_COOLDOWN_MS = 75;
    private static final long PLAYER_KILL_COOLDOWN_MS = 500;
    private static final long KILL_CLEANUP_MS = 300_000;

    private final Map<UUID, CMPlayer> playersMap;
    private final ServerManager serverManager;
    private final ShootHandler shootHandler;
    private final Map<UUID, Long> lastKillTimePerPlayer = new ConcurrentHashMap<>();

    private long lastKill = -1;
    private long lastHit = -1;
    private long lastShootPress = -1;

    private CMPlayer pendingDeath = null;
    private int pendingDeathTicks = 0;
    private boolean pendingChatDeath = false;
    private int pendingChatDeathTicks = 0;

    public CombatTracker(
            Map<UUID, CMPlayer> playersMap,
            ServerManager serverManager,
            ShootHandler shootHandler
    ) {
        this.playersMap = playersMap;
        this.serverManager = serverManager;
        this.shootHandler = shootHandler;
    }

    public void onTick(List<CMPlayer> cachedPlayers) {
        if (pendingDeath != null && pendingChatDeath) {
            EventManager.callEvent(new KillEvent(pendingDeath));
            pendingDeath = null;
            pendingDeathTicks = 0;
            pendingChatDeath = false;
            pendingChatDeathTicks = 0;
        }

        pendingDeathTicks++;
        pendingChatDeathTicks++;

        if (!pendingChatDeath && pendingDeathTicks > 15) {
            pendingDeath = null;
            pendingDeathTicks = 0;
            pendingChatDeathTicks = 0;
        }

        if (pendingChatDeath && pendingChatDeathTicks > 15) {
            pendingDeathTicks = 0;
            pendingChatDeath = false;
            pendingChatDeathTicks = 0;
        }

        detectKills(cachedPlayers);
    }

    private void detectKills(List<CMPlayer> cachedPlayers) {
        long now = System.currentTimeMillis();
        long ms = serverManager.isCherryPizza() ? 150 : 500;

        for (CMPlayer nowPlayer : cachedPlayers) {
            if (nowPlayer == null || nowPlayer.isTeammate()) continue;

            if (nowPlayer.isWasAlive() && !nowPlayer.isAlive() && now - lastShootPress <= ms) {
                if (registerKill(nowPlayer, now)) {
                    pendingDeath = nowPlayer;
                    pendingDeathTicks = 0;
                }
            }
        }

        lastKillTimePerPlayer.entrySet().removeIf(e -> now - e.getValue() > KILL_CLEANUP_MS);
    }

    private boolean registerKill(CMPlayer victim, long now) {
        Long lastTime = lastKillTimePerPlayer.get(victim.getUuid());
        if (lastTime != null && now - lastTime <= PLAYER_KILL_COOLDOWN_MS) return false;
        if (now - lastKill < KILL_COOLDOWN_MS) return false;

        lastKill = now;
        lastKillTimePerPlayer.put(victim.getUuid(), now);
        return true;
    }

    public void onHit(HitEvent e) {
        lastHit = System.currentTimeMillis();
    }

    public void onShoot(ShootEvent e) {
        if (!e.isCancelled()) {
            lastShootPress = System.currentTimeMillis();
        }
    }

    public void onAutoShoot(AutoShootEvent e) {
        lastShootPress = System.currentTimeMillis();
    }

    public void onPacket(PacketEvent e) {
        if (e.getPacket() instanceof GameMessageS2CPacket chat) {
            if (serverManager.getActiveServer().isKillChatMessage(chat.content().getString())) {
                pendingChatDeath = true;
                pendingChatDeathTicks = 0;
            }
        }

        if (mc.player == null) return;

        handleParticles(e);
        handleShootAction(e);
    }

    private void handleParticles(PacketEvent e) {
        if (!(e.getPacket() instanceof ParticleS2CPacket p)) return;

        ParticleEffect params = p.getParameters();
        long now = System.currentTimeMillis();
        if (now - lastHit > 50
                && params instanceof BlockStateParticleEffect blockParticle
                && blockParticle.getBlockState().getBlock() == Blocks.REDSTONE_BLOCK
                && now - lastShootPress <= 300) {
            List<DisplayEntity.ItemDisplayEntity> displays = mc.world.getNonSpectatingEntities(
                    DisplayEntity.ItemDisplayEntity.class,
                    new Box(BlockPos.ofFloored(new Vec3d(p.getX(), p.getY(), p.getZ()))).expand(2)
            );

            if (displays == null || displays.isEmpty()) {
                EventManager.callEvent(new HitEvent(null));
            } else {
                CMPlayer foundPlayer = null;
                double bestDistanceSq = Double.MAX_VALUE;

                for (DisplayEntity.ItemDisplayEntity display : displays) {
                    CMPlayer otherPlayer = playersMap.get(display.getUuid());
                    if (otherPlayer == null) continue;

                    Vec3d currentPos = otherPlayer.getItemDisplay().getEntityPos();
                    Vec3d targetPos = foundPlayer != null
                            ? foundPlayer.getItemDisplay().getEntityPos()
                            : null;

                    double distanceSq = currentPos.squaredDistanceTo(targetPos != null ? targetPos : currentPos);
                    if (foundPlayer == null || distanceSq < bestDistanceSq) {
                        bestDistanceSq = distanceSq;
                        foundPlayer = otherPlayer;
                    }
                }

                EventManager.callEvent(new HitEvent(foundPlayer));
            }
        }
    }

    private void handleShootAction(PacketEvent e) {
        if (e.isCancelled() || !(e.getPacket() instanceof PlayerActionC2SPacket action)) return;
        if (action.getAction() != PlayerActionC2SPacket.Action.START_DESTROY_BLOCK) return;
        ShootExecutor exec = Initialization.getInstance().getManager().ShootExecutor;
        ezdlc.modules.impl.legit.TriggerBot tb = ezdlc.modules.impl.legit.TriggerBot.getInstance();
        if ((exec != null && (exec.isShooting || exec.isSyntheticTapActive()))
                || (tb != null && tb.isSyntheticTapActive())) return;

        if (shootHandler.shouldShoot(lastShootPress)) {
            Initialization.getInstance().getManager().getGunDetector().preShoot();

            Angle angle = AngleConnection.INSTANCE.getRotation();
            ShootEvent shoot = new ShootEvent(angle.getYaw(), angle.getPitch());
            EventManager.callEvent(shoot);
            if (shoot.isCancelled()) {
                e.setCancelled(true);
            }
        }
    }

    public void reset() {
        lastKillTimePerPlayer.clear();
        lastKill = -1;
        lastShootPress = -1;
        pendingDeath = null;
        pendingDeathTicks = 0;
        pendingChatDeath = false;
        pendingChatDeathTicks = 0;
    }
}
