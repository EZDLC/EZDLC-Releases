package ezdlc.modules.impl.misc;

import ezdlc.Initialization;
import ezdlc.countermine.trackers.gun.GunType;
import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.TickEvent;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.Setting;
import ezdlc.modules.module.setting.implement.*;
import ezdlc.screens.hud.Notifications;
import ezdlc.util.Instance;
import ezdlc.util.move.AutoStop;
import ezdlc.util.string.chat.ChatMessage;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import java.util.*;

@Getter
public class Settings extends ModuleStructure {
    public static Settings getInstance() {
        return Instance.get(Settings.class);
    }

    BooleanSetting customCape = new BooleanSetting("Custom Cape", "Custom cape with cheat logo")
            .setValue(true);

    BooleanSetting safeMod = new BooleanSetting("Safe Mode", "Safe mode for undetected gameplay")
            .saveable(false)
            .setValue(true);

    SelectSetting guiScale = new SelectSetting("UI Size", "Interface scale preset for ClickGUI, HUD, and overlays")
            .value("75%", "100%", "125%", "150%")
            .selected("100%");

    SelectSetting mode = new SelectSetting("Game Mode", "Adjust settings for specific game mode")
            .value("5x5", "DeathMatch")
            .selected("5x5");

    private final SliderSettings multipointMultiplier = new SliderSettings("Multipoint Multiplier", "Number of points generated around each body part")
            .setValue(7)
            .range(1, 125);

    private final BooleanSetting onEdge = new BooleanSetting("On edge", "Generate multipoints on hitbox edges")
            .setValue(false);

    private final SelectSetting weaponSelector = new SelectSetting("Select Weapon", "Select weapon to configure")
            .value(
                    // ===== PISTOLS =====
                    "ZEUS_X27", "GLOCK_18", "DUAL_BERETTAS", "TEC_9", "REVOLVER_R8",
                    "DESERT_EAGLE", "P2000", "P250", "CZ75_AUTO", "USP_S", "FIVE_SEVEN",
                    // ===== SHOTGUNS =====
                    "NOVA", "XM1014", "SAWED_OFF", "MAG_7",
                    // ===== SMG =====
                    "P90", "MP7", "MP9", "UMP_45", "MP5_SD", "BISON", "MAC_10",
                    // ===== MACHINE GUN =====
                    "M249", "NEGEV",
                    // ===== RIFLES =====
                    "GALIL", "AK_47", "SG_553", "FAMAS", "M4A1_S", "M4A4", "AUG",
                    // ===== SNIPERS =====
                    "SSG_08", "AWP", "SCAR_20", "G3SG1"
            )
            .selected("ZEUS_X27");

    private String lastSelectedWeapon = weaponSelector.getSelected();

    private final Map<String, WeaponSettings> weaponSettingsMap = new LinkedHashMap<>();
    private final WeaponSettings fallbackSettings;

    private boolean lastSafeMod = safeMod.isValue();

    private static final String[] RAY_POINT_OPTIONS = {"Head", "Body", "Arms", "Legs"};

    @Getter
    public static class WeaponSettings {
        private final SliderSettings delay;
        private final SliderSettings range;
        private final MultiSelectSetting rayPoints;
        private final SelectSetting hitboxPriority;
        private final BooleanSetting wallBang;
        private final SliderSettings penetrationBlocks;
        private final BooleanSetting onlyInScope;
        private final BooleanSetting onlyOnGround;
        private final SelectSetting autoStopType;
        private final SelectSetting rageAutoStopMode;
        private final SelectSetting legitAutoStopMode;
        private final SliderSettings partialSpeed;
        private final SliderSettings stopBeforeTicks;
        private final SliderSettings stopAfterTicks;
        private final SliderSettings legitStopBeforeTicks;
        private final SliderSettings legitStopAfterTicks;
        private final String weaponName;

        public WeaponSettings(String weaponName, GunType gun, boolean isSniper) {
            this.weaponName = weaponName;

            this.delay = new SliderSettings(weaponName + "_Delay", "Shoot delay for " + weaponName)
                    .setValue(getDefaultDelay(gun)).range(0, 5000);

            this.range = new SliderSettings(weaponName + "_Range", "Max range for " + weaponName)
                    .setValue(getDefaultRange(gun)).range(0, 200);

            this.rayPoints = new MultiSelectSetting(weaponName + "_RayPoints", "Aim points for " + weaponName)
                    .value(RAY_POINT_OPTIONS).selected(getDefaultRayPoints(gun));

            this.hitboxPriority = new SelectSetting(weaponName + "_HitboxPriority", "Priority order for " + weaponName)
                    .value("Head > Body > Arms/Legs",
                            "Body > Head > Arms/Legs",
                            "Head > Arms/Legs > Body",
                            "Body > Arms/Legs > Head",
                            "Arms/Legs > Head > Body",
                            "Arms/Legs > Body > Head")
                    .selected("Head > Body > Arms/Legs");

            this.wallBang = new BooleanSetting(weaponName + "_WallBang", "Enable wall penetration for " + weaponName)
                    .setValue(getDefaultWallBang(gun));

            this.penetrationBlocks = new SliderSettings(weaponName + "_PenetrationBlocks", "Max blocks to penetrate with " + weaponName)
                    .setValue(getDefaultPenetrationBlocks(gun))
                    .range(0.0f, 5.0f)
                    .visible(this.wallBang::isValue);

            if (isSniper) {
                this.onlyInScope = new BooleanSetting(weaponName + "_OnlyInScope", "Shoot only when scoped in")
                        .setValue(getDefaultOnlyInScope(gun));
            } else {
                this.onlyInScope = null;
            }

            this.onlyOnGround = new BooleanSetting(weaponName + "_OnlyOnGround", "Disable shooting in air")
                    .setValue(getDefaultOnlyOnGround(gun));

            if (gun != GunType.ZEUS_X27) {
                this.autoStopType = new SelectSetting(weaponName + "_AutoStopType", "AutoStop type for " + weaponName)
                        .value("Rage", "Legit")
                        .selected("Rage");

                this.rageAutoStopMode = new SelectSetting(weaponName + "_RageAutoStopMode", "Rage AutoStop mode for " + weaponName)
                        .value("Full", "Partial", "Off")
                        .selected(getDefaultAutoStopType(gun))
                        .visible(() -> this.autoStopType.isSelected("Rage"));

                this.legitAutoStopMode = new SelectSetting(weaponName + "_LegitAutoStopMode", "Legit AutoStop mode for " + weaponName)
                        .value("Legit", "Partial", "Off")
                        .selected("Legit")
                        .visible(() -> this.autoStopType.isSelected("Legit"));

                this.partialSpeed = new SliderSettings(weaponName + "_PartialSpeed", "Speed multiplier during Rage Partial AutoStop")
                        .range(0.1f, 0.9f)
                        .setValue(0.5f)
                        .visible(() -> this.autoStopType.isSelected("Rage") && this.rageAutoStopMode.isSelected("Partial"));

                this.stopBeforeTicks = new SliderSettings(weaponName + "_StopBefore", "Ticks to stop before shooting")
                        .range(0, 5)
                        .setValue(getDefaultStopBefore(gun))
                        .visible(() -> this.autoStopType.isSelected("Rage") && (this.rageAutoStopMode.isSelected("Full") || this.rageAutoStopMode.isSelected("Partial")));

                this.stopAfterTicks = new SliderSettings(weaponName + "_StopAfter", "Ticks to stop after shooting")
                        .range(0, 5)
                        .setValue(getDefaultStopAfter(gun))
                        .visible(() -> this.autoStopType.isSelected("Rage") && (this.rageAutoStopMode.isSelected("Full") || this.rageAutoStopMode.isSelected("Partial")));

                this.legitStopBeforeTicks = new SliderSettings(weaponName + "_LegitStopBefore", "Ticks to stop before shooting")
                        .range(0, 10)
                        .setValue(getDefaultStopBefore(gun))
                        .visible(() -> this.autoStopType.isSelected("Legit") && (this.legitAutoStopMode.isSelected("Legit") || this.legitAutoStopMode.isSelected("Partial")));

                this.legitStopAfterTicks = new SliderSettings(weaponName + "_LegitStopAfter", "Ticks to keep keys disabled after shooting")
                        .range(0, 10)
                        .setValue(getDefaultStopAfter(gun))
                        .visible(() -> this.autoStopType.isSelected("Legit") && (this.legitAutoStopMode.isSelected("Legit") || this.legitAutoStopMode.isSelected("Partial")));
            } else {
                this.autoStopType = null;
                this.rageAutoStopMode = null;
                this.legitAutoStopMode = null;
                this.partialSpeed = null;
                this.stopBeforeTicks = null;
                this.stopAfterTicks = null;
                this.legitStopBeforeTicks = null;
                this.legitStopAfterTicks = null;
            }
        }

        public WeaponSettings() {
            this.weaponName = "Fallback";

            this.delay = new SliderSettings("Fallback_Delay", "Delay if weapon is not detected")
                    .setValue(500).range(0, 5000);

            this.range = new SliderSettings("Fallback_Range", "Range if weapon is not detected")
                    .setValue(50f).range(0, 100);

            this.rayPoints = new MultiSelectSetting("Fallback_RayPoints", "Aim points if weapon is not detected")
                    .value(RAY_POINT_OPTIONS).selected("Head", "Body");

            this.hitboxPriority = new SelectSetting("Fallback_HitboxPriority", "Priority order if weapon is not detected")
                    .value("Head > Body > Arms/Legs",
                            "Body > Head > Arms/Legs",
                            "Head > Arms/Legs > Body",
                            "Body > Arms/Legs > Head",
                            "Arms/Legs > Head > Body",
                            "Arms/Legs > Body > Head")
                    .selected("Head > Body > Arms/Legs");

            this.wallBang = new BooleanSetting("Fallback_WallBang", "Enable wall penetration if weapon is not detected")
                    .setValue(false);

            this.penetrationBlocks = new SliderSettings("Fallback_PenetrationBlocks", "Max blocks to penetrate")
                    .setValue(1.0f).range(0.0f, 5.0f)
                    .visible(this.wallBang::isValue);

            this.onlyInScope = new BooleanSetting("Fallback_OnlyInScope", "Shoot only when scoped in (sniper rifles)")
                    .setValue(false);

            this.onlyOnGround = new BooleanSetting("Fallback_OnlyOnGround", "Disable shooting in air")
                    .setValue(false);

            this.autoStopType = new SelectSetting("Fallback_AutoStopType", "AutoStop type if weapon is not detected")
                    .value("Rage", "Legit")
                    .selected("Rage");

            this.rageAutoStopMode = new SelectSetting("Fallback_RageAutoStopMode", "Rage AutoStop mode if weapon is not detected")
                    .value("Full", "Partial", "Off")
                    .selected("Full")
                    .visible(() -> this.autoStopType.isSelected("Rage"));

            this.legitAutoStopMode = new SelectSetting("Fallback_LegitAutoStopMode", "Legit AutoStop mode if weapon is not detected")
                    .value("Legit", "Partial", "Off")
                    .selected("Legit")
                    .visible(() -> this.autoStopType.isSelected("Legit"));

            this.partialSpeed = new SliderSettings("Fallback_PartialSpeed", "Speed multiplier during Rage Partial AutoStop")
                    .range(0.1f, 0.9f)
                    .setValue(0.5f)
                    .visible(() -> this.autoStopType.isSelected("Rage") && this.rageAutoStopMode.isSelected("Partial"));

            this.stopBeforeTicks = new SliderSettings("Fallback_StopBefore", "Ticks to stop before shooting")
                    .range(0, 5)
                    .setValue(2)
                    .visible(() -> this.autoStopType.isSelected("Rage") && (this.rageAutoStopMode.isSelected("Full") || this.rageAutoStopMode.isSelected("Partial")));

            this.stopAfterTicks = new SliderSettings("Fallback_StopAfter", "Ticks to stop after shooting")
                    .range(0, 5)
                    .setValue(1)
                    .visible(() -> this.autoStopType.isSelected("Rage") && (this.rageAutoStopMode.isSelected("Full") || this.rageAutoStopMode.isSelected("Partial")));

            this.legitStopBeforeTicks = new SliderSettings("Fallback_LegitStopBefore", "Ticks to stop before shooting")
                    .range(0, 10)
                    .setValue(2)
                    .visible(() -> this.autoStopType.isSelected("Legit") && (this.legitAutoStopMode.isSelected("Legit") || this.legitAutoStopMode.isSelected("Partial")));

            this.legitStopAfterTicks = new SliderSettings("Fallback_LegitStopAfter", "Ticks to keep keys disabled after shooting")
                    .range(0, 10)
                    .setValue(1)
                    .visible(() -> this.autoStopType.isSelected("Legit") && (this.legitAutoStopMode.isSelected("Legit") || this.legitAutoStopMode.isSelected("Partial")));
        }

        public int getDelay() { return delay.getInt(); }
        public float getRange() { return range.getValue(); }
        public Set<String> getRayPoints() { return rayPoints.getSelectedAsSet(); }
        public String getHitboxPrioritySelected() {
            return hitboxPriority != null ? hitboxPriority.getSelected() : "Head > Body > Arms/Legs";
        }
        public boolean isWallBangEnabled() { return wallBang.isValue(); }
        public double getPenetrationThickness() { return penetrationBlocks.getValue(); }
        public boolean isOnlyInScope() { return onlyInScope != null && onlyInScope.isValue(); }
        public boolean isOnlyOnGround() { return onlyOnGround.isValue(); }
        private void normalizeLegacyAutoStop() {
            if (autoStopType == null) return;
            String sel = autoStopType.getSelected();
            if ("Rage".equals(sel) || "Legit".equals(sel)) return;
            if (rageAutoStopMode != null && ("Full".equals(sel) || "Partial".equals(sel) || "Off".equals(sel))) {
                rageAutoStopMode.setSelected(sel);
            }
            autoStopType.setSelected("Rage");
        }

        public boolean isRageAutoStopType() {
            if (autoStopType == null) return true;
            normalizeLegacyAutoStop();
            return "Rage".equals(autoStopType.getSelected());
        }

        public AutoStop.Mode getAutoStopType() {
            if (autoStopType == null) return AutoStop.Mode.OFF;
            normalizeLegacyAutoStop();
            if ("Rage".equals(autoStopType.getSelected())) {
                String mode = rageAutoStopMode != null ? rageAutoStopMode.getSelected() : "Off";
                return AutoStop.Mode.fromString(mode);
            }
            String legitMode = legitAutoStopMode != null ? legitAutoStopMode.getSelected() : "Off";
            return switch (legitMode) {
                case "Legit" -> AutoStop.Mode.LEGIT;
                case "Partial" -> AutoStop.Mode.LEGIT_PARTIAL;
                default -> AutoStop.Mode.OFF;
            };
        }
        public float getPartialSpeed() { return partialSpeed != null ? partialSpeed.getValue() : 0.5f; }
        public int getStopBeforeTicks() {
            if (!isRageAutoStopType()) {
                return legitStopBeforeTicks != null ? legitStopBeforeTicks.getInt() : 0;
            }
            return stopBeforeTicks != null ? stopBeforeTicks.getInt() : 0;
        }
        public int getStopAfterTicks() {
            if (!isRageAutoStopType()) {
                return legitStopAfterTicks != null ? legitStopAfterTicks.getInt() : 0;
            }
            return stopAfterTicks != null ? stopAfterTicks.getInt() : 0;
        }

        public List<Setting> getSettings() {
            List<Setting> settings = new ArrayList<>();
            settings.add(delay);
            settings.add(range);
            settings.add(rayPoints);
            settings.add(hitboxPriority);
            settings.add(wallBang);
            settings.add(penetrationBlocks);
            if (onlyInScope != null) settings.add(onlyInScope);
            settings.add(onlyOnGround);
            if (autoStopType != null) settings.add(autoStopType);
            if (rageAutoStopMode != null) settings.add(rageAutoStopMode);
            if (legitAutoStopMode != null) settings.add(legitAutoStopMode);
            if (partialSpeed != null) settings.add(partialSpeed);
            if (stopBeforeTicks != null) settings.add(stopBeforeTicks);
            if (stopAfterTicks != null) settings.add(stopAfterTicks);
            if (legitStopBeforeTicks != null) settings.add(legitStopBeforeTicks);
            if (legitStopAfterTicks != null) settings.add(legitStopAfterTicks);
            return settings;
        }

        public void setVisible(boolean visible) {
            for (Setting setting : getSettings()) {
                setting.setVisible(() -> visible);
            }
        }
    }

    @EventHandler
    public void onChange(TickEvent e) {
    }

    public Settings() {
        super("Settings", "Global client and target filtering settings", ModuleCategory.MISC);

        List<Setting> allSettings = new ArrayList<>();

        // ==================== VISUAL ====================
        allSettings.add(new SeparatorSetting("Visualisation"));
        allSettings.add(customCape);

        // ==================== CLIENT MODE ====================
        allSettings.add(new SeparatorSetting("Client Mode"));
        safeMod.setValue(false);
        allSettings.add(mode);

        allSettings.add(new SeparatorSetting("Multipoint"));
        allSettings.add(multipointMultiplier);
        allSettings.add(onEdge);

        // ==================== FALLBACK ====================
        fallbackSettings = new WeaponSettings();
        fallbackSettings.setVisible(false);
        allSettings.addAll(fallbackSettings.getSettings());

        // ==================== WEAPON SETTINGS ====================
        weaponSelector.visible(() -> false);
        allSettings.add(weaponSelector);

        // ==================== WEAPONS ====================
        Set<GunType> allGuns = new LinkedHashSet<>();
        for (GunType gun : GunType.values()) {
            if (gun.isWeapon()) allGuns.add(gun);
        }

        for (GunType gun : allGuns) {
            String weaponName = gun.name();
            WeaponSettings ws = new WeaponSettings(weaponName, gun, gun.isSniper());
            weaponSettingsMap.put(weaponName, ws);

            ws.setVisible(false);
            allSettings.addAll(ws.getSettings());
        }

        settings(allSettings.toArray(new Setting[0]));

        if (safeMod.isValue()) {
            ChatMessage.brandmessage("[Settings] Safe mode enabled! Some modules may not work.");
        }

        if (!isState()) setState(true);
        setFavorite(true);
    }

    private void updateWeaponVisibility(String oldWeapon, String newWeapon) {
        // Hide all weapon settings
        for (WeaponSettings ws : weaponSettingsMap.values()) {
            ws.setVisible(false);
        }

        // Show selected weapon settings
        if (newWeapon != null && weaponSettingsMap.containsKey(newWeapon)) {
            weaponSettingsMap.get(newWeapon).setVisible(true);
        }
    }

    public int getMultipointMultiplier() {
        return multipointMultiplier != null ? multipointMultiplier.getInt() : 1;
    }

    public boolean isOnEdge() {
        return onEdge != null && onEdge.isValue();
    }

    public int getHitboxPriority(String hitbox) {
        GunType currentGun = Initialization.getInstance() != null
                && Initialization.getInstance().getManager() != null
                && Initialization.getInstance().getManager().getGunDetector() != null
                ? Initialization.getInstance().getManager().getGunDetector().getCurrentGun()
                : null;
        return getHitboxPriority(currentGun, hitbox);
    }

    public int getHitboxPriority(@Nullable GunType gun, String hitbox) {
        String selected = getWeaponSettings(gun).getHitboxPrioritySelected();
        return switch (selected) {
            case "Head > Body > Arms/Legs" -> switch (hitbox) {
                case "Head" -> 0;
                case "Body" -> 1;
                default -> 2;
            };
            case "Body > Head > Arms/Legs" -> switch (hitbox) {
                case "Body" -> 0;
                case "Head" -> 1;
                default -> 2;
            };
            case "Head > Arms/Legs > Body" -> switch (hitbox) {
                case "Head" -> 0;
                default -> hitbox.equals("Body") ? 2 : 1;
            };
            case "Body > Arms/Legs > Head" -> switch (hitbox) {
                case "Body" -> 0;
                default -> hitbox.equals("Head") ? 2 : 1;
            };
            case "Arms/Legs > Head > Body" -> hitbox.equals("Head") ? 1 : (hitbox.equals("Body") ? 2 : 0);
            case "Arms/Legs > Body > Head" -> hitbox.equals("Body") ? 1 : (hitbox.equals("Head") ? 2 : 0);
            default -> 0;
        };
    }

    // ==================== DEFAULTS ====================
    private static int getDefaultDelay(GunType gun) {
        return switch (gun) {
            case GLOCK_18 -> 200;
            case DUAL_BERETTAS -> 300;
            case TEC_9, P2000, P250, USP_S -> 350;
            case FIVE_SEVEN -> 600;
            case DESERT_EAGLE, REVOLVER_R8 -> 635;
            case ZEUS_X27 -> 5000;
            case CZ75_AUTO -> 50;
            case NOVA, SAWED_OFF, MAG_7 -> 1100;
            case XM1014 -> 500;
            case P90, MP7, MP9, UMP_45, MP5_SD, BISON, MAC_10 -> 50;
            case M249, NEGEV -> 800;
            case GALIL, FAMAS -> 500;
            case AK_47 -> 450;
            case SG_553 -> 300;
            case M4A1_S -> 250;
            case M4A4, AUG -> 350;
            case SSG_08, AWP -> 1350;
            case SCAR_20, G3SG1 -> 500;
            default -> 500;
        };
    }

    private static float getDefaultRange(GunType gun) {
        return switch (gun) {
            case GLOCK_18, FIVE_SEVEN, P2000, P250, USP_S -> 30f;
            case DUAL_BERETTAS, TEC_9 -> 25f;
            case DESERT_EAGLE -> 40f;
            case REVOLVER_R8 -> 50f;
            case ZEUS_X27 -> 5f;
            case CZ75_AUTO -> 20f;
            case NOVA, XM1014, SAWED_OFF, MAG_7 -> 7f;
            case P90, MP7, MP9, UMP_45, MP5_SD -> 25f;
            case BISON, MAC_10 -> 15f;
            case M249 -> 60f;
            case NEGEV -> 50f;
            case GALIL, SG_553, M4A1_S, M4A4, AUG -> 50f;
            case AK_47 -> 60f;
            case FAMAS -> 40f;
            case SSG_08, AWP, SCAR_20, G3SG1 -> 200f;
            default -> 50f;
        };
    }

    private static String[] getDefaultRayPoints(GunType gun) {
        return switch (gun.getCategory()) {
            case PISTOL -> switch (gun) {
                case DESERT_EAGLE, GLOCK_18, REVOLVER_R8, USP_S, FIVE_SEVEN -> new String[]{"Head"};
                case ZEUS_X27 -> new String[]{"Head", "Body", "Arms", "Legs"};
                default -> new String[]{"Head", "Body"};
            };
            case SHOTGUN, MACHINE_GUN -> new String[]{"Head", "Body", "Arms", "Legs"};
            case RIFLE -> switch (gun) {
                case FAMAS, GALIL -> new String[]{"Head", "Body"};
                default -> new String[]{"Head"};
            };
            case SNIPER -> switch (gun) {
                case SCAR_20, G3SG1 -> new String[]{"Head", "Body"};
                default -> new String[]{"Head"};
            };
            default -> new String[]{"Head", "Body"};
        };
    }

    private static boolean getDefaultWallBang(GunType gun) {
        return switch (gun.getCategory()) {
            case SNIPER, RIFLE -> true;
            case PISTOL -> gun == GunType.DESERT_EAGLE || gun == GunType.REVOLVER_R8;
            case SHOTGUN -> false;
            case SMG -> gun == GunType.MP5_SD;
            case MACHINE_GUN -> true;
            default -> false;
        };
    }

    private static int getDefaultPenetrationBlocks(GunType gun) {
        return switch (gun.getCategory()) {
            case SNIPER, RIFLE -> 2;
            case PISTOL -> gun == GunType.DESERT_EAGLE ? 1 : (gun == GunType.REVOLVER_R8 ? 2 : 1);
            case SHOTGUN -> 1;
            case SMG -> 1;
            case MACHINE_GUN -> 1;
            default -> 1;
        };
    }

    private static boolean getDefaultOnlyInScope(GunType gun) {
        return gun.isSniper();
    }

    private static boolean getDefaultOnlyOnGround(GunType gun) {
        return switch (gun.getCategory()) {
            case RIFLE -> true;
            case SNIPER -> gun != GunType.SSG_08;
            case SMG -> true;
            case MACHINE_GUN -> true;
            case PISTOL -> false;
            case SHOTGUN -> false;
            default -> false;
        };
    }

    private static String getDefaultAutoStopType(GunType gun) {
        return switch (gun.getCategory()) {
            case PISTOL, SHOTGUN, SMG -> "Partial";
            default -> "Full";
        };
    }

    private static int getDefaultStopBefore(GunType gun) {
        return gun.isPistol() && gun != GunType.DESERT_EAGLE ? 1 : 2;
    }

    private static int getDefaultStopAfter(GunType gun) {
        return gun == GunType.AWP ? 2 : 1;
    }

    // ==================== GETTERS ====================
    private WeaponSettings getWeaponSettings(@Nullable GunType gun) {
        if (gun == null) return fallbackSettings;
        WeaponSettings settings = weaponSettingsMap.get(gun.name());
        return settings != null ? settings : fallbackSettings;
    }

    public int getDelay(@Nullable GunType gun) {
        return getWeaponSettings(gun).getDelay();
    }

    public float getRange(@Nullable GunType gun) {
        return getWeaponSettings(gun).getRange();
    }

    public Set<String> getRayPoints(@Nullable GunType gun) {
        return getWeaponSettings(gun).getRayPoints();
    }

    public boolean isWallBangEnabled(@Nullable GunType gun) {
        return getWeaponSettings(gun).isWallBangEnabled();
    }

    public double getPenetrationThickness(@Nullable GunType gun) {
        return getWeaponSettings(gun).getPenetrationThickness();
    }

    public boolean isOnlyInScope(@Nullable GunType gun) {
        return getWeaponSettings(gun).isOnlyInScope();
    }

    public boolean isOnlyOnGround(@Nullable GunType gun) {
        return getWeaponSettings(gun).isOnlyOnGround();
    }

    public AutoStop.Mode getAutoStopType(@Nullable GunType gun) {
        return getWeaponSettings(gun).getAutoStopType();
    }

    public float getPartialSpeed(@Nullable GunType gun) {
        return getWeaponSettings(gun).getPartialSpeed();
    }

    public int getStopBeforeTicks(@Nullable GunType gun) {
        return getWeaponSettings(gun).getStopBeforeTicks();
    }

    public int getStopAfterTicks(@Nullable GunType gun) {
        return getWeaponSettings(gun).getStopAfterTicks();
    }

    public void onSafeModeChanged(boolean enabled) {
        if (enabled) {
            for (ModuleStructure module : Initialization.getInstance().getManager().getModuleRepository().allModules()) {
                if (!module.isWorkOnSafeMod() && module.isState()) {
                    module.setState(false, false);
                    Notifications.getInstance().addNotification("Module \"" + module.getName() + "\" disabled due to Safe Mode", 2000);
                }
            }
            ChatMessage.brandmessage("[Settings] Safe mode enabled! Some modules may not work.");
        }
        lastSafeMod = enabled;
    }

    @EventHandler
    public void on(TickEvent e) {
        boolean safeModVal = this.safeMod.isValue();
        if (!lastSafeMod && safeModVal) {
            onSafeModeChanged(true);
        } else if (lastSafeMod && !safeModVal) {
            lastSafeMod = false;
        }
    }

    @Override
    public void setState(boolean state, boolean silent) {
        super.setState(true, silent);
    }

    @Override
    public void setState(boolean state) {
        super.setState(true);
    }

    @Override
    public void setFavorite(boolean favorite) {
        super.setFavorite(true);
    }
}