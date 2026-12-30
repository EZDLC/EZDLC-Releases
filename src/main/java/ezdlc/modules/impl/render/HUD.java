package ezdlc.modules.impl.render;

import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.KeyEvent;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.setting.implement.*;
import ezdlc.util.Instance;
import ezdlc.util.media.MediaBridge;
import org.lwjgl.glfw.GLFW;

@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class HUD extends ModuleStructure {
    public static HUD getInstance() {
        return Instance.get(HUD.class);
    }

    public SeparatorSetting widgetsSeparator = new SeparatorSetting("Widgets");

    public MultiSelectSetting interfaceSettings = new MultiSelectSetting("Elements", "HUD element settings")
            .value(
                    "BombInfo",
                    "DebugInfo",
                    "GunInfo",
                    "HotKeys",
                    "Info",
                    "MusicPlayer",
                    "Notifications",
                    "StaffList",
                    "TickBase",
                    "Watermark"
            )
            .selected(
                    "BombInfo",
                    "DebugInfo",
                    "HotKeys",
                    "Info",
                    "MusicPlayer",
                    "Notifications",
                    "TickBase",
                    "Watermark"
            );

    public BooleanSetting showBps = new BooleanSetting("Show BPS", "Show blocks per second")
            .setValue(true)
            .visible(() -> interfaceSettings.isSelected("Info"));

    public BooleanSetting bindsOnlyActive = new BooleanSetting("Binds: Only Active", "Show only active binds in Binds widget")
            .setValue(true)
            .visible(() -> interfaceSettings.isSelected("HotKeys"));

    public BindSetting musicPlayPause = new BindSetting("Music: Play/Pause", "Play/Pause system player")
            .visible(() -> interfaceSettings.isSelected("MusicPlayer"));
    public BindSetting musicNext = new BindSetting("Music: Next", "Next track")
            .visible(() -> interfaceSettings.isSelected("MusicPlayer"));
    public BindSetting musicPrev = new BindSetting("Music: Previous", "Previous track")
            .visible(() -> interfaceSettings.isSelected("MusicPlayer"));

    public HUD() {
        super("HUD", "Configures on-screen HUD elements and notifications", ModuleCategory.RENDER);
        settings(
                widgetsSeparator, interfaceSettings, showBps, bindsOnlyActive,
                musicPlayPause, musicNext, musicPrev
        );
        setFavorite(true);
    }

    @EventHandler
    public void onTick(ezdlc.events.impl.TickEvent e) {
        ezdlc.screens.clickgui.newgui.ThemeManager.get().tick();
    }

    @EventHandler
    public void onKey(KeyEvent e) {
        if (!interfaceSettings.isSelected("MusicPlayer")) return;
        if (isBound(musicPlayPause) && e.isKeyDown(musicPlayPause.getKey())) {
            MediaBridge.getInstance().playPause();
        }
        if (isBound(musicNext) && e.isKeyDown(musicNext.getKey())) {
            MediaBridge.getInstance().next();
        }
        if (isBound(musicPrev) && e.isKeyDown(musicPrev.getKey())) {
            MediaBridge.getInstance().previous();
        }
    }

    private static boolean isBound(BindSetting b) {
        return b.getKey() != GLFW.GLFW_KEY_UNKNOWN;
    }

    @Override
    public void setFavorite(boolean favorite) {
        if (favorite) super.setFavorite(true);
    }
}