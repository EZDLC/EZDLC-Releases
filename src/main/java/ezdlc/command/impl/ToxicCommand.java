package ezdlc.command.impl;

import ezdlc.command.Command;
import ezdlc.command.CommandManager;
import ezdlc.command.helpers.Paginator;
import ezdlc.command.helpers.TabCompleteHelper;
import ezdlc.modules.impl.misc.ToxicBot;
import ezdlc.util.repository.toxic.ToxicUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import static ezdlc.command.impl.HelpCommand.getLine;

public class ToxicCommand extends Command {

    public ToxicCommand() {
        super("toxic", "Manage ToxicBot targets and settings", "tb", "toxicbot");
    }

    @Override
    public void execute(String label, String[] args) {
        CommandManager manager = CommandManager.getInstance();

        if (args.length == 0) {
            printHelp(label);
            return;
        }

        String action = args[0].toLowerCase(Locale.US);

        switch (action) {
            case "add" -> {
                if (args.length < 2) {
                    logDirect("Usage: " + manager.getPrefix() + label + " add <name>", Formatting.RED);
                    return;
                }
                String name = args[1].trim();
                if (ToxicUtils.isTarget(name)) {
                    logDirect(String.format("Player %s is already in toxic list!", name), Formatting.RED);
                    return;
                }
                ToxicUtils.addTargetAndSave(name);
                logDirect(String.format("Player %s added to toxic targets!", name), Formatting.GREEN);
            }
            case "remove", "del", "delete" -> {
                if (args.length < 2) {
                    logDirect("Usage: " + manager.getPrefix() + label + " remove <name>", Formatting.RED);
                    return;
                }
                String name = args[1].trim();
                if (!ToxicUtils.isTarget(name)) {
                    logDirect(String.format("Player %s not found in toxic list!", name), Formatting.RED);
                    return;
                }
                ToxicUtils.removeTargetAndSave(name);
                logDirect(String.format("Player %s removed from toxic targets!", name), Formatting.GREEN);
            }
            case "clear" -> {
                int count = ToxicUtils.size();
                ToxicUtils.clearAndSave();
                logDirect(String.format("Toxic list cleared! Removed: %d", count), Formatting.GREEN);
            }
            case "key" -> {
                if (args.length < 2) {
                    logDirect("Usage: " + manager.getPrefix() + label + " key <groq_api_key>", Formatting.RED);
                    return;
                }
                String key = args[1].trim();
                ToxicBot bot = ToxicBot.getInstance();
                if (bot != null) {
                    bot.apiKey.setText(key);
                }
                logDirect("API key updated successfully!", Formatting.GREEN);
            }
            case "list" -> {
                int page = 1;
                if (args.length > 1) {
                    try {
                        page = Integer.parseInt(args[1]);
                    } catch (NumberFormatException ignored) {}
                }

                List<String> targets = ToxicUtils.getTargetNames();

                if (targets.isEmpty()) {
                    logDirect("Toxic targets list is empty! Use " + manager.getPrefix() + label + " add <name>", Formatting.RED);
                    return;
                }

                Paginator<String> paginator = new Paginator<>(targets);
                paginator.setPage(page);

                paginator.display(
                        () -> {
                            logDirectRaw(Text.literal(getLine()));
                            logDirect("§c§lTOXIC TARGETS §7(" + targets.size() + ")");
                            logDirectRaw(Text.literal(getLine()));
                        },
                        targetName -> {
                            MutableText nameComponent = Text.literal("  §c☠ §f" + targetName + " ");
                            MutableText removeBtn = Text.literal("§7[§c✕§7]");

                            MutableText hoverText = Text.literal("§7Click to remove §c" + targetName + " §7from toxic list");
                            String removeCommand = manager.getPrefix() + label + " remove " + targetName;

                            removeBtn.setStyle(removeBtn.getStyle()
                                    .withHoverEvent(new HoverEvent.ShowText(hoverText))
                                    .withClickEvent(new ClickEvent.RunCommand(removeCommand)));

                            nameComponent.append(removeBtn);
                            return nameComponent;
                        },
                        manager.getPrefix() + label + " list"
                );
            }
            default -> {
                String potentialName = args[0].trim();
                if (ToxicUtils.isTarget(potentialName)) {
                    ToxicUtils.removeTargetAndSave(potentialName);
                    logDirect(String.format("Player %s removed from toxic targets!", potentialName), Formatting.GREEN);
                } else {
                    ToxicUtils.addTargetAndSave(potentialName);
                    logDirect(String.format("Player %s added to toxic targets!", potentialName), Formatting.GREEN);
                }
            }
        }
    }

    private void printHelp(String label) {
        CommandManager manager = CommandManager.getInstance();
        String p = manager.getPrefix();
        logDirectRaw(Text.literal(getLine()));
        logDirect("§c§lTOXIC BOT MANAGEMENT");
        logDirectRaw(Text.literal(getLine()));
        logDirect("§7> " + p + label + " <name> §8- §fToggle player in toxic list");
        logDirect("§7> " + p + label + " add <name> §8- §fAdd player to toxic list");
        logDirect("§7> " + p + label + " remove <name> §8- §fRemove player from toxic list");
        logDirect("§7> " + p + label + " list §8- §fShow tracked players");
        logDirect("§7> " + p + label + " clear §8- §fClear tracked players");
        logDirect("§7> " + p + label + " key <apiKey> §8- §fSet Groq API key");
        logDirectRaw(Text.literal(getLine()));
    }

    @Override
    public Stream<String> tabComplete(String label, String[] args) {
        if (args.length == 1) {
            List<String> list = new ArrayList<>(Arrays.asList("add", "remove", "list", "clear", "key"));
            list.addAll(getOnlinePlayers());
            return new TabCompleteHelper()
                    .append(list.toArray(new String[0]))
                    .sortAlphabetically()
                    .filterPrefix(args[0])
                    .stream();
        }
        if (args.length == 2) {
            String action = args[0].toLowerCase(Locale.US);
            if ("add".equals(action)) {
                return new TabCompleteHelper()
                        .append(getOnlinePlayers().toArray(new String[0]))
                        .sortAlphabetically()
                        .filterPrefix(args[1])
                        .stream();
            }
            if ("remove".equals(action) || "del".equals(action) || "delete".equals(action)) {
                return new TabCompleteHelper()
                        .append(ToxicUtils.getTargetNames().toArray(new String[0]))
                        .sortAlphabetically()
                        .filterPrefix(args[1])
                        .stream();
            }
        }
        return Stream.empty();
    }

    @Override
    public String getShortDesc() {
        return "ToxicBot targets management";
    }

    @Override
    public List<String> getLongDesc() {
        return Arrays.asList(
                "Command for managing ToxicBot targets and settings",
                "Usage:",
                "> toxic <name> - Toggle player in toxic targets",
                "> toxic add <name> - Add player to toxic targets",
                "> toxic remove <name> - Remove player from toxic targets",
                "> toxic list - Show toxic targets",
                "> toxic clear - Clear toxic targets",
                "> toxic key <apiKey> - Set Groq API key"
        );
    }

    private List<String> getOnlinePlayers() {
        List<String> players = new ArrayList<>();
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.getNetworkHandler() != null) {
            for (PlayerListEntry entry : mc.getNetworkHandler().getPlayerList()) {
                String name = entry.getProfile().name();
                if (!ToxicUtils.isTarget(name)) {
                    players.add(name);
                }
            }
        }
        return players;
    }
}
