package ezdlc.command.impl;

import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import ezdlc.command.Command;
import ezdlc.command.CommandManager;
import ezdlc.command.helpers.Paginator;
import ezdlc.command.helpers.TabCompleteHelper;
import ezdlc.util.config.ConfigSystem;
import ezdlc.util.config.impl.ConfigPath;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import static ezdlc.command.impl.HelpCommand.getLine;

public class ConfigCommand extends Command {

    public ConfigCommand() {
        super("config", "Manage configurations", "cfg");
    }

    @Override
    public void execute(String label, String[] args) {
        CommandManager manager = CommandManager.getInstance();

        String arg = args.length > 0 ? args[0].toLowerCase(Locale.US) : "list";

        switch (arg) {
            case "load" -> {
                if (args.length < 2) {
                    logDirect("Usage: config load <name>", Formatting.RED);
                    return;
                }
                String name = args[1];
                if (!isValidConfigName(name)) {
                    logDirect("Invalid config name!", Formatting.RED);
                    return;
                }
                Path configDir = ConfigPath.getConfigDirectory();
                Path configFile = configDir.resolve(name + ".json");

                if (Files.exists(configFile)) {
                    try {
                        if (ConfigSystem.getInstance().loadFrom(configFile)) {
                            logDirect(String.format("Config %s loaded!", name));
                        } else {
                            logDirect(String.format("Failed to load config %s (invalid format)!", name), Formatting.RED);
                        }
                    } catch (Exception e) {
                        logDirect(String.format("Error while loading config! Details: %s", e.getMessage()), Formatting.RED);
                    }
                } else {
                    logDirect(String.format("Config %s not found!", name), Formatting.RED);
                }
            }
            case "save" -> {
                if (args.length < 2) {
                    if (ConfigSystem.getInstance().save()) {
                        logDirect("Config saved!");
                        logDirect(ConfigSystem.SENSITIVE_DATA_WARNING, Formatting.YELLOW);
                        ConfigSystem.notifySensitiveDataWarning();
                    } else {
                        logDirect("Failed to save config!", Formatting.RED);
                    }
                    return;
                }
                String name = args[1];
                if (!isValidConfigName(name) || name.equalsIgnoreCase("autoconfig")) {
                    logDirect("Invalid or reserved config name!", Formatting.RED);
                    return;
                }
                try {
                    Path configDir = ConfigPath.getConfigDirectory();
                    Path newConfig = configDir.resolve(name + ".json");

                    if (ConfigSystem.getInstance().saveTo(newConfig)) {
                        logDirect(String.format("Config %s saved!", name));
                        logDirect(ConfigSystem.SENSITIVE_DATA_WARNING, Formatting.YELLOW);
                        ConfigSystem.notifySensitiveDataWarning();
                    } else {
                        logDirect(String.format("Failed to save config %s!", name), Formatting.RED);
                    }
                } catch (Exception e) {
                    logDirect(String.format("Error while saving config! Details: %s", e.getMessage()), Formatting.RED);
                }
            }
            case "delete", "del" -> {
                if (args.length < 2) {
                    logDirect("Usage: config delete <name>", Formatting.RED);
                    return;
                }
                String name = args[1];
                if (!isValidConfigName(name) || name.equalsIgnoreCase("autoconfig")) {
                    logDirect("Invalid or reserved config name!", Formatting.RED);
                    return;
                }
                try {
                    Path configFile = ConfigPath.getConfigDirectory().resolve(name + ".json");
                    if (Files.deleteIfExists(configFile)) {
                        logDirect(String.format("Config %s deleted!", name));
                    } else {
                        logDirect(String.format("Config %s not found!", name), Formatting.RED);
                    }
                } catch (Exception e) {
                    logDirect(String.format("Error while deleting config! Details: %s", e.getMessage()), Formatting.RED);
                }
            }
            case "list" -> {
                int page = 1;
                if (args.length > 1) {
                    try {
                        page = Integer.parseInt(args[1]);
                    } catch (NumberFormatException ignored) {}
                }

                List<String> configs = getConfigs();

                if (configs.isEmpty()) {
                    logDirect("Config not found!", Formatting.RED);
                    return;
                }

                Paginator<String> paginator = new Paginator<>(configs);
                paginator.setPage(page);

                paginator.display(
                        () -> {
                            logDirectRaw(Text.literal(getLine()));
                            logDirect("§f§lCONFIG LIST");
                            logDirectRaw(Text.literal(getLine()));
                        },
                        config -> {
                            MutableText namesComponent = Text.literal("  §b● §f" + config);

                            MutableText hoverText = Text.literal("§7Click to load the config §f" + config);
                            String loadCommand = manager.getPrefix() + "config load " + config;

                            namesComponent.setStyle(namesComponent.getStyle()
                                    .withHoverEvent(new HoverEvent.ShowText(hoverText))
                                    .withClickEvent(new ClickEvent.RunCommand(loadCommand)));

                            return namesComponent;
                        },
                        manager.getPrefix() + label + " list"
                );
            }
            case "dir" -> {
                try {
                    Path configDir = ConfigPath.getConfigDirectory();
                    String os = System.getProperty("os.name").toLowerCase();

                    ProcessBuilder pb;
                    if (os.contains("win")) {
                        pb = new ProcessBuilder("explorer", configDir.toAbsolutePath().toString());
                    } else if (os.contains("mac")) {
                        pb = new ProcessBuilder("open", configDir.toAbsolutePath().toString());
                    } else {
                        pb = new ProcessBuilder("xdg-open", configDir.toAbsolutePath().toString());
                    }
                    pb.start();
                    logDirect("Folder with configurations open!");
                } catch (IOException e) {
                    logDirect("Folder with configurations not found! " + e.getMessage(), Formatting.RED);
                }
            }
            default -> {
                logDirectRaw(Text.literal(getLine()));
                logDirect("§f§lUSAGE");
                logDirectRaw(Text.literal(getLine()));
                logDirect("§7> config load <name> §8- §fLoads the config");
                logDirect("§7> config save <name> §8- §fSaves the config");
                logDirect("§7> config list §8- §fReturns a list of configs");
                logDirect("§7> config dir §8- §fOpens the folder with configs");
                logDirectRaw(Text.literal(getLine()));
            }
        }
    }

    @Override
    public Stream<String> tabComplete(String label, String[] args) {
        if (args.length == 1) {
            return new TabCompleteHelper()
                    .append("load", "save", "list", "dir", "delete")
                    .sortAlphabetically()
                    .filterPrefix(args[0])
                    .stream();
        }
        if (args.length == 2) {
            String action = args[0].toLowerCase();
            if (action.equals("load") || action.equals("save") || action.equals("delete") || action.equals("del")) {
                return new TabCompleteHelper()
                        .append(getConfigs().toArray(new String[0]))
                        .sortAlphabetically()
                        .filterPrefix(args[1])
                        .stream();
            }
        }
        return Stream.empty();
    }

    @Override
    public String getShortDesc() {
        return "Allows you to interact with configs in the cheat";
    }

    @Override
    public List<String> getLongDesc() {
        return Arrays.asList(
                "You can load/save configs using this command",
                "Usage:",
                "> config load <name> - Loads the config",
                "> config save <name> - Saves the config",
                "> config list - Returns a list of configs",
                "> config dir - Opens the folder with configs"
        );
    }

    public List<String> getConfigs() {
        List<String> configs = new ArrayList<>();
        try {
            Path configDir = ConfigPath.getConfigDirectory();
            if (Files.exists(configDir)) {
                Files.list(configDir)
                        .filter(path -> path.toString().endsWith(".json"))
                        .forEach(path -> {
                            String name = path.getFileName().toString();
                            configs.add(name.substring(0, name.length() - 5));
                        });
            }
        } catch (IOException ignored) {}
        return configs;
    }

    private static boolean isValidConfigName(String name) {
        return name != null && !name.isEmpty()
                && !name.contains("/") && !name.contains("\\") && !name.contains("..");
    }
}