package ezdlc.util.config.impl.drag;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import ezdlc.Initialization;
import ezdlc.client.draggables.HudElement;
import ezdlc.client.draggables.HudManager;
import ezdlc.util.config.impl.consolelogger.Logger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

public class DragConfig {
    private static DragConfig instance;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private final Path configPath;

    private DragConfig() {
        Path configDir = Paths.get("EZDLC", "configs");
        try {
            Files.createDirectories(configDir);
        } catch (IOException ignored) {}
        configPath = configDir.resolve("draggables.json");
    }

    public static DragConfig getInstance() {
        if (instance == null) {
            instance = new DragConfig();
        }
        return instance;
    }

    public void save() {
        try {
            HudManager hudManager = getHudManager();
            if (hudManager == null || !hudManager.isInitialized()) return;

            JsonObject root = new JsonObject();
            int currentW = 0;
            int currentH = 0;
            var window = net.minecraft.client.MinecraftClient.getInstance().getWindow();
            if (window != null && window.getScaledWidth() > 0 && window.getScaledHeight() > 0) {
                currentW = window.getScaledWidth();
                currentH = window.getScaledHeight();
            } else if (hudManager.getLastScaledWidth() > 0 && hudManager.getLastScaledHeight() > 0) {
                currentW = hudManager.getLastScaledWidth();
                currentH = hudManager.getLastScaledHeight();
            }

            if (currentW > 0 && currentH > 0) {
                JsonObject screenJson = new JsonObject();
                screenJson.addProperty("width", currentW);
                screenJson.addProperty("height", currentH);
                root.add("_screen", screenJson);
            }

            for (HudElement element : hudManager.getElements()) {
                JsonObject elementJson = new JsonObject();
                elementJson.addProperty("x", element.getX());
                elementJson.addProperty("y", element.getY());
                elementJson.addProperty("width", element.getWidth());
                elementJson.addProperty("height", element.getHeight());
                root.add(element.getName(), elementJson);
            }

            Files.writeString(configPath, gson.toJson(root), StandardCharsets.UTF_8);
            Logger.success("DragConfig: draggables.json saved successfully!");
        } catch (IOException e) {
            Logger.error("DragConfig: Save failed! " + e.getMessage());
        }
    }

    public void load() {
        try {
            if (!Files.exists(configPath)) {
                Logger.info("DragConfig: No config file found, using defaults.");
                return;
            }

            HudManager hudManager = getHudManager();
            if (hudManager == null) {
                Logger.error("DragConfig: HudManager is null, cannot load.");
                return;
            }

            String json = Files.readString(configPath, StandardCharsets.UTF_8);
            if (json == null || json.trim().isEmpty()) {
                Logger.error("DragConfig: Config file is empty.");
                return;
            }

            JsonObject root = JsonParser.parseString(json).getAsJsonObject();

            int savedW = -1;
            int savedH = -1;
            if (root.has("_screen")) {
                JsonObject screenJson = root.getAsJsonObject("_screen");
                if (screenJson.has("width")) savedW = screenJson.get("width").getAsInt();
                if (screenJson.has("height")) savedH = screenJson.get("height").getAsInt();
            }

            for (HudElement element : hudManager.getElements()) {
                if (root.has(element.getName())) {
                    JsonObject elementJson = root.getAsJsonObject(element.getName());
                    if (elementJson.has("x")) {
                        element.setX(elementJson.get("x").getAsInt());
                    }
                    if (elementJson.has("y")) {
                        element.setY(elementJson.get("y").getAsInt());
                    }
                    if (elementJson.has("width")) {
                        element.setWidth(elementJson.get("width").getAsInt());
                    }
                    if (elementJson.has("height")) {
                        element.setHeight(elementJson.get("height").getAsInt());
                    }
                }
            }

            if (savedW > 0 && savedH > 0) {
                hudManager.setLastScaledWidth(savedW);
                hudManager.setLastScaledHeight(savedH);
            }

            Logger.success("DragConfig: draggables.json loaded successfully!");
        } catch (Exception e) {
            Logger.error("DragConfig: Load failed! " + e.getMessage());
        }
    }

    private HudManager getHudManager() {
        if (Initialization.getInstance() == null) return null;
        if (Initialization.getInstance().getManager() == null) return null;
        return Initialization.getInstance().getManager().getHudManager();
    }
}