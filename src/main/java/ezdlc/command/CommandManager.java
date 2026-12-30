package ezdlc.command;

import lombok.Getter;
import lombok.Setter;
import net.minecraft.client.MinecraftClient;
import net.minecraft.server.command.ParticleCommand;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import ezdlc.command.impl.*;
import ezdlc.events.api.EventManager;
import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.ChatEvent;
import ezdlc.events.impl.TabCompleteEvent;
import ezdlc.util.config.impl.prefix.PrefixConfig;
import ezdlc.util.string.chat.ChatMessage;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;

public class CommandManager {
    @Getter
    private static CommandManager instance;
    private final List<Command> commands;
    @Getter @Setter
    private String prefix;

    public CommandManager() {
        instance = this;
        this.commands = new CopyOnWriteArrayList<>();
        this.prefix = PrefixConfig.getInstance().getPrefix();
    }

    public void init() {
        registerCommand(new AutoAuthCommand());
        registerCommand(new BindCommand());
        registerCommand(new ConfigCommand());
        registerCommand(new DebugCommand());
        registerCommand(new EzChatCommand());
        registerCommand(new HelpCommand());
        registerCommand(new MacroCommand());
        registerCommand(new MlCommand());
        registerCommand(new MuteCommand());
        registerCommand(new PrefixCommand());
        registerCommand(new StaffCommand());
        registerCommand(new ToxicCommand());
        registerCommand(new VClipCommand());
        registerCommand(new WayCommand());

        EventManager.register(this);
    }

    public void registerCommand(Command command) {
        commands.add(command);
    }

    public void unregisterCommand(Command command) {
        commands.remove(command);
    }

    public Command getCommand(String name) {
        return commands.stream()
                .filter(cmd -> cmd.matches(name))
                .findFirst()
                .orElse(null);
    }

    public List<Command> getCommands() {
        return new ArrayList<>(commands);
    }

    @EventHandler
    public void onChat(ChatEvent event) {
        String msg = event.getMessage();
        if (msg.startsWith(prefix)) {
            event.cancel();
            String commandStr = msg.substring(prefix.length());

            if (commandStr.trim().isEmpty()) {
                execute("help");
                return;
            }

            if (!execute(commandStr)) {
                sendError("Unknown command. Use " + prefix + "help for command list.");
            }
        }
    }

    @EventHandler
    public void onTabComplete(TabCompleteEvent event) {
        String eventPrefix = event.prefix;

        if (prefix == null || !eventPrefix.startsWith(prefix)) {
            return;
        }

        String msg = eventPrefix.substring(prefix.length());
        Stream<String> stream = tabComplete(msg);

        String[] parts = msg.split(" ", -1);
        if (parts.length <= 1) {
            stream = stream.map(x -> prefix + x);
        }

        event.completions = stream.distinct().toArray(String[]::new);
    }

    public boolean execute(String input) {
        if (input == null || input.trim().isEmpty()) {
            return execute("help");
        }

        String[] parts = input.trim().split("\\s+", 2);
        String commandName = parts[0];
        String[] args = parts.length > 1 ? parts[1].split("\\s+") : new String[0];

        Command command = getCommand(commandName);
        if (command != null) {
            try {
                command.execute(commandName, args);
                return true;
            } catch (Exception e) {
                sendError("Error executing command: " + e.getMessage());
                e.printStackTrace();
            }
        }

        return false;
    }

    public Stream<String> tabComplete(String input) {
        if (input == null) {
            input = "";
        }

        String clean = input.stripLeading();
        String[] args = clean.split("\\s+", -1);

        if (args.length <= 1) {
            String partial = args.length == 0 ? "" : args[0].toLowerCase(Locale.US);
            return getCommandSuggestions(partial);
        }

        String commandName = args[0];
        Command command = getCommand(commandName);

        if (command != null) {
            String[] subArgs = Arrays.copyOfRange(args, 1, args.length);
            return command.tabComplete(commandName, subArgs);
        }

        return Stream.empty();
    }

    private Stream<String> getCommandSuggestions(String partial) {
        Set<String> suggestions = new LinkedHashSet<>();

        if (partial.isEmpty()) {
            for (Command cmd : commands) {
                suggestions.add(cmd.getName());
            }
            return suggestions.stream().sorted(String.CASE_INSENSITIVE_ORDER);
        }

        for (Command cmd : commands) {
            if (cmd.getName().toLowerCase(Locale.US).startsWith(partial)) {
                suggestions.add(cmd.getName());
            }
            for (String alias : cmd.getAliases()) {
                if (alias.toLowerCase(Locale.US).startsWith(partial)) {
                    suggestions.add(alias);
                }
            }
        }

        return suggestions.stream().sorted(String.CASE_INSENSITIVE_ORDER);
    }

    public void sendMessage(String message) {
        ChatMessage.brandmessage(message);
    }

    public void sendSuccess(String message) {
        if (MinecraftClient.getInstance().player != null) {
            Text prefixText = ChatMessage.brandmessage();
            Text formattedMessage = prefixText.copy()
                    .append(Text.literal(" » ").formatted(Formatting.DARK_GRAY))
                    .append(Text.literal(message).formatted(Formatting.GREEN));
            MinecraftClient.getInstance().player.sendMessage(formattedMessage, false);
        }
    }

    public void sendError(String message) {
        if (MinecraftClient.getInstance().player != null) {
            Text prefixText = ChatMessage.brandmessage();
            Text formattedMessage = prefixText.copy()
                    .append(Text.literal(" » ").formatted(Formatting.DARK_GRAY))
                    .append(Text.literal(message).formatted(Formatting.RED));
            MinecraftClient.getInstance().player.sendMessage(formattedMessage, false);
        }
    }

    public void sendRaw(Text text) {
        if (MinecraftClient.getInstance().player != null) {
            MinecraftClient.getInstance().player.sendMessage(text, false);
        }
    }
}