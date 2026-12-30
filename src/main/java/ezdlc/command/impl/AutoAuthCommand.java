package ezdlc.command.impl;

import ezdlc.command.Command;
import ezdlc.command.CommandManager;
import ezdlc.command.helpers.Paginator;
import ezdlc.command.helpers.TabCompleteHelper;
import ezdlc.util.config.impl.auth.AutoAuthStorage;
import ezdlc.util.string.chat.ChatMessage;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

import static ezdlc.command.impl.HelpCommand.getLine;

public class AutoAuthCommand extends Command {

    public AutoAuthCommand() {
        super("autoauth", "Manage AutoAuth accounts and passwords", "aa");
    }

    @Override
    public void execute(String label, String[] args) {
        CommandManager manager = CommandManager.getInstance();
        AutoAuthStorage storage = AutoAuthStorage.getInstance();
        String p = manager.getPrefix();

        String action = args.length > 0 ? args[0].toLowerCase(Locale.US) : "list";

        switch (action) {
            case "add" -> {
                if (args.length < 3) {
                    logDirect("Usage: " + p + "autoauth add <nick> <password>", Formatting.RED);
                    return;
                }
                String nick = args[1];
                String password = args[2];
                if (storage.hasNick(nick)) {
                    logDirect("Account §f" + nick + " §calready exists! Use §f" + p + "autoauth edit", Formatting.RED);
                    return;
                }
                storage.setPassword(nick, password);
                logDirect("§7Added account §f" + nick + " §8(§b" + password + "§8)", Formatting.GREEN);
            }
            case "edit", "set" -> {
                if (args.length < 3) {
                    logDirect("Usage: " + p + "autoauth edit <nick> [newNick] <password>", Formatting.RED);
                    return;
                }
                String oldNick = args[1];
                if (!storage.hasNick(oldNick)) {
                    logDirect("Account §f" + oldNick + " §cnot found!", Formatting.RED);
                    return;
                }
                String newNick = args.length >= 4 ? args[2] : oldNick;
                String newPassword = args.length >= 4 ? args[3] : args[2];
                storage.edit(oldNick, newNick, newPassword);
                if (oldNick.equalsIgnoreCase(newNick)) {
                    logDirect("§7Updated password for §f" + newNick + " §8(§b" + newPassword + "§8)", Formatting.GREEN);
                } else {
                    logDirect("§7Updated §f" + oldNick + " §8-> §f" + newNick + " §8(§b" + newPassword + "§8)", Formatting.GREEN);
                }
            }
            case "remove", "del", "delete" -> {
                if (args.length < 2) {
                    logDirect("Usage: " + p + "autoauth remove <nick>", Formatting.RED);
                    return;
                }
                String nick = args[1];
                if (!storage.removePassword(nick)) {
                    logDirect("Account §f" + nick + " §cnot found!", Formatting.RED);
                    return;
                }
                logDirect("§7Removed account §f" + nick, Formatting.GREEN);
            }
            case "clear" -> {
                int count = storage.clear();
                logDirect("§7Cleared all accounts (§b" + count + "§7)", Formatting.GREEN);
            }
            case "list" -> {
                int page = 1;
                if (args.length > 1) {
                    try {
                        page = Integer.parseInt(args[1]);
                    } catch (NumberFormatException ignored) {}
                }

                Map<String, String> creds = storage.getCredentials();
                if (creds.isEmpty()) {
                    logDirect("No saved AutoAuth accounts!", Formatting.RED);
                    return;
                }

                List<Map.Entry<String, String>> entries = new ArrayList<>(creds.entrySet());
                Paginator<Map.Entry<String, String>> paginator = new Paginator<>(entries);
                paginator.setPage(page);

                paginator.display(
                        () -> {
                            logDirectRaw(Text.literal(getLine()));
                            logDirectRaw(ChatMessage.brandmessage().append(Text.literal(" §8• §f§lAutoAuth §7(" + entries.size() + ")")));
                            logDirectRaw(Text.literal(getLine()));
                        },
                        entry -> {
                            String nick = entry.getKey();
                            String pass = entry.getValue();

                            MutableText passText = Text.literal("§b" + pass);
                            passText.setStyle(passText.getStyle()
                                    .withHoverEvent(new HoverEvent.ShowText(Text.literal("§7Click to copy password")))
                                    .withClickEvent(new ClickEvent.CopyToClipboard(pass)));

                            MutableText editBtn = Text.literal(" §8[§eEdit§8]");
                            editBtn.setStyle(editBtn.getStyle()
                                    .withHoverEvent(new HoverEvent.ShowText(Text.literal("§7Click to edit §f" + nick)))
                                    .withClickEvent(new ClickEvent.SuggestCommand(p + "autoauth edit " + nick + " ")));

                            MutableText delBtn = Text.literal(" §8[§cDel§8]");
                            delBtn.setStyle(delBtn.getStyle()
                                    .withHoverEvent(new HoverEvent.ShowText(Text.literal("§7Click to remove §f" + nick)))
                                    .withClickEvent(new ClickEvent.RunCommand(p + "autoauth remove " + nick)));

                            return Text.literal("  §b• §f" + nick + " §8: ")
                                    .append(passText)
                                    .append(editBtn)
                                    .append(delBtn);
                        },
                        p + label + " list"
                );
            }
            default -> {
                logDirectRaw(Text.literal(getLine()));
                logDirectRaw(ChatMessage.brandmessage().append(Text.literal(" §8• §f§lAutoAuth Management")));
                logDirectRaw(Text.literal(getLine()));
                logDirectRaw(Text.literal("  §b" + p + "autoauth add §7<nick> <password> §8— §fAdd account"));
                logDirectRaw(Text.literal("  §b" + p + "autoauth edit §7<nick> [newNick] <password> §8— §fEdit account"));
                logDirectRaw(Text.literal("  §b" + p + "autoauth remove §7<nick> §8— §fRemove account"));
                logDirectRaw(Text.literal("  §b" + p + "autoauth list §8— §fShow saved nicks & passwords"));
                logDirectRaw(Text.literal("  §b" + p + "autoauth clear §8— §fClear all accounts"));
                logDirectRaw(Text.literal(getLine()));
            }
        }
    }

    @Override
    public Stream<String> tabComplete(String label, String[] args) {
        if (args.length == 1) {
            return new TabCompleteHelper()
                    .append("add", "edit", "remove", "list", "clear", "help")
                    .sortAlphabetically()
                    .filterPrefix(args[0])
                    .stream();
        }
        if (args.length == 2) {
            String action = args[0].toLowerCase(Locale.US);
            if (action.equals("edit") || action.equals("set")
                    || action.equals("remove") || action.equals("del") || action.equals("delete")) {
                return new TabCompleteHelper()
                        .append(AutoAuthStorage.getInstance().getCredentials().keySet().toArray(new String[0]))
                        .sortAlphabetically()
                        .filterPrefix(args[1])
                        .stream();
            }
            if (action.equals("add")) {
                MinecraftClient mc = MinecraftClient.getInstance();
                if (mc.player != null) {
                    return new TabCompleteHelper()
                            .append(mc.player.getName().getString())
                            .filterPrefix(args[1])
                            .stream();
                }
            }
        }
        return Stream.empty();
    }

    @Override
    public String getShortDesc() {
        return "Manage AutoAuth accounts and passwords";
    }

    @Override
    public List<String> getLongDesc() {
        return Arrays.asList(
                "Command for viewing, adding, editing and removing AutoAuth credentials",
                "Usage:",
                "> autoauth add <nick> <password> - Add account",
                "> autoauth edit <nick> [newNick] <password> - Edit account",
                "> autoauth remove <nick> - Remove account",
                "> autoauth list - Show saved nicks & passwords",
                "> autoauth clear - Clear all accounts"
        );
    }
}
