package ezdlc.util.render.font;

import java.util.LinkedHashMap;
import java.util.Map;

public class Fonts {

    private static final Map<String, String> FONT_REGISTRY = new LinkedHashMap<>();

    public static final Font BOLD = register("bold", "bold");
    public static final Font ICONS = register("icons", "icons");
    public static final Font GUI_ICONS = register("guiicons", "guiicons");
    public static final Font CATEGORY_ICONS = register("categoryicons", "categoryicons");
    public static final Font DEFAULT = register("default", "default");
    public static final Font TEST = register("test", "test");

    public static final Font INTER = register("inter", "inter_medium");
    public static final Font INTER_REGULAR = register("inter_regular", "inter_regular");
    public static final Font INTER_MEDIUM = register("inter_medium", "inter_medium");
    public static final Font INTER_SEMIBOLD = register("inter_semibold", "inter_semibold");
    public static final Font INTER_BOLD = register("inter_bold", "inter_bold");
    public static final Font REGULARNEW = register("regularnew", "regularnew");
    public static final Font MAINMENUSCREEN = register("mainmenuicons", "mainmenuicons");

    private static Font register(String name, String path) {
        FONT_REGISTRY.put(name, path);
        return new Font(name);
    }

    public static Map<String, String> getRegistry() {
        return FONT_REGISTRY;
    }

    private Fonts() {}
}