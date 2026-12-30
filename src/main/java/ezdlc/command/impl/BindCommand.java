package ezdlc.command.impl;

import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;
import ezdlc.Initialization;
import ezdlc.command.Command;
import ezdlc.command.CommandManager;
import ezdlc.command.helpers.Paginator;
import ezdlc.command.helpers.TabCompleteHelper;
import ezdlc.modules.module.ModuleRepository;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.util.config.ConfigSystem;
import ezdlc.util.config.impl.bind.BindConfig;
import ezdlc.util.string.KeyHelper;
import ezdlc.util.string.chat.ChatMessage;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import static ezdlc.command.impl.HelpCommand.getLine;

public class BindCommand extends Command {

    public BindCommand() {
        super("bind", "Module bind management", "b");
    }

    @Override
    public void execute(String label, String[] args) {
        CommandManager manager = CommandManager.getInstance();
        ModuleRepository repository = getModuleRepository();

        if (repository == null) {
            logDirect("Module repository not found!", Formatting.RED);
            return;
        }

        String action = args.length > 0 ? args[0].toLowerCase(Locale.US) : "list";

        switch (action) {
            case "add" -> {
                if (args.length < 3) {
                    logDirect("Usage: " + manager.getPrefix() + "bind add <module> <key>", Formatting.RED);
                    return;
                }

                String moduleName = args[1];
                String keyName = args[2];

                ModuleStructure module = findModule(repository, moduleName);
                if (module == null) {
                    logDirect("Module §f" + moduleName + " §cnot found!", Formatting.RED);
                    return;
                }

                int mouseButton = KeyHelper.getMouseButtonCode(keyName);
                if (mouseButton != -1) {
                    module.setKey(mouseButton);
                    module.setType(0);
                } else {
                    int key = KeyHelper.getKeyCode(keyName);
                    if (key == -1) {
                        logDirect("Unknown key: §f" + keyName, Formatting.RED);
                        return;
                    }
                    module.setKey(key);
                    module.setType(1);
                }

                ConfigSystem.getInstance().save();

                String bindDisplay = KeyHelper.getBindName(module.getKey(), module.getType());
                logDirect("§f" + module.getName() + " §7bound to §b" + bindDisplay, Formatting.GREEN);
            }
            case "remove", "del", "delete" -> {
                if (args.length < 2) {
                    logDirect("Usage: " + manager.getPrefix() + "bind remove <module>", Formatting.RED);
                    return;
                }

                String moduleName = args[1];
                ModuleStructure module = findModule(repository, moduleName);

                if (module == null) {
                    logDirect("Module §f" + moduleName + " §cnot found!", Formatting.RED);
                    return;
                }

                module.setKey(GLFW.GLFW_KEY_UNKNOWN);
                module.setType(1);
                ConfigSystem.getInstance().save();

                logDirect("§7Bind for §f" + module.getName() + " §7removed", Formatting.GREEN);
            }
            case "clear" -> {
                int count = 0;
                for (ModuleStructure module : repository.modules()) {
                    if (KeyHelper.hasBind(module.getKey(), module.getType())) {
                        module.setKey(GLFW.GLFW_KEY_UNKNOWN);
                        module.setType(1);
                        count++;
                    }
                }
                ConfigSystem.getInstance().save();
                logDirect("§7Cleared all binds (§b" + count + "§7)", Formatting.GREEN);
            }
            case "set" -> {
                if (args.length < 3) {
                    logDirect("Usage: " + manager.getPrefix() + "bind set bind <key>", Formatting.RED);
                    return;
                }

                String target = args[1].toLowerCase(Locale.US);
                String keyName = args[2];

                int key = KeyHelper.getKeyCode(keyName);
                if (key == -1) {
                    logDirect("Unknown key: §f" + keyName, Formatting.RED);
                    return;
                }

                if (target.equals("bind")) {
                    BindConfig.getInstance().setKeyAndSave(key);
                    logDirect("§7GUI bind changed to §b" + KeyHelper.getKeyName(key), Formatting.GREEN);
                } else {
                    logDirect("Unknown target: §f" + target, Formatting.RED);
                }
            }
            case "list" -> {
                int page = 1;
                if (args.length > 1) {
                    try {
                        page = Integer.parseInt(args[1]);
                    } catch (NumberFormatException ignored) {}
                }

                List<MutableText> entries = new java.util.ArrayList<>();
                for (ModuleStructure module : repository.modules()) {
                    if (KeyHelper.hasBind(module.getKey(), module.getType())) {
                        String name = module.getName();
                        String keyName = KeyHelper.getBindName(module.getKey(), module.getType());
                        MutableText component = Text.literal("  §b• §f" + name + " §8[§b" + keyName + "§8]");
                        MutableText hoverText = Text.literal("§7Click to unbind §f" + name);
                        String removeCommand = manager.getPrefix() + "bind remove " + name;
                        component.setStyle(component.getStyle()
                                .withHoverEvent(new HoverEvent.ShowText(hoverText))
                                .withClickEvent(new ClickEvent.RunCommand(removeCommand)));
                        entries.add(component);
                    }
                    collectSettingBindEntries(module.getName(), module.settings(), entries);
                }

                if (entries.isEmpty()) {
                    logDirect("No binds found!", Formatting.RED);
                    return;
                }

                Paginator<MutableText> paginator = new Paginator<>(entries);
                paginator.setPage(page);

                paginator.display(
                        () -> {
                            logDirectRaw(Text.literal(getLine()));
                            logDirectRaw(ChatMessage.brandmessage().append(Text.literal(" §8• §f§lBinds §7(" + entries.size() + ")")));
                            logDirectRaw(Text.literal(getLine()));
                        },
                        entry -> entry,
                        manager.getPrefix() + label + " list"
                );
            }
            default -> {
                String p = manager.getPrefix();
                logDirectRaw(Text.literal(getLine()));
                logDirectRaw(ChatMessage.brandmessage().append(Text.literal(" §8• §f§lBind Management")));
                logDirectRaw(Text.literal(getLine()));
                logDirectRaw(Text.literal("  §b" + p + "bind add §7<module> <key> §8— §fBind module (supports M4/M5)"));
                logDirectRaw(Text.literal("  §b" + p + "bind remove §7<module> §8— §fRemove module bind"));
                logDirectRaw(Text.literal("  §b" + p + "bind list §8— §fList all binds"));
                logDirectRaw(Text.literal("  §b" + p + "bind clear §8— §fClear all binds"));
                logDirectRaw(Text.literal("  §b" + p + "bind set bind §7<key> §8— §fChange GUI bind key"));
                logDirectRaw(Text.literal(getLine()));
            }
        }
    }

    @Override
    public Stream<String> tabComplete(String label, String[] args) {
        ModuleRepository repository = getModuleRepository();

        if (args.length == 1) {
            return new TabCompleteHelper()
                    .append("add", "remove", "list", "clear", "set", "help")
                    .sortAlphabetically()
                    .filterPrefix(args[0])
                    .stream();
        }
        if (args.length == 2) {
            String action = args[0].toLowerCase();
            if (action.equals("add")) {
                return new TabCompleteHelper()
                        .append(getModuleNames(repository))
                        .sortAlphabetically()
                        .filterPrefix(args[1])
                        .stream();
            }
            if (action.equals("remove") || action.equals("del") || action.equals("delete")) {
                return new TabCompleteHelper()
                        .append(getBoundModuleNames(repository))
                        .sortAlphabetically()
                        .filterPrefix(args[1])
                        .stream();
            }
            if (action.equals("set")) {
                return new TabCompleteHelper()
                        .append("Bind")
                        .filterPrefix(args[1])
                        .stream();
            }
        }
        if (args.length == 3) {
            String action = args[0].toLowerCase();
            if (action.equals("add")) {
                return new TabCompleteHelper()
                        .append(KeyHelper.getAllBindNames())
                        .sortAlphabetically()
                        .filterPrefix(args[2])
                        .stream();
            }
            if (action.equals("set")) {
                return new TabCompleteHelper()
                        .append(KeyHelper.getAllKeyNames())
                        .sortAlphabetically()
                        .filterPrefix(args[2])
                        .stream();
            }
        }
        return Stream.empty();
    }

    @Override
    public String getShortDesc() {
        return "Module bind management";
    }

    @Override
    public List<String> getLongDesc() {
        return Arrays.asList(
                "Command for managing module binds and GUI",
                "Usage:",
                "> bind add <module> <key> - Bind module to key",
                "> bind remove <module> - Remove module bind",
                "> bind list - List all binds",
                "> bind clear - Clear all binds",
                "> bind set Bind <key> - Change Bind key"
        );
    }

    private void collectSettingBindEntries(String moduleName, List<ezdlc.modules.module.setting.Setting> settings, List<MutableText> entries) {
        if (settings == null) return;
        for (ezdlc.modules.module.setting.Setting s : settings) {
            int key = GLFW.GLFW_KEY_UNKNOWN;
            int type = 1;
            if (s instanceof ezdlc.modules.module.setting.implement.BooleanSetting b) {
                key = b.getKey();
                type = b.getType();
            } else if (s instanceof ezdlc.modules.module.setting.implement.SliderSettings sl) {
                key = sl.getKey();
                type = sl.getType();
            } else if (s instanceof ezdlc.modules.module.setting.implement.SelectSetting sel) {
                key = sel.getKey();
                type = sel.getType();
            } else if (s instanceof ezdlc.modules.module.setting.implement.MultiSelectSetting m) {
                key = m.getKey();
                type = m.getType();
            } else if (s instanceof ezdlc.modules.module.setting.implement.GroupSetting g) {
                collectSettingBindEntries(moduleName, g.getSubSettings(), entries);
                continue;
            }
            if (KeyHelper.hasBind(key, type)) {
                String keyName = KeyHelper.getBindName(key, type);
                String sName = s.getName().replace('_', ' ');
                entries.add(Text.literal("  §b• §7" + moduleName + " §8> §f" + sName + " §8[§b" + keyName + "§8]"));
            }
        }
    }

    private ModuleRepository getModuleRepository() {
        Initialization instance = Initialization.getInstance();
        if (instance != null && instance.getManager() != null) {
            return instance.getManager().getModuleRepository();
        }
        return null;
    }

    private ModuleStructure findModule(ModuleRepository repository, String name) {
        return repository.modules().stream()
                .filter(m -> m.getName().equalsIgnoreCase(name))
                .findFirst()
                .orElse(null);
    }

    private String[] getModuleNames(ModuleRepository repository) {
        if (repository == null) return new String[0];
        return repository.modules().stream()
                .map(ModuleStructure::getName)
                .toArray(String[]::new);
    }

    private String[] getBoundModuleNames(ModuleRepository repository) {
        if (repository == null) return new String[0];
        return repository.modules().stream()
                .filter(m -> KeyHelper.hasBind(m.getKey(), m.getType()))
                .map(ModuleStructure::getName)
                .toArray(String[]::new);
    }
}