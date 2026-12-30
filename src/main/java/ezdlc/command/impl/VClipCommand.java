package ezdlc.command.impl;

import ezdlc.IMinecraft;
import ezdlc.Initialization;
import ezdlc.command.Command;
import ezdlc.command.CommandManager;
import ezdlc.command.helpers.Paginator;
import ezdlc.command.helpers.TabCompleteHelper;
import ezdlc.modules.module.ModuleRepository;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.util.config.ConfigSystem;
import ezdlc.util.config.impl.bind.BindConfig;
import ezdlc.util.ray.Angle;
import ezdlc.util.ray.AngleConnection;
import ezdlc.util.string.KeyHelper;
import ezdlc.util.string.PlayerInteractionHelper;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static ezdlc.command.impl.HelpCommand.getLine;

public class VClipCommand extends Command implements IMinecraft {

    public VClipCommand() {
        super("vclip", "Vertical teleport", "vc");
    }

    @Override
    public void execute(String label, String[] args) {
        if (mc.player == null) return;

        try {
            if (args.length == 0) {
                logDirect("Put number!", Formatting.RED);
                return;
            }

            double blocks = Double.parseDouble(args[0]);

            int packetsRequired = (int) Math.ceil(Math.abs(blocks / 10));
            for (int packetNumber = 0; packetNumber < (packetsRequired - 1); packetNumber++) {
                PlayerInteractionHelper.sendPacketWithOutEvent(new PlayerMoveC2SPacket.OnGroundOnly(true, mc.player.horizontalCollision));
            }

            PlayerInteractionHelper.sendPacketWithOutEvent(
                    new PlayerMoveC2SPacket.PositionAndOnGround(
                            mc.player.getX(), mc.player.getY() + blocks, mc.player.getZ(),
                            true,
                            mc.player.horizontalCollision
                    )
            );
            mc.player.setPosition(mc.player.getX(), mc.player.getY() + blocks, mc.player.getZ());
            logDirect("Vclipped for " + blocks + " blocks!", Formatting.GREEN);
        } catch (NumberFormatException ex) {
            logDirect("Put number!", Formatting.RED);
        }
    }

    @Override
    public Stream<String> tabComplete(String label, String[] args) {
        if (args.length == 1) {
            return new TabCompleteHelper()
                    .append("1", "2", "3", "5", "10", "-1", "-2", "-3", "-5", "-10")
                    .filterPrefix(args[0])
                    .stream();
        }
        return Stream.empty();
    }

    @Override
    public String getShortDesc() {
        return "Vertical teleport";
    }

    @Override
    public List<String> getLongDesc() {
        return Arrays.asList(
                "Command for vertical teleportation",
                "Usage:",
                "> vclip <number> - teleports you <number> blocks up"
        );
    }
}