package ezdlc.command.impl;

import ezdlc.countermine.model.ModelUtil;
import ezdlc.IMinecraft;
import ezdlc.command.Command;
import ezdlc.command.CommandManager;
import ezdlc.command.helpers.TabCompleteHelper;
import ezdlc.countermine.debuggers.HudExtraDebugger;
import ezdlc.countermine.trackers.item.ItemDetector;
import ezdlc.countermine.debuggers.CMDebugger;
import ezdlc.countermine.debuggers.ModelExtraDebugger;
import ezdlc.modules.impl.misc.DiscordRPC;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Box;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import static ezdlc.command.impl.HelpCommand.getLine;

public class DebugCommand extends Command implements IMinecraft {
    private boolean warned = false;
    public static float RECOIL_FACTOR = Integer.MIN_VALUE;

    public DebugCommand() {
        super("debug", "Debug utilities", "debugger");
    }

    @Override
    public void execute(String label, String[] args) {
        if (mc.player == null || mc.world == null) return;

        if (!DiscordRPC.resolveRole().equals("Dev") && !warned) {
            logDirect("Эта команда предназначена для разработчиков", Formatting.RED);
            logDirect("Для продолжения повторите команду", Formatting.RED);
            warned = true;
            return;
        }

        String action;
        String[] effectiveArgs;

        String lowerLabel = label.toLowerCase(Locale.US);
        if (lowerLabel.startsWith("debug-")) {
            action = lowerLabel.substring("debug-".length());
            effectiveArgs = args;
        } else if (args.length > 0) {
            action = args[0].toLowerCase(Locale.US);
            effectiveArgs = Arrays.copyOfRange(args, 1, args.length);
        } else {
            action = "help";
            effectiveArgs = new String[0];
        }

        switch (action) {
            case "fingerprint", "fp" -> executeFingerprint();
            case "json-pattern", "pattern", "jp" -> executeJsonPattern(effectiveArgs);
            case "json-near", "near", "jnear" -> executeJsonNear(effectiveArgs);
            case "entities", "ents" -> executeEntities(effectiveArgs);
            case "extra-model", "model" -> executeModelExtra(effectiveArgs);
            case "extra-hud", "hud" -> executeHudExtra(effectiveArgs);
            case "recoil-factor", "recoil" -> executeRecoilFactor(effectiveArgs);
            case "json-passengers", "passengers", "passenger", "json-pass", "pass" -> executeJsonPassengers();
            case "multipoints", "points", "multi" -> executeMultipoints(effectiveArgs);
            default -> showHelp();
        }
    }

    private void executeFingerprint() {
        Box area = new Box(mc.player.getBlockPos()).expand(5);
        List<DisplayEntity.ItemDisplayEntity> displays = mc.world.getNonSpectatingEntities(DisplayEntity.ItemDisplayEntity.class, area);
        if (displays == null || displays.isEmpty()) {
            logDirect("No display entities found nearby", Formatting.RED);
            return;
        }

        mc.player.sendMessage(Text.of(" ====== START ======= "), false);

        for (DisplayEntity.ItemDisplayEntity display : displays) {
            if (display == null) continue;

            if (mc.player.getPassengerList().contains(display)) continue;

            String fingerprint = ItemDetector.getFingerprint(display, false);
            String shapeFingerprint = ItemDetector.getFingerprint(display, true);

            if (fingerprint == null || shapeFingerprint == null) continue;

            mc.player.sendMessage(Text.of("Fingeprints: Default: " + fingerprint + " / Shape: " + shapeFingerprint), false);
        }

        mc.player.sendMessage(Text.of(" ====== END ======= "), false);
    }

    private void executeJsonPattern(String[] args) {
        if (args.length > 0) {
            String pattern = String.join(" ", args).trim();
            if (pattern.equalsIgnoreCase("clear") || pattern.equalsIgnoreCase("off") || pattern.equalsIgnoreCase("reset")) {
                CMDebugger.setDebugJsonPattern(null);
                mc.player.sendMessage(Text.of("JSON pattern debugger disabled"), false);
            } else {
                CMDebugger.setDebugJsonPattern(pattern);
                mc.player.sendMessage(Text.of("JSON pattern debugger set: " + CMDebugger.getDebugJsonPattern()), false);
            }
        } else {
            if (CMDebugger.getDebugJsonPattern() != null) {
                CMDebugger.setDebugJsonPattern(null);
                mc.player.sendMessage(Text.of("JSON pattern debugger disabled"), false);
            } else {
                String prefix = CommandManager.getInstance().getPrefix();
                logDirect("Usage: " + prefix + "debug json-pattern <pattern|clear>", Formatting.RED);
            }
        }
    }

    private void executeJsonNear(String[] args) {
        double distance = 2.0;
        if (args.length > 0) {
            try {
                distance = Double.parseDouble(args[0]);
            } catch (NumberFormatException e) {
                logDirect("Invalid distance!", Formatting.RED);
                return;
            }
        }

        Box area = new Box(mc.player.getBlockPos()).expand(distance);
        List<DisplayEntity.ItemDisplayEntity> displays = mc.world.getNonSpectatingEntities(
                DisplayEntity.ItemDisplayEntity.class, area
        );

        if (displays == null || displays.isEmpty()) {
            logDirect("No display entities found nearby", Formatting.RED);
            return;
        }

        int i = 0;

        for (DisplayEntity.ItemDisplayEntity display : displays) {
            if (display == null || mc.player.getPassengerList().contains(display)) continue;

            i++;
            debugDisplayModel(i, display);
        }
    }

    private void executeEntities(String[] args) {
        Iterable<Entity> entities;
        if (args.length > 0) {
            double distance;
            try {
                distance = Double.parseDouble(args[0]);
            } catch (NumberFormatException e) {
                logDirect("Invalid distance!", Formatting.RED);
                return;
            }
            Box area = new Box(mc.player.getBlockPos()).expand(distance);
            entities = mc.world.getOtherEntities(mc.player, area);
        } else {
            entities = mc.world.getEntities();
        }

        int i = 0;
        for (Entity entity : entities) {
            if (entity == null || entity == mc.player || mc.player.getPassengerList().contains(entity)) continue;
            i++;
            String typeId = String.valueOf(EntityType.getId(entity.getType()));
            String className = entity.getClass().getSimpleName();
            double dist = mc.player.distanceTo(entity);
            logDirect(String.format(Locale.US, "%d: %s (%s) [%.2fm]", i, typeId, className, dist));
        }

        if (i == 0) {
            logDirect("No entities found nearby", Formatting.RED);
        }
    }

    private void executeJsonPassengers() {
        int i = 0;

        for (Entity entity : mc.player.getPassengerList()) {
            if (!(entity instanceof DisplayEntity.ItemDisplayEntity display)) continue;

            i++;
            debugDisplayModel(i, display);
        }

        if (i == 0) {
            logDirect("No passenger display entities found", Formatting.RED);
        }
    }

    private void debugDisplayModel(int index, DisplayEntity.ItemDisplayEntity display) {
        ItemStack stack = display.getItemStack();

        String modelId = ModelUtil.getModelIdFromNbt(stack, mc.player.getRegistryManager());
        if (modelId == null) {
            mc.player.sendMessage(Text.of(index + ": modelId null | item=" + stack.getItem() + " | components=" + stack.getComponents()), false);
            return;
        }

        String modelJson = ModelUtil.findHashedModel(modelId);
        if (modelJson == null) {
            mc.player.sendMessage(Text.of(index + ": modelJson null (modelId='" + modelId + "')"), false);
            return;
        }

        mc.player.sendMessage(Text.of(index + ": '" + modelId + "' - " + modelJson), false);
    }

    private void executeMultipoints(String[] args) {
        if (args.length > 0) {
            if (args[0].equalsIgnoreCase("on") || args[0].equalsIgnoreCase("true")) {
                CMDebugger.setShowMultipoints(true);
            } else if (args[0].equalsIgnoreCase("off") || args[0].equalsIgnoreCase("false")) {
                CMDebugger.setShowMultipoints(false);
            } else {
                CMDebugger.setShowMultipoints(!CMDebugger.isShowMultipoints());
            }
        } else {
            CMDebugger.setShowMultipoints(!CMDebugger.isShowMultipoints());
        }

        mc.player.sendMessage(Text.of("Multipoints debugger: " + (CMDebugger.isShowMultipoints() ? "enabled" : "disabled")), false);
    }

    private void executeModelExtra(String[] args) {
        if (args.length > 0) {
            if (args[0].equalsIgnoreCase("on") || args[0].equalsIgnoreCase("true")) {
                ModelExtraDebugger.setActive(true);
            } else if (args[0].equalsIgnoreCase("off") || args[0].equalsIgnoreCase("false")) {
                ModelExtraDebugger.setActive(false);
            } else {
                ModelExtraDebugger.setActive(!ModelExtraDebugger.isActive());
            }
        } else {
            ModelExtraDebugger.setActive(!ModelExtraDebugger.isActive());
        }

        mc.player.sendMessage(Text.of("ModelExtra debugger: " + (ModelExtraDebugger.isActive() ? "enabled" : "disabled")), false);
    }

    private void executeHudExtra(String[] args) {
        if (args.length > 0) {
            String sub = args[0].toLowerCase(Locale.US);
            if (sub.equals("on") || sub.equals("true")) {
                HudExtraDebugger.setActive(true);
                mc.player.sendMessage(Text.of("HudExtra debugger: enabled"), false);
            } else if (sub.equals("off") || sub.equals("false")) {
                HudExtraDebugger.setActive(false);
                mc.player.sendMessage(Text.of("HudExtra debugger: disabled"), false);
            } else if (sub.equals("dump")) {
                boolean all = args.length > 1 && args[1].equalsIgnoreCase("all");
                HudExtraDebugger.getInstance().dumpAllToChat(all);
            } else if (sub.equals("tab")) {
                HudExtraDebugger.getInstance().dumpTabToChat();
            } else if (sub.equals("capture")) {
                HudExtraDebugger.getInstance().dumpCaptureToChat();
            } else {
                HudExtraDebugger.getInstance().inspectById(args[0]);
            }
            return;
        }

        HudExtraDebugger.setActive(!HudExtraDebugger.isActive());
        mc.player.sendMessage(Text.of("HudExtra debugger: " + (HudExtraDebugger.isActive() ? "enabled" : "disabled")), false);
    }

    private void executeRecoilFactor(String[] args) {
        if (args.length > 0) {
            try {
                float sub = Float.parseFloat(args[0].toLowerCase(Locale.US));
                RECOIL_FACTOR = sub < 0 ? Integer.MIN_VALUE : sub;

                mc.player.sendMessage(Text.of("Recoil factor set to: " + RECOIL_FACTOR + "f"), false);
            } catch (NumberFormatException ex) {
                logDirect("Type number!", Formatting.RED);
            }
        } else {
            RECOIL_FACTOR = Integer.MIN_VALUE;
            logDirect("Recoil factor reset");
        }
    }

    private void showHelp() {
        String prefix = CommandManager.getInstance().getPrefix();
        logDirectRaw(Text.literal(getLine()));
        logDirect("§f§lDEBUGGER COMMANDS");
        logDirectRaw(Text.literal(getLine()));
        logDirect("§7> " + prefix + "debug fingerprint §8- §fDump display entity fingerprints");
        logDirect("§7> " + prefix + "debug json-pattern <pattern|clear> §8- §fHighlight hitboxes by pattern");
        logDirect("§7> " + prefix + "debug json-near [blocks] §8- §fInspect nearby display entities");
        logDirect("§7> " + prefix + "debug entities [blocks] §8- §fList nearby entity types");
        logDirect("§7> " + prefix + "debug extra-model [on|off] §8- §fHighlight & raycast ItemDisplay models");
        logDirect("§7> " + prefix + "debug extra-hud [on|off|dump|<id>] §8- §fInspect & decode custom HUD glyphs");
        logDirect("§7> " + prefix + "debug json-passengers §8- §fInspect passenger display entities");
        logDirect("§7> " + prefix + "debug multipoints [on|off] §8- §fToggle multipoints render");
        logDirectRaw(Text.literal(getLine()));
    }

    @Override
    public Stream<String> tabComplete(String label, String[] args) {
        if (args.length == 1) {
            return new TabCompleteHelper()
                    .append("fingerprint", "json-pattern", "json-near", "entities", "extra-model", "extra-hud", "recoil-factor", "json-passengers", "multipoints")
                    .sortAlphabetically()
                    .filterPrefix(args[0])
                    .stream();
        }

        if (args.length == 2) {
            String action = args[0].toLowerCase(Locale.US);
            switch (action) {
                case "json-pattern", "pattern", "jp" -> {
                    return new TabCompleteHelper()
                            .append("clear", "off", "reset")
                            .sortAlphabetically()
                            .filterPrefix(args[1])
                            .stream();
                }
                case "json-near", "near", "jnear", "entities", "ents" -> {
                    return new TabCompleteHelper()
                            .append("2", "5", "10", "15")
                            .filterPrefix(args[1])
                            .stream();
                }
                case "multipoints", "points", "multi", "extra-model", "model" -> {
                    return new TabCompleteHelper()
                            .append("on", "off")
                            .sortAlphabetically()
                            .filterPrefix(args[1])
                            .stream();
                }
                case "extra-hud", "hud" -> {
                    return new TabCompleteHelper()
                            .append("on", "off", "dump", "tab", "capture")
                            .sortAlphabetically()
                            .filterPrefix(args[1])
                            .stream();
                }
            }
        }

        return Stream.empty();
    }

    @Override
    public String getShortDesc() {
        return "CMDebugger utilities";
    }

    @Override
    public List<String> getLongDesc() {
        return Arrays.asList(
                "Commands for countermine debugging",
                "Usage:",
                "> debug fingerprint - Dump display entity fingerprints",
                "> debug json-pattern <pattern|clear> - Highlight hitboxes by pattern",
                "> debug json-near [blocks] - Inspect nearby display entities",
                "> debug entities [blocks] - List nearby entity types",
                "> debug extra-model [on|off] - Highlight & raycast ItemDisplay models",
                "> debug extra-hud [on|off|dump|<id>] - Inspect & decode custom HUD glyphs",
                "> debug recoil-factor <number> - Set recoil factor",
                "> debug json-passengers - Inspect passenger display entities",
                "> debug multipoints [on|off] - Toggle multipoints render"
        );
    }
}
