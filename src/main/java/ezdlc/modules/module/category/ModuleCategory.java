package ezdlc.modules.module.category;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
@Getter
public enum ModuleCategory {
    RAGE("Rage"),
    LEGIT("Legit"),
    PLAYER("Player"),
    MOVEMENT("Movement"),
    RENDER("Render"),
    MISC("Misc"),
    WEAPONS("Weapons"),
    SKINCHANGER("Skins"),
    THEMES("Themes"),
    CONFIGS("Configs");

    final String readableName;
}