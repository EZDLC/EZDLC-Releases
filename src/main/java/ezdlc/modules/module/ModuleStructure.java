package ezdlc.modules.module;

import ezdlc.IMinecraft;
import ezdlc.Initialization;
import ezdlc.events.api.EventManager;
import ezdlc.events.impl.ModuleToggleEvent;
import ezdlc.modules.impl.misc.Settings;
import ezdlc.modules.impl.render.HUD;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.category.ModuleSubcategory;
import ezdlc.modules.module.setting.SettingRepository;
import ezdlc.screens.hud.Notifications;
import ezdlc.util.animations.Animation;
import ezdlc.util.animations.Decelerate;
import ezdlc.util.animations.Direction;
import ezdlc.util.sounds.SoundManager;
import ezdlc.util.string.chat.ChatMessage;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

@Getter
@Setter
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ModuleStructure extends SettingRepository implements IMinecraft {
    String name;
    String description;
    ModuleCategory category;
    ModuleSubcategory subcategory = ModuleSubcategory.NONE;
    Animation animation = new Decelerate().setMs(175).setValue(1);
    boolean unregisterEvents = true;
    boolean workOnSafeMod = true;

    public ModuleStructure(String name, ModuleCategory category) {
        this.name = name;
        this.category = category;
        this.description = "";
        if (category == ModuleCategory.RAGE) {
            this.workOnSafeMod = false;
        }
    }

    public ModuleStructure(String name, String description, ModuleCategory category) {
        this.name = name;
        this.description = description;
        this.category = category;
        if (category == ModuleCategory.RAGE) {
            this.workOnSafeMod = false;
        }
    }

    @NonFinal
    int key = GLFW.GLFW_KEY_UNKNOWN, type = 1;

    @NonFinal
    public boolean holdMode = false;

    @NonFinal
    public boolean bindVisible = true;

    @NonFinal
    public boolean state;

    @Setter
    @NonFinal
    public boolean favorite;

    public void setUnregisterEvents(boolean unregisterEvents) {
        this.unregisterEvents = unregisterEvents;
        if (!unregisterEvents) {
            EventManager.register(this);
        }
    }

    public void switchState() {
        setState(!state, false);
    }

    public void switchState(boolean silent) {
        setState(!state, silent);
    }

    public void setState(boolean state) {
        setState(state, false);
    }

    public void setState(boolean state, boolean silent) {
        if (!workOnSafeMod && state && Settings.getInstance().getSafeMod().isValue()) {
            SoundManager.playSoundDirect(SoundManager.DENIED, 1, 1);
            Notifications.getInstance().addNotification("Turn off safe mode to turn on \"" + this.getName() + "\"", 2000);
            return;
        }

        animation.setDirection(state ? Direction.FORWARDS : Direction.BACKWARDS);
        if (state != this.state) {
            this.state = state;
            handleStateChange(silent);
        }
    }

    public void switchFavorite() {
        setFavorite(!favorite);
    }

    private void handleStateChange() {
        handleStateChange(false);
    }

    private void handleStateChange(boolean silent) {
        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc.player != null && mc.world != null) {
            HUD hud = HUD.getInstance();
            Notifications notifications = Notifications.getInstance();

            if (!silent)
                if (hud != null && hud.isState() && notifications != null) {
                    if (hud.interfaceSettings.isSelected("Notifications")) {
                        if (state)
                            notifications.addNotification(name + " enabled!", 1500, 0xFF00FF00);
                        else
                            notifications.addNotification(name + " disabled!", 1500, 0xFFFF0000);
                    }
                }

            if (state) {
                if (!silent)
                    SoundManager.playSound(SoundManager.ON);
                activate();
            } else {
                if (!silent)
                    SoundManager.playSound(SoundManager.OFF);
                deactivate();
            }
        }

        if (state) {
            EventManager.register(this);
        } else {
            if (unregisterEvents) EventManager.unregister(this);
        }

        ModuleToggleEvent event = new ModuleToggleEvent(this, state);
        EventManager.callEvent(event);
    }

    public void activate() {
    }

    public void deactivate() {
    }

    public ModuleSubcategory getSubcategory() {
        if (subcategory != null && subcategory != ModuleSubcategory.NONE) {
            return subcategory;
        }
        return resolveDefaultSubcategory();
    }

    private ModuleSubcategory resolveDefaultSubcategory() {
        String n = getName();
        if (n == null) return ModuleSubcategory.NONE;
        return switch (n) {
            case "AutoShoot", "Resolver" -> ModuleSubcategory.RAGE_WEAPON;
            case "AntiAim", "FakeLag", "PeekAssist", "TickBase" -> ModuleSubcategory.RAGE_ANTIAIM;
            case "AimAssist", "TriggerBot" -> ModuleSubcategory.LEGIT_AIM;
            case "NoRecoil", "NoShake" -> ModuleSubcategory.LEGIT_ASSIST;
            case "FreeCam", "FreeLook" -> ModuleSubcategory.PLAYER_CAMERA;
            case "AntiAFK", "NoDelay", "NoPush" -> ModuleSubcategory.PLAYER_TWEAKS;
            case "Speed", "BunnyHop", "Strafe" -> ModuleSubcategory.MOVEMENT_SPEED;
            case "AutoSprint", "CounterStrafe", "GuiMove", "NoSlow", "Flight", "Timer" -> ModuleSubcategory.MOVEMENT_ASSIST;
            case "ESP", "SoundESP", "Arrows", "Trails", "Tags" -> ModuleSubcategory.RENDER_PLAYERS;
            case "ShaderHands", "FireHands", "GlowHands", "ViewModel", "SmoothAnimations" -> ModuleSubcategory.RENDER_HAND;
            case "Crosshair", "HitCross", "BulletTracer", "ItemHelper", "WallThickness" -> ModuleSubcategory.RENDER_OVERLAY;
            case "Ambience", "CustomFog", "FullBright", "SkyShader", "WorldParticles", "Rain" -> ModuleSubcategory.RENDER_ENVIRONMENT;
            case "CameraSettings", "SmoothCamera", "AspectRatio", "ScopeZoom", "KillZoom" -> ModuleSubcategory.RENDER_CAMERA;
            case "HUD", "FlashTimer", "JumpCircle", "KillEffect", "KillFlash", "Particles", "NoRender" -> ModuleSubcategory.RENDER_EFFECTS;
            case "DeathExcuse", "KillInsults", "TrashTalk", "ShootSound", "ToxicBot" -> ModuleSubcategory.MISC_CHAT;
            case "AntiCrash", "DiscordRPC", "FastLatency", "NameProtect", "Settings", "Spoofer" -> ModuleSubcategory.MISC_CLIENT;
            default -> {
                if (getCategory() == ModuleCategory.RENDER) yield ModuleSubcategory.RENDER_PLAYERS;
                if (getCategory() == ModuleCategory.MOVEMENT) yield ModuleSubcategory.MOVEMENT_SPEED;
                if (getCategory() == ModuleCategory.RAGE) yield ModuleSubcategory.RAGE_WEAPON;
                if (getCategory() == ModuleCategory.LEGIT) yield ModuleSubcategory.LEGIT_AIM;
                if (getCategory() == ModuleCategory.PLAYER) yield ModuleSubcategory.PLAYER_CAMERA;
                yield ModuleSubcategory.MISC_CLIENT;
            }
        };
    }
}