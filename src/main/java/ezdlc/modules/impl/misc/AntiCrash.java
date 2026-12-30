package ezdlc.modules.impl.misc;

import ezdlc.Initialization;
import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.PacketEvent;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.screens.hud.DebugInfo;
import ezdlc.util.timer.StopWatch;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.ExplosionS2CPacket;
import net.minecraft.network.packet.s2c.play.GameStateChangeS2CPacket;
import net.minecraft.network.packet.s2c.play.ParticleS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;

public class AntiCrash extends ModuleStructure {
    private final BooleanSetting debug = new BooleanSetting("Debug", "For developers")
            .setValue(true);
    private final StopWatch debugTimer = new StopWatch();

    public AntiCrash() {
        super("AntiCrash", "Prevents game crashes by admins", ModuleCategory.MISC);
        settings(debug);
    }

    @EventHandler
    public void onEvent(PacketEvent e) {
        if (mc.player == null) return;

        Packet<?> p = e.getPacket();

        if (p instanceof ExplosionS2CPacket exp) {
            if (Math.abs(exp.center().getX()) > 1e9 || Math.abs(exp.center().getY()) > 1e9 || Math.abs(exp.center().getZ()) > 1e9
                    || Math.abs(exp.radius()) > 1e9) {
                if (debug.isValue() && debugTimer.finished(1000)) {
                    DebugInfo.getInstance().success("AntiCrash - Explosion", 3500);
                    debugTimer.reset();
                }
                e.cancel();
            }
        } else if (p instanceof ParticleS2CPacket part) {
            if (Math.abs(part.getX()) > 1e9 || Math.abs(part.getY()) > 1e9
                    || Math.abs(part.getOffsetZ()) > 1e9 || Math.abs(part.getOffsetX()) > 1e9
                    || Math.abs(part.getOffsetY()) > 1e9 || Math.abs(part.getZ()) > 1e9
                    || Math.abs(part.getSpeed()) > 1e9) {
                if (debug.isValue() && debugTimer.finished(1000)) {
                    DebugInfo.getInstance().success("AntiCrash - Particle - Ban", 3500);
                    debugTimer.reset();
                }
                e.cancel();
            }
        } else if (p instanceof PlayerPositionLookS2CPacket pos) {
            //if (AnimBreaker.getInstance().isState()) return;

            if (Math.abs(pos.change().position().x) > 1e9 || Math.abs(pos.change().position().y) > 1e9 || Math.abs(pos.change().position().z) > 1e9
                    || Math.abs(pos.change().yaw()) > 1e9 || Math.abs(pos.change().pitch()) > 1e9) {
                if (debug.isValue() && debugTimer.finished(1000)) {
                    DebugInfo.getInstance().success("AntiCrash - Position", 3500);
                    debugTimer.reset();
                }
                e.cancel();
            }
        } else if (p instanceof GameStateChangeS2CPacket change) {
            if (change.getReason() == GameStateChangeS2CPacket.DEMO_MESSAGE_SHOWN || change.getReason() == GameStateChangeS2CPacket.GAME_WON) {
                e.cancel();
                if (debug.isValue() && debugTimer.finished(1000)) {
                    DebugInfo.getInstance().success("AntiCrash - Win/Demo", 3500);
                    debugTimer.reset();
                }
            }
        }
    }
}
