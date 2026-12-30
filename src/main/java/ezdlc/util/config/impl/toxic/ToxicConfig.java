package ezdlc.util.config.impl.toxic;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import ezdlc.util.config.impl.consolelogger.Logger;
import ezdlc.util.repository.toxic.ToxicUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

public class ToxicConfig {
    private static ToxicConfig instance;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private final Path configPath;

    private ToxicConfig() {
        Path configDir = Paths.get("EZDLC", "configs");
        try {
            Files.createDirectories(configDir);
        } catch (IOException ignored) {}
        configPath = configDir.resolve("toxic.json");
    }

    public static ToxicConfig getInstance() {
        if (instance == null) {
            instance = new ToxicConfig();
        }
        return instance;
    }

    public void save() {
        try {
            JsonArray array = new JsonArray();
            for (String name : ToxicUtils.getTargetNames()) {
                array.add(name);
            }
            Files.writeString(configPath, gson.toJson(array), StandardCharsets.UTF_8);
        } catch (IOException e) {
            Logger.error("ToxicConfig: Save failed! " + e.getMessage());
        }
    }

    public void load() {
        try {
            if (!Files.exists(configPath)) {
                return;
            }
            String json = Files.readString(configPath, StandardCharsets.UTF_8);
            JsonArray array = JsonParser.parseString(json).getAsJsonArray();
            List<String> names = new ArrayList<>();
            array.forEach(element -> names.add(element.getAsString()));
            ToxicUtils.setTargets(names);
            Logger.success("ToxicConfig: toxic.json loaded successfully!");
        } catch (Exception e) {
            Logger.error("ToxicConfig: Load failed! " + e.getMessage());
        }
    }
}
