package ezdlc.modules.module.category;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@RequiredArgsConstructor
@Getter
public enum ModuleSubcategory {
    NONE(null, "", false),

    RAGE_WEAPON(ModuleCategory.RAGE, "Weapon", false),
    RAGE_ANTIAIM(ModuleCategory.RAGE, "Anti-Aim", false),

    LEGIT_AIM(ModuleCategory.LEGIT, "Aim", false),
    LEGIT_ASSIST(ModuleCategory.LEGIT, "Assist", false),

    PLAYER_CAMERA(ModuleCategory.PLAYER, "Camera", false),
    PLAYER_TWEAKS(ModuleCategory.PLAYER, "Tweaks", false),

    MOVEMENT_SPEED(ModuleCategory.MOVEMENT, "Speed", false),
    MOVEMENT_ASSIST(ModuleCategory.MOVEMENT, "Assist", false),

    RENDER_PLAYERS(ModuleCategory.RENDER, "Players", true),
    RENDER_HAND(ModuleCategory.RENDER, "Hand & Model", true),
    RENDER_OVERLAY(ModuleCategory.RENDER, "Overlay", true),
    RENDER_CAMERA(ModuleCategory.RENDER, "Camera", true),

    RENDER_ENVIRONMENT(ModuleCategory.RENDER, "Environment", false),
    RENDER_EFFECTS(ModuleCategory.RENDER, "Effects", false),

    MISC_CLIENT(ModuleCategory.MISC, "Client", false),
    MISC_CHAT(ModuleCategory.MISC, "Chat", false);

    private final ModuleCategory category;
    private final String readableName;
    private final boolean playerMode;

    private static final Map<ModuleCategory, List<ModuleSubcategory>> BY_CATEGORY = initCategoryMap();

    private static Map<ModuleCategory, List<ModuleSubcategory>> initCategoryMap() {
        EnumMap<ModuleCategory, List<ModuleSubcategory>> map = new EnumMap<>(ModuleCategory.class);
        for (ModuleCategory cat : ModuleCategory.values()) {
            map.put(cat, new ArrayList<>());
        }
        for (ModuleSubcategory sub : values()) {
            if (sub.category != null) {
                map.get(sub.category).add(sub);
            }
        }
        for (ModuleCategory cat : ModuleCategory.values()) {
            map.put(cat, Collections.unmodifiableList(map.get(cat)));
        }
        return Collections.unmodifiableMap(map);
    }

    public static List<ModuleSubcategory> getSubcategories(ModuleCategory category) {
        return BY_CATEGORY.getOrDefault(category, List.of());
    }
}
