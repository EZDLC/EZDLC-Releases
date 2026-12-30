package ezdlc.util.config.impl;

import com.google.gson.*;
import ezdlc.Initialization;
import ezdlc.modules.module.ModuleRepository;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.setting.Setting;
import ezdlc.modules.module.setting.implement.*;
import ezdlc.util.config.impl.consolelogger.Logger;

import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public class ConfigSerializer {

    private static final Gson GSON = new GsonBuilder()
            .setPrettyPrinting()
            .disableHtmlEscaping()
            .create();

    private JsonObject defaultModulesSnapshot;

    public void captureDefaults() {
        if (defaultModulesSnapshot != null) {
            return;
        }
        ModuleRepository repository = getModuleRepository();
        if (repository == null) {
            return;
        }
        JsonObject snapshot = new JsonObject();
        for (ModuleStructure module : repository.modules()) {
            snapshot.add(module.getName(), serializeModule(module));
        }
        defaultModulesSnapshot = snapshot;
    }

    public String serialize() {
        JsonObject root = new JsonObject();
        JsonObject modulesJson = new JsonObject();

        ModuleRepository repository = getModuleRepository();
        if (repository != null) {
            for (ModuleStructure module : repository.modules()) {
                JsonObject moduleJson = serializeModule(module);
                modulesJson.add(module.getName(), moduleJson);
            }
        }

        root.add("modules", modulesJson);
        root.addProperty("version", "1.0");
        root.addProperty("timestamp", System.currentTimeMillis());
        root.addProperty("client", "EZDLC");

        return GSON.toJson(root);
    }

    private JsonObject serializeModule(ModuleStructure module) {
        JsonObject moduleJson = new JsonObject();
        moduleJson.addProperty("enabled", module.isState());
        moduleJson.addProperty("key", module.getKey());
        moduleJson.addProperty("type", module.getType());
        moduleJson.addProperty("holdMode", module.isHoldMode());
        moduleJson.addProperty("favorite", module.isFavorite());
        moduleJson.addProperty("bindVisible", module.isBindVisible());

        JsonObject settingsJson = new JsonObject();
        for (Setting setting : module.settings()) {
            if (!setting.isSaveable() || isExcludedFromConfig(setting)) {
                continue;
            }
            JsonElement element = serializeSetting(setting);
            if (element != null) {
                settingsJson.add(setting.getName(), element);
            }
        }
        moduleJson.add("settings", settingsJson);

        return moduleJson;
    }

    private boolean isExcludedFromConfig(Setting setting) {
        if (setting == null || setting.getName() == null) return false;
        String name = setting.getName().toLowerCase();
        return name.contains("safe mode") || name.contains("safemod");
    }

    private JsonElement serializeSetting(Setting setting) {
        if (setting instanceof SeparatorSetting || !setting.isSaveable() || isExcludedFromConfig(setting)) {
            return null;
        }
        if (setting instanceof BooleanSetting boolSetting) {
            if (boolSetting.getKey() == GLFW.GLFW_KEY_UNKNOWN && !boolSetting.isHoldMode() && boolSetting.isBindVisible()) {
                return new JsonPrimitive(boolSetting.isValue());
            }
            JsonObject obj = new JsonObject();
            obj.addProperty("value", boolSetting.isValue());
            obj.addProperty("key", boolSetting.getKey());
            obj.addProperty("type", boolSetting.getType());
            obj.addProperty("holdMode", boolSetting.isHoldMode());
            obj.addProperty("bindVisible", boolSetting.isBindVisible());
            return obj;
        }
        if (setting instanceof SliderSettings sliderSetting) {
            if (sliderSetting.getKey() == GLFW.GLFW_KEY_UNKNOWN && !sliderSetting.isHoldMode() && sliderSetting.isBindVisible()) {
                return new JsonPrimitive(sliderSetting.getBaseValue());
            }
            JsonObject obj = new JsonObject();
            obj.addProperty("value", sliderSetting.getBaseValue());
            obj.addProperty("key", sliderSetting.getKey());
            obj.addProperty("type", sliderSetting.getType());
            obj.addProperty("holdMode", sliderSetting.isHoldMode());
            obj.addProperty("bindValue", sliderSetting.getBindValue());
            obj.addProperty("bindVisible", sliderSetting.isBindVisible());
            return obj;
        }
        if (setting instanceof RangeSetting rangeSetting) {
            JsonObject bindJson = new JsonObject();
            bindJson.addProperty("min", rangeSetting.getBaseMin());
            bindJson.addProperty("max", rangeSetting.getBaseMax());
            if (rangeSetting.getKey() != GLFW.GLFW_KEY_UNKNOWN || rangeSetting.isHoldMode() || !rangeSetting.isBindVisible()) {
                bindJson.addProperty("key", rangeSetting.getKey());
                bindJson.addProperty("type", rangeSetting.getType());
                bindJson.addProperty("holdMode", rangeSetting.isHoldMode());
                bindJson.addProperty("bindMin", rangeSetting.getBindMin());
                bindJson.addProperty("bindMax", rangeSetting.getBindMax());
                bindJson.addProperty("bindVisible", rangeSetting.isBindVisible());
            }
            return bindJson;
        }
        if (setting instanceof BindSetting bindSetting) {
            JsonObject bindJson = new JsonObject();
            bindJson.addProperty("key", bindSetting.getKey());
            bindJson.addProperty("type", bindSetting.getType());
            bindJson.addProperty("holdMode", bindSetting.isHoldMode());
            bindJson.addProperty("bindVisible", bindSetting.isBindVisible());
            return bindJson;
        }
        if (setting instanceof TextSetting textSetting) {
            return new JsonPrimitive(textSetting.getText() != null ? textSetting.getText() : "");
        }
        if (setting instanceof SelectSetting selectSetting) {
            if (selectSetting.getKey() == GLFW.GLFW_KEY_UNKNOWN && !selectSetting.isHoldMode() && selectSetting.isBindVisible()) {
                return new JsonPrimitive(selectSetting.getBaseSelected());
            }
            JsonObject obj = new JsonObject();
            obj.addProperty("selected", selectSetting.getBaseSelected());
            obj.addProperty("key", selectSetting.getKey());
            obj.addProperty("type", selectSetting.getType());
            obj.addProperty("holdMode", selectSetting.isHoldMode());
            obj.addProperty("bindVisible", selectSetting.isBindVisible());
            if (selectSetting.getBindSelected() != null) {
                obj.addProperty("bindSelected", selectSetting.getBindSelected());
            }
            return obj;
        }
        if (setting instanceof ColorSetting colorSetting) {
            JsonObject colorJson = new JsonObject();
            colorJson.addProperty("clientColor", colorSetting.isClientColor());
            colorJson.addProperty("hue", colorSetting.getHue());
            colorJson.addProperty("saturation", colorSetting.getSaturation());
            colorJson.addProperty("brightness", colorSetting.getBrightness());
            colorJson.addProperty("alpha", colorSetting.getAlpha());
            colorJson.addProperty("rainbow", colorSetting.isRainbow());
            colorJson.addProperty("rainbowSpeed", colorSetting.getRainbowSpeed());
            return colorJson;
        }
        if (setting instanceof MultiSelectSetting multiSetting) {
            JsonArray array = new JsonArray();
            for (String value : multiSetting.getBaseSelected()) {
                array.add(value);
            }
            if (multiSetting.getKey() == GLFW.GLFW_KEY_UNKNOWN && !multiSetting.isHoldMode() && multiSetting.isBindVisible()) {
                return array;
            }
            JsonObject obj = new JsonObject();
            obj.add("selected", array);
            obj.addProperty("key", multiSetting.getKey());
            obj.addProperty("type", multiSetting.getType());
            obj.addProperty("holdMode", multiSetting.isHoldMode());
            obj.addProperty("bindVisible", multiSetting.isBindVisible());
            JsonArray bindArr = new JsonArray();
            for (String value : multiSetting.getBindSelected()) {
                bindArr.add(value);
            }
            obj.add("bindSelected", bindArr);
            return obj;
        }
        if (setting instanceof GroupSetting groupSetting) {
            JsonObject groupJson = new JsonObject();
            groupJson.addProperty("value", groupSetting.isValue());
            JsonObject subSettingsJson = new JsonObject();
            for (Setting subSetting : groupSetting.getSubSettings()) {
                if (!subSetting.isSaveable() || isExcludedFromConfig(subSetting)) {
                    continue;
                }
                JsonElement element = serializeSetting(subSetting);
                if (element != null) {
                    subSettingsJson.add(subSetting.getName(), element);
                }
            }
            groupJson.add("subSettings", subSettingsJson);
            return groupJson;
        }
        return null;
    }

    public boolean deserialize(String json) {
        try {
            captureDefaults();
            JsonElement parsed = JsonParser.parseString(json);
            if (!parsed.isJsonObject()) {
                Logger.error("AutoConfiguration: Root JSON is not an object!");
                return false;
            }
            JsonObject root = parsed.getAsJsonObject();
            if (!root.has("modules") || !root.get("modules").isJsonObject()) {
                Logger.error("AutoConfiguration: Missing modules object!");
                return false;
            }

            JsonObject modulesJson = root.getAsJsonObject("modules");
            ModuleRepository repository = getModuleRepository();
            if (repository != null) {
                for (ModuleStructure module : repository.modules()) {
                    JsonObject defaultModuleJson = defaultModulesSnapshot != null
                            && defaultModulesSnapshot.has(module.getName())
                            && defaultModulesSnapshot.get(module.getName()).isJsonObject()
                            ? defaultModulesSnapshot.getAsJsonObject(module.getName())
                            : null;
                    if (modulesJson.has(module.getName()) && modulesJson.get(module.getName()).isJsonObject()) {
                        deserializeModule(module, modulesJson.getAsJsonObject(module.getName()), defaultModuleJson);
                    } else if (defaultModuleJson != null && !"DiscordRPC".equals(module.getName())) {
                        deserializeModule(module, defaultModuleJson, defaultModuleJson);
                    }
                }
            }
            return true;
        } catch (Exception e) {
            Logger.error("AutoConfiguration: JSON parse error! " + e.getMessage());
            return false;
        }
    }

    private void deserializeModule(ModuleStructure module, JsonObject moduleJson, JsonObject defaultModuleJson) {
        boolean enabled = moduleJson.has("enabled")
                ? moduleJson.get("enabled").getAsBoolean()
                : defaultModuleJson != null && defaultModuleJson.has("enabled") && defaultModuleJson.get("enabled").getAsBoolean();
        module.setState(enabled, true);

        module.setKey(moduleJson.has("key") ? moduleJson.get("key").getAsInt() : GLFW.GLFW_KEY_UNKNOWN);
        module.setType(moduleJson.has("type") ? moduleJson.get("type").getAsInt() : 1);
        module.setHoldMode(moduleJson.has("holdMode") && moduleJson.get("holdMode").getAsBoolean());
        module.setFavorite(moduleJson.has("favorite") && moduleJson.get("favorite").getAsBoolean());
        module.setBindVisible(!moduleJson.has("bindVisible") || moduleJson.get("bindVisible").getAsBoolean());

        JsonObject settingsJson = moduleJson.has("settings") && moduleJson.get("settings").isJsonObject()
                ? moduleJson.getAsJsonObject("settings")
                : null;
        JsonObject defaultSettingsJson = defaultModuleJson != null
                && defaultModuleJson.has("settings")
                && defaultModuleJson.get("settings").isJsonObject()
                ? defaultModuleJson.getAsJsonObject("settings")
                : null;

        for (Setting setting : module.settings()) {
            if (!setting.isSaveable() || isExcludedFromConfig(setting)) {
                continue;
            }
            String key = setting.getName();
            if (settingsJson != null && !settingsJson.has(key) && "UI Size".equals(key) && settingsJson.has("Menu Size")) {
                key = "Menu Size";
            }
            if (settingsJson != null && settingsJson.has(key)) {
                JsonElement defaultEl = defaultSettingsJson != null ? defaultSettingsJson.get(setting.getName()) : null;
                deserializeSetting(setting, settingsJson.get(key), defaultEl);
            } else if (defaultSettingsJson != null && defaultSettingsJson.has(setting.getName())) {
                JsonElement defaultEl = defaultSettingsJson.get(setting.getName());
                deserializeSetting(setting, defaultEl, defaultEl);
            }
        }
    }

    private void deserializeSetting(Setting setting, JsonElement element, JsonElement defaultElement) {
        try {
            if (setting instanceof SeparatorSetting || !setting.isSaveable() || isExcludedFromConfig(setting)) {
                return;
            }

            if (setting instanceof BooleanSetting boolSetting) {
                boolSetting.setKey(GLFW.GLFW_KEY_UNKNOWN);
                boolSetting.setType(1);
                boolSetting.setHoldMode(false);
                boolSetting.setBindVisible(true);
                if (element.isJsonObject()) {
                    JsonObject obj = element.getAsJsonObject();
                    if (obj.has("value")) boolSetting.setValue(obj.get("value").getAsBoolean());
                    if (obj.has("key")) boolSetting.setKey(obj.get("key").getAsInt());
                    if (obj.has("type")) boolSetting.setType(obj.get("type").getAsInt());
                    if (obj.has("holdMode")) boolSetting.setHoldMode(obj.get("holdMode").getAsBoolean());
                    if (obj.has("bindVisible")) boolSetting.setBindVisible(obj.get("bindVisible").getAsBoolean());
                } else {
                    boolSetting.setValue(element.getAsBoolean());
                }
            } else if (setting instanceof SliderSettings sliderSetting) {
                sliderSetting.setKey(GLFW.GLFW_KEY_UNKNOWN);
                sliderSetting.setType(1);
                sliderSetting.setHoldMode(false);
                sliderSetting.setBindActive(false);
                sliderSetting.setBindVisible(true);
                if (element.isJsonObject()) {
                    JsonObject obj = element.getAsJsonObject();
                    if (obj.has("value")) {
                        float val = clampSlider(sliderSetting, (float) obj.get("value").getAsDouble(), sliderSetting.getBaseValue());
                        sliderSetting.setValue(val);
                    }
                    if (obj.has("key")) sliderSetting.setKey(obj.get("key").getAsInt());
                    if (obj.has("type")) sliderSetting.setType(obj.get("type").getAsInt());
                    if (obj.has("holdMode")) sliderSetting.setHoldMode(obj.get("holdMode").getAsBoolean());
                    if (obj.has("bindVisible")) sliderSetting.setBindVisible(obj.get("bindVisible").getAsBoolean());
                    if (obj.has("bindValue")) {
                        float bindVal = clampSlider(sliderSetting, (float) obj.get("bindValue").getAsDouble(), sliderSetting.getBaseValue());
                        sliderSetting.setBindValue(bindVal);
                    } else {
                        sliderSetting.setBindValue(sliderSetting.getBaseValue());
                    }
                } else {
                    float val = clampSlider(sliderSetting, (float) element.getAsDouble(), sliderSetting.getBaseValue());
                    sliderSetting.setValue(val);
                    sliderSetting.setBindValue(val);
                }
            } else if (setting instanceof RangeSetting rangeSetting) {
                rangeSetting.setKey(GLFW.GLFW_KEY_UNKNOWN);
                rangeSetting.setType(1);
                rangeSetting.setHoldMode(false);
                rangeSetting.setBindActive(false);
                rangeSetting.setBindVisible(true);
                if (element.isJsonObject()) {
                    JsonObject bindJson = element.getAsJsonObject();
                    if (bindJson.has("min")) {
                        float minVal = bindJson.get("min").getAsFloat();
                        if (Float.isFinite(minVal)) {
                            rangeSetting.setMin(minVal);
                        }
                    }
                    if (bindJson.has("max")) {
                        float maxVal = bindJson.get("max").getAsFloat();
                        if (Float.isFinite(maxVal)) {
                            rangeSetting.setMax(maxVal);
                        }
                    }
                    if (bindJson.has("key")) rangeSetting.setKey(bindJson.get("key").getAsInt());
                    if (bindJson.has("type")) rangeSetting.setType(bindJson.get("type").getAsInt());
                    if (bindJson.has("holdMode")) rangeSetting.setHoldMode(bindJson.get("holdMode").getAsBoolean());
                    if (bindJson.has("bindVisible")) rangeSetting.setBindVisible(bindJson.get("bindVisible").getAsBoolean());
                    if (bindJson.has("bindMin") || bindJson.has("bindMax")) {
                        float bMin = bindJson.has("bindMin") && Float.isFinite(bindJson.get("bindMin").getAsFloat())
                                ? bindJson.get("bindMin").getAsFloat()
                                : rangeSetting.getBaseMin();
                        float bMax = bindJson.has("bindMax") && Float.isFinite(bindJson.get("bindMax").getAsFloat())
                                ? bindJson.get("bindMax").getAsFloat()
                                : rangeSetting.getBaseMax();
                        rangeSetting.setBindValues(bMin, bMax);
                    } else {
                        rangeSetting.setBindValues(rangeSetting.getBaseMin(), rangeSetting.getBaseMax());
                    }
                } else {
                    float value = element.getAsFloat();
                    if (Float.isFinite(value)) {
                        rangeSetting.setMin(value);
                        rangeSetting.setMax(value);
                    }
                    rangeSetting.setBindValues(rangeSetting.getBaseMin(), rangeSetting.getBaseMax());
                }
            } else if (setting instanceof BindSetting bindSetting) {
                bindSetting.setKey(GLFW.GLFW_KEY_UNKNOWN);
                bindSetting.setType(1);
                bindSetting.setHoldMode(false);
                bindSetting.setBindVisible(true);
                if (element.isJsonObject()) {
                    JsonObject bindJson = element.getAsJsonObject();
                    if (bindJson.has("key")) bindSetting.setKey(bindJson.get("key").getAsInt());
                    if (bindJson.has("type")) bindSetting.setType(bindJson.get("type").getAsInt());
                    if (bindJson.has("holdMode")) bindSetting.setHoldMode(bindJson.get("holdMode").getAsBoolean());
                    if (bindJson.has("bindVisible")) bindSetting.setBindVisible(bindJson.get("bindVisible").getAsBoolean());
                } else {
                    bindSetting.setKey(element.getAsInt());
                }
            } else if (setting instanceof TextSetting textSetting) {
                textSetting.setText(element.getAsString());
            } else if (setting instanceof SelectSetting selectSetting) {
                selectSetting.setKey(GLFW.GLFW_KEY_UNKNOWN);
                selectSetting.setType(1);
                selectSetting.setHoldMode(false);
                selectSetting.setBindActive(false);
                selectSetting.setBindVisible(true);
                List<String> validOpts = selectSetting.getList();
                if (element.isJsonObject()) {
                    JsonObject obj = element.getAsJsonObject();
                    if (obj.has("selected")) {
                        String val = obj.get("selected").getAsString();
                        if (validOpts == null || validOpts.contains(val)) {
                            selectSetting.setSelected(val);
                        } else if (defaultElement != null && defaultElement.isJsonPrimitive()) {
                            String defVal = defaultElement.getAsString();
                            if (validOpts.contains(defVal)) selectSetting.setSelected(defVal);
                        }
                    }
                    if (obj.has("key")) selectSetting.setKey(obj.get("key").getAsInt());
                    if (obj.has("type")) selectSetting.setType(obj.get("type").getAsInt());
                    if (obj.has("holdMode")) selectSetting.setHoldMode(obj.get("holdMode").getAsBoolean());
                    if (obj.has("bindVisible")) selectSetting.setBindVisible(obj.get("bindVisible").getAsBoolean());
                    if (obj.has("bindSelected")) {
                        String bindVal = obj.get("bindSelected").getAsString();
                        if (validOpts == null || validOpts.contains(bindVal)) {
                            selectSetting.setBindSelected(bindVal);
                        } else {
                            selectSetting.setBindSelected(selectSetting.getBaseSelected());
                        }
                    } else {
                        selectSetting.setBindSelected(selectSetting.getBaseSelected());
                    }
                } else {
                    String val = element.getAsString();
                    if (validOpts == null || validOpts.contains(val)) {
                        selectSetting.setSelected(val);
                    } else if (defaultElement != null && defaultElement.isJsonPrimitive()) {
                        String defVal = defaultElement.getAsString();
                        if (validOpts.contains(defVal)) selectSetting.setSelected(defVal);
                    }
                    selectSetting.setBindSelected(selectSetting.getBaseSelected());
                }
            } else if (setting instanceof ColorSetting colorSetting) {
                if (element.isJsonObject()) {
                    JsonObject colorJson = element.getAsJsonObject();
                    colorSetting.setClientColor(colorJson.has("clientColor") && colorJson.get("clientColor").getAsBoolean());
                    if (colorJson.has("hue") && Float.isFinite(colorJson.get("hue").getAsFloat())) {
                        colorSetting.setHue(colorJson.get("hue").getAsFloat());
                    }
                    if (colorJson.has("saturation") && Float.isFinite(colorJson.get("saturation").getAsFloat())) {
                        colorSetting.setSaturation(colorJson.get("saturation").getAsFloat());
                    }
                    if (colorJson.has("brightness") && Float.isFinite(colorJson.get("brightness").getAsFloat())) {
                        colorSetting.setBrightness(colorJson.get("brightness").getAsFloat());
                    }
                    if (colorJson.has("alpha") && Float.isFinite(colorJson.get("alpha").getAsFloat())) {
                        colorSetting.setAlpha(colorJson.get("alpha").getAsFloat());
                    }
                    colorSetting.setRainbow(colorJson.has("rainbow") && colorJson.get("rainbow").getAsBoolean());
                    float rSpeed = colorJson.has("rainbowSpeed") ? colorJson.get("rainbowSpeed").getAsFloat() : 1.0f;
                    colorSetting.setRainbowSpeed(Float.isFinite(rSpeed) ? rSpeed : 1.0f);
                } else {
                    colorSetting.setClientColor(false);
                    colorSetting.setRainbow(false);
                    colorSetting.setRainbowSpeed(1.0f);
                    colorSetting.setColor(element.getAsInt());
                }
            } else if (setting instanceof MultiSelectSetting multiSetting) {
                multiSetting.setKey(GLFW.GLFW_KEY_UNKNOWN);
                multiSetting.setType(1);
                multiSetting.setHoldMode(false);
                multiSetting.setBindActive(false);
                multiSetting.setBindVisible(true);
                List<String> validOpts = multiSetting.getList();
                if (element.isJsonObject()) {
                    JsonObject obj = element.getAsJsonObject();
                    if (obj.has("selected") && obj.get("selected").isJsonArray()) {
                        List<String> selected = readFilteredList(obj.getAsJsonArray("selected"), validOpts);
                        multiSetting.setSelected(selected);
                    }
                    if (obj.has("key")) multiSetting.setKey(obj.get("key").getAsInt());
                    if (obj.has("type")) multiSetting.setType(obj.get("type").getAsInt());
                    if (obj.has("holdMode")) multiSetting.setHoldMode(obj.get("holdMode").getAsBoolean());
                    if (obj.has("bindVisible")) multiSetting.setBindVisible(obj.get("bindVisible").getAsBoolean());
                    if (obj.has("bindSelected") && obj.get("bindSelected").isJsonArray()) {
                        multiSetting.setBindSelected(readFilteredList(obj.getAsJsonArray("bindSelected"), validOpts));
                    } else {
                        multiSetting.setBindSelected(new ArrayList<>(multiSetting.getBaseSelected()));
                    }
                } else if (element.isJsonArray()) {
                    List<String> selected = readFilteredList(element.getAsJsonArray(), validOpts);
                    multiSetting.setSelected(selected);
                    multiSetting.setBindSelected(new ArrayList<>(selected));
                }
            } else if (setting instanceof GroupSetting groupSetting) {
                if (element.isJsonObject()) {
                    JsonObject groupJson = element.getAsJsonObject();
                    if (groupJson.has("value")) {
                        groupSetting.setValue(groupJson.get("value").getAsBoolean());
                    }
                    JsonObject subSettingsJson = groupJson.has("subSettings") && groupJson.get("subSettings").isJsonObject()
                            ? groupJson.getAsJsonObject("subSettings")
                            : null;
                    JsonObject defaultSubJson = defaultElement != null && defaultElement.isJsonObject()
                            && defaultElement.getAsJsonObject().has("subSettings")
                            && defaultElement.getAsJsonObject().get("subSettings").isJsonObject()
                            ? defaultElement.getAsJsonObject().getAsJsonObject("subSettings")
                            : null;
                    for (Setting subSetting : groupSetting.getSubSettings()) {
                        if (!subSetting.isSaveable() || isExcludedFromConfig(subSetting)) {
                            continue;
                        }
                        if (subSettingsJson != null && subSettingsJson.has(subSetting.getName())) {
                            JsonElement defSub = defaultSubJson != null ? defaultSubJson.get(subSetting.getName()) : null;
                            deserializeSetting(subSetting, subSettingsJson.get(subSetting.getName()), defSub);
                        } else if (defaultSubJson != null && defaultSubJson.has(subSetting.getName())) {
                            JsonElement defSub = defaultSubJson.get(subSetting.getName());
                            deserializeSetting(subSetting, defSub, defSub);
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    private float clampSlider(SliderSettings slider, float value, float fallback) {
        if (!Float.isFinite(value)) {
            return fallback;
        }
        if (slider.getMax() > slider.getMin()) {
            return Math.max(slider.getMin(), Math.min(slider.getMax(), value));
        }
        return value;
    }

    private List<String> readFilteredList(JsonArray array, List<String> validOpts) {
        List<String> selected = new ArrayList<>();
        for (JsonElement e : array) {
            String val = e.getAsString();
            if ((validOpts == null || validOpts.contains(val)) && !selected.contains(val)) {
                selected.add(val);
            }
        }
        return selected;
    }

    private ModuleRepository getModuleRepository() {
        Initialization instance = Initialization.getInstance();
        if (instance != null && instance.getManager() != null) {
            return instance.getManager().getModuleRepository();
        }
        return null;
    }
}