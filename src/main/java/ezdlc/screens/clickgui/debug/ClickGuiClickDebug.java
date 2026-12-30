package ezdlc.screens.clickgui.debug;

import net.minecraft.client.MinecraftClient;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

public final class ClickGuiClickDebug {
    public static boolean ENABLED = false;

    private ClickGuiClickDebug() {
    }

    public static void log(String message) {
        if (!ENABLED) return;
        String line = "[ClickGuiDbg] " + message;
        System.out.println(line);
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc == null || mc.runDirectory == null) return;
            Path logFile = mc.runDirectory.toPath().resolve("logs/clickgui-click-debug.log");
            Files.writeString(logFile, line + System.lineSeparator(),
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (Exception ignored) {
        }
    }
}
