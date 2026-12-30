package ezdlc.countermine.trackers;

import ezdlc.IMinecraft;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.hud.GlyphManager;
import ezdlc.countermine.server.CMServer;
import ezdlc.countermine.server.ServerManager;
import ezdlc.events.api.EventManager;
import ezdlc.events.impl.BossBarEvent;
import ezdlc.events.impl.DeathEvent;
import ezdlc.events.impl.FovEvent;
import ezdlc.events.impl.RoundEvent;
import lombok.Getter;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.util.Identifier;
import net.minecraft.world.GameMode;
import org.jetbrains.annotations.Nullable;

@Getter
public final class MatchTracker implements IMinecraft {
    private final ServerManager serverManager;
    private final GlyphManager glyphManager;
    private final PlayerTracker playerTracker;

    private float gameFov = mc.options.getFov().getValue().floatValue();
    private int currentSlot = -1;
    private GameMode lastGameMode = null;

    private CMData.Team team = null;
    private boolean bombPlanted = false;
    private boolean bombDefused = false;
    private long bombDate = 0;
    private long lastRound = 0;

    private boolean hasBullets = true;
    private boolean hasZeroSpeed = false;
    private boolean roundStarted = false;

    public MatchTracker(ServerManager serverManager, GlyphManager glyphManager, PlayerTracker playerTracker) {
        this.serverManager = serverManager;
        this.glyphManager = glyphManager;
        this.playerTracker = playerTracker;
    }

    public float getGameFov() {
        if (FovEvent.getSmoothRatio() < 0.999f && gameFov > 0.0f) {
            return gameFov * FovEvent.getSmoothRatio();
        }
        return gameFov;
    }

    public void onFov(FovEvent e) {
        gameFov = e.getBaseFov() > 0.0f ? e.getBaseFov() : e.getFov();
    }

    public void onRound(RoundEvent e) {
        lastRound = System.currentTimeMillis();
        playerTracker.resetRound();
        resetBomb();
    }

    public void onTick() {
        if (serverManager.isCherryPizza()) {
            double speed = mc.player.getAttributeValue(EntityAttributes.MOVEMENT_SPEED);
            if (speed <= 0 && !hasZeroSpeed) {
                roundStarted = false;
                hasZeroSpeed = true;
                EventManager.callEvent(new RoundEvent());
            } else if (speed > 0) {
                if (!roundStarted) {
                    playerTracker.resetRound();
                }
                roundStarted = true;
                hasZeroSpeed = false;
            }
        } else {
            EntityAttributeInstance atr = mc.player.getAttributeInstance(EntityAttributes.MOVEMENT_SPEED);
            if (atr != null) {
                boolean freezed = atr.hasModifier(Identifier.of("bcs", "freeze"));
                if (freezed && !hasZeroSpeed) {
                    roundStarted = false;
                    hasZeroSpeed = true;
                    EventManager.callEvent(new RoundEvent());
                } else if (!freezed) {
                    if (!roundStarted) {
                        playerTracker.resetRound();
                    }
                    roundStarted = true;
                    hasZeroSpeed = false;
                }
            }
        }

        int slot = mc.player.getInventory().getSelectedSlot();
        if (slot != 7) {
            this.currentSlot = slot;
        }

        GameMode gameMode = mc.player.getGameMode();
        if (lastGameMode != null && lastGameMode != gameMode && gameMode == GameMode.SPECTATOR) {
            EventManager.callEvent(new DeathEvent());
        }
        lastGameMode = gameMode;
    }

    public void onBossBar(BossBarEvent e) {
        boolean foundBomb = false;
        boolean foundBombDefused = false;
        boolean foundNoAmmo = false;

        @Nullable CMData.Team detectedTeam = null;
        CMServer server = serverManager.getActiveServer();

        for (BossBar bar : e.getBossBars()) {
            for (char c : bar.getName().getString().toCharArray()) {
                String ch = String.valueOf(c);
                String fp = glyphManager.getFingerprint(ch);
                if (fp != null && !fp.equals("unknown")) {
                    if (server.getBombPlantedFingerprints().contains(fp)) {
                        foundBomb = true;
                    } else if (fp.equals(server.getBombDefusedFingerprint())) {
                        foundBombDefused = true;
                    }

                    if (fp.equals(server.getNoAmmoFingerprint())) {
                        foundNoAmmo = true;
                    } else if (fp.equals(server.getCtFingerprint())) {
                        detectedTeam = CMData.Team.CT;
                    } else if (fp.equals(server.getTFingerprint())) {
                        detectedTeam = CMData.Team.T;
                    }
                }
            }
        }

        this.team = detectedTeam;

        if (foundBomb) {
            if (!bombPlanted) {
                bombPlanted = true;
                bombDefused = false;
                bombDate = System.currentTimeMillis();
            }
        } else if (foundBombDefused) {
            if (bombPlanted) {
                bombPlanted = false;
                bombDefused = true;
                bombDate = 0;
            }
        }

        if (!foundNoAmmo && !hasBullets) {
            hasBullets = true;
        } else if (foundNoAmmo) {
            hasBullets = false;
        }
    }

    public boolean isBombPlanted() {
        if (bombPlanted && System.currentTimeMillis() - bombDate >= 40_000L) {
            resetBomb();
        }
        return bombPlanted;
    }

    public void resetBomb() {
        bombPlanted = false;
        bombDefused = false;
        bombDate = 0;
    }

    public void reset() {
        roundStarted = false;
        hasZeroSpeed = false;
        resetBomb();
    }
}
