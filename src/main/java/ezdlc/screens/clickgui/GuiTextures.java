package ezdlc.screens.clickgui;

import ezdlc.modules.module.category.ModuleCategory;
import net.minecraft.util.Identifier;

public final class GuiTextures {

    private GuiTextures() {}

    private static Identifier tex(String name) {
        return Identifier.of("ezdlc", "textures/gui/" + name);
    }

    public static final Identifier IC_LOGOTYPE  = Identifier.of("ezdlc", "icons/menu/new/logotype.png");
    public static final Identifier IC_ICON_LOGO = Identifier.of("ezdlc", "icons/hud/icon_logo.png");
    public static final Identifier IC_LOGO      = tex("logo.png");
    public static final Identifier IC_SEARCH    = tex("search.png");
    public static final Identifier IC_RAGE      = tex("rage.png");
    public static final Identifier IC_LEGIT     = tex("legit.png");
    public static final Identifier IC_PLAYER    = tex("player.png");
    public static final Identifier IC_MOVEMENT  = tex("movement.png");
    public static final Identifier IC_VISUALS   = tex("visuals.png");
    public static final Identifier IC_MISC      = tex("misc.png");
    public static final Identifier IC_WEAPONS   = Identifier.of("ezdlc", "textures/cm/guns/eq_taser.png");
    public static final Identifier IC_SKINCHANGER = tex("skinchanger.png");
    public static final Identifier IC_THEMES    = tex("themes.png");
    public static final Identifier IC_CONFIGS   = tex("configs.png");

    public static final Identifier IC_PLUS      = Identifier.of("ezdlc", "textures/icons/plus.png");
    public static final Identifier IC_FOLDER    = Identifier.of("ezdlc", "textures/icons/folder.png");
    public static final Identifier IC_TRASH     = Identifier.of("ezdlc", "textures/icons/trash.png");
    public static final Identifier IC_DOWNLOAD  = Identifier.of("ezdlc", "textures/icons/download.png");
    public static final Identifier IC_FLOPPY    = Identifier.of("ezdlc", "textures/icons/device-floppy.png");
    public static final Identifier IC_REFRESH   = Identifier.of("ezdlc", "textures/icons/refresh.png");
    public static final Identifier IC_CHEVRON_RIGHT = Identifier.of("ezdlc", "textures/icons/chevron-right.png");
    public static final Identifier IC_WARNING = Identifier.of("ezdlc", "textures/icons/triangle-exclamation.png");
    public static final Identifier IC_KEYBOARD = Identifier.of("ezdlc", "textures/icons/keyboard.png");
    public static final Identifier IC_HOTKEYS  = Identifier.of("ezdlc", "textures/icons/hotkeys.png");

    public static Identifier categoryTex(ModuleCategory c) {
        return switch (c) {
            case RAGE        -> IC_RAGE;
            case LEGIT       -> IC_LEGIT;
            case PLAYER      -> IC_PLAYER;
            case MOVEMENT    -> IC_MOVEMENT;
            case RENDER      -> IC_VISUALS;
            case MISC        -> IC_MISC;
            case WEAPONS     -> IC_WEAPONS;
            case SKINCHANGER -> IC_SKINCHANGER;
            case THEMES      -> IC_THEMES;
            case CONFIGS     -> IC_CONFIGS;
        };
    }

    public static void preload() {
        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        if (mc == null || mc.getTextureManager() == null) return;
        Identifier[] all = {
                IC_LOGOTYPE, IC_ICON_LOGO, IC_LOGO, IC_SEARCH,
                IC_RAGE, IC_LEGIT, IC_PLAYER, IC_MOVEMENT, IC_VISUALS,
                IC_MISC, IC_WEAPONS, IC_SKINCHANGER, IC_THEMES, IC_CONFIGS,
                IC_PLUS, IC_FOLDER, IC_TRASH, IC_DOWNLOAD, IC_FLOPPY,
                IC_REFRESH, IC_CHEVRON_RIGHT, IC_WARNING, IC_KEYBOARD
        };
        for (Identifier id : all) {
            try {
                mc.getTextureManager().getTexture(id);
            } catch (Exception ignored) {
            }
        }
    }
}