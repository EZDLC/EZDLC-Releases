package ezdlc.command.impl;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import ezdlc.IMinecraft;
import ezdlc.command.Command;
import ezdlc.command.CommandManager;
import ezdlc.command.helpers.TabCompleteHelper;
import ezdlc.events.api.EventHandler;
import ezdlc.events.api.EventManager;
import ezdlc.events.api.types.Priority;
import ezdlc.events.impl.PacketEvent;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.network.packet.s2c.play.ChatMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.lang.reflect.Type;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

public class MuteCommand extends Command implements IMinecraft {

    private static final Set<String> MUTED = ConcurrentHashMap.newKeySet();
    private static boolean debug = false;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type SET_TYPE = new TypeToken<List<String>>() {}.getType();

    public MuteCommand() {
        super("mute", "Mute player chat messages", "m");
        load();
    }

    public static Text filterText(Text message) {
        if (MUTED.isEmpty() || message == null) return message;
        String raw = getFullText(message);
        int colonIdx = raw.indexOf(":");
        if (colonIdx <= 0) return message;

        String header = raw.substring(0, colonIdx);
        String lowerHeader = header.toLowerCase(Locale.ROOT).trim();

        boolean matched = false;
        for (String muted : MUTED) {
            if (matchesMuted(lowerHeader, muted)) {
                matched = true;
                break;
            }
        }
        if (!matched) return message;

        int[] remaining = new int[]{colonIdx};
        net.minecraft.text.MutableText preservedHeader = Text.empty();
        message.visit((style, str) -> {
            if (remaining[0] <= 0) return Optional.of(Boolean.TRUE);
            if (!str.isEmpty()) {
                int take = Math.min(str.length(), remaining[0]);
                if (take > 0) {
                    preservedHeader.append(Text.literal(str.substring(0, take)).setStyle(style));
                    remaining[0] -= take;
                }
            }
            return Optional.empty();
        }, net.minecraft.text.Style.EMPTY);
        return preservedHeader.append(Text.literal(": ").formatted(Formatting.WHITE))
                .append(Text.literal("*muted*").formatted(Formatting.GRAY));
    }

    private static File getFile() {
        File dir = new File(mc.runDirectory, "EZDLC");
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, "muted.json");
    }

    private static void save() {
        try (FileWriter writer = new FileWriter(getFile())) {
            GSON.toJson(new ArrayList<>(MUTED), writer);
        } catch (Exception ignored) {}
    }

    private static void load() {
        File file = getFile();
        if (!file.exists()) return;
        try (FileReader reader = new FileReader(file)) {
            List<String> list = GSON.fromJson(reader, SET_TYPE);
            if (list != null) {
                MUTED.clear();
                for (String s : list) {
                    if (s != null && !s.isEmpty()) {
                        MUTED.add(s.toLowerCase(Locale.ROOT));
                    }
                }
            }
        } catch (Exception ignored) {}
    }

    @EventHandler(Priority.HIGHEST)
    public void onPacket(PacketEvent e) {
        if (MUTED.isEmpty() || mc.player == null || e.isSend()) return;
        String raw;
        if (e.getPacket() instanceof GameMessageS2CPacket packet) {
            raw = getFullText(packet.content());
        } else if (e.getPacket() instanceof ChatMessageS2CPacket chatPacket) {
            Text content = chatPacket.unsignedContent() != null ? chatPacket.unsignedContent() : Text.literal(chatPacket.body().content());
            raw = getFullText(content);
        } else {
            raw = null;
        }
        if (raw == null) return;

        if (debug) {
            String pktName = e.getPacket().getClass().getSimpleName();
            mc.execute(() -> logDirect("§8[MuteDebug] §7" + pktName + " §f" + raw));
        }

        int colonIdx = raw.indexOf(":");
        if (colonIdx <= 0) return;

        String header = raw.substring(0, colonIdx);
        String lowerHeader = header.toLowerCase(Locale.ROOT).trim();

        boolean matched = false;
        for (String muted : MUTED) {
            if (matchesMuted(lowerHeader, muted)) {
                matched = true;
                break;
            }
        }
        if (!matched) return;

        e.cancel();

        Text replacement = Text.literal(header + ": ").append(Text.literal("*muted*").formatted(Formatting.GRAY));
        mc.execute(() -> {
            if (mc.inGameHud != null && mc.inGameHud.getChatHud() != null) {
                mc.inGameHud.getChatHud().addMessage(replacement);
            }
        });
    }

    private static String getFullText(Text text) {
        StringBuilder sb = new StringBuilder(text.getString());
        for (Text sibling : text.getSiblings()) {
            sb.append(getFullText(sibling));
        }
        return sb.toString();
    }

    private static boolean matchesMuted(String lowerHeader, String muted) {
        if (muted == null || muted.isEmpty()) return false;

        if (lowerHeader.equals(muted)) return true;

        int idx = 0;
        while ((idx = lowerHeader.indexOf(muted, idx)) != -1) {
            int before = idx - 1;
            int after = idx + muted.length();

            boolean leftOk = before < 0 || !isNameChar(lowerHeader.charAt(before));
            boolean rightOk = after >= lowerHeader.length() || !isNameChar(lowerHeader.charAt(after));

            boolean rightAt = after < lowerHeader.length() && lowerHeader.charAt(after) == '@';
            boolean leftAt = before >= 0 && lowerHeader.charAt(before) == '@';

            if (leftOk && !leftAt && (rightOk || rightAt)) return true;
            idx = after;
        }
        return false;
    }

    private static boolean isNameChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }

    @Override
    public void execute(String label, String[] args) {
        if (args.length == 0) {
            logDirect("Usage: " + CommandManager.getInstance().getPrefix() + "mute <player | add/remove/list/clear>", Formatting.RED);
            return;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "list" -> {
                if (MUTED.isEmpty()) {
                    logDirect("Muted list is empty.", Formatting.GRAY);
                } else {
                    logDirect("Muted (" + MUTED.size() + "): §f" + String.join("§7, §f", MUTED), Formatting.AQUA);
                }
            }
            case "clear" -> {
                MUTED.clear();
                save();
                logDirect("Cleared all muted players.", Formatting.GREEN);
            }
            case "debug" -> {
                debug = !debug;
                logDirect("Mute debug: " + (debug ? "ON" : "OFF"), Formatting.YELLOW);
            }
            case "add" -> {
                if (args.length < 2) {
                    logDirect("Specify a player name.", Formatting.RED);
                    return;
                }
                String rawName = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
                String name = rawName.toLowerCase(Locale.ROOT);
                MUTED.add(name);
                save();
                logDirect("Muted §f" + rawName, Formatting.GREEN);
            }
            case "remove", "del", "unmute" -> {
                if (args.length < 2) {
                    logDirect("Specify a player name.", Formatting.RED);
                    return;
                }
                String rawName = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
                String name = rawName.toLowerCase(Locale.ROOT);
                if (MUTED.remove(name)) {
                    save();
                    logDirect("Unmuted §f" + rawName, Formatting.GREEN);
                } else {
                    logDirect(rawName + " is not muted.", Formatting.RED);
                }
            }
            default -> {
                String rawName = String.join(" ", args);
                String name = rawName.toLowerCase(Locale.ROOT);
                if (MUTED.contains(name)) {
                    MUTED.remove(name);
                    save();
                    logDirect("Unmuted §f" + rawName, Formatting.GREEN);
                } else {
                    MUTED.add(name);
                    save();
                    logDirect("Muted §f" + rawName, Formatting.GREEN);
                }
            }
        }
    }

    @Override
    public Stream<String> tabComplete(String label, String[] args) {
        if (args.length == 1) {
            TabCompleteHelper helper = new TabCompleteHelper().append("add", "remove", "list", "clear", "debug");
            if (mc.getNetworkHandler() != null) {
                for (PlayerListEntry entry : mc.getNetworkHandler().getPlayerList()) {
                    helper.append(entry.getProfile().name());
                }
            }
            return helper.sortAlphabetically().filterPrefix(args[0]).stream();
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("add") || args[0].equalsIgnoreCase("remove") || args[0].equalsIgnoreCase("unmute"))) {
            TabCompleteHelper helper = new TabCompleteHelper();
            if (args[0].equalsIgnoreCase("add") && mc.getNetworkHandler() != null) {
                for (PlayerListEntry entry : mc.getNetworkHandler().getPlayerList()) {
                    helper.append(entry.getProfile().name());
                }
            } else {
                helper.append(MUTED.toArray(new String[0]));
            }
            return helper.sortAlphabetically().filterPrefix(args[1]).stream();
        }
        return Stream.empty();
    }

    @Override
    public List<String> getLongDesc() {
        return Arrays.asList(
                "Mutes player chat messages and replaces them with *muted*",
                "Usage:",
                "> mute <player> - Toggle mute for player",
                "> mute add/remove <player> - Add or remove player",
                "> mute list / clear - List or clear muted players"
        );
    }
}