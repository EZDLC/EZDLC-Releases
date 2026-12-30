package ezdlc.screens.clickgui;

import ezdlc.Initialization;
import ezdlc.countermine.trackers.gun.GunDetector;
import ezdlc.countermine.trackers.gun.GunType;
import ezdlc.modules.impl.misc.Settings;
import ezdlc.modules.module.setting.Setting;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.MultiSelectSetting;
import ezdlc.modules.module.setting.implement.SelectSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;
import ezdlc.util.string.KeyHelper;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.util.*;

public final class WeaponsEditor {

    private static final float LIST_W = 104.0F;
    private static final float COL_GAP = 8.0F;
    private static final float ITEM_H = 16.0F;
    private static final float HEADER_H = 13.0F;
    private static final float ITEM_GAP = 2.5F;
    private static final float SETTING_GAP = 3.5F;

    private record WeaponListEntry(boolean header, String key, String label) {}

    private final UiAnimationState listScroll = new UiAnimationState().setAutoHide(true);
    private final UiAnimationState settingsScroll = new UiAnimationState().setAutoHide(true);
    private final AnimationTimeline openAnim = new AnimationTimeline();
    private final AnimationTimeline weaponSwitchAnim = new AnimationTimeline();

    private final Map<String, Float> weaponHover = new HashMap<>();
    private final Map<String, Float> weaponSelect = new HashMap<>();
    private final Map<Setting, Float> switchAnim = new HashMap<>();
    private final Map<Setting, Float> switchHover = new HashMap<>();
    private final Map<Setting, Float> sliderProg = new HashMap<>();
    private final Map<Setting, Float> sliderHover = new HashMap<>();
    private final Map<Setting, Float> visAnim = new HashMap<>();
    private final Map<Setting, Float> fadeAnim = new HashMap<>();
    private final Map<String, Float> chipAnim = new HashMap<>();
    private final Map<String, Float> chipHover = new HashMap<>();
    private Settings.WeaponSettings lastAutoStopWs = null;
    private boolean lastAutoStopRage = true;
    private final Map<SelectSetting, Boolean> dropdownExpanded = new HashMap<>();
    private final Map<SelectSetting, Float> dropdownAnim = new HashMap<>();
    private final Map<SelectSetting, Float> dropdownBoxHoverAnim = new HashMap<>();
    private final Map<SelectSetting, Map<String, Float>> dropdownHoverAnim = new HashMap<>();
    private final Map<SelectSetting, Map<String, Float>> dropdownSelectAnim = new HashMap<>();

    private boolean inHandMode = false;
    private float inHandHover = 0.0F;
    private float inHandActive = 0.0F;
    private String selectedKey = "AK_47";
    private SliderSettings activeSlider = null;
    private float activeSliderX = 0.0F;
    private float activeSliderW = 0.0F;
    private long lastTime = System.currentTimeMillis();

    public void open() {
        this.activeSlider = null;
        this.dropdownExpanded.clear();
        this.fadeAnim.clear();
        this.lastAutoStopWs = null;
        this.openAnim.setValue(0.0);
        this.openAnim.animate(1.0, 0.35, EasingFunctions.expoOut);
        this.weaponSwitchAnim.setValue(1.0);
        Settings s = Settings.getInstance();
        if (s != null && s.getWeaponSelector() != null) {
            String sel = s.getWeaponSelector().getSelected();
            if (sel != null && !sel.isEmpty()) {
                this.selectedKey = sel;
            }
        }
    }

    private List<WeaponListEntry> getWeaponEntries() {
        List<WeaponListEntry> entries = new ArrayList<>();
        entries.add(new WeaponListEntry(false, "Fallback", "Fallback (Default)"));
        Settings s = Settings.getInstance();
        if (s == null) return entries;

        GunType.Category lastCat = null;
        for (String key : s.getWeaponSettingsMap().keySet()) {
            GunType.Category cat = null;
            try {
                cat = GunType.valueOf(key).getCategory();
            } catch (Exception ignored) {
            }
            if (cat != null && cat != lastCat) {
                entries.add(new WeaponListEntry(true, null, formatCategoryHeader(cat)));
                lastCat = cat;
            }
            entries.add(new WeaponListEntry(false, key, formatWeaponName(key)));
        }
        return entries;
    }

    private static final Map<Identifier, Float> ICON_ASPECT_CACHE = new HashMap<>();

    private static float getIconAspect(Identifier id) {
        if (id == null) return 2.0F;
        return ICON_ASPECT_CACHE.computeIfAbsent(id, key -> {
            String path = "/assets/" + key.getNamespace() + "/" + key.getPath();
            try (var is = WeaponsEditor.class.getResourceAsStream(path)) {
                if (is != null) {
                    byte[] header = is.readNBytes(24);
                    if (header.length >= 24) {
                        int w = ((header[16] & 0xFF) << 24) | ((header[17] & 0xFF) << 16)
                                | ((header[18] & 0xFF) << 8) | (header[19] & 0xFF);
                        int h = ((header[20] & 0xFF) << 24) | ((header[21] & 0xFF) << 16)
                                | ((header[22] & 0xFF) << 8) | (header[23] & 0xFF);
                        if (w > 0 && h > 0) {
                            return (float) w / (float) h;
                        }
                    }
                }
            } catch (Exception ignored) {
            }
            return 2.0F;
        });
    }

    private static Identifier resolveWeaponIcon(String key) {
        if (key == null || key.equalsIgnoreCase("DEFAULT") || key.equalsIgnoreCase("FALLBACK")) return null;
        String file = switch (key) {
            case "PP_BIZON", "BISON" -> "bizon";
            case "CZ75_AUTO" -> "cz75a";
            case "DESERT_EAGLE" -> "deagle";
            case "DUAL_BERETTAS" -> "elite";
            case "FIVE_SEVEN" -> "fiveseven";
            case "GALIL_AR", "GALIL" -> "galilar";
            case "AK_47" -> "ak47";
            case "P2000" -> "hkp2000";
            case "SG_553" -> "sg556";
            case "GLOCK_18" -> "glock";
            case "USP_S" -> "usp_silencer";
            case "M4A1_S" -> "m4a1_silencer";
            case "M4A4" -> "m4a1";
            case "TEC_9" -> "tec9";
            case "SCAR_20" -> "scar20";
            case "SSG_08" -> "ssg08";
            case "MAC_10" -> "mac10";
            case "UMP_45" -> "ump45";
            case "MP5_SD" -> "mp5sd";
            case "MAG_7" -> "mag7";
            case "SAWED_OFF" -> "sawedoff";
            case "REVOLVER_R8" -> "revolver";
            case "ZEUS_X27" -> "taser";
            default -> key.toLowerCase(Locale.ROOT);
        };
        return Identifier.of("ezdlc", "textures/cm/guns/eq_" + file + ".png");
    }

    private static String formatCategoryHeader(GunType.Category cat) {
        return switch (cat) {
            case PISTOL -> "PISTOLS";
            case SHOTGUN -> "SHOTGUNS";
            case SMG -> "SMG";
            case MACHINE_GUN -> "HEAVY";
            case RIFLE -> "RIFLES";
            case SNIPER -> "SNIPERS";
            default -> cat.name();
        };
    }

    private Settings.WeaponSettings resolveActiveWeaponSettings() {
        Settings s = Settings.getInstance();
        if (s == null) return null;

        if (inHandMode) {
            GunDetector gd = Initialization.getInstance() != null && Initialization.getInstance().getManager() != null
                    ? Initialization.getInstance().getManager().getGunDetector()
                    : null;
            GunType hand = gd != null ? gd.getCurrentGun() : null;
            if (hand != null && hand.isWeapon() && s.getWeaponSettingsMap().containsKey(hand.name())) {
                if (!hand.name().equals(selectedKey)) {
                    selectedKey = hand.name();
                    weaponSwitchAnim.setValue(0.0);
                    weaponSwitchAnim.animate(1.0, 0.22, EasingFunctions.quadOut);
                }
                return s.getWeaponSettingsMap().get(hand.name());
            }
            if (!"Fallback".equals(selectedKey)) {
                selectedKey = "Fallback";
                weaponSwitchAnim.setValue(0.0);
                weaponSwitchAnim.animate(1.0, 0.22, EasingFunctions.quadOut);
            }
            return s.getFallbackSettings();
        }

        if ("Fallback".equals(selectedKey)) {
            return s.getFallbackSettings();
        }
        Settings.WeaponSettings ws = s.getWeaponSettingsMap().get(selectedKey);
        return ws != null ? ws : s.getFallbackSettings();
    }

    public void render(DrawContext context, float mouseX, float mouseY, float delta, float alpha,
                       float x, float y, float w, float h) {
        openAnim.update();
        weaponSwitchAnim.update();
        float openVal = openAnim.getValue();
        float effAlpha = alpha * Math.min(1.0F, openVal * 1.4F);
        if (effAlpha <= 0.001F) return;

        long now = System.currentTimeMillis();
        float dt = Math.min(0.05F, Math.max(0.001F, (now - lastTime) / 1000.0F));
        lastTime = now;

        Settings.WeaponSettings activeWs = resolveActiveWeaponSettings();

        float inHandH = 20.0F;
        boolean overInHand = mouseX >= x && mouseX <= x + LIST_W && mouseY >= y && mouseY <= y + inHandH;
        inHandHover = MathHelper.lerp(14.0F * dt, inHandHover, overInHand ? 1.0F : 0.0F);
        inHandActive = MathHelper.lerp(12.0F * dt, inHandActive, inHandMode ? 1.0F : 0.0F);

        int inHandBg = ColorMath.interpolate(
                ColorMath.rgba(16, 20, 30, 220),
                ColorMath.withAlpha(UiColorUtils.getAccent(), 0.24F),
                inHandActive
        );
        if (inHandHover > 0.01F && !inHandMode) {
            inHandBg = ColorMath.interpolate(inHandBg, ColorMath.rgba(26, 32, 46, 235), inHandHover);
        }
        Render2D.rect(x, y, LIST_W, inHandH, ColorMath.withAlpha(inHandBg, effAlpha), 5.0F);

        int inHandBorder = ColorMath.interpolate(UiColorUtils.getCardBorder(), UiColorUtils.getAccent(), Math.max(inHandActive, inHandHover * 0.5F));
        Render2D.outline(x, y, LIST_W, inHandH, 0.7F, ColorMath.withAlpha(inHandBorder, effAlpha), 5.0F);

        int dotCol = inHandMode ? ColorMath.rgba(46, 204, 113, 255) : UiColorUtils.getTextMuted();
        Render2D.rect(x + 7.0F, y + (inHandH - 4.0F) / 2.0F, 4.0F, 4.0F, ColorMath.withAlpha(dotCol, effAlpha), 2.0F);

        int inHandTextCol = ColorMath.interpolate(UiColorUtils.getTextSoft(), ColorMath.WHITE, Math.max(inHandActive, inHandHover));
        Fonts.INTER_SEMIBOLD.draw("In Hand", x + 15.0F, y + (inHandH - 6.5F) / 2.0F, 6.5F, ColorMath.withAlpha(inHandTextCol, effAlpha));

        float listY = y + inHandH + 5.0F;
        float listH = h - inHandH - 5.0F;
        Render2D.rect(x, listY, LIST_W, listH, ColorMath.withAlpha(ColorMath.rgba(12, 16, 24, 180), effAlpha), 5.5F);
        Render2D.outline(x, listY, LIST_W, listH, 0.65F, ColorMath.withAlpha(UiColorUtils.getCardBorder(), effAlpha), 5.5F);

        List<WeaponListEntry> entries = getWeaponEntries();
        float totalListH = 4.0F;
        for (WeaponListEntry entry : entries) {
            totalListH += (entry.header() ? HEADER_H : ITEM_H) + ITEM_GAP;
        }
        listScroll.update(totalListH, listH - 4.0F);
        listScroll.updateHover(mouseX, mouseY);

        ScissorStackUtils.push(context, x + 1.0F, listY + 2.0F, LIST_W - 2.0F, listH - 4.0F);
        float listIconH = 8.5F;
        float maxListIconW = 0.0F;
        for (WeaponListEntry e : entries) {
            if (!e.header()) {
                Identifier ic = resolveWeaponIcon(e.key());
                if (ic != null) {
                    maxListIconW = Math.max(maxListIconW, listIconH * getIconAspect(ic));
                }
            }
        }
        float textOffsetX = maxListIconW > 0.0F ? 7.0F + maxListIconW + 5.0F : 9.0F;

        float iy = listY + 3.0F + listScroll.getScroll();
        for (WeaponListEntry entry : entries) {
            float eh = entry.header() ? HEADER_H : ITEM_H;
            if (iy + eh >= listY && iy <= listY + listH) {
                if (entry.header()) {
                    float labelW = Fonts.INTER_BOLD.getWidth(entry.label(), 5.0F);
                    float labelX = x + (LIST_W - labelW) / 2.0F;
                    Fonts.INTER_BOLD.draw(entry.label(), labelX, iy + 4.0F, 5.0F,
                            ColorMath.withAlpha(UiColorUtils.getTextMuted(), 0.75F * effAlpha));
                    float leftLineW = (labelX - 4.0F) - (x + 6.0F);
                    if (leftLineW > 4.0F) {
                        Render2D.rect(x + 6.0F, iy + 6.2F, leftLineW, 0.6F,
                                ColorMath.withAlpha(UiColorUtils.getCardBorder(), 0.6F * effAlpha), 0.3F);
                    }
                    float rightLineX = labelX + labelW + 4.0F;
                    float rightLineW = (x + LIST_W - 6.0F) - rightLineX;
                    if (rightLineW > 4.0F) {
                        Render2D.rect(rightLineX, iy + 6.2F, rightLineW, 0.6F,
                                ColorMath.withAlpha(UiColorUtils.getCardBorder(), 0.6F * effAlpha), 0.3F);
                    }
                } else {
                    String key = entry.key();
                    boolean isSel = key.equals(selectedKey);
                    boolean hov = mouseX >= x + 3.0F && mouseX <= x + LIST_W - 3.0F && mouseY >= iy && mouseY <= iy + ITEM_H
                            && mouseY >= listY && mouseY <= listY + listH;

                    float curHov = weaponHover.getOrDefault(key, 0.0F);
                    curHov = MathHelper.lerp(14.0F * dt, curHov, hov ? 1.0F : 0.0F);
                    weaponHover.put(key, curHov);

                    float curSel = weaponSelect.getOrDefault(key, isSel ? 1.0F : 0.0F);
                    curSel = MathHelper.lerp(12.0F * dt, curSel, isSel ? 1.0F : 0.0F);
                    weaponSelect.put(key, curSel);

                    float itemW = LIST_W - 6.0F;
                    if (curHov > 0.01F && curSel < 0.99F) {
                        Render2D.rect(x + 3.0F, iy, itemW, ITEM_H,
                                ColorMath.withAlpha(ColorMath.rgba(255, 255, 255, 14), curHov * (1.0F - curSel) * effAlpha), 4.0F);
                    }
                    if (curSel > 0.01F) {
                        Render2D.rect(x + 3.0F, iy, itemW, ITEM_H,
                                ColorMath.withAlpha(UiColorUtils.getAccent(), 0.22F * curSel * effAlpha), 4.0F);
                        Render2D.rect(x + 4.0F, iy + 3.0F, 1.5F, ITEM_H - 6.0F,
                                ColorMath.withAlpha(UiColorUtils.getAccent(), curSel * effAlpha), 1.0F);
                    }

                    int txtCol = ColorMath.interpolate(UiColorUtils.getTextSoft(), ColorMath.WHITE, Math.max(curSel, curHov * 0.8F));
                    Identifier icon = resolveWeaponIcon(entry.key());
                    if (icon != null) {
                        float iconW = listIconH * getIconAspect(icon);
                        float iconX = x + 7.0F + (maxListIconW - iconW) / 2.0F;
                        Render2D.texture(icon, iconX, iy + (ITEM_H - listIconH) / 2.0F, iconW, listIconH, ColorMath.withAlpha(txtCol, effAlpha));
                        Fonts.INTER_MEDIUM.draw(trimText(entry.label(), itemW - textOffsetX - 3.0F, 6.0F),
                                x + textOffsetX, iy + (ITEM_H - 6.0F) / 2.0F, 6.0F, ColorMath.withAlpha(txtCol, effAlpha));
                    } else {
                        String trimmed = trimText(entry.label(), itemW - 10.0F, 6.0F);
                        float labelW = Fonts.INTER_MEDIUM.getWidth(trimmed, 6.0F);
                        Fonts.INTER_MEDIUM.draw(trimmed,
                                x + 3.0F + (itemW - labelW) / 2.0F, iy + (ITEM_H - 6.0F) / 2.0F, 6.0F, ColorMath.withAlpha(txtCol, effAlpha));
                    }
                }
            }
            iy += eh + ITEM_GAP;
        }
        ScissorStackUtils.pop(context);
        listScroll.render(context, x + LIST_W - 3.5F, listY + 3.0F, listH - 6.0F, totalListH, effAlpha);

        float rightX = x + LIST_W + COL_GAP;
        float rightW = w - LIST_W - COL_GAP;

        float headerH = 22.0F;
        Render2D.rect(rightX, y, rightW, headerH, ColorMath.withAlpha(ColorMath.rgba(14, 18, 28, 220), effAlpha), 5.5F);
        Render2D.outline(rightX, y, rightW, headerH, 0.65F, ColorMath.withAlpha(UiColorUtils.getCardBorder(), effAlpha), 5.5F);

        String title = formatWeaponName(selectedKey);
        Identifier headerIcon = resolveWeaponIcon(selectedKey);
        if (headerIcon != null) {
            float headerIconH = 11.5F;
            float headerIconW = headerIconH * getIconAspect(headerIcon);
            Render2D.texture(headerIcon, rightX + 8.0F, y + (headerH - headerIconH) / 2.0F, headerIconW, headerIconH, ColorMath.withAlpha(ColorMath.WHITE, effAlpha));
            Fonts.INTER_BOLD.draw(title, rightX + 8.0F + headerIconW + 5.0F, y + (headerH - 7.5F) / 2.0F, 7.5F, ColorMath.withAlpha(ColorMath.WHITE, effAlpha));
        } else {
            Fonts.INTER_BOLD.draw(title, rightX + 8.0F, y + (headerH - 7.5F) / 2.0F, 7.5F, ColorMath.withAlpha(ColorMath.WHITE, effAlpha));
        }

        String catLabel = resolveCategoryLabel(selectedKey);
        if (inHandMode) {
            catLabel = "IN HAND · " + catLabel;
        }
        float catW = Fonts.INTER_SEMIBOLD.getWidth(catLabel, 5.5F);
        int badgeCol = inHandMode ? ColorMath.rgba(46, 204, 113, 255) : UiColorUtils.getAccent();
        Render2D.rect(rightX + rightW - catW - 14.0F, y + 5.0F, catW + 8.0F, 12.0F,
                ColorMath.withAlpha(badgeCol, 0.18F * effAlpha), 3.0F);
        Fonts.INTER_SEMIBOLD.draw(catLabel, rightX + rightW - catW - 10.0F, y + 8.0F, 5.5F,
                ColorMath.withAlpha(badgeCol, effAlpha));

        float bodyY = y + headerH + 5.0F;
        float bodyH = h - headerH - 5.0F;
        Render2D.rect(rightX, bodyY, rightW, bodyH, ColorMath.withAlpha(ColorMath.rgba(12, 16, 24, 180), effAlpha), 5.5F);
        Render2D.outline(rightX, bodyY, rightW, bodyH, 0.65F, ColorMath.withAlpha(UiColorUtils.getCardBorder(), effAlpha), 5.5F);

        if (activeWs == null) return;

        float swAlpha = effAlpha * Math.min(1.0F, weaponSwitchAnim.getValue() * 1.4F);
        float innerX = rightX + 8.0F;
        float innerW = rightW - 16.0F;

        boolean curRage = activeWs.isRageAutoStopType();
        if (activeWs != lastAutoStopWs) {
            lastAutoStopWs = activeWs;
            lastAutoStopRage = curRage;
        } else if (curRage != lastAutoStopRage) {
            lastAutoStopRage = curRage;
            applyAutoStopTypeTransition(activeWs, curRage);
        }

        List<Setting> settings = activeWs.getSettings();
        float totalSettingsH = 8.0F;
        for (Setting s : settings) {
            float targetVis = isWeaponSettingVisible(activeWs, s) ? 1.0F : 0.0F;
            float curVis = visAnim.getOrDefault(s, targetVis);
            float step = 6.5F * dt;
            if (curVis < targetVis) {
                curVis = Math.min(targetVis, curVis + step);
            } else if (curVis > targetVis) {
                curVis = Math.max(targetVis, curVis - step);
            }
            visAnim.put(s, curVis);

            float curFade = fadeAnim.getOrDefault(s, 1.0F);
            if (curFade < 1.0F) {
                curFade = Math.min(1.0F, curFade + 7.5F * dt);
                fadeAnim.put(s, curFade);
            }

            if (s instanceof SelectSetting select && isDropdownSelect(select)) {
                boolean expanded = dropdownExpanded.getOrDefault(select, false);
                float targetDrop = expanded ? 1.0F : 0.0F;
                float curDrop = dropdownAnim.getOrDefault(select, targetDrop);
                curDrop = MathHelper.lerp(14.0F * dt, curDrop, targetDrop);
                if (Math.abs(curDrop - targetDrop) < 0.001F) curDrop = targetDrop;
                dropdownAnim.put(select, curDrop);
            }
            if (curVis > 0.001F) {
                float easedVis = (float) EasingFunctions.cubicOut.ease(curVis);
                totalSettingsH += (getSettingHeight(s) + SETTING_GAP) * easedVis;
            }
        }

        settingsScroll.update(totalSettingsH, bodyH - 4.0F);
        settingsScroll.updateHover(mouseX, mouseY);

        ScissorStackUtils.push(context, rightX + 1.0F, bodyY + 2.0F, rightW - 2.0F, bodyH - 4.0F);
        float curY = bodyY + 6.0F + settingsScroll.getScroll();
        boolean hasPrevVisible = false;
        for (Setting s : settings) {
            float curVis = visAnim.getOrDefault(s, isWeaponSettingVisible(activeWs, s) ? 1.0F : 0.0F);
            if (curVis <= 0.001F) continue;
            float easedVis = (float) EasingFunctions.cubicOut.ease(curVis);
            float easedFade = (float) EasingFunctions.cubicOut.ease(fadeAnim.getOrDefault(s, 1.0F));
            if (hasPrevVisible) {
                float divY = curY - (SETTING_GAP * easedVis) / 2.0F - 0.3F;
                if (divY >= bodyY + 2.0F && divY <= bodyY + bodyH - 2.0F) {
                    Render2D.rect(innerX, divY, innerW, 0.6F,
                            ColorMath.withAlpha(UiColorUtils.getCardBorder(), 0.55F * swAlpha * easedVis * easedFade), 0.3F);
                }
            }
            float sh = getSettingHeight(s) * easedVis;
            if (curY + sh >= bodyY && curY <= bodyY + bodyH) {
                boolean clipped = false;
                if (easedVis < 0.999F) {
                    float clipY1 = Math.max(curY, bodyY + 2.0F);
                    float clipY2 = Math.min(curY + sh, bodyY + bodyH - 2.0F);
                    clipped = clipY2 > clipY1 && ScissorStackUtils.push(context, rightX + 1.0F, clipY1, rightW - 2.0F, clipY2 - clipY1);
                }
                if (easedVis >= 0.999F || clipped) {
                    renderWeaponSetting(context, s, innerX, curY, innerW, getSettingHeight(s), mouseX, mouseY, dt, swAlpha * easedVis * easedFade);
                }
                if (clipped) {
                    ScissorStackUtils.pop(context);
                }
            }
            hasPrevVisible = true;
            curY += (getSettingHeight(s) + SETTING_GAP) * easedVis;
        }
        ScissorStackUtils.pop(context);
        settingsScroll.render(context, rightX + rightW - 3.5F, bodyY + 3.0F, bodyH - 6.0F, totalSettingsH, effAlpha);
    }

    private void renderWeaponSetting(DrawContext context, Setting s, float x, float y, float w, float h,
                                     float mouseX, float mouseY, float dt, float alpha) {
        String label = cleanSettingName(s.getName());
        if (s instanceof BooleanSetting bool) {
            float cur = switchAnim.getOrDefault(bool, bool.isValue() ? 1.0F : 0.0F);
            cur = MathHelper.lerp(14.0F * dt, cur, bool.isValue() ? 1.0F : 0.0F);
            switchAnim.put(bool, cur);

            boolean hov = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
            float curHov = switchHover.getOrDefault(bool, 0.0F);
            curHov = MathHelper.lerp(14.0F * dt, curHov, hov ? 1.0F : 0.0F);
            switchHover.put(bool, curHov);

            int textCol = ColorMath.interpolate(UiColorUtils.getTextSoft(), ColorMath.WHITE, Math.max(cur, curHov));
            Fonts.INTER_MEDIUM.draw(label, x, y + (h - 6.5F) / 2.0F, 6.5F, ColorMath.withAlpha(textCol, alpha));

            float swX = x + w - SettingControlRenderer.SWITCH_WIDTH;
            float swY = y + (h - SettingControlRenderer.SWITCH_HEIGHT) / 2.0F;
            if (bool.getKey() != GLFW.GLFW_KEY_UNKNOWN) {
                String bindTxt = KeyHelper.getBindName(bool.getKey(), bool.getType());
                float btw = Fonts.INTER_MEDIUM.getWidth(bindTxt, 5.0F);
                float badgeW = btw + 5.0F;
                float badgeH = 9.0F;
                float badgeX = swX - badgeW - 4.0F;
                float badgeY = y + (h - badgeH) / 2.0F;
                Render2D.rect(badgeX, badgeY, badgeW, badgeH, ColorMath.withAlpha(UiColorUtils.getAccent(), 0.22F * alpha), 2.5F);
                Render2D.outline(badgeX, badgeY, badgeW, badgeH, 0.5F, ColorMath.withAlpha(UiColorUtils.getAccent(), 0.55F * alpha), 2.5F);
                Fonts.INTER_MEDIUM.draw(bindTxt, badgeX + 2.5F, badgeY + (badgeH - 5.0F) / 2.0F, 5.0F, ColorMath.withAlpha(ColorMath.WHITE, alpha));
            }
            SettingControlRenderer.renderSwitch(context, swX, swY, cur, curHov, alpha);
        } else if (s instanceof SliderSettings slider) {
            float min = slider.getMin();
            float max = slider.getMax();
            float val = slider.getValue();
            float targetProg = (max > min) ? MathHelper.clamp((val - min) / (max - min), 0.0F, 1.0F) : 0.0F;
            float curProg = sliderProg.getOrDefault(slider, targetProg);
            curProg = MathHelper.lerp(activeSlider == slider ? 0.5F : 14.0F * dt, curProg, targetProg);
            sliderProg.put(slider, curProg);

            float slH = 9.0F;
            float slY = y + 11.0F;
            boolean hov = mouseX >= x && mouseX <= x + w && mouseY >= slY - 2.0F && mouseY <= slY + slH + 2.0F;
            float curHov = sliderHover.getOrDefault(slider, 0.0F);
            curHov = MathHelper.lerp(14.0F * dt, curHov, (hov || activeSlider == slider) ? 1.0F : 0.0F);
            sliderHover.put(slider, curHov);

            Fonts.INTER_MEDIUM.draw(label, x, y + 1.0F, 6.5F, ColorMath.withAlpha(UiColorUtils.getTextSoft(), alpha));
            if (slider.getKey() != GLFW.GLFW_KEY_UNKNOWN) {
                String bindTxt = KeyHelper.getBindName(slider.getKey(), slider.getType());
                float nameW = Fonts.INTER_MEDIUM.getWidth(label, 6.5F);
                float btw = Fonts.INTER_MEDIUM.getWidth(bindTxt, 5.0F);
                float badgeW = btw + 4.5F;
                float badgeH = 8.0F;
                float badgeX = x + nameW + 4.0F;
                float badgeY = y + 0.5F;
                float bgAlpha = slider.isBindActive() ? 0.42F : 0.20F;
                Render2D.rect(badgeX, badgeY, badgeW, badgeH, ColorMath.withAlpha(UiColorUtils.getAccent(), bgAlpha * alpha), 2.5F);
                Render2D.outline(badgeX, badgeY, badgeW, badgeH, 0.5F, ColorMath.withAlpha(UiColorUtils.getAccent(), 0.55F * alpha), 2.5F);
                Fonts.INTER_MEDIUM.draw(bindTxt, badgeX + 2.25F, badgeY + (badgeH - 5.0F) / 2.0F, 5.0F, ColorMath.withAlpha(ColorMath.WHITE, alpha));
            }

            String valStr = slider.isInteger() ? String.valueOf(Math.round(val)) : String.format(Locale.US, "%.2f", val);
            float valW = Fonts.INTER_MEDIUM.getWidth(valStr, 6.5F);
            int valCol = ColorMath.interpolate(ColorMath.WHITE, UiColorUtils.getAccent(), curHov);
            Fonts.INTER_MEDIUM.draw(valStr, x + w - valW, y + 1.0F, 6.5F, ColorMath.withAlpha(valCol, alpha));

            SettingControlRenderer.renderSlider(context, x, slY, w, slH, curProg, curHov, alpha);
        } else if (s instanceof MultiSelectSetting multi) {
            renderChips(label, multi.getName(), multi.getList(), multi::isSelected, x, y, w, mouseX, mouseY, dt, alpha);
        } else if (s instanceof SelectSetting select) {
            if (isDropdownSelect(select)) {
                renderDropdownSelect(context, label, select, x, y, w, mouseX, mouseY, dt, alpha);
            } else {
                renderChips(label, select.getName(), select.getList(), select::isSelected, x, y, w, mouseX, mouseY, dt, alpha);
            }
        }
    }

    private void renderChips(String label, String settingName, List<String> opts,
                             java.util.function.Predicate<String> isSelected,
                             float x, float y, float w, float mouseX, float mouseY, float dt, float alpha) {
        Fonts.INTER_MEDIUM.draw(label, x, y + 1.0F, 6.5F, ColorMath.withAlpha(UiColorUtils.getTextSoft(), alpha));
        float chipY = y + 11.0F;
        float chipH = 13.0F;
        float gap = 4.0F;
        float chipW = (w - gap * (opts.size() - 1)) / Math.max(1, opts.size());
        float cx = x;
        for (String opt : opts) {
            boolean active = isSelected.test(opt);
            boolean hov = mouseX >= cx && mouseX <= cx + chipW && mouseY >= chipY && mouseY <= chipY + chipH;
            String chipKey = settingName + ":" + opt;
            float curAct = chipAnim.getOrDefault(chipKey, active ? 1.0F : 0.0F);
            curAct = MathHelper.lerp(14.0F * dt, curAct, active ? 1.0F : 0.0F);
            chipAnim.put(chipKey, curAct);
            float curHov = chipHover.getOrDefault(chipKey, 0.0F);
            curHov = MathHelper.lerp(14.0F * dt, curHov, hov ? 1.0F : 0.0F);
            chipHover.put(chipKey, curHov);

            int bg = ColorMath.interpolate(ColorMath.rgba(20, 26, 38, 220), ColorMath.withAlpha(UiColorUtils.getAccent(), 0.30F), curAct);
            if (curHov > 0.01F && !active) {
                bg = ColorMath.interpolate(bg, ColorMath.rgba(30, 38, 54, 235), curHov);
            }
            int ol = ColorMath.interpolate(UiColorUtils.getCardBorder(), UiColorUtils.getAccent(), curAct);
            Render2D.rect(cx, chipY, chipW, chipH, ColorMath.withAlpha(bg, alpha), 3.5F);
            Render2D.outline(cx, chipY, chipW, chipH, 0.6F, ColorMath.withAlpha(ol, alpha), 3.5F);

            int tc = ColorMath.interpolate(UiColorUtils.getTextSoft(), ColorMath.WHITE, Math.max(curAct, curHov));
            float tw = Fonts.INTER_MEDIUM.getWidth(opt, 5.8F);
            Fonts.INTER_MEDIUM.draw(opt, cx + (chipW - tw) / 2.0F, chipY + (chipH - 5.8F) / 2.0F, 5.8F, ColorMath.withAlpha(tc, alpha));
            cx += chipW + gap;
        }
    }

    private void renderDropdownSelect(DrawContext context, String label, SelectSetting select,
                                      float x, float y, float w, float mouseX, float mouseY, float dt, float alpha) {
        Fonts.INTER_MEDIUM.draw(label, x, y + 1.0F, 6.5F, ColorMath.withAlpha(UiColorUtils.getTextSoft(), alpha));

        float boxH = 13.0F;
        float boxY = y + 11.0F;
        boolean boxHovered = mouseX >= x && mouseX <= x + w && mouseY >= boxY && mouseY <= boxY + boxH;

        float curBoxHov = dropdownBoxHoverAnim.getOrDefault(select, 0.0F);
        curBoxHov = MathHelper.lerp(16.0F * dt, curBoxHov, boxHovered ? 1.0F : 0.0F);
        if (Math.abs(curBoxHov - (boxHovered ? 1.0F : 0.0F)) < 0.001F) curBoxHov = boxHovered ? 1.0F : 0.0F;
        dropdownBoxHoverAnim.put(select, curBoxHov);

        float curDrop = dropdownAnim.getOrDefault(select, 0.0F);

        int boxInactiveBg = ColorMath.interpolate(ColorMath.rgba(22, 28, 38, 255), ColorMath.rgba(28, 36, 48, 255), curBoxHov);
        int boxActiveBg = ColorMath.withAlpha(UiColorUtils.getAccent(), 0.18F);
        int boxBg = ColorMath.interpolate(boxInactiveBg, boxActiveBg, curDrop);
        Render2D.rect(x, boxY, w, boxH, ColorMath.withAlpha(boxBg, alpha), 3.0F);

        int boxBorder = ColorMath.interpolate(UiColorUtils.getCardBorder(), UiColorUtils.getAccent(), Math.max(curBoxHov * 0.45F, curDrop));
        Render2D.outline(x, boxY, w, boxH, 0.6F + 0.4F * curDrop, ColorMath.withAlpha(boxBorder, alpha), 3.0F);

        String sel = select.getSelected();
        Fonts.INTER_MEDIUM.draw(sel != null ? sel : "", x + 5.0F, boxY + (boxH - 6.5F) / 2.0F, 6.5F, ColorMath.withAlpha(ColorMath.WHITE, alpha));

        int caretCol = ColorMath.interpolate(UiColorUtils.getTextMuted(), UiColorUtils.getAccent(), curDrop);
        GuiDrawContext.drawCaret(context, x + w - 8.0F, boxY + boxH / 2.0F, 4.0F, curDrop * 90.0F, ColorMath.withAlpha(caretCol, alpha));

        if (curDrop > 0.01F) {
            float listTotalH = select.getList().size() * 13.0F + 1.0F;
            float curExpandedH = listTotalH * curDrop;
            float dropY = boxY + boxH + 2.5F;

            if (ScissorStackUtils.push(context, x - 1.0F, dropY, w + 2.0F, curExpandedH)) {
                Render2D.rect(x, dropY, w, curExpandedH, ColorMath.withAlpha(ColorMath.rgba(14, 18, 26, 225), alpha * curDrop), 3.0F);
                Render2D.outline(x, dropY, w, curExpandedH, 0.6F, ColorMath.withAlpha(UiColorUtils.getAccent(), 0.35F * alpha * curDrop), 3.0F);

                float slideY = (1.0F - curDrop) * -5.0F;
                float optY = dropY + 1.0F + slideY;
                Map<String, Float> hoverMap = dropdownHoverAnim.computeIfAbsent(select, k -> new HashMap<>());
                Map<String, Float> selectMap = dropdownSelectAnim.computeIfAbsent(select, k -> new HashMap<>());

                for (String opt : select.getList()) {
                    boolean optHovered = (mouseY >= dropY && mouseY <= dropY + curExpandedH)
                            && (mouseX >= x && mouseX <= x + w && mouseY >= optY && mouseY <= optY + 12.0F);
                    float optHov = hoverMap.getOrDefault(opt, 0.0F);
                    optHov = MathHelper.lerp(14.0F * dt, optHov, optHovered ? 1.0F : 0.0F);
                    if (Math.abs(optHov - (optHovered ? 1.0F : 0.0F)) < 0.001F) optHov = optHovered ? 1.0F : 0.0F;
                    hoverMap.put(opt, optHov);

                    boolean isSel = opt.equals(select.getSelected());
                    float targetSel = isSel ? 1.0F : 0.0F;
                    float curSel = selectMap.getOrDefault(opt, targetSel);
                    curSel = MathHelper.lerp(13.0F * dt, curSel, targetSel);
                    if (Math.abs(curSel - targetSel) < 0.001F) curSel = targetSel;
                    selectMap.put(opt, curSel);

                    if (curSel > 0.01F) {
                        Render2D.rect(x + 1.0F, optY, w - 2.0F, 12.0F, ColorMath.withAlpha(UiColorUtils.getAccent(), 0.18F * curSel * alpha * curDrop), 2.0F);
                        float barH = 7.0F * curSel;
                        float barY = optY + 2.5F + (7.0F - barH) / 2.0F;
                        Render2D.rect(x + 2.0F, barY, 2.0F, barH, ColorMath.withAlpha(UiColorUtils.getAccent(), curSel * alpha * curDrop), 1.0F);
                    }
                    if (optHov > 0.01F && curSel < 0.99F) {
                        int bgCol = ColorMath.rgba(255, 255, 255, Math.round(18 * optHov * (1.0F - curSel)));
                        Render2D.rect(x + 1.0F, optY, w - 2.0F, 12.0F, ColorMath.withAlpha(bgCol, alpha * curDrop), 2.0F);
                    }

                    int baseCol = ColorMath.interpolate(UiColorUtils.getTextSoft(), UiColorUtils.getAccent(), curSel);
                    int optTextCol = ColorMath.interpolate(baseCol, ColorMath.WHITE, optHov);
                    float textOffset = 6.0F + curSel * 2.0F + optHov * (1.0F - curSel) * 1.5F;
                    Fonts.INTER_MEDIUM.draw(opt, x + textOffset, optY + 2.5F, 6.5F, ColorMath.withAlpha(optTextCol, alpha * curDrop));

                    optY += 13.0F;
                }
                ScissorStackUtils.pop(context);
            }
        }
    }

    public boolean mouseClicked(double mx, double my, int button, float x, float y, float w, float h) {
        float inHandH = 20.0F;
        if (button == 0 && mx >= x && mx <= x + LIST_W && my >= y && my <= y + inHandH) {
            inHandMode = !inHandMode;
            weaponSwitchAnim.setValue(0.0);
            weaponSwitchAnim.animate(1.0, 0.22, EasingFunctions.quadOut);
            return true;
        }

        float listY = y + inHandH + 5.0F;
        float listH = h - inHandH - 5.0F;
        if (mx >= x && mx <= x + LIST_W && my >= listY && my <= listY + listH) {
            if (listScroll.mouseClicked(mx, my)) return true;
            if (button == 0) {
                List<WeaponListEntry> entries = getWeaponEntries();
                float listIconH = 8.5F;
        float maxListIconW = 0.0F;
        for (WeaponListEntry e : entries) {
            if (!e.header()) {
                Identifier ic = resolveWeaponIcon(e.key());
                if (ic != null) {
                    maxListIconW = Math.max(maxListIconW, listIconH * getIconAspect(ic));
                }
            }
        }
        float textOffsetX = maxListIconW > 0.0F ? 7.0F + maxListIconW + 5.0F : 9.0F;

        float iy = listY + 3.0F + listScroll.getScroll();
                for (WeaponListEntry entry : entries) {
                    float eh = entry.header() ? HEADER_H : ITEM_H;
                    if (!entry.header() && my >= iy && my <= iy + eh) {
                        String key = entry.key();
                        inHandMode = false;
                        if (!key.equals(selectedKey)) {
                            selectedKey = key;
                            weaponSwitchAnim.setValue(0.0);
                            weaponSwitchAnim.animate(1.0, 0.22, EasingFunctions.quadOut);
                            Settings s = Settings.getInstance();
                            if (s != null && s.getWeaponSelector() != null && !"Fallback".equals(key)) {
                                s.getWeaponSelector().setSelected(key);
                            }
                        }
                        return true;
                    }
                    iy += eh + ITEM_GAP;
                }
            }
            return true;
        }

        float rightX = x + LIST_W + COL_GAP;
        float rightW = w - LIST_W - COL_GAP;
        float bodyY = y + 27.0F;
        float bodyH = h - 27.0F;
        if (mx >= rightX && mx <= rightX + rightW && my >= bodyY && my <= bodyY + bodyH) {
            if (settingsScroll.mouseClicked(mx, my)) return true;
            Settings.WeaponSettings activeWs = resolveActiveWeaponSettings();
            if (activeWs == null) return true;

            float innerX = rightX + 8.0F;
            float innerW = rightW - 16.0F;
            float curY = bodyY + 6.0F + settingsScroll.getScroll();
            for (Setting s : activeWs.getSettings()) {
                float curVis = visAnim.getOrDefault(s, isWeaponSettingVisible(activeWs, s) ? 1.0F : 0.0F);
                if (curVis <= 0.001F) continue;
                float easedVis = (float) EasingFunctions.cubicOut.ease(curVis);
                float baseH = getSettingHeight(s);
                float sh = baseH * easedVis;
                if (curVis > 0.5F && mx >= innerX && mx <= innerX + innerW && my >= curY && my <= curY + sh) {
                    if (s instanceof BooleanSetting bool) {
                        if (button == 1) {
                            ClickGui.INSTANCE.openKeyPopup(bool, mx, my);
                        } else if (button == 0) {
                            bool.setValue(!bool.isValue());
                        }
                        return true;
                    } else if (s instanceof SliderSettings slider) {
                        if (button == 1) {
                            ClickGui.INSTANCE.openKeyPopup(slider, mx, my);
                        } else if (button == 0) {
                            activeSlider = slider;
                            activeSliderX = innerX;
                            activeSliderW = innerW;
                            updateSlider(slider, innerX, innerW, mx);
                        }
                        return true;
                    } else if (s instanceof MultiSelectSetting multi && button == 0) {
                        List<String> opts = multi.getList();
                        float chipY = curY + 11.0F;
                        float chipH = 13.0F;
                        float gap = 4.0F;
                        float chipW = (innerW - gap * (opts.size() - 1)) / Math.max(1, opts.size());
                        if (my >= chipY && my <= chipY + chipH) {
                            float cx = innerX;
                            for (String opt : opts) {
                                if (mx >= cx && mx <= cx + chipW) {
                                    multi.toggle(opt);
                                    return true;
                                }
                                cx += chipW + gap;
                            }
                        }
                        return true;
                    } else if (s instanceof SelectSetting select) {
                        if (isDropdownSelect(select)) {
                            float boxH = 13.0F;
                            float boxY = curY + 11.0F;
                            if (my <= boxY + boxH) {
                                if (button == 1 || button == 2) {
                                    ClickGui.INSTANCE.openKeyPopup(select, mx, my);
                                } else if (button == 0) {
                                    boolean nextState = !dropdownExpanded.getOrDefault(select, false);
                                    dropdownExpanded.clear();
                                    dropdownExpanded.put(select, nextState);
                                }
                            } else if (button == 0) {
                                float curDrop = dropdownAnim.getOrDefault(select, 0.0F);
                                if (curDrop > 0.2F) {
                                    float listTotalH = select.getList().size() * 13.0F + 1.0F;
                                    float curExpandedH = listTotalH * curDrop;
                                    float dropY = boxY + boxH + 2.5F;
                                    if (my >= dropY && my <= dropY + curExpandedH) {
                                        float slideY = (1.0F - curDrop) * -5.0F;
                                        float optY = dropY + 1.0F + slideY;
                                        for (String opt : select.getList()) {
                                            if (my >= optY && my <= optY + 12.0F) {
                                                select.setSelected(opt);
                                                dropdownExpanded.put(select, false);
                                                break;
                                            }
                                            optY += 13.0F;
                                        }
                                    }
                                }
                            }
                            return true;
                        }
                        if (button == 1) {
                            ClickGui.INSTANCE.openKeyPopup(select, mx, my);
                        } else if (button == 0) {
                            List<String> opts = select.getList();
                            float chipY = curY + 11.0F;
                            float chipH = 13.0F;
                            float gap = 4.0F;
                            float chipW = (innerW - gap * (opts.size() - 1)) / Math.max(1, opts.size());
                            if (my >= chipY && my <= chipY + chipH) {
                                float cx = innerX;
                                for (String opt : opts) {
                                    if (mx >= cx && mx <= cx + chipW) {
                                        select.setSelected(opt);
                                        return true;
                                    }
                                    cx += chipW + gap;
                                }
                            }
                        }
                        return true;
                    }
                }
                curY += (baseH + SETTING_GAP) * easedVis;
            }
            return true;
        }
        return false;
    }

    public boolean mouseDragged(double mx, double my, int button, float x, float y, float w, float h) {
        if (listScroll.mouseDragged(mx, my) || settingsScroll.mouseDragged(mx, my)) {
            return true;
        }
        if (activeSlider != null && button == 0) {
            updateSlider(activeSlider, activeSliderX, activeSliderW, mx);
            return true;
        }
        return false;
    }

    public void mouseReleased(int button) {
        listScroll.mouseReleased();
        settingsScroll.mouseReleased();
        if (button == 0) {
            activeSlider = null;
        }
    }

    public boolean mouseScrolled(double mx, double my, double amount, float x, float y, float w, float h) {
        if (mx >= x && mx <= x + LIST_W && my >= y + 25.0F && my <= y + h) {
            listScroll.scroll((float) (amount * 6.0));
            return true;
        }
        float rightX = x + LIST_W + COL_GAP;
        if (mx >= rightX && mx <= x + w && my >= y + 27.0F && my <= y + h) {
            settingsScroll.scroll((float) (amount * 6.0));
            return true;
        }
        return false;
    }

    private void updateSlider(SliderSettings slider, float sx, float sw, double mx) {
        float min = slider.getMin();
        float max = slider.getMax();
        float t = MathHelper.clamp((float) ((mx - sx) / sw), 0.0F, 1.0F);
        float val = min + t * (max - min);
        if (slider.isInteger()) {
            val = Math.round(val);
        } else {
            val = Math.round(val * 100.0F) / 100.0F;
        }
        slider.setValue(val);
    }

    private void applyAutoStopTypeTransition(Settings.WeaponSettings ws, boolean toRage) {
        Setting rageMode = null;
        Setting legitMode = null;
        Setting rageBefore = null;
        Setting legitBefore = null;
        Setting rageAfter = null;
        Setting legitAfter = null;

        for (Setting s : ws.getSettings()) {
            String n = s.getName();
            if (n.endsWith("_RageAutoStopMode")) rageMode = s;
            else if (n.endsWith("_LegitAutoStopMode")) legitMode = s;
            else if (n.endsWith("_StopBefore")) rageBefore = s;
            else if (n.endsWith("_LegitStopBefore")) legitBefore = s;
            else if (n.endsWith("_StopAfter")) rageAfter = s;
            else if (n.endsWith("_LegitStopAfter")) legitAfter = s;
        }

        swapSettingSlot(ws, toRage ? legitMode : rageMode, toRage ? rageMode : legitMode);
        swapSettingSlot(ws, toRage ? legitBefore : rageBefore, toRage ? rageBefore : legitBefore);
        swapSettingSlot(ws, toRage ? legitAfter : rageAfter, toRage ? rageAfter : legitAfter);

        chipAnim.keySet().removeIf(k -> k.contains("_RageAutoStopMode:") || k.contains("_LegitAutoStopMode:"));
    }

    private void swapSettingSlot(Settings.WeaponSettings ws, Setting fromSetting, Setting toSetting) {
        if (fromSetting == null || toSetting == null) return;
        boolean wasFromVis = visAnim.getOrDefault(fromSetting, 0.0F) > 0.5F;
        boolean isToVis = isWeaponSettingVisible(ws, toSetting);
        if (wasFromVis && isToVis) {
            visAnim.put(fromSetting, 0.0F);
            visAnim.put(toSetting, 1.0F);
            fadeAnim.put(toSetting, 0.0F);
        }
    }

    private boolean isWeaponSettingVisible(Settings.WeaponSettings ws, Setting s) {
        if (s == ws.getPenetrationBlocks()) {
            return ws.getWallBang().isValue();
        }
        if (s.getName().endsWith("_RageAutoStopMode")) {
            return ws.isRageAutoStopType();
        }
        if (s.getName().endsWith("_LegitAutoStopMode")) {
            return !ws.isRageAutoStopType();
        }
        if (s.getName().endsWith("_PartialSpeed")) {
            return ws.isRageAutoStopType() && ws.getAutoStopType() == ezdlc.util.move.AutoStop.Mode.PARTIAL;
        }
        if (s.getName().endsWith("_LegitStopBefore") || s.getName().endsWith("_LegitStopAfter")) {
            return !ws.isRageAutoStopType() && (ws.getAutoStopType() == ezdlc.util.move.AutoStop.Mode.LEGIT
                    || ws.getAutoStopType() == ezdlc.util.move.AutoStop.Mode.LEGIT_PARTIAL);
        }
        if (s.getName().endsWith("_StopBefore") || s.getName().endsWith("_StopAfter")) {
            return ws.isRageAutoStopType() && (ws.getAutoStopType() == ezdlc.util.move.AutoStop.Mode.FULL
                    || ws.getAutoStopType() == ezdlc.util.move.AutoStop.Mode.PARTIAL);
        }
        return true;
    }

    private float getSettingHeight(Setting s) {
        if (s instanceof BooleanSetting) return 14.0F;
        if (s instanceof SliderSettings) return 21.0F;
        if (s instanceof SelectSetting select && isDropdownSelect(select)) {
            float curDrop = dropdownAnim.getOrDefault(select, 0.0F);
            float extra = curDrop > 0.001F ? (select.getList().size() * 13.0F + 3.5F) * curDrop : 0.0F;
            return 25.0F + extra;
        }
        if (s instanceof MultiSelectSetting || s instanceof SelectSetting) return 25.0F;
        return 14.0F;
    }

    private static boolean isDropdownSelect(SelectSetting select) {
        return select.getName().endsWith("_HitboxPriority") || select.getList().size() > 4;
    }

    private static String cleanSettingName(String raw) {
        int idx = raw.lastIndexOf('_');
        String base = idx >= 0 && idx + 1 < raw.length() ? raw.substring(idx + 1) : raw;
        return switch (base) {
            case "Delay" -> "Delay (ms)";
            case "Range" -> "Max Range";
            case "RayPoints" -> "Hitboxes";
            case "HitboxPriority" -> "Hitbox Priority";
            case "WallBang" -> "Wall Penetration";
            case "PenetrationBlocks" -> "Max Penetration Blocks";
            case "OnlyInScope" -> "Only In Scope";
            case "OnlyOnGround" -> "Only On Ground";
            case "AutoStopType" -> "AutoStop Type";
            case "RageAutoStopMode", "LegitAutoStopMode" -> "AutoStop Mode";
            case "PartialSpeed" -> "Partial Speed";
            case "StopBefore" -> "Stop before shoot";
            case "StopAfter" -> "Stop after shoot";
            case "LegitStopBefore" -> "Legit wait before shoot";
            case "LegitStopAfter" -> "Legit wait after shoot";
            default -> base;
        };
    }

    private static String formatWeaponName(String key) {
        if ("Fallback".equals(key)) return "Fallback (Default)";
        return key.replace('_', ' ');
    }

    private static String trimText(String text, float maxW, float size) {
        if (Fonts.INTER_MEDIUM.getWidth(text, size) <= maxW) return text;
        StringBuilder sb = new StringBuilder(text);
        while (sb.length() > 1 && Fonts.INTER_MEDIUM.getWidth(sb + "...", size) > maxW) {
            sb.setLength(sb.length() - 1);
        }
        return sb + "...";
    }

    private static String resolveCategoryLabel(String key) {
        if ("Fallback".equals(key)) return "DEFAULT";
        try {
            return GunType.valueOf(key).getCategory().name();
        } catch (Exception e) {
            return "WEAPON";
        }
    }
}
