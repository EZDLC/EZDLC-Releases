package ezdlc.screens.clickgui;

import ezdlc.countermine.core.CMData;
import ezdlc.countermine.trackers.gun.GunType;
import ezdlc.countermine.skinchanger.GunSkinData;
import ezdlc.countermine.skinchanger.SkinChanger;
import ezdlc.countermine.skinchanger.SkinDatabase;
import ezdlc.countermine.skinchanger.SkinEntry;
import ezdlc.screens.clickgui.skinchanger.SkinModel3DRenderer;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix3x2fStack;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;

import java.util.*;

public final class SkinChangerEditor {

    private static final String[] TEAMS = {"SHARED", "T", "CT"};
    private static final String[] TEAM_NAMES = {"Shared (Both)", "Terrorists (T)", "Counter-Terrorists (CT)"};

    private static final String[] CATEGORIES = {"ALL", "PISTOLS", "RIFLES", "SNIPERS", "SMG", "SHOTGUNS", "HEAVY", "GLOVES", "GRENADES"};
    private static final String[] CATEGORY_NAMES = {"All", "Pistols", "Rifles", "Snipers", "SMG", "Shotguns", "Heavy", "Gloves", "Grenades"};

    private CMData.Team selectedTeam = null;
    private int activeTeamIndex = 0;
    private int targetTeamIndex = 0;
    private boolean teamTransitioning = false;
    private final AnimationTimeline teamTimeline = new AnimationTimeline();
    private final AnimationTimeline teamSwitchAnim = new AnimationTimeline();
    private final float[] teamHoverAnim = new float[TEAMS.length];

    private int activeCategoryIndex = 0;
    private int targetCategoryIndex = 0;
    private boolean categoryTransitioning = false;
    private final AnimationTimeline tabTimeline = new AnimationTimeline();
    private final AnimationTimeline categorySwitchAnim = new AnimationTimeline();
    private final AnimationTimeline gunSwitchAnim = new AnimationTimeline();
    private final float[] tabHoverAnim = new float[CATEGORIES.length];

    private String weaponSearchQuery = "";
    private boolean weaponSearchFocused = false;
    private float weaponSearchBlinkTime = 0.0F;
    private float weaponSearchFocusAnim = 0.0F;
    private final TextInputAnimator weaponSearchAnim = new TextInputAnimator();

    private String skinSearchQuery = "";
    private boolean skinSearchFocused = false;
    private float skinSearchBlinkTime = 0.0F;
    private float skinSearchFocusAnim = 0.0F;
    private final TextInputAnimator skinSearchAnim = new TextInputAnimator();

    private GunSkinData selectedGun = null;
    private GunSkinData targetGun = null;
    private boolean gunTransitioning = false;
    private String previewSkinId = null;

    private final SkinModel3DRenderer model3dRenderer = new SkinModel3DRenderer();
    private final UiAnimationState weaponScroll = new UiAnimationState().setAutoHide(true);
    private final UiAnimationState skinScroll = new UiAnimationState().setAutoHide(true);
    private final AnimationTimeline openAnim = new AnimationTimeline();

    private final Map<String, Float> weaponHoverAnim = new HashMap<>();
    private final Map<String, Float> weaponShiftAnim = new HashMap<>();
    private final Map<String, Float> skinHoverAnim = new HashMap<>();
    private final Map<String, Float> skinEquipAnim = new HashMap<>();

    private float resetBtnHoverAnim = 0.0F;
    private float globalTime = 0.0F;
    private long lastTime = System.currentTimeMillis();

    private float lastX;
    private float lastY;
    private float lastWidth;
    private float lastHeight;

    public void open() {
        this.openAnim.setValue(0.0);
        this.openAnim.animate(1.0, 0.35, EasingFunctions.expoOut);

        boolean separate = SkinChanger.getInstance().isSeparateTeams();
        this.activeTeamIndex = separate ? 1 : 0;
        this.targetTeamIndex = this.activeTeamIndex;
        this.selectedTeam = (this.activeTeamIndex == 1) ? CMData.Team.T : ((this.activeTeamIndex == 2) ? CMData.Team.CT : null);
        this.teamTimeline.setValue(this.activeTeamIndex);
        this.teamSwitchAnim.setValue(1.0);
        this.teamTransitioning = false;

        this.categorySwitchAnim.setValue(0.0);
        this.categorySwitchAnim.animate(1.0, 0.30, EasingFunctions.expoOut);
        this.gunSwitchAnim.setValue(0.0);
        this.gunSwitchAnim.animate(1.0, 0.32, EasingFunctions.expoOut);
        this.categoryTransitioning = false;
        this.gunTransitioning = false;
        this.targetCategoryIndex = activeCategoryIndex;
        this.tabTimeline.setValue(activeCategoryIndex);
        this.weaponScroll.setScroll(0.0F);
        this.skinScroll.setScroll(0.0F);
        this.weaponSearchFocused = false;
        this.skinSearchFocused = false;
        this.model3dRenderer.resetOrientation();

        List<GunSkinData> list = getFilteredGuns();
        if (selectedGun != null) {
            String equipped = SkinChanger.getInstance().getEquippedSkin(selectedGun.getKey(), selectedTeam);
            this.previewSkinId = (equipped != null && !equipped.isEmpty()) ? equipped : selectedGun.getBaseModelId();
            this.model3dRenderer.setSkin(this.previewSkinId, selectedGun);
        } else if (!list.isEmpty()) {
            selectGunInstant(list.get(0));
        }
    }

    private void selectGunInstant(GunSkinData gun) {
        this.selectedGun = gun;
        this.targetGun = gun;
        this.gunTransitioning = false;
        this.skinScroll.setScroll(0.0F);
        this.skinHoverAnim.clear();
        this.skinEquipAnim.clear();

        if (gun != null) {
            String equipped = SkinChanger.getInstance().getEquippedSkin(gun.getKey(), selectedTeam);
            this.previewSkinId = (equipped != null && !equipped.isEmpty()) ? equipped : gun.getBaseModelId();
            this.model3dRenderer.setSkin(this.previewSkinId, gun);
        } else {
            this.previewSkinId = null;
            this.model3dRenderer.setSkin(null, null);
        }
    }

    private void selectGun(GunSkinData gun) {
        if (gun == null) return;
        if (gun == selectedGun && !gunTransitioning) return;
        this.targetGun = gun;
        this.gunTransitioning = true;
        this.gunSwitchAnim.animate(0.0, 0.08, EasingFunctions.quadIn);
    }

    private void previewSkin(String skinModelId) {
        this.previewSkinId = skinModelId;
        this.model3dRenderer.setSkin(skinModelId, selectedGun);
    }

    private List<GunSkinData> getFilteredGuns() {
        String cat = CATEGORIES[activeCategoryIndex];
        List<GunSkinData> baseList = SkinDatabase.getInstance().getGunsByCategory(cat);
        if (weaponSearchQuery.trim().isEmpty()) {
            return baseList;
        }
        String q = weaponSearchQuery.trim().toLowerCase(Locale.ROOT);
        List<GunSkinData> filtered = new ArrayList<>();
        for (GunSkinData g : baseList) {
            if (g.getName().toLowerCase(Locale.ROOT).contains(q) || g.getKey().toLowerCase(Locale.ROOT).contains(q)) {
                filtered.add(g);
            }
        }
        return filtered;
    }

    private List<SkinEntry> getFilteredSkins() {
        if (selectedGun == null || selectedGun.getSkins() == null) {
            return Collections.emptyList();
        }
        List<SkinEntry> list = selectedGun.getSkins();
        if (skinSearchQuery.trim().isEmpty()) {
            return list;
        }
        String q = skinSearchQuery.trim().toLowerCase(Locale.ROOT);
        List<SkinEntry> filtered = new ArrayList<>();
        for (SkinEntry s : list) {
            if (s.getName() != null && s.getName().toLowerCase(Locale.ROOT).contains(q)) {
                filtered.add(s);
            }
        }
        return filtered;
    }

    private float getGun2DIconScale(GunSkinData gun) {
        if (gun == null) return 1.0F;
        String key = gun.getKey() != null ? gun.getKey().toLowerCase(Locale.ROOT) : "";
        GunType type = gun.getMappedGunType();
        if (type == GunType.ZEUS_X27 || key.contains("zeus")) {
            return 5.35F;
        }
        if (type == GunType.P2000 || key.contains("p2000")) {
            return 5.0F;
        }
        return 1.0F;
    }

    public void render(DrawContext context, float mouseX, float mouseY, float delta, float alpha,
                       float x, float y, float width, float height) {
        SkinChanger.setBypass(true);
        try {
            openAnim.update();
            tabTimeline.update();
            teamTimeline.update();

            teamSwitchAnim.update();
            if (teamTransitioning && teamSwitchAnim.getValue() <= 0.001) {
                activeTeamIndex = targetTeamIndex;
                teamTransitioning = false;
                if (activeTeamIndex == 0) {
                    selectedTeam = null;
                    SkinChanger.getInstance().setSeparateTeams(false);
                } else if (activeTeamIndex == 1) {
                    selectedTeam = CMData.Team.T;
                    SkinChanger.getInstance().setSeparateTeams(true);
                } else if (activeTeamIndex == 2) {
                    selectedTeam = CMData.Team.CT;
                    SkinChanger.getInstance().setSeparateTeams(true);
                }
                if (selectedGun != null) {
                    String equipped = SkinChanger.getInstance().getEquippedSkin(selectedGun.getKey(), selectedTeam);
                    this.previewSkinId = (equipped != null && !equipped.isEmpty()) ? equipped : selectedGun.getBaseModelId();
                    this.model3dRenderer.setSkin(this.previewSkinId, selectedGun);
                }
                teamSwitchAnim.setValue(0.0);
                teamSwitchAnim.animate(1.0, 0.24, EasingFunctions.expoOut);
            }

            categorySwitchAnim.update();
            if (categoryTransitioning && categorySwitchAnim.getValue() <= 0.001) {
                activeCategoryIndex = targetCategoryIndex;
                categoryTransitioning = false;
                weaponScroll.setScroll(0.0F);
                skinScroll.setScroll(0.0F);
                List<GunSkinData> list = getFilteredGuns();
                if (!list.isEmpty()) {
                    selectGunInstant(list.get(0));
                } else {
                    selectGunInstant(null);
                }
                categorySwitchAnim.setValue(0.0);
                categorySwitchAnim.animate(1.0, 0.24, EasingFunctions.expoOut);
                gunSwitchAnim.setValue(0.0);
                gunSwitchAnim.animate(1.0, 0.26, EasingFunctions.expoOut);
                gunTransitioning = false;
            }

            gunSwitchAnim.update();
            if (gunTransitioning && gunSwitchAnim.getValue() <= 0.001) {
                selectGunInstant(targetGun);
                gunTransitioning = false;
                gunSwitchAnim.setValue(0.0);
                gunSwitchAnim.animate(1.0, 0.24, EasingFunctions.expoOut);
            }

            float openProg = (float) openAnim.getValue();
            float effectiveAlpha = alpha * Math.min(1.0F, openProg * 1.5F);

            if (effectiveAlpha <= 0.001F) {
                return;
            }

            this.lastX = x;
            this.lastY = y;
            this.lastWidth = width;
            this.lastHeight = height;

            weaponScroll.updateHover(mouseX, mouseY);
            skinScroll.updateHover(mouseX, mouseY);

            long now = System.currentTimeMillis();
            float dt = Math.min((now - lastTime) / 1000.0F, 0.1F);
            lastTime = now;
            globalTime += dt;

            weaponSearchFocusAnim = MathHelper.lerp(12.0F * dt, weaponSearchFocusAnim, weaponSearchFocused ? 1.0F : 0.0F);
            skinSearchFocusAnim = MathHelper.lerp(12.0F * dt, skinSearchFocusAnim, skinSearchFocused ? 1.0F : 0.0F);
            weaponSearchAnim.update(dt, weaponSearchFocused, false, weaponSearchQuery);
            skinSearchAnim.update(dt, skinSearchFocused, false, skinSearchQuery);

            if (weaponSearchFocused) {
                weaponSearchBlinkTime += dt * 2.0F;
                if (weaponSearchBlinkTime > 1.0F) weaponSearchBlinkTime -= 1.0F;
            }
            if (skinSearchFocused) {
                skinSearchBlinkTime += dt * 2.0F;
                if (skinSearchBlinkTime > 1.0F) skinSearchBlinkTime -= 1.0F;
            }

            float curY = y;

            float teamBarProg = openProg;
            float teamBarEase = (float) EasingFunctions.expoOut.ease(teamBarProg);
            float teamBarAlpha = effectiveAlpha * teamBarEase;
            float teamBarSlideY = (1.0F - teamBarEase) * -6.0F;

            float teamBarH = 15.0F;
            float teamBarW = getTeamBarWidth(width);
            renderTeamBar(context, mouseX, mouseY, dt, x, curY + teamBarSlideY, teamBarW, teamBarH, teamBarAlpha);
            renderSkinChangerToggle(mouseX, mouseY, dt, x + teamBarW + TOP_BAR_GAP, curY + teamBarSlideY, TOGGLE_BTN_W, teamBarH, teamBarAlpha);
            curY += teamBarH + 3.0F;

            float tabsProg = MathHelper.clamp((openProg - 0.04F) / 0.96F, 0.0F, 1.0F);
            float tabsEase = (float) EasingFunctions.expoOut.ease(tabsProg);
            float tabsAlpha = effectiveAlpha * tabsEase;
            float tabsSlideY = (1.0F - tabsEase) * -6.0F;

            float tabsH = 15.0F;
            renderCategoryTabs(context, mouseX, mouseY, dt, x, curY + tabsSlideY, width, tabsH, tabsAlpha);
            curY += tabsH + 4.0F;

            float mainAreaH = height - (curY - y);
            float leftW = 108.0F;
            float rightX = x + leftW + 5.0F;
            float rightW = width - leftW - 5.0F;

            float leftProg = MathHelper.clamp((openProg - 0.08F) / 0.92F, 0.0F, 1.0F);
            float leftEase = (float) EasingFunctions.expoOut.ease(leftProg);
            float leftAlpha = effectiveAlpha * leftEase;
            float leftSlideY = (1.0F - leftEase) * 8.0F;

            renderWeaponList(context, mouseX, mouseY, dt, leftAlpha, x, curY + leftSlideY, leftW, mainAreaH);

            float rightProg = MathHelper.clamp((openProg - 0.12F) / 0.88F, 0.0F, 1.0F);
            float rightEase = (float) EasingFunctions.expoOut.ease(rightProg);
            float rightAlpha = effectiveAlpha * rightEase;
            float rightSlideY = (1.0F - rightEase) * 8.0F;

            renderRightPanel(context, mouseX, mouseY, dt, rightAlpha, rightX, curY + rightSlideY, rightW, mainAreaH);
        } finally {
            SkinChanger.setBypass(false);
        }
    }

    private static final float TOGGLE_BTN_W = 68.0F;
    private static final float TOP_BAR_GAP = 4.0F;
    private float toggleHoverAnim = 0.0F;
    private float toggleStateAnim = 1.0F;

    private float getTeamBarWidth(float totalWidth) {
        return Math.max(80.0F, totalWidth - TOGGLE_BTN_W - TOP_BAR_GAP);
    }

    private void renderSkinChangerToggle(float mouseX, float mouseY, float dt, float x, float y, float width, float height, float alpha) {
        SkinChanger sc = SkinChanger.getInstance();
        boolean supported = sc.isSupported();
        boolean enabled = supported && sc.isEnabled();

        boolean hovered = supported && mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
        float hoverBlend = 1.0F - (float) Math.exp(-14.0 * dt);
        float stateBlend = 1.0F - (float) Math.exp(-12.0 * dt);
        toggleHoverAnim += ((hovered ? 1.0F : 0.0F) - toggleHoverAnim) * hoverBlend;
        toggleStateAnim += ((enabled ? 1.0F : 0.0F) - toggleStateAnim) * stateBlend;

        int barBg = ColorMath.interpolate(
                ColorMath.rgba(9, 12, 17, 255),
                ColorMath.rgba(18, 23, 33, 255),
                toggleHoverAnim * 0.85F
        );
        int borderCol;
        if (!supported) {
            borderCol = ColorMath.withAlpha(ColorMath.rgba(239, 68, 68, 255), 0.35F * alpha);
        } else {
            int offBorder = ColorMath.withAlpha(UiColorUtils.getCardBorder(), (0.35F + 0.30F * toggleHoverAnim) * alpha);
            int onBorder = ColorMath.withAlpha(UiColorUtils.getAccent(), (0.65F + 0.30F * toggleHoverAnim) * alpha);
            borderCol = ColorMath.interpolate(offBorder, onBorder, toggleStateAnim);
        }

        Render2D.rect(x, y, width, height, ColorMath.withAlpha(barBg, alpha), 4.0F);
        Render2D.outline(x, y, width, height, 0.6F, borderCol, 4.0F);

        float switchW = 13.0F;
        float switchH = 7.0F;
        float switchX = x + 5.5F;
        float switchY = y + (height - switchH) * 0.5F;

        if (!supported) {
            Render2D.rect(switchX, switchY, switchW, switchH, ColorMath.withAlpha(ColorMath.rgba(45, 22, 26, 255), alpha), switchH * 0.5F);
            float knobSize = 4.6F;
            float knobY = switchY + (switchH - knobSize) * 0.5F;
            Render2D.rect(switchX + 1.2F, knobY, knobSize, knobSize, ColorMath.withAlpha(ColorMath.rgba(239, 68, 68, 255), 0.85F * alpha), knobSize * 0.5F);
        } else {
            int trackOff = ColorMath.rgba(38, 42, 54, 255);
            int trackOn = UiColorUtils.getAccent();
            int trackCol = ColorMath.interpolate(trackOff, trackOn, toggleStateAnim);
            Render2D.rect(switchX, switchY, switchW, switchH, ColorMath.withAlpha(trackCol, (0.85F + 0.15F * toggleHoverAnim) * alpha), switchH * 0.5F);

            float knobSize = 4.8F + 0.4F * toggleHoverAnim;
            float knobMinX = switchX + 1.1F;
            float knobMaxX = switchX + switchW - knobSize - 1.1F;
            float knobX = MathHelper.lerp(toggleStateAnim, knobMinX, knobMaxX);
            float knobY = switchY + (switchH - knobSize) * 0.5F;
            int knobCol = ColorMath.interpolate(ColorMath.rgba(165, 170, 182, 255), ColorMath.WHITE, toggleStateAnim);
            Render2D.rect(knobX, knobY, knobSize, knobSize, ColorMath.withAlpha(knobCol, alpha), knobSize * 0.5F);
        }

        String label = !supported ? "No SC" : (enabled ? "Enabled" : "Disabled");
        int textCol;
        if (!supported) {
            textCol = ColorMath.withAlpha(ColorMath.rgba(160, 165, 175, 255), 0.65F * alpha);
        } else {
            textCol = ColorMath.interpolate(UiColorUtils.getTextMuted(), ColorMath.WHITE, toggleStateAnim);
            textCol = ColorMath.withAlpha(textCol, alpha);
        }

        float fontS = 5.2F;
        Fonts.INTER_SEMIBOLD.draw(label, switchX + switchW + 4.5F, y + (height - fontS) * 0.5F - 0.6F, fontS, textCol);
    }

    private void renderTeamBar(DrawContext context, float mouseX, float mouseY, float dt, float x, float y, float width, float height, float alpha) {
        int barBg = ColorMath.withAlpha(ColorMath.rgba(9, 12, 17, 255), alpha);
        Render2D.rect(x, y, width, height, barBg, 4.0F);
        Render2D.outline(x, y, width, height, 0.6F, ColorMath.withAlpha(UiColorUtils.getCardBorder(), 0.35F * alpha), 4.0F);

        float teamW = width / TEAMS.length;
        float pillPos = teamTimeline.getValue();
        float pillX = x + pillPos * teamW;

        int activeColor = getTeamColor(activeTeamIndex);
        int targetColor = getTeamColor(targetTeamIndex);
        float teamSwitchVal = (float) teamSwitchAnim.getValue();
        int pillAccent = ColorMath.interpolate(targetColor, activeColor, teamSwitchVal);

        int pillBg = ColorMath.withAlpha(pillAccent, 0.26F * alpha);
        Render2D.rect(pillX + 1.0F, y + 1.0F, teamW - 2.0F, height - 2.0F, pillBg, 3.0F);
        Render2D.outline(pillX + 1.0F, y + 1.0F, teamW - 2.0F, height - 2.0F, 0.65F, ColorMath.withAlpha(pillAccent, 0.85F * alpha), 3.0F);

        for (int i = 0; i < TEAMS.length; i++) {
            float tx = x + i * teamW;
            boolean hovered = mouseX >= tx && mouseX <= tx + teamW && mouseY >= y && mouseY <= y + height;
            teamHoverAnim[i] = MathHelper.lerp(14.0F * dt, teamHoverAnim[i], hovered ? 1.0F : 0.0F);
            float hov = teamHoverAnim[i];

            float activeFactor = MathHelper.clamp(1.0F - Math.abs(pillPos - i), 0.0F, 1.0F);
            if (hov > 0.01F && activeFactor < 0.7F) {
                int hovBg = ColorMath.withAlpha(ColorMath.WHITE, 0.04F * hov * alpha);
                Render2D.rect(tx + 2.0F, y + 2.0F, teamW - 4.0F, height - 4.0F, hovBg, 2.5F);
            }

            int itemTeamCol = getTeamColor(i);
            int baseCol = ColorMath.interpolate(UiColorUtils.getTextMuted(), itemTeamCol, 0.4F + 0.3F * hov);
            int textCol = ColorMath.interpolate(baseCol, ColorMath.WHITE, activeFactor);

            String name = TEAM_NAMES[i];
            float fontS = 5.4F;
            float tw = Fonts.INTER_SEMIBOLD.getWidth(name, fontS);
            Fonts.INTER_SEMIBOLD.draw(name, tx + (teamW - tw) / 2.0F, y + (height - fontS) / 2.0F - 0.7F, fontS, ColorMath.withAlpha(textCol, alpha));
        }
    }

    private int getTeamColor(int teamIdx) {
        if (teamIdx == 1) {
            return ColorMath.rgba(245, 158, 11, 255);
        } else if (teamIdx == 2) {
            return ColorMath.rgba(59, 130, 246, 255);
        }
        return UiColorUtils.getAccent();
    }

    private void renderCategoryTabs(DrawContext context, float mouseX, float mouseY, float dt, float x, float y, float width, float height, float alpha) {
        int barBg = ColorMath.withAlpha(ColorMath.rgba(9, 12, 18, 255), alpha);
        Render2D.rect(x, y, width, height, barBg, 4.0F);

        float tabW = width / CATEGORIES.length;
        float pillPos = tabTimeline.getValue();
        float pillX = x + pillPos * tabW;

        int accent = UiColorUtils.getAccent();
        int pillBg = ColorMath.withAlpha(accent, 0.28F * alpha);
        Render2D.rect(pillX + 1.0F, y + 1.0F, tabW - 2.0F, height - 2.0F, pillBg, 3.0F);
        Render2D.outline(pillX + 1.0F, y + 1.0F, tabW - 2.0F, height - 2.0F, 0.65F, ColorMath.withAlpha(accent, 0.85F * alpha), 3.0F);

        for (int i = 0; i < CATEGORIES.length; i++) {
            float tx = x + i * tabW;
            boolean hovered = mouseX >= tx && mouseX <= tx + tabW && mouseY >= y && mouseY <= y + height;
            tabHoverAnim[i] = MathHelper.lerp(14.0F * dt, tabHoverAnim[i], hovered ? 1.0F : 0.0F);
            float hov = tabHoverAnim[i];

            float activeFactor = MathHelper.clamp(1.0F - Math.abs(pillPos - i), 0.0F, 1.0F);
            if (hov > 0.01F && activeFactor < 0.7F) {
                int hovBg = ColorMath.withAlpha(ColorMath.WHITE, 0.04F * hov * alpha);
                Render2D.rect(tx + 2.0F, y + 2.0F, tabW - 4.0F, height - 4.0F, hovBg, 2.5F);
            }

            int baseCol = ColorMath.interpolate(UiColorUtils.getTextMuted(), ColorMath.rgba(220, 230, 245, 255), hov);
            int textCol = ColorMath.interpolate(baseCol, ColorMath.WHITE, activeFactor);

            String name = CATEGORY_NAMES[i];
            float fontS = 5.4F;
            float tw = Fonts.INTER_MEDIUM.getWidth(name, fontS);
            Fonts.INTER_MEDIUM.draw(name, tx + (tabW - tw) / 2.0F, y + (height - fontS) / 2.0F - 0.7F, fontS, ColorMath.withAlpha(textCol, alpha));
        }
    }

    private void renderWeaponList(DrawContext context, float mouseX, float mouseY, float dt, float alpha,
                                  float x, float y, float width, float height) {
        int panelBg = ColorMath.withAlpha(ColorMath.rgba(9, 12, 17, 245), alpha);
        Render2D.rect(x, y, width, height, panelBg, 5.0F);
        Render2D.outline(x, y, width, height, 0.7F, ColorMath.withAlpha(UiColorUtils.getCardBorder(), 0.3F * alpha), 5.0F);

        float searchH = 14.0F;
        float searchX = x + 3.0F;
        float searchY = y + 3.0F;
        float searchW = width - 6.0F;

        int sBg = ColorMath.interpolate(ColorMath.rgba(13, 17, 24, 220), ColorMath.rgba(18, 24, 34, 255), weaponSearchFocusAnim);
        Render2D.rect(searchX, searchY, searchW, searchH, ColorMath.withAlpha(sBg, alpha), 3.5F);
        int sBorder = ColorMath.interpolate(UiColorUtils.getCardBorder(), UiColorUtils.getAccent(), weaponSearchFocusAnim);
        Render2D.outline(searchX, searchY, searchW, searchH, 0.6F, ColorMath.withAlpha(sBorder, (0.4F + 0.6F * weaponSearchFocusAnim) * alpha), 3.5F);

        String sText = weaponSearchQuery.isEmpty() ? (weaponSearchFocused ? "" : "Search weapon...") : weaponSearchQuery;
        int sCol = weaponSearchQuery.isEmpty()
                ? ColorMath.withAlpha(UiColorUtils.getTextMuted(), (1.0F - weaponSearchAnim.getFocusAnim() * 0.6F) * alpha)
                : weaponSearchAnim.getTextColor(ColorMath.WHITE, alpha);
        Fonts.INTER_REGULAR.draw(sText, searchX + 5.0F, searchY + 3.5F + weaponSearchAnim.getTextYOffset(), 5.5F, sCol);

        float tw = Fonts.INTER_REGULAR.getWidth(weaponSearchQuery, 5.5F);
        weaponSearchAnim.drawCursor(searchX + 5.5F, searchY + 3.0F, 8.0F, tw, alpha);

        float listY = y + searchH + 5.0F;
        float listH = height - searchH - 8.0F;

        List<GunSkinData> guns = getFilteredGuns();
        float itemH = 22.0F;
        float itemGap = 2.5F;
        float totalH = guns.size() * (itemH + itemGap);

        weaponScroll.update(totalH, listH);
        float scroll = weaponScroll.getScroll();

        float catProg = (float) categorySwitchAnim.getValue();

        boolean scissored = ScissorStackUtils.push(context, x + 2.0F, listY, width - 4.0F, listH);
        if (scissored) {
            float curItemY = listY + scroll;
            for (int i = 0; i < guns.size(); i++) {
                GunSkinData gun = guns.get(i);
                if (curItemY + itemH >= listY && curItemY <= listY + listH) {
                    float itemProgress;
                    float slideOffset;
                    if (categoryTransitioning) {
                        float outEase = (float) EasingFunctions.quadIn.ease(catProg);
                        itemProgress = outEase;
                        slideOffset = (1.0F - outEase) * 6.0F;
                    } else {
                        float staggerDelay = Math.min(i * 0.02F, 0.3F);
                        itemProgress = MathHelper.clamp((catProg - staggerDelay) / 0.70F, 0.0F, 1.0F);
                        float inEase = (float) EasingFunctions.expoOut.ease(itemProgress);
                        slideOffset = (1.0F - inEase) * 8.0F;
                    }
                    float itemAlpha = alpha * itemProgress;

                    float ix = x + 3.0F;
                    float iw = width - 6.0F;
                    float iy = curItemY + slideOffset;

                    boolean hovered = !categoryTransitioning && mouseX >= ix && mouseX <= ix + iw && mouseY >= iy && mouseY <= iy + itemH && mouseY >= listY && mouseY <= listY + listH;
                    boolean selected = (selectedGun != null && selectedGun.getKey().equalsIgnoreCase(gun.getKey()));

                    float hovVal = weaponHoverAnim.getOrDefault(gun.getKey(), 0.0F);
                    hovVal = MathHelper.lerp(14.0F * dt, hovVal, hovered ? 1.0F : 0.0F);
                    weaponHoverAnim.put(gun.getKey(), hovVal);

                    float shiftVal = weaponShiftAnim.getOrDefault(gun.getKey(), 0.0F);
                    shiftVal = MathHelper.lerp(14.0F * dt, shiftVal, (hovered || selected) ? 2.0F : 0.0F);
                    weaponShiftAnim.put(gun.getKey(), shiftVal);

                    float drawX = ix + shiftVal;

                    if (selected) {
                        int accent = UiColorUtils.getAccent();
                        int selBg = ColorMath.withAlpha(accent, 0.22F * itemAlpha);
                        Render2D.rect(drawX, iy, iw - shiftVal, itemH, selBg, 4.0F);
                        Render2D.outline(drawX, iy, iw - shiftVal, itemH, 0.7F, ColorMath.withAlpha(accent, 0.9F * itemAlpha), 4.0F);
                    } else if (hovVal > 0.01F) {
                        int hoverBg = ColorMath.withAlpha(ColorMath.rgba(255, 255, 255, 14), hovVal * itemAlpha);
                        Render2D.rect(drawX, iy, iw - shiftVal, itemH, hoverBg, 4.0F);
                    }

                    float comp = Render2D.getScaleMultiplier();
                    float iconAlphaScale = itemAlpha;
                    float gun2dScale = getGun2DIconScale(gun);
                    float iconScale = (1.15F + 0.1F * hovVal) * comp * iconAlphaScale * gun2dScale;
                    float iconCenterY = iy + itemH / 2.0F;
                    if (itemAlpha > 0.08F && iconScale > 0.05F && iconCenterY + 12.0F > listY && iconCenterY - 12.0F < listY + listH) {
                        ItemStack gunIconStack = SkinChanger.createSkinStack(gun.getBaseModelId());
                        GL11.glEnable(GL11.GL_DEPTH_TEST);
                        GL11.glDepthMask(true);
                        GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);

                        Matrix3x2fStack matrices = context.getMatrices();
                        matrices.pushMatrix();
                        matrices.translate((drawX + 10.5F) * comp, iconCenterY * comp);
                        matrices.scale(iconScale, iconScale);
                        matrices.translate(-8.0F, -8.0F);
                        context.drawItem(gunIconStack, 0, 0);
                        matrices.popMatrix();

                        GL11.glDisable(GL11.GL_DEPTH_TEST);
                        GL11.glDepthMask(false);
                    }

                    int textCol = selected ? ColorMath.withAlpha(ColorMath.WHITE, itemAlpha)
                            : ColorMath.interpolate(UiColorUtils.getTextSoft(), ColorMath.WHITE, hovVal);
                    Fonts.INTER_MEDIUM.draw(gun.getName(), drawX + 23.0F, iy + 3.5F, 6.0F, ColorMath.withAlpha(textCol, itemAlpha));

                    String equippedSkinId = SkinChanger.getInstance().getEquippedSkin(gun.getKey(), selectedTeam);
                    boolean hasCustom = (equippedSkinId != null && !equippedSkinId.isEmpty());

                    if (hasCustom) {
                        float pulse = (float) Math.sin(globalTime * 3.0F) * 0.5F + 0.5F;
                        int dotCol = ColorMath.withAlpha(ColorMath.rgba(74, 222, 128, 255), itemAlpha);
                        Render2D.rect(drawX + iw - shiftVal - 7.5F, iy + itemH / 2.0F - 2.0F, 4.0F, 4.0F, dotCol, 2.0F);
                        Render2D.rect(drawX + iw - shiftVal - 8.5F, iy + itemH / 2.0F - 3.0F, 6.0F, 6.0F, ColorMath.withAlpha(ColorMath.rgba(74, 222, 128, 60), pulse * itemAlpha), 3.0F);
                    }

                    String subText = hasCustom ? "Custom" : (gun.getSkinsCount() + " skins");
                    int subCol = hasCustom ? ColorMath.withAlpha(ColorMath.rgba(74, 222, 128, 220), itemAlpha) : ColorMath.withAlpha(UiColorUtils.getTextMuted(), itemAlpha);
                    Fonts.INTER_REGULAR.draw(subText, drawX + 23.0F, iy + 12.0F, 4.8F, subCol);
                }
                curItemY += itemH + itemGap;
            }
            ScissorStackUtils.pop(context);
        }

        if (totalH > listH) {
            weaponScroll.render(context, x + width - 1.5F, listY, listH, totalH, alpha);
        }
    }

    private void renderRightPanel(DrawContext context, float mouseX, float mouseY, float dt, float alpha,
                                  float x, float y, float width, float height) {
        float catProg = (float) categorySwitchAnim.getValue();
        float catEase = (float) (categoryTransitioning ? EasingFunctions.quadIn.ease(catProg) : EasingFunctions.expoOut.ease(catProg));
        float catAlpha = alpha * MathHelper.clamp(catEase, 0.0F, 1.0F);
        float catSlide = (1.0F - catEase) * 8.0F;

        float topH = 86.0F;

        renderPreviewSection(context, mouseX, mouseY, dt, catAlpha, catSlide, x, y, width, topH);

        float botY = y + topH + 4.0F;
        float botH = height - topH - 4.0F;

        renderSkinsGridSection(context, mouseX, mouseY, dt, catAlpha, catSlide, x, botY, width, botH);
    }

    private void renderPreviewSection(DrawContext context, float mouseX, float mouseY, float dt, float alpha, float catSlide,
                                      float x, float y, float width, float height) {
        float curY = y + catSlide;
        float viewW = 98.0F;
        model3dRenderer.setBounds(x, curY, viewW, height);
        model3dRenderer.render(context, mouseX, mouseY, dt, alpha);

        float infoX = x + viewW + 4.0F;
        float infoW = width - viewW - 4.0F;

        int infoBg = ColorMath.withAlpha(ColorMath.rgba(9, 12, 17, 245), alpha);
        Render2D.rect(infoX, curY, infoW, height, infoBg, 6.0F);
        Render2D.outline(infoX, curY, infoW, height, 0.7F, ColorMath.withAlpha(UiColorUtils.getCardBorder(), 0.3F * alpha), 6.0F);

        if (selectedGun != null) {
            float gunProg = gunSwitchAnim.getValue();
            float gunEase = (float) (gunTransitioning ? EasingFunctions.quadIn.ease(gunProg) : EasingFunctions.expoOut.ease(gunProg));
            float teamSwitchProg = teamSwitchAnim.getValue();
            float teamEase = (float) (teamTransitioning ? EasingFunctions.quadIn.ease(teamSwitchProg) : EasingFunctions.expoOut.ease(teamSwitchProg));

            float combinedEase = gunEase * teamEase;
            float gunSlide = (1.0F - combinedEase) * 6.0F;
            float gunAlpha = alpha * MathHelper.clamp(combinedEase, 0.0F, 1.0F);

            Fonts.INTER_BOLD.draw(selectedGun.getName(), infoX + 7.0F, curY + 5.0F + gunSlide, 8.0F, ColorMath.withAlpha(ColorMath.WHITE, gunAlpha));

            String catStr = "Category: " + (selectedGun.getCategory() != null ? selectedGun.getCategory() : "Other");
            Fonts.INTER_REGULAR.draw(catStr, infoX + 7.0F, curY + 16.0F + gunSlide, 5.2F, ColorMath.withAlpha(UiColorUtils.getTextMuted(), gunAlpha));

            String countStr = "Total skins: " + selectedGun.getSkinsCount();
            Fonts.INTER_REGULAR.draw(countStr, infoX + 7.0F, curY + 23.5F + gunSlide, 5.2F, ColorMath.withAlpha(UiColorUtils.getTextMuted(), gunAlpha));

            String equippedId = SkinChanger.getInstance().getEquippedSkin(selectedGun.getKey(), selectedTeam);
            String exactId = SkinChanger.getInstance().getEquippedSkinExact(selectedGun.getKey(), selectedTeam);
            boolean hasCustom = (equippedId != null && !equippedId.isEmpty());
            boolean hasExact = (exactId != null && !exactId.isEmpty());

            String eqName = "Default";
            if (hasCustom) {
                for (SkinEntry s : selectedGun.getSkins()) {
                    if (s.getId() != null && s.getId().equalsIgnoreCase(equippedId)) {
                        eqName = s.getName();
                        break;
                    }
                }
            }

            String teamSuffix = "";
            if (hasCustom) {
                if (selectedTeam == CMData.Team.T) {
                    teamSuffix = hasExact ? " (T)" : " (Shared)";
                } else if (selectedTeam == CMData.Team.CT) {
                    teamSuffix = hasExact ? " (CT)" : " (Shared)";
                } else {
                    teamSuffix = " (Shared)";
                }
            }

            Fonts.INTER_MEDIUM.draw("Equipped:", infoX + 7.0F, curY + 33.0F + gunSlide, 5.2F, ColorMath.withAlpha(UiColorUtils.getTextSoft(), gunAlpha));
            int badgeBg = hasCustom ? ColorMath.withAlpha(ColorMath.rgba(34, 197, 94, 45), gunAlpha) : ColorMath.withAlpha(ColorMath.rgba(255, 255, 255, 15), gunAlpha);
            int badgeBorder = hasCustom ? ColorMath.withAlpha(ColorMath.rgba(34, 197, 94, 180), gunAlpha) : ColorMath.withAlpha(UiColorUtils.getCardBorder(), 0.5F * gunAlpha);
            int badgeText = hasCustom ? ColorMath.withAlpha(ColorMath.rgba(74, 222, 128, 255), gunAlpha) : ColorMath.withAlpha(UiColorUtils.getTextSoft(), gunAlpha);

            String fullBadgeText = eqName + teamSuffix;
            float badgeW = Math.min(infoW - 14.0F, Fonts.INTER_SEMIBOLD.getWidth(fullBadgeText, 5.2F) + 10.0F);
            Render2D.rect(infoX + 7.0F, curY + 41.0F + gunSlide, badgeW, 12.0F, badgeBg, 3.0F);
            Render2D.outline(infoX + 7.0F, curY + 41.0F + gunSlide, badgeW, 12.0F, 0.6F, badgeBorder, 3.0F);
            Fonts.INTER_SEMIBOLD.draw(fullBadgeText, infoX + 11.0F, curY + 44.5F + gunSlide, 5.2F, badgeText);

            float btnY = curY + height - 17.0F;
            float btnH = 13.0F;

            boolean canReset = hasExact || (selectedTeam == null && hasCustom);
            if (canReset) {
                float resetW = infoW - 14.0F;
                boolean rHover = !gunTransitioning && !categoryTransitioning && !teamTransitioning && mouseX >= infoX + 7.0F && mouseX <= infoX + 7.0F + resetW && mouseY >= btnY && mouseY <= btnY + btnH;
                resetBtnHoverAnim = MathHelper.lerp(12.0F * dt, resetBtnHoverAnim, rHover ? 1.0F : 0.0F);

                int rBg = ColorMath.interpolate(ColorMath.rgba(239, 68, 68, 35), ColorMath.rgba(239, 68, 68, 75), resetBtnHoverAnim);
                Render2D.rect(infoX + 7.0F, btnY, resetW, btnH, ColorMath.withAlpha(rBg, gunAlpha), 3.0F);
                Render2D.outline(infoX + 7.0F, btnY, resetW, btnH, 0.6F, ColorMath.withAlpha(ColorMath.rgba(239, 68, 68, 180), gunAlpha), 3.0F);
                String rText = (selectedTeam == CMData.Team.T) ? "Reset T Skin" : ((selectedTeam == CMData.Team.CT) ? "Reset CT Skin" : "Reset to Default");
                float rtw = Fonts.INTER_MEDIUM.getWidth(rText, 5.2F);
                Fonts.INTER_MEDIUM.draw(rText, infoX + 7.0F + (resetW - rtw) / 2.0F, btnY + 3.5F, 5.2F, ColorMath.withAlpha(ColorMath.rgba(252, 165, 165, 255), gunAlpha));
            } else {
                float defW = infoW - 14.0F;
                int dBg = ColorMath.withAlpha(ColorMath.rgba(255, 255, 255, 10), gunAlpha);
                Render2D.rect(infoX + 7.0F, btnY, defW, btnH, dBg, 3.0F);
                String dText = hasCustom ? "Using Shared Skin" : "Using Default Skin";
                float dtw = Fonts.INTER_REGULAR.getWidth(dText, 4.8F);
                Fonts.INTER_REGULAR.draw(dText, infoX + 7.0F + (defW - dtw) / 2.0F, btnY + 3.5F, 4.8F, ColorMath.withAlpha(UiColorUtils.getTextMuted(), gunAlpha));
            }
        }
    }

    private void renderSkinsGridSection(DrawContext context, float mouseX, float mouseY, float dt, float alpha, float catSlide,
                                        float x, float y, float width, float height) {
        float curY = y + catSlide;
        int panelBg = ColorMath.withAlpha(ColorMath.rgba(9, 12, 17, 245), alpha);
        Render2D.rect(x, curY, width, height, panelBg, 5.0F);
        Render2D.outline(x, curY, width, height, 0.7F, ColorMath.withAlpha(UiColorUtils.getCardBorder(), 0.3F * alpha), 5.0F);

        float headerH = 15.0F;
        List<SkinEntry> skins = getFilteredSkins();

        float teamSwitchProg = (float) teamSwitchAnim.getValue();
        float teamEase = (float) (teamTransitioning ? EasingFunctions.quadIn.ease(teamSwitchProg) : EasingFunctions.expoOut.ease(teamSwitchProg));
        float sectionHeaderAlpha = alpha * MathHelper.clamp(teamEase, 0.0F, 1.0F);

        String label = "Available Skins (" + skins.size() + ")";
        Fonts.INTER_BOLD.draw(label, x + 6.0F, curY + 4.5F, 6.5F, ColorMath.withAlpha(ColorMath.WHITE, sectionHeaderAlpha));

        float searchW = 82.0F;
        float searchH = 12.0F;
        float searchX = x + width - searchW - 5.0F;
        float searchY = curY + 1.5F;

        int sBg = ColorMath.interpolate(ColorMath.rgba(18, 22, 31, 200), ColorMath.rgba(24, 30, 42, 255), skinSearchFocusAnim);
        Render2D.rect(searchX, searchY, searchW, searchH, ColorMath.withAlpha(sBg, alpha), 3.0F);
        int sBorder = ColorMath.interpolate(UiColorUtils.getCardBorder(), UiColorUtils.getAccent(), skinSearchFocusAnim);
        Render2D.outline(searchX, searchY, searchW, searchH, 0.6F, ColorMath.withAlpha(sBorder, (0.4F + 0.6F * skinSearchFocusAnim) * alpha), 3.0F);

        String sText = skinSearchQuery.isEmpty() ? (skinSearchFocused ? "" : "Search skin...") : skinSearchQuery;
        int sCol = skinSearchQuery.isEmpty()
                ? ColorMath.withAlpha(UiColorUtils.getTextMuted(), (1.0F - skinSearchAnim.getFocusAnim() * 0.6F) * alpha)
                : skinSearchAnim.getTextColor(ColorMath.WHITE, alpha);
        Fonts.INTER_REGULAR.draw(sText, searchX + 4.0F, searchY + 3.0F + skinSearchAnim.getTextYOffset(), 5.0F, sCol);

        float tw = Fonts.INTER_REGULAR.getWidth(skinSearchQuery, 5.0F);
        skinSearchAnim.drawCursor(searchX + 4.5F, searchY + 2.5F, 7.0F, tw, alpha);

        float gridY = curY + headerH + 2.0F;
        float gridH = height - headerH - 4.0F;

        int cols = 3;
        float gap = 4.0F;
        float cardW = (width - 10.0F - gap * (cols - 1)) / cols;
        float cardH = 38.0F;

        int rows = (skins.size() + cols - 1) / cols;
        float totalH = rows * (cardH + gap);

        skinScroll.update(totalH, gridH);
        float scroll = skinScroll.getScroll();

        String equippedId = (selectedGun != null) ? SkinChanger.getInstance().getEquippedSkin(selectedGun.getKey(), selectedTeam) : null;
        String exactId = (selectedGun != null) ? SkinChanger.getInstance().getEquippedSkinExact(selectedGun.getKey(), selectedTeam) : null;

        float gunProg = (float) gunSwitchAnim.getValue();

        boolean scissored = ScissorStackUtils.push(context, x + 2.0F, gridY, width - 4.0F, gridH);
        if (scissored) {
            for (int i = 0; i < skins.size(); i++) {
                SkinEntry skin = skins.get(i);
                int col = i % cols;
                int row = i / cols;

                float cardAlpha;
                float cardSlide;
                if (gunTransitioning || teamTransitioning) {
                    float outEase = (float) EasingFunctions.quadIn.ease(Math.min(gunProg, teamSwitchProg));
                    cardAlpha = alpha * outEase;
                    cardSlide = (1.0F - outEase) * 6.0F;
                } else {
                    float stagger = Math.min((row * 0.03F) + (col * 0.015F), 0.3F);
                    float combinedProg = Math.min(gunProg, teamSwitchProg);
                    float cardProgress = MathHelper.clamp((combinedProg - stagger) / 0.70F, 0.0F, 1.0F);
                    float inEase = (float) EasingFunctions.expoOut.ease(cardProgress);
                    cardAlpha = alpha * inEase;
                    cardSlide = (1.0F - inEase) * 8.0F;
                }

                float cx = x + 5.0F + col * (cardW + gap);
                float cy = gridY + scroll + row * (cardH + gap) + cardSlide;

                if (cy + cardH >= gridY && cy <= gridY + gridH) {
                    boolean hovered = !gunTransitioning && !categoryTransitioning && !teamTransitioning && mouseX >= cx && mouseX <= cx + cardW && mouseY >= cy && mouseY <= cy + cardH && mouseY >= gridY && mouseY <= gridY + gridH;
                    boolean equipped = (equippedId != null && equippedId.equalsIgnoreCase(skin.getId()));
                    boolean exactEquipped = (exactId != null && exactId.equalsIgnoreCase(skin.getId()));
                    boolean previewing = (previewSkinId != null && previewSkinId.equalsIgnoreCase(skin.getId()));

                    float hovVal = skinHoverAnim.getOrDefault(skin.getId(), 0.0F);
                    hovVal = MathHelper.lerp(14.0F * dt, hovVal, hovered ? 1.0F : 0.0F);
                    skinHoverAnim.put(skin.getId(), hovVal);

                    float eqVal = skinEquipAnim.getOrDefault(skin.getId(), 0.0F);
                    eqVal = MathHelper.lerp(14.0F * dt, eqVal, equipped ? 1.0F : 0.0F);
                    skinEquipAnim.put(skin.getId(), eqVal);

                    float cardLift = hovVal * 1.5F;
                    float drawCy = cy - cardLift;

                    int accent = getTeamColor(activeTeamIndex);
                    int baseCardBg = previewing ? ColorMath.rgba(30, 40, 58, 255) : ColorMath.rgba(20, 25, 36, 255);
                    int cBg = ColorMath.interpolate(baseCardBg, accent, (0.20F + 0.10F * hovVal) * eqVal);
                    Render2D.rect(cx, drawCy, cardW, cardH, ColorMath.withAlpha(cBg, cardAlpha), 4.0F);

                    int cBorder = ColorMath.interpolate(
                            hovered ? ColorMath.withAlpha(accent, 0.65F) : ColorMath.withAlpha(UiColorUtils.getCardBorder(), 0.25F),
                            accent,
                            eqVal
                    );
                    Render2D.outline(cx, drawCy, cardW, cardH, 0.65F, ColorMath.withAlpha(cBorder, cardAlpha), 4.0F);

                    float comp = Render2D.getScaleMultiplier();
                    float skinAlphaScale = cardAlpha;
                    float gun2dScale = getGun2DIconScale(selectedGun);
                    float itemScale = (1.40F + 0.12F * hovVal) * comp * skinAlphaScale * gun2dScale;
                    float iconCenterY = drawCy + 15.0F;
                    if (cardAlpha > 0.08F && itemScale > 0.05F && iconCenterY + 16.0F > gridY && iconCenterY - 16.0F < gridY + gridH) {
                        ItemStack skinStack = SkinChanger.createSkinStack(skin.getId());
                        GL11.glEnable(GL11.GL_DEPTH_TEST);
                        GL11.glDepthMask(true);
                        GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);

                        Matrix3x2fStack matrices = context.getMatrices();
                        matrices.pushMatrix();
                        matrices.translate((cx + cardW / 2.0F) * comp, iconCenterY * comp);
                        matrices.scale(itemScale, itemScale);
                        matrices.translate(-8.0F, -8.0F);
                        context.drawItem(skinStack, 0, 0);
                        matrices.popMatrix();

                        GL11.glDisable(GL11.GL_DEPTH_TEST);
                        GL11.glDepthMask(false);
                    }

                    String sName = (skin.getName() != null) ? skin.getName() : "Skin";
                    float fontS = 5.0F;
                    float nameW = Fonts.INTER_MEDIUM.getWidth(sName, fontS);
                    if (nameW > cardW - 4.0F) {
                        while (nameW > cardW - 8.0F && sName.length() > 3) {
                            sName = sName.substring(0, sName.length() - 1);
                            nameW = Fonts.INTER_MEDIUM.getWidth(sName + "..", fontS);
                        }
                        sName += "..";
                        nameW = Fonts.INTER_MEDIUM.getWidth(sName, fontS);
                    }

                    int textCol = equipped ? ColorMath.withAlpha(ColorMath.WHITE, cardAlpha)
                            : ColorMath.interpolate(UiColorUtils.getTextSoft(), ColorMath.WHITE, hovVal);
                    Fonts.INTER_MEDIUM.draw(sName, cx + (cardW - nameW) / 2.0F, drawCy + cardH - 8.0F, fontS, ColorMath.withAlpha(textCol, cardAlpha));

                    if (eqVal > 0.01F) {
                        float badgeScale = (float) EasingFunctions.expoOut.ease(eqVal);
                        float badgeSize = 6.0F * badgeScale;
                        float bx = cx + cardW - 8.0F + (6.0F - badgeSize) / 2.0F;
                        float by = drawCy + 2.0F + (6.0F - badgeSize) / 2.0F;
                        int badgeCol = exactEquipped ? accent : ColorMath.rgba(148, 163, 184, 255);
                        Render2D.rect(bx, by, badgeSize, badgeSize, ColorMath.withAlpha(badgeCol, eqVal * cardAlpha), 1.5F);
                        if (eqVal > 0.5F) {
                            Fonts.INTER_BOLD.draw("v", bx + 1.2F, by + 0.5F, 4.5F * badgeScale, ColorMath.withAlpha(ColorMath.WHITE, eqVal * cardAlpha));
                        }
                    }
                }
            }
            ScissorStackUtils.pop(context);
        }

        if (totalH > gridH) {
            skinScroll.render(context, x + width - 1.5F, gridY, gridH, totalH, alpha);
        }
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button, float x, float y, float width, float height) {
        if (model3dRenderer.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }

        if (weaponScroll.mouseClicked(mouseX, mouseY)) {
            return true;
        }

        if (skinScroll.mouseClicked(mouseX, mouseY)) {
            return true;
        }

        float curY = y;
        float teamBarH = 15.0F;
        float teamBarW = getTeamBarWidth(width);
        float toggleX = x + teamBarW + TOP_BAR_GAP;

        if (mouseY >= curY && mouseY <= curY + teamBarH && mouseX >= toggleX && mouseX <= toggleX + TOGGLE_BTN_W) {
            SkinChanger.getInstance().toggleEnabled();
            return true;
        }

        if (mouseY >= curY && mouseY <= curY + teamBarH && mouseX >= x && mouseX <= x + teamBarW) {
            float teamW = teamBarW / TEAMS.length;
            int clickedIdx = (int) ((mouseX - x) / teamW);
            if (clickedIdx >= 0 && clickedIdx < TEAMS.length) {
                if (teamTransitioning) {
                    if (clickedIdx == activeTeamIndex) {
                        targetTeamIndex = activeTeamIndex;
                        teamTransitioning = false;
                        teamTimeline.animate(activeTeamIndex, 0.28, EasingFunctions.expoOut);
                        teamSwitchAnim.animate(1.0, 0.24, EasingFunctions.expoOut);
                    } else if (clickedIdx != targetTeamIndex) {
                        targetTeamIndex = clickedIdx;
                        teamTimeline.animate(targetTeamIndex, 0.28, EasingFunctions.expoOut);
                    }
                } else if (clickedIdx != activeTeamIndex) {
                    targetTeamIndex = clickedIdx;
                    teamTimeline.animate(targetTeamIndex, 0.28, EasingFunctions.expoOut);
                    teamTransitioning = true;
                    teamSwitchAnim.animate(0.0, 0.09, EasingFunctions.quadIn);
                }
                return true;
            }
        }
        curY += teamBarH + 3.0F;

        float tabsH = 15.0F;

        if (mouseY >= curY && mouseY <= curY + tabsH && mouseX >= x && mouseX <= x + width) {
            float tabW = width / CATEGORIES.length;
            int clickedIdx = (int) ((mouseX - x) / tabW);
            if (clickedIdx >= 0 && clickedIdx < CATEGORIES.length) {
                if (categoryTransitioning) {
                    if (clickedIdx == activeCategoryIndex) {
                        targetCategoryIndex = activeCategoryIndex;
                        categoryTransitioning = false;
                        tabTimeline.animate(activeCategoryIndex, 0.28, EasingFunctions.expoOut);
                        categorySwitchAnim.animate(1.0, 0.24, EasingFunctions.expoOut);
                    } else if (clickedIdx != targetCategoryIndex) {
                        targetCategoryIndex = clickedIdx;
                        tabTimeline.animate(targetCategoryIndex, 0.28, EasingFunctions.expoOut);
                    }
                } else if (clickedIdx != activeCategoryIndex) {
                    targetCategoryIndex = clickedIdx;
                    tabTimeline.animate(targetCategoryIndex, 0.28, EasingFunctions.expoOut);
                    categoryTransitioning = true;
                    categorySwitchAnim.animate(0.0, 0.09, EasingFunctions.quadIn);
                }
                return true;
            }
        }
        curY += tabsH + 4.0F;

        float mainAreaH = height - (curY - y);
        float leftW = 108.0F;
        float rightX = x + leftW + 5.0F;
        float rightW = width - leftW - 5.0F;

        float searchH = 14.0F;
        float searchX = x + 3.0F;
        float searchY = curY + 3.0F;
        float searchW = leftW - 6.0F;

        if (mouseX >= searchX && mouseX <= searchX + searchW && mouseY >= searchY && mouseY <= searchY + searchH) {
            weaponSearchFocused = true;
            skinSearchFocused = false;
            weaponSearchBlinkTime = 0.0F;
            return true;
        } else {
            weaponSearchFocused = false;
        }

        float listY = curY + searchH + 5.0F;
        float listH = mainAreaH - searchH - 8.0F;

        if (!categoryTransitioning && mouseX >= x + 2.0F && mouseX <= x + leftW - 2.0F && mouseY >= listY && mouseY <= listY + listH) {
            List<GunSkinData> guns = getFilteredGuns();
            float itemH = 22.0F;
            float itemGap = 2.5F;
            float scroll = weaponScroll.getScroll();

            for (int i = 0; i < guns.size(); i++) {
                float iy = listY + scroll + i * (itemH + itemGap);
                if (mouseY >= iy && mouseY <= iy + itemH) {
                    selectGun(guns.get(i));
                    return true;
                }
            }
        }

        float topH = 86.0F;
        float viewW = 98.0F;
        float infoX = rightX + viewW + 4.0F;
        float infoW = rightW - viewW - 4.0F;

        if (!categoryTransitioning && !gunTransitioning && !teamTransitioning && selectedGun != null) {
            String exactId = SkinChanger.getInstance().getEquippedSkinExact(selectedGun.getKey(), selectedTeam);
            String equippedId = SkinChanger.getInstance().getEquippedSkin(selectedGun.getKey(), selectedTeam);
            boolean canReset = (exactId != null && !exactId.isEmpty()) || (selectedTeam == null && equippedId != null && !equippedId.isEmpty());

            float btnY = curY + topH - 17.0F;
            float btnH = 13.0F;
            float resetW = infoW - 14.0F;

            if (canReset && mouseX >= infoX + 7.0F && mouseX <= infoX + 7.0F + resetW && mouseY >= btnY && mouseY <= btnY + btnH) {
                SkinChanger.getInstance().resetSkin(selectedGun.getKey(), selectedTeam);
                String newEquipped = SkinChanger.getInstance().getEquippedSkin(selectedGun.getKey(), selectedTeam);
                previewSkin((newEquipped != null && !newEquipped.isEmpty()) ? newEquipped : selectedGun.getBaseModelId());
                return true;
            }
        }

        float botY = curY + topH + 4.0F;
        float botH = mainAreaH - topH - 4.0F;
        float skinSearchW = 82.0F;
        float skinSearchH = 12.0F;
        float skinSearchX = rightX + rightW - skinSearchW - 5.0F;
        float skinSearchY = botY + 1.5F;

        if (mouseX >= skinSearchX && mouseX <= skinSearchX + skinSearchW && mouseY >= skinSearchY && mouseY <= skinSearchY + skinSearchH) {
            skinSearchFocused = true;
            weaponSearchFocused = false;
            skinSearchBlinkTime = 0.0F;
            return true;
        } else {
            skinSearchFocused = false;
        }

        float headerH = 15.0F;
        float gridY = botY + headerH + 2.0F;
        float gridH = botH - headerH - 4.0F;

        if (!categoryTransitioning && !gunTransitioning && !teamTransitioning && mouseX >= rightX + 2.0F && mouseX <= rightX + rightW - 2.0F && mouseY >= gridY && mouseY <= gridY + gridH) {
            List<SkinEntry> skins = getFilteredSkins();
            int cols = 3;
            float gap = 4.0F;
            float cardW = (rightW - 10.0F - gap * (cols - 1)) / cols;
            float cardH = 38.0F;
            float scroll = skinScroll.getScroll();

            for (int i = 0; i < skins.size(); i++) {
                int col = i % cols;
                int row = i / cols;
                float cx = rightX + 5.0F + col * (cardW + gap);
                float cy = gridY + scroll + row * (cardH + gap);

                if (mouseX >= cx && mouseX <= cx + cardW && mouseY >= cy && mouseY <= cy + cardH) {
                    SkinEntry clickedSkin = skins.get(i);
                    previewSkin(clickedSkin.getId());

                    if (selectedGun != null) {
                        String currentExact = SkinChanger.getInstance().getEquippedSkinExact(selectedGun.getKey(), selectedTeam);
                        if (currentExact != null && currentExact.equalsIgnoreCase(clickedSkin.getId())) {
                            SkinChanger.getInstance().resetSkin(selectedGun.getKey(), selectedTeam);
                            String newEq = SkinChanger.getInstance().getEquippedSkin(selectedGun.getKey(), selectedTeam);
                            previewSkin((newEq != null && !newEq.isEmpty()) ? newEq : selectedGun.getBaseModelId());
                        } else {
                            SkinChanger.getInstance().equipSkin(selectedGun.getKey(), clickedSkin.getId(), selectedTeam);
                            previewSkin(clickedSkin.getId());
                        }
                    }
                    return true;
                }
            }
        }

        return false;
    }

    public boolean mouseDragged(double mouseX, double mouseY, int button, float x, float y, float width, float height) {
        if (weaponScroll.mouseDragged(mouseX, mouseY)) {
            return true;
        }
        if (skinScroll.mouseDragged(mouseX, mouseY)) {
            return true;
        }
        return model3dRenderer.mouseDragged(mouseX, mouseY, button);
    }

    public boolean mouseReleased(int button) {
        weaponScroll.mouseReleased();
        skinScroll.mouseReleased();
        return model3dRenderer.mouseReleased(button);
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double amount, float x, float y, float width, float height) {
        float leftW = 108.0F;
        if (mouseX <= x + leftW + 3.0F) {
            weaponScroll.scroll(amount);
            return true;
        } else {
            skinScroll.scroll(amount);
            return true;
        }
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        return mouseScrolled(mouseX, mouseY, amount, lastX, lastY, lastWidth, lastHeight);
    }

    public boolean keyPressed(int keyCode) {
        if (weaponSearchFocused) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_ENTER) {
                weaponSearchFocused = false;
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                if (!weaponSearchQuery.isEmpty()) {
                    weaponSearchQuery = weaponSearchQuery.substring(0, weaponSearchQuery.length() - 1);
                    weaponScroll.setScroll(0.0F);
                }
                return true;
            }
        }

        if (skinSearchFocused) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_ENTER) {
                skinSearchFocused = false;
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                if (!skinSearchQuery.isEmpty()) {
                    skinSearchQuery = skinSearchQuery.substring(0, skinSearchQuery.length() - 1);
                    skinScroll.setScroll(0.0F);
                }
                return true;
            }
        }

        return false;
    }

    public boolean charTyped(char chr) {
        if (weaponSearchFocused) {
            weaponSearchQuery += chr;
            weaponScroll.setScroll(0.0F);
            return true;
        }

        if (skinSearchFocused) {
            skinSearchQuery += chr;
            skinScroll.setScroll(0.0F);
            return true;
        }

        return false;
    }

    public boolean isTyping() {
        return weaponSearchFocused || skinSearchFocused;
    }

    public float getTeamSwitchProgress() {
        float prog = (float) teamSwitchAnim.getValue();
        return (float) (teamTransitioning ? EasingFunctions.quadIn.ease(prog) : EasingFunctions.expoOut.ease(prog));
    }

    public boolean isTeamTransitioning() {
        return teamTransitioning;
    }

    public AnimationTimeline getTeamSwitchAnim() {
        return teamSwitchAnim;
    }
}
