package ezdlc.modules.impl.misc;

import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.PacketEvent;
import ezdlc.events.impl.TickEvent;
import ezdlc.modules.impl.rage.autoshoot.AutoShoot;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.Instance;
import ezdlc.util.string.PlayerInteractionHelper;
import ezdlc.util.timer.StopWatch;
import net.minecraft.network.packet.c2s.play.RequestCommandCompletionsC2SPacket;
import net.minecraft.network.packet.s2c.play.CommandSuggestionsS2CPacket;
import net.minecraft.util.math.MathHelper;

public class FastLatency extends ModuleStructure {
    public static FastLatency getInstance() {
        return Instance.get(FastLatency.class);
    }

    SliderSettings delay = new SliderSettings("Delay", "Delay in sending packets")
            .setMin(10)
            .setMax(1000)
            .setValue(150);

    BooleanSetting onlyAutoShoot = new BooleanSetting("Only when AutoShoot", "Works only when AutoShoot is enabled")
            .setValue(false);

    private final StopWatch timer = new StopWatch();
    private final StopWatch limitTimer = new StopWatch();

    private long ping;
    public int resolvedPing;

    private int id = 0;
    private int expectedId = -1;

    public FastLatency() {
        super("FastLatency", "Reduces network latency when sending packets", ModuleCategory.MISC);
        settings(delay, onlyAutoShoot);
        setWorkOnSafeMod(false);
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (onlyAutoShoot.isValue() && !AutoShoot.getInstance().isState()) return;

        if (!timer.finished(5000) || !limitTimer.every(delay.getValue())) return;

        expectedId = id++;

        PlayerInteractionHelper.sendPacketWithOutEvent(new RequestCommandCompletionsC2SPacket(expectedId, ""));
        ping = System.currentTimeMillis();
        timer.reset();
    }

    @EventHandler
    public void onPacketReceive(PacketEvent e) {
        if (e.getType() != PacketEvent.Type.RECEIVE) return;

        if (e.getPacket() instanceof CommandSuggestionsS2CPacket c && c.id() == expectedId) {
            resolvedPing = (int) MathHelper.clamp(System.currentTimeMillis() - ping, 0, 1000);
            timer.setMs(5000);
            expectedId = -1;
        }
    }
}