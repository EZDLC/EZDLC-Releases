package ezdlc.util.config.impl.theme;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import ezdlc.util.config.impl.consolelogger.Logger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

public class ThemeConfig {
    private static ThemeConfig instance;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private final Path configPath;

    private int selectedPreset = 0;
    private boolean rainbow = false;
    private float rainbowSpeed = 0.18f;
    private float saturation = 0.85f;
    private float customR = 0, customG = 95, customB = 230;
    private float customR2 = 0, customG2 = 195, customB2 = 235;
    private boolean customGradient = true;
    private float gradientSpeed = 1.0f;
    private float glassFrost = 0.35f;
    private float glassWhiteness = 0.16f;
    private float hudWhiteness = 0.13f;
    private float glassConvexity = 0.12f;

    private ThemeConfig() {
        Path configDir = Paths.get("EZDLC", "configs");
        try {
            Files.createDirectories(configDir);
        } catch (IOException ignored) {}
        configPath = configDir.resolve("Theme.json");
        load();
    }

    public static ThemeConfig getInstance() {
        if (instance == null) {
            instance = new ThemeConfig();
        }
        return instance;
    }

    public int getSelectedPreset() { return selectedPreset; }
    public boolean isRainbow() { return rainbow; }
    public float getRainbowSpeed() { return rainbowSpeed; }
    public float getSaturation() { return saturation; }
    public float getCustomR() { return customR; }
    public float getCustomG() { return customG; }
    public float getCustomB() { return customB; }
    public float getCustomR2() { return customR2; }
    public float getCustomG2() { return customG2; }
    public float getCustomB2() { return customB2; }
    public boolean isCustomGradient() { return customGradient; }
    public float getGradientSpeed() { return gradientSpeed; }
    public void setGradientSpeed(float gradientSpeed) { this.gradientSpeed = gradientSpeed; }
    public float getGlassFrost() { return glassFrost; }
    public float getGlassWhiteness() { return glassWhiteness; }
    public float getHudWhiteness() { return hudWhiteness; }
    public float getGlassConvexity() { return glassConvexity; }

    public void set(int selectedPreset, boolean rainbow, float rainbowSpeed, float saturation,
                    float customR, float customG, float customB,
                    float customR2, float customG2, float customB2, boolean customGradient) {
        this.selectedPreset = selectedPreset;
        this.rainbow = rainbow;
        this.rainbowSpeed = rainbowSpeed;
        this.saturation = saturation;
        this.customR = customR;
        this.customG = customG;
        this.customB = customB;
        this.customR2 = customR2;
        this.customG2 = customG2;
        this.customB2 = customB2;
        this.customGradient = customGradient;
    }

    public void set(int selectedPreset, boolean rainbow, float rainbowSpeed, float saturation,
                    float customR, float customG, float customB) {
        set(selectedPreset, rainbow, rainbowSpeed, saturation, customR, customG, customB, customR2, customG2, customB2, customGradient);
    }

    public void setGlass(float glassFrost, float glassWhiteness,
                         float hudWhiteness, float glassConvexity) {
        this.glassFrost = glassFrost;
        this.glassWhiteness = glassWhiteness;
        this.hudWhiteness = hudWhiteness;
        this.glassConvexity = glassConvexity;
    }

    public void save() {
        try {
            JsonObject obj = new JsonObject();
            obj.addProperty("selectedPreset", selectedPreset);
            obj.addProperty("rainbow", rainbow);
            obj.addProperty("rainbowSpeed", rainbowSpeed);
            obj.addProperty("saturation", saturation);
            obj.addProperty("customR", customR);
            obj.addProperty("customG", customG);
            obj.addProperty("customB", customB);
            obj.addProperty("customR2", customR2);
            obj.addProperty("customG2", customG2);
            obj.addProperty("customB2", customB2);
            obj.addProperty("customGradient", customGradient);
            obj.addProperty("gradientSpeed", gradientSpeed);
            obj.addProperty("glassFrost", glassFrost);
            obj.addProperty("glassWhiteness", glassWhiteness);
            obj.addProperty("hudWhiteness", hudWhiteness);
            obj.addProperty("glassConvexity", glassConvexity);
            Files.writeString(configPath, gson.toJson(obj), StandardCharsets.UTF_8);
        } catch (IOException e) {
            Logger.error("ThemeConfig: Save failed! " + e.getMessage());
        }
    }

    public void load() {
        try {
            if (!Files.exists(configPath)) {
                return;
            }
            String json = Files.readString(configPath, StandardCharsets.UTF_8);
            JsonObject obj = JsonParser.parseString(json).getAsJsonObject();
            if (obj.has("selectedPreset")) selectedPreset = obj.get("selectedPreset").getAsInt();
            if (obj.has("rainbow")) rainbow = obj.get("rainbow").getAsBoolean();
            if (obj.has("rainbowSpeed")) rainbowSpeed = obj.get("rainbowSpeed").getAsFloat();
            if (obj.has("saturation")) saturation = obj.get("saturation").getAsFloat();
            if (obj.has("customR")) customR = obj.get("customR").getAsFloat();
            if (obj.has("customG")) customG = obj.get("customG").getAsFloat();
            if (obj.has("customB")) customB = obj.get("customB").getAsFloat();
            if (obj.has("customR2")) customR2 = obj.get("customR2").getAsFloat();
            if (obj.has("customG2")) customG2 = obj.get("customG2").getAsFloat();
            if (obj.has("customB2")) customB2 = obj.get("customB2").getAsFloat();
            if (obj.has("customGradient")) customGradient = obj.get("customGradient").getAsBoolean();
            if (obj.has("gradientSpeed")) gradientSpeed = obj.get("gradientSpeed").getAsFloat();
            if (obj.has("glassFrost")) glassFrost = obj.get("glassFrost").getAsFloat();
            if (obj.has("glassWhiteness")) glassWhiteness = obj.get("glassWhiteness").getAsFloat();
            if (obj.has("hudWhiteness")) hudWhiteness = obj.get("hudWhiteness").getAsFloat();
            if (obj.has("glassConvexity")) glassConvexity = obj.get("glassConvexity").getAsFloat();
            Logger.success("ThemeConfig: Theme.json loaded successfully!");
        } catch (Exception e) {
            Logger.error("ThemeConfig: Load failed! " + e.getMessage());
        }
    }
}
