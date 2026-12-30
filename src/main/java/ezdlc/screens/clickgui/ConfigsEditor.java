package ezdlc.screens.clickgui;

import ezdlc.screens.hud.Notifications;
import ezdlc.util.config.ConfigSystem;
import ezdlc.util.config.impl.ConfigPath;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.*;

public final class ConfigsEditor {

    private static final float CARD_H = 24.0F;
    private static final float CARD_GAP = 3.5F;
    private static final SimpleDateFormat DATE_FORMAT = new SimpleDateFormat("dd.MM.yyyy HH:mm");

    private final UiAnimationState scrollState = new UiAnimationState().setAutoHide(true);
    private final AnimationTimeline openAnim = new AnimationTimeline();
    private final AnimationTimeline createBoxAnim = new AnimationTimeline();

    private final List<ConfigItem> configs = new ArrayList<>();
    private final Map<String, Float> itemHover = new HashMap<>();
    private final Map<String, Float> itemSelect = new HashMap<>();
    private final Map<String, Float> itemClick = new HashMap<>();
    private final Map<String, Float> loadHover = new HashMap<>();
    private final Map<String, Float> loadClick = new HashMap<>();
    private final Map<String, Float> saveHover = new HashMap<>();
    private final Map<String, Float> saveClick = new HashMap<>();
    private final Map<String, Float> deleteHover = new HashMap<>();
    private final Map<String, Float> deleteClick = new HashMap<>();

    private boolean creating = false;
    private String newConfigName = "";
    private final TextInputAnimator configInputAnim = new TextInputAnimator();

    private String searchQuery = "";
    private boolean searchFocused = false;
    private final TextInputAnimator searchInputAnim = new TextInputAnimator();

    private final Map<String, Float> shareHover = new HashMap<>();
    private final Map<String, Float> shareClick = new HashMap<>();
    private float importBtnHover = 0.0F;
    private String pendingAction = null;
    private long pendingActionTime = 0L;
    private final Map<String, Float> confirmPulse = new HashMap<>();

    private float folderBtnHover = 0.0F;
    private float createBtnHover = 0.0F;
    private float saveBtnHover = 0.0F;
    private float cancelBtnHover = 0.0F;

    private final TooltipRenderer tooltip = new TooltipRenderer();
    private float lastTipAnchorX;
    private float lastTipAnchorY;
    private float lastTipAnchorW;
    private float lastTipAnchorH;
    private TooltipRenderer.TooltipSide lastTipSide = TooltipRenderer.TooltipSide.TOP;
    private String activeTipTitle;
    private String activeTipDesc;
    private float activeTipAnchorX;
    private float activeTipAnchorY;
    private float activeTipAnchorW;
    private float activeTipAnchorH;
    private TooltipRenderer.TooltipSide activeTipSide = TooltipRenderer.TooltipSide.TOP;

    private String notificationText = null;
    private boolean notificationSuccess = true;
    private float notificationAlpha = 0.0F;
    private long notificationTimer = 0L;

    private String selectedConfig = null;
    private long lastTime = System.currentTimeMillis();

    public static class ConfigItem {
        final String name;
        final long lastModified;
        final long sizeBytes;

        public ConfigItem(String name, long lastModified, long sizeBytes) {
            this.name = name;
            this.lastModified = lastModified;
            this.sizeBytes = sizeBytes;
        }
    }

    public void open() {
        this.scrollState.setScroll(0.0F);
        this.creating = false;
        this.newConfigName = "";
        this.searchQuery = "";
        this.searchFocused = false;
        this.searchInputAnim.reset("");
        this.pendingAction = null;
        this.openAnim.setValue(0.0);
        this.openAnim.animate(1.0, 0.40, EasingFunctions.expoOut);
        this.createBoxAnim.setValue(0.0);
        this.activeTipTitle = null;
        this.activeTipDesc = null;
        this.itemClick.clear();
        this.shareClick.clear();
        this.loadClick.clear();
        this.saveClick.clear();
        this.deleteClick.clear();
        refresh();
    }

    private List<ConfigItem> getFilteredConfigs() {
        String q = searchQuery.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            return configs;
        }
        List<ConfigItem> out = new ArrayList<>();
        for (ConfigItem item : configs) {
            if (item.name.toLowerCase(Locale.ROOT).contains(q)) {
                out.add(item);
            }
        }
        return out;
    }

    public void refresh() {
        configs.clear();
        try {
            Path configDir = ConfigPath.getConfigDirectory();
            if (Files.exists(configDir)) {
                try (var stream = Files.list(configDir)) {
                    stream.filter(p -> p.toString().toLowerCase(Locale.ROOT).endsWith(".json"))
                            .filter(p -> {
                                String fileName = p.getFileName().toString();
                                String cfgName = fileName.substring(0, fileName.length() - 5);
                                return !cfgName.equalsIgnoreCase("autoconfig");
                            })
                            .sorted((p1, p2) -> Long.compare(p2.toFile().lastModified(), p1.toFile().lastModified()))
                            .forEach(p -> {
                                String fileName = p.getFileName().toString();
                                String cfgName = fileName.substring(0, fileName.length() - 5);
                                configs.add(new ConfigItem(cfgName, p.toFile().lastModified(), p.toFile().length()));
                            });
                }
            } else {
                Files.createDirectories(configDir);
            }
        } catch (Exception ignored) {}
    }

    private float getDeltaTime() {
        long now = System.currentTimeMillis();
        float dt = Math.min((now - lastTime) / 1000.0F, 0.1F);
        lastTime = now;
        return dt;
    }

    public void render(DrawContext context, float mouseX, float mouseY, float delta, float alpha,
                       float x, float y, float width, float height) {
        openAnim.update();
        createBoxAnim.update();

        float openProg = (float) openAnim.getValue();
        float effectiveAlpha = alpha * Math.min(1.0F, openProg * 1.5F);
        float dt = getDeltaTime();

        activeTipTitle = null;
        activeTipDesc = null;

        updateNotification(dt);

        if (pendingAction != null && System.currentTimeMillis() - pendingActionTime > 2500L) {
            pendingAction = null;
        }

        configInputAnim.update(dt, creating, false, newConfigName);

        float createAnim = (float) createBoxAnim.getValue();
        float createBoxH = createAnim * 30.0F;

        float headerH = 42.0F;
        float footerH = 18.0F;
        float listY = y + headerH + createBoxH;
        float listH = height - headerH - createBoxH - footerH;

        List<ConfigItem> visibleConfigs = getFilteredConfigs();
        float totalHeight = visibleConfigs.size() * (CARD_H + CARD_GAP) + 6.0F;
        scrollState.update(totalHeight, listH);
        float scroll = scrollState.getScroll();

        float openSlideY = (1.0F - (float) EasingFunctions.expoOut.ease(openProg)) * 10.0F;

        Fonts.INTER_BOLD.draw("Configurations", x + 2.0F, y + 2.0F + openSlideY, 7.5F, ColorMath.withAlpha(ColorMath.WHITE, effectiveAlpha));
        Fonts.INTER_REGULAR.draw("Manage, load and export your configuration presets", x + 2.0F, y + 11.0F + openSlideY, 5.5F, ColorMath.withAlpha(UiColorUtils.getTextMuted(), effectiveAlpha));

        float btnH = 14.0F;
        String createText = creating ? "Cancel" : "New Config";
        float createTextW = Fonts.INTER_MEDIUM.getWidth(createText, 5.5F);
        float createBtnW = createTextW + 19.5F;
        float createBtnX = x + width - createBtnW;
        float createBtnY = y + 2.0F + openSlideY;

        boolean createHov = isInside(mouseX, mouseY, createBtnX, createBtnY, createBtnW, btnH);
        createBtnHover = MathHelper.lerp(10.0F * dt, createBtnHover, createHov ? 1.0F : 0.0F);
        if (createHov) {
            activeTipTitle = creating ? "Cancel Creation" : "New Config";
            activeTipDesc = creating ? "Cancel creating a new config preset" : "Create and save a new configuration preset";
            activeTipAnchorX = createBtnX;
            activeTipAnchorY = createBtnY;
            activeTipAnchorW = createBtnW;
            activeTipAnchorH = btnH;
            activeTipSide = TooltipRenderer.TooltipSide.BOTTOM;
        }

        int createBg = creating
                ? ColorMath.withAlpha(UiColorUtils.getAccent(), 0.3F * effectiveAlpha)
                : ColorMath.interpolate(ColorMath.rgba(20, 24, 34, 230), ColorMath.rgba(30, 38, 52, 255), createBtnHover);
        Render2D.rect(createBtnX, createBtnY, createBtnW, btnH, ColorMath.withAlpha(createBg, effectiveAlpha), 3.5F);

        int createBorder = creating
                ? ColorMath.withAlpha(UiColorUtils.getAccent(), 0.9F * effectiveAlpha)
                : ColorMath.interpolate(UiColorUtils.getCardBorder(), ColorMath.rgba(255, 255, 255, 60), createBtnHover);
        Render2D.outline(createBtnX, createBtnY, createBtnW, btnH, 0.6F, ColorMath.withAlpha(createBorder, effectiveAlpha), 3.5F);

        float createIconX = createBtnX + 4.5F;
        Render2D.textureLinear(GuiTextures.IC_PLUS, createIconX, createBtnY + 3.0F, 8.0F, 8.0F,
                ColorMath.withAlpha(creating ? UiColorUtils.getAccent() : ColorMath.WHITE, effectiveAlpha));
        Fonts.INTER_MEDIUM.draw(createText, createIconX + 10.5F, createBtnY + 4.0F, 5.5F,
                ColorMath.withAlpha(creating ? UiColorUtils.getAccent() : ColorMath.WHITE, effectiveAlpha));

        String folderText = "Open Folder";
        float folderTextW = Fonts.INTER_MEDIUM.getWidth(folderText, 5.5F);
        float folderBtnW = folderTextW + 19.5F;
        float folderBtnX = createBtnX - folderBtnW - 4.0F;
        float folderBtnY = createBtnY;

        boolean folderHov = isInside(mouseX, mouseY, folderBtnX, folderBtnY, folderBtnW, btnH);
        folderBtnHover = MathHelper.lerp(10.0F * dt, folderBtnHover, folderHov ? 1.0F : 0.0F);
        if (folderHov) {
            activeTipTitle = "Open Folder";
            activeTipDesc = "Open configuration directory in file explorer";
            activeTipAnchorX = folderBtnX;
            activeTipAnchorY = folderBtnY;
            activeTipAnchorW = folderBtnW;
            activeTipAnchorH = btnH;
            activeTipSide = TooltipRenderer.TooltipSide.BOTTOM;
        }

        int folderBg = ColorMath.interpolate(ColorMath.rgba(20, 24, 34, 230), ColorMath.rgba(30, 38, 52, 255), folderBtnHover);
        Render2D.rect(folderBtnX, folderBtnY, folderBtnW, btnH, ColorMath.withAlpha(folderBg, effectiveAlpha), 3.5F);

        int folderBorder = ColorMath.interpolate(UiColorUtils.getCardBorder(), ColorMath.rgba(255, 255, 255, 60), folderBtnHover);
        Render2D.outline(folderBtnX, folderBtnY, folderBtnW, btnH, 0.6F, ColorMath.withAlpha(folderBorder, effectiveAlpha), 3.5F);

        float folderIconX = folderBtnX + 4.5F;
        Render2D.textureLinear(GuiTextures.IC_FOLDER, folderIconX, folderBtnY + 3.0F, 8.0F, 8.0F,
                ColorMath.withAlpha(UiColorUtils.getTextSoft(), effectiveAlpha));
        Fonts.INTER_MEDIUM.draw(folderText, folderIconX + 10.5F, folderBtnY + 4.0F, 5.5F,
                ColorMath.withAlpha(ColorMath.WHITE, effectiveAlpha));

        float subY = y + 21.0F + openSlideY;
        float subH = 15.0F;
        String importText = "Import";
        float importBtnW = Fonts.INTER_MEDIUM.getWidth(importText, 5.5F) + 18.5F;
        float importBtnX = x + width - importBtnW;
        float searchW = width - importBtnW - 4.0F;

        boolean searchHov = isInside(mouseX, mouseY, x, subY, searchW, subH);
        searchInputAnim.update(dt, searchFocused, searchHov, searchQuery);
        float sFocus = searchInputAnim.getFocusAnim();
        float sHover = searchInputAnim.getHoverAnim();

        int sBg = ColorMath.withAlpha(ColorMath.interpolate(
                ColorMath.interpolate(ColorMath.rgba(14, 18, 26, 220), ColorMath.rgba(20, 26, 38, 235), sHover),
                ColorMath.rgba(20, 26, 38, 255), sFocus), effectiveAlpha);
        Render2D.rect(x, subY, searchW, subH, sBg, 3.5F);
        int sBorder = ColorMath.withAlpha(ColorMath.interpolate(
                ColorMath.interpolate(UiColorUtils.getCardBorder(), UiColorUtils.getAccent(), sHover * 0.45F),
                UiColorUtils.getAccent(), sFocus), effectiveAlpha);
        Render2D.outline(x, subY, searchW, subH, 0.6F, sBorder, 3.5F);

        int sIconCol = ColorMath.withAlpha(ColorMath.interpolate(UiColorUtils.getTextMuted(), UiColorUtils.getAccent(), Math.max(sFocus, sHover * 0.6F)), effectiveAlpha);
        Render2D.textureLinear(GuiTextures.IC_SEARCH, x + 5.0F, subY + 3.75F, 7.5F, 7.5F, sIconCol);

        String sDisp = searchQuery.isEmpty() ? (searchFocused ? "" : "Search configs...") : searchQuery;
        int sTxtCol = searchQuery.isEmpty()
                ? ColorMath.withAlpha(UiColorUtils.getTextMuted(), (1.0F - sFocus * 0.6F) * effectiveAlpha)
                : searchInputAnim.getTextColor(ColorMath.WHITE, effectiveAlpha);
        float sTextX = x + 15.5F;
        float sTextW = searchW - (searchQuery.isEmpty() ? 20.0F : 28.0F);
        if (ScissorStackUtils.push(context, sTextX, subY, sTextW, subH)) {
            Fonts.INTER_REGULAR.draw(sDisp, sTextX, subY + 4.2F + searchInputAnim.getTextYOffset(), 5.8F, sTxtCol);
            float tw = Fonts.INTER_REGULAR.getWidth(searchQuery, 5.8F);
            searchInputAnim.drawCursor(sTextX + 1.0F, subY + 3.5F, 8.0F, tw, effectiveAlpha);
            ScissorStackUtils.pop(context);
        }
        if (!searchQuery.isEmpty()) {
            Fonts.INTER_MEDIUM.draw("x", x + searchW - 9.0F, subY + 4.0F, 5.6F, ColorMath.withAlpha(UiColorUtils.getTextMuted(), effectiveAlpha));
        }

        boolean importHov = isInside(mouseX, mouseY, importBtnX, subY, importBtnW, subH);
        importBtnHover = MathHelper.lerp(10.0F * dt, importBtnHover, importHov ? 1.0F : 0.0F);
        if (importHov) {
            activeTipTitle = "Import from Clipboard";
            activeTipDesc = "Import a shared config code or JSON from clipboard";
            activeTipAnchorX = importBtnX;
            activeTipAnchorY = subY;
            activeTipAnchorW = importBtnW;
            activeTipAnchorH = subH;
            activeTipSide = TooltipRenderer.TooltipSide.BOTTOM;
        }
        int impBg = ColorMath.interpolate(ColorMath.rgba(20, 24, 34, 230), ColorMath.rgba(30, 38, 52, 255), importBtnHover);
        Render2D.rect(importBtnX, subY, importBtnW, subH, ColorMath.withAlpha(impBg, effectiveAlpha), 3.5F);
        Render2D.outline(importBtnX, subY, importBtnW, subH, 0.6F,
                ColorMath.withAlpha(ColorMath.interpolate(UiColorUtils.getCardBorder(), UiColorUtils.getAccent(), importBtnHover * 0.6F), effectiveAlpha), 3.5F);
        Render2D.textureLinear(GuiTextures.IC_DOWNLOAD, importBtnX + 4.5F, subY + 3.5F, 8.0F, 8.0F,
                ColorMath.withAlpha(ColorMath.interpolate(UiColorUtils.getTextSoft(), ColorMath.WHITE, importBtnHover), effectiveAlpha));
        Fonts.INTER_MEDIUM.draw(importText, importBtnX + 14.5F, subY + 4.5F, 5.5F, ColorMath.withAlpha(ColorMath.WHITE, effectiveAlpha));

        if (createAnim > 0.01F) {
            float boxY = y + headerH + (1.0F - createAnim) * -10.0F;
            float boxH = 22.0F;
            float boxAlpha = effectiveAlpha * createAnim;

            Render2D.rect(x, boxY, width, boxH, ColorMath.withAlpha(ColorMath.rgba(20, 24, 34, 240), boxAlpha), 4.0F);
            Render2D.outline(x, boxY, width, boxH, 0.6F, ColorMath.withAlpha(UiColorUtils.getAccent(), 0.7F * boxAlpha), 4.0F);

            float inputX = x + 5.0F;
            float inputY = boxY + 3.0F;
            float inputW = width - 78.0F;
            float inputH = 16.0F;

            Render2D.rect(inputX, inputY, inputW, inputH, ColorMath.withAlpha(ColorMath.rgba(14, 17, 24, 255), boxAlpha), 3.0F);
            Render2D.outline(inputX, inputY, inputW, inputH, 0.6F, ColorMath.withAlpha(UiColorUtils.getCardBorder(), boxAlpha), 3.0F);

            String displayInput = newConfigName.isEmpty() ? "Enter config name..." : newConfigName;
            int inputCol = newConfigName.isEmpty()
                    ? ColorMath.withAlpha(UiColorUtils.getTextMuted(), boxAlpha)
                    : configInputAnim.getTextColor(ColorMath.WHITE, boxAlpha);
            Fonts.INTER_MEDIUM.draw(displayInput, inputX + 6.0F, inputY + 4.5F + configInputAnim.getTextYOffset(), 5.5F, inputCol);

            float nameW = newConfigName.isEmpty() ? 0.0F : Fonts.INTER_MEDIUM.getWidth(newConfigName, 5.5F);
            configInputAnim.drawCursor(inputX + 7.0F, inputY + 3.5F, 9.0F, nameW, boxAlpha);

            float saveW = 34.0F;
            float saveX = x + width - 68.0F;
            float saveY = inputY;

            boolean saveHov = isInside(mouseX, mouseY, saveX, saveY, saveW, inputH);
            saveBtnHover = MathHelper.lerp(10.0F * dt, saveBtnHover, saveHov ? 1.0F : 0.0F);

            int saveBg = ColorMath.interpolate(ColorMath.rgba(40, 140, 70, 180), ColorMath.rgba(50, 170, 85, 230), saveBtnHover);
            Render2D.rect(saveX, saveY, saveW, inputH, ColorMath.withAlpha(saveBg, boxAlpha), 3.0F);
            Render2D.outline(saveX, saveY, saveW, inputH, 0.6F, ColorMath.withAlpha(ColorMath.rgba(80, 220, 120, 200), boxAlpha), 3.0F);

            float saveTextW = Fonts.INTER_BOLD.getWidth("Save", 5.5F);
            Fonts.INTER_BOLD.draw("Save", saveX + (saveW - saveTextW) / 2.0F, saveY + 4.5F, 5.5F, ColorMath.withAlpha(ColorMath.WHITE, boxAlpha));

            float cancelW = 30.0F;
            float cancelX = saveX + saveW + 3.0F;
            float cancelY = inputY;

            boolean cancelHov = isInside(mouseX, mouseY, cancelX, cancelY, cancelW, inputH);
            cancelBtnHover = MathHelper.lerp(10.0F * dt, cancelBtnHover, cancelHov ? 1.0F : 0.0F);

            int cancelBg = ColorMath.interpolate(ColorMath.rgba(30, 36, 48, 200), ColorMath.rgba(40, 48, 64, 255), cancelBtnHover);
            Render2D.rect(cancelX, cancelY, cancelW, inputH, ColorMath.withAlpha(cancelBg, boxAlpha), 3.0F);
            Render2D.outline(cancelX, cancelY, cancelW, inputH, 0.6F, ColorMath.withAlpha(UiColorUtils.getCardBorder(), boxAlpha), 3.0F);

            float cancelTextW = Fonts.INTER_MEDIUM.getWidth("Esc", 5.5F);
            Fonts.INTER_MEDIUM.draw("Esc", cancelX + (cancelW - cancelTextW) / 2.0F, cancelY + 4.5F, 5.5F, ColorMath.withAlpha(UiColorUtils.getTextSoft(), boxAlpha));
        }

        boolean scissored = ScissorStackUtils.push(context, x - 2.0F, listY - 1.0F, width + 4.0F, listH + 2.0F);
        if (scissored) {
            float curY = listY + scroll;

            if (visibleConfigs.isEmpty()) {
                float emptyY = listY + listH / 2.0F - 12.0F;
                String emptyTitle = configs.isEmpty() ? "No Configurations Found" : "No Matching Configs";
                float emptyTitleW = Fonts.INTER_BOLD.getWidth(emptyTitle, 6.5F);
                Fonts.INTER_BOLD.draw(emptyTitle, x + (width - emptyTitleW) / 2.0F, emptyY, 6.5F,
                        ColorMath.withAlpha(ColorMath.WHITE, 0.6F * effectiveAlpha));

                String hint = configs.isEmpty()
                        ? "Create a config with '+ New Config' or drag and drop a .json file here"
                        : "Try clearing the search query";
                float hintW = Fonts.INTER_REGULAR.getWidth(hint, 5.5F);
                Fonts.INTER_REGULAR.draw(hint, x + (width - hintW) / 2.0F, emptyY + 10.0F, 5.5F,
                        ColorMath.withAlpha(UiColorUtils.getTextMuted(), 0.7F * effectiveAlpha));
            } else {
                for (int i = 0; i < visibleConfigs.size(); i++) {
                    ConfigItem item = visibleConfigs.get(i);
                    float cy = curY + i * (CARD_H + CARD_GAP);

                    if (cy + CARD_H >= listY && cy <= listY + listH) {
                        float cardDelay = Math.min(i * 0.02F, 0.25F);
                        float cardProg = MathHelper.clamp((openProg - cardDelay) / 0.75F, 0.0F, 1.0F);
                        float cardEased = (float) EasingFunctions.expoOut.ease(cardProg);
                        float cardAlpha = effectiveAlpha * cardProg;
                        float cardSlideY = (1.0F - cardEased) * 8.0F;

                        renderConfigCard(context, item, x, cy + cardSlideY, width, CARD_H, mouseX, mouseY, dt, cardAlpha);
                    }
                }
            }

            GuiRenderUtils.drawScrollFade(x - 2.0F, listY - 1.0F, width + 4.0F, listH + 2.0F,
                    scroll, scrollState.getMinScroll(), effectiveAlpha, UiColorUtils.getWindowBackground());
            ScissorStackUtils.pop(context);
        }

        if (totalHeight > listH) {
            scrollState.render(context, x + width + 2.0F, listY, listH, totalHeight, effectiveAlpha);
        }

        renderFooterBar(x, y + height - footerH + 1.0F, width, footerH - 1.0F, effectiveAlpha);

        if (activeTipTitle != null) {
            lastTipAnchorX = activeTipAnchorX;
            lastTipAnchorY = activeTipAnchorY;
            lastTipAnchorW = activeTipAnchorW;
            lastTipAnchorH = activeTipAnchorH;
            lastTipSide = activeTipSide;
            tooltip.setHovered();
            tooltip.update(activeTipTitle, activeTipDesc);
            tooltip.render(context, activeTipAnchorX, activeTipAnchorY, activeTipAnchorW, activeTipAnchorH, activeTipSide, effectiveAlpha);
        } else {
            tooltip.update(null, null);
            tooltip.render(context, lastTipAnchorX, lastTipAnchorY, lastTipAnchorW, lastTipAnchorH, lastTipSide, effectiveAlpha);
        }
    }

    private void renderConfigCard(DrawContext context, ConfigItem item, float cx, float cy, float cw, float ch,
                                  float mouseX, float mouseY, float dt, float alpha) {
        boolean cardHov = isInside(mouseX, mouseY, cx, cy, cw, ch);
        float hov = itemHover.getOrDefault(item.name, 0.0F);
        hov = MathHelper.lerp(12.0F * dt, hov, cardHov ? 1.0F : 0.0F);
        itemHover.put(item.name, hov);

        boolean isSelected = item.name.equals(selectedConfig);
        float sel = itemSelect.getOrDefault(item.name, 0.0F);
        sel = MathHelper.lerp(14.0F * dt, sel, isSelected ? 1.0F : 0.0F);
        if (Math.abs(sel - (isSelected ? 1.0F : 0.0F)) < 0.001F) {
            sel = isSelected ? 1.0F : 0.0F;
        }
        itemSelect.put(item.name, sel);

        float clickVal = itemClick.getOrDefault(item.name, 0.0F);
        clickVal = MathHelper.lerp(10.0F * dt, clickVal, 0.0F);
        if (clickVal < 0.001F) clickVal = 0.0F;
        itemClick.put(item.name, clickVal);

        int baseBg = ColorMath.interpolate(ColorMath.rgba(20, 24, 34, 230), ColorMath.rgba(26, 32, 44, 255), hov);
        int accentBg = ColorMath.withAlpha(UiColorUtils.getAccent(), (0.16F + 0.06F * hov) * alpha);
        int cardBg = ColorMath.interpolate(baseBg, accentBg, sel);
        Render2D.rect(cx, cy, cw, ch, ColorMath.withAlpha(cardBg, alpha), 4.0F);

        int baseBorder = ColorMath.interpolate(UiColorUtils.getCardBorder(), ColorMath.rgba(255, 255, 255, 50), hov);
        int accentBorder = ColorMath.withAlpha(UiColorUtils.getAccent(), 0.85F * alpha);
        int borderCol = ColorMath.interpolate(baseBorder, accentBorder, sel);
        float outlineThick = 0.6F + 0.4F * sel;
        Render2D.outline(cx, cy, cw, ch, outlineThick, ColorMath.withAlpha(borderCol, alpha), 4.0F);

        if (sel > 0.01F) {
            float barH = (ch - 8.0F) * sel;
            float barY = cy + (ch - barH) / 2.0F;
            Render2D.rect(cx + 1.2F, barY, 1.8F, barH, ColorMath.withAlpha(UiColorUtils.getAccent(), sel * 0.9F * alpha), 0.9F);
        }

        if (clickVal > 0.01F) {
            int flashBg = ColorMath.withAlpha(ColorMath.WHITE, 0.12F * clickVal * alpha);
            Render2D.rect(cx, cy, cw, ch, flashBg, 4.0F);
        }

        float iconBoxSize = 16.0F;
        float iconBoxX = cx + 4.0F;
        float iconBoxY = cy + (ch - iconBoxSize) / 2.0F;
        int iconBg = ColorMath.interpolate(ColorMath.rgba(14, 18, 26, 200), ColorMath.withAlpha(UiColorUtils.getAccent(), 0.15F * alpha), sel);
        Render2D.rect(iconBoxX, iconBoxY, iconBoxSize, iconBoxSize, ColorMath.withAlpha(iconBg, alpha), 3.0F);
        int iconBorder = ColorMath.interpolate(UiColorUtils.getCardBorder(), UiColorUtils.getAccent(), sel * 0.7F);
        Render2D.outline(iconBoxX, iconBoxY, iconBoxSize, iconBoxSize, 0.5F, ColorMath.withAlpha(iconBorder, alpha), 3.0F);

        float iconSize = 9.0F * (1.0F + 0.14F * hov);
        float iconOff = (9.0F - iconSize) / 2.0F;
        Render2D.textureLinear(GuiTextures.IC_FLOPPY, iconBoxX + 3.5F + iconOff, iconBoxY + 3.5F + iconOff, iconSize, iconSize,
                ColorMath.withAlpha(UiColorUtils.getAccent(), alpha));

        float textSlide = 2.5F * (hov * 0.45F + sel * 0.55F);
        float textX = iconBoxX + iconBoxSize + 6.0F + textSlide;
        int baseNameCol = ColorMath.interpolate(UiColorUtils.getTextSoft(), ColorMath.WHITE, hov);
        int nameCol = ColorMath.interpolate(baseNameCol, ColorMath.WHITE, sel);
        Fonts.INTER_BOLD.draw(item.name, textX, cy + 4.0F, 5.5F, ColorMath.withAlpha(nameCol, alpha));

        String dateStr = DATE_FORMAT.format(new Date(item.lastModified));
        String sizeStr = formatFileSize(item.sizeBytes);
        String metaText = dateStr + " • " + sizeStr;
        int metaCol = ColorMath.interpolate(UiColorUtils.getTextMuted(), ColorMath.rgba(210, 220, 235, 255), sel * 0.4F);
        Fonts.INTER_REGULAR.draw(metaText, textX, cy + 13.0F, 4.8F, ColorMath.withAlpha(metaCol, 0.8F * alpha));

        float actionBtnSize = 15.0F;
        float actionBtnY = cy + (ch - actionBtnSize) / 2.0F;

        float delX = cx + cw - actionBtnSize - 4.0F;
        float saveX = delX - actionBtnSize - 3.0F;
        float loadX = saveX - actionBtnSize - 3.0F;
        float shareX = loadX - actionBtnSize - 3.0F;

        boolean delConfirm = ("delete:" + item.name).equals(pendingAction);
        float dConf = MathHelper.lerp(12.0F * dt, confirmPulse.getOrDefault("delete:" + item.name, 0.0F), delConfirm ? 1.0F : 0.0F);
        confirmPulse.put("delete:" + item.name, dConf);

        boolean delHov = isInside(mouseX, mouseY, delX, actionBtnY, actionBtnSize, actionBtnSize);
        float dHov = deleteHover.getOrDefault(item.name, 0.0F);
        dHov = MathHelper.lerp(12.0F * dt, dHov, delHov ? 1.0F : 0.0F);
        deleteHover.put(item.name, dHov);

        float delClick = deleteClick.getOrDefault(item.name, 0.0F);
        delClick = MathHelper.lerp(10.0F * dt, delClick, 0.0F);
        if (delClick < 0.001F) delClick = 0.0F;
        deleteClick.put(item.name, delClick);

        int delBg = ColorMath.interpolate(ColorMath.rgba(16, 20, 28, 160), ColorMath.rgba(195, 45, 45, 225), Math.max(dHov, dConf));
        Render2D.rect(delX, actionBtnY, actionBtnSize, actionBtnSize, ColorMath.withAlpha(delBg, alpha), 3.0F);
        Render2D.outline(delX, actionBtnY, actionBtnSize, actionBtnSize, 0.5F + 0.35F * dConf,
                ColorMath.withAlpha(ColorMath.interpolate(UiColorUtils.getCardBorder(), ColorMath.rgba(255, 85, 85, 240), Math.max(dHov, dConf)), alpha), 3.0F);
        if (dConf > 0.35F) {
            float qW = Fonts.INTER_BOLD.getWidth("?", 6.5F);
            Fonts.INTER_BOLD.draw("?", delX + (actionBtnSize - qW) / 2.0F, actionBtnY + 4.0F, 6.5F, ColorMath.withAlpha(ColorMath.WHITE, alpha * dConf));
        } else {
            Render2D.textureLinear(GuiTextures.IC_TRASH, delX + 3.5F, actionBtnY + 3.5F, 8.0F, 8.0F,
                    ColorMath.withAlpha(ColorMath.interpolate(UiColorUtils.getTextMuted(), ColorMath.WHITE, dHov), alpha));
        }
        if (delClick > 0.01F) {
            Render2D.rect(delX, actionBtnY, actionBtnSize, actionBtnSize, ColorMath.withAlpha(ColorMath.WHITE, 0.25F * delClick * alpha), 3.0F);
        }

        boolean saveConfirm = ("save:" + item.name).equals(pendingAction);
        float sConf = MathHelper.lerp(12.0F * dt, confirmPulse.getOrDefault("save:" + item.name, 0.0F), saveConfirm ? 1.0F : 0.0F);
        confirmPulse.put("save:" + item.name, sConf);

        boolean sHov = isInside(mouseX, mouseY, saveX, actionBtnY, actionBtnSize, actionBtnSize);
        float svHov = saveHover.getOrDefault(item.name, 0.0F);
        svHov = MathHelper.lerp(12.0F * dt, svHov, sHov ? 1.0F : 0.0F);
        saveHover.put(item.name, svHov);

        float svClick = saveClick.getOrDefault(item.name, 0.0F);
        svClick = MathHelper.lerp(10.0F * dt, svClick, 0.0F);
        if (svClick < 0.001F) svClick = 0.0F;
        saveClick.put(item.name, svClick);

        int sBg = ColorMath.interpolate(ColorMath.rgba(16, 20, 28, 160), ColorMath.interpolate(ColorMath.rgba(50, 120, 200, 180), ColorMath.rgba(210, 140, 35, 225), sConf), Math.max(svHov, sConf));
        Render2D.rect(saveX, actionBtnY, actionBtnSize, actionBtnSize, ColorMath.withAlpha(sBg, alpha), 3.0F);
        Render2D.outline(saveX, actionBtnY, actionBtnSize, actionBtnSize, 0.5F + 0.35F * sConf,
                ColorMath.withAlpha(ColorMath.interpolate(UiColorUtils.getCardBorder(), ColorMath.interpolate(ColorMath.rgba(70, 150, 240, 200), ColorMath.rgba(255, 190, 60, 240), sConf), Math.max(svHov, sConf)), alpha), 3.0F);
        if (sConf > 0.35F) {
            float qW = Fonts.INTER_BOLD.getWidth("?", 6.5F);
            Fonts.INTER_BOLD.draw("?", saveX + (actionBtnSize - qW) / 2.0F, actionBtnY + 4.0F, 6.5F, ColorMath.withAlpha(ColorMath.WHITE, alpha * sConf));
        } else {
            Render2D.textureLinear(GuiTextures.IC_REFRESH, saveX + 3.5F, actionBtnY + 3.5F, 8.0F, 8.0F,
                    ColorMath.withAlpha(ColorMath.interpolate(UiColorUtils.getTextMuted(), ColorMath.WHITE, svHov), alpha));
        }
        if (svClick > 0.01F) {
            Render2D.rect(saveX, actionBtnY, actionBtnSize, actionBtnSize, ColorMath.withAlpha(ColorMath.WHITE, 0.25F * svClick * alpha), 3.0F);
        }

        boolean lHov = isInside(mouseX, mouseY, loadX, actionBtnY, actionBtnSize, actionBtnSize);
        float ldHov = loadHover.getOrDefault(item.name, 0.0F);
        ldHov = MathHelper.lerp(12.0F * dt, ldHov, lHov ? 1.0F : 0.0F);
        loadHover.put(item.name, ldHov);

        float ldClick = loadClick.getOrDefault(item.name, 0.0F);
        ldClick = MathHelper.lerp(10.0F * dt, ldClick, 0.0F);
        if (ldClick < 0.001F) ldClick = 0.0F;
        loadClick.put(item.name, ldClick);

        int lBg = ColorMath.interpolate(ColorMath.rgba(16, 20, 28, 160), ColorMath.rgba(40, 160, 80, 180), ldHov);
        Render2D.rect(loadX, actionBtnY, actionBtnSize, actionBtnSize, ColorMath.withAlpha(lBg, alpha), 3.0F);
        Render2D.outline(loadX, actionBtnY, actionBtnSize, actionBtnSize, 0.5F,
                ColorMath.withAlpha(ColorMath.interpolate(UiColorUtils.getCardBorder(), ColorMath.rgba(70, 220, 110, 200), ldHov), alpha), 3.0F);
        Render2D.textureLinear(GuiTextures.IC_DOWNLOAD, loadX + 3.5F, actionBtnY + 3.5F, 8.0F, 8.0F,
                ColorMath.withAlpha(ColorMath.interpolate(UiColorUtils.getTextMuted(), ColorMath.WHITE, ldHov), alpha));
        if (ldClick > 0.01F) {
            Render2D.rect(loadX, actionBtnY, actionBtnSize, actionBtnSize, ColorMath.withAlpha(ColorMath.WHITE, 0.25F * ldClick * alpha), 3.0F);
        }

        boolean shHov = isInside(mouseX, mouseY, shareX, actionBtnY, actionBtnSize, actionBtnSize);
        float shHovAnim = shareHover.getOrDefault(item.name, 0.0F);
        shHovAnim = MathHelper.lerp(12.0F * dt, shHovAnim, shHov ? 1.0F : 0.0F);
        shareHover.put(item.name, shHovAnim);

        float shClick = shareClick.getOrDefault(item.name, 0.0F);
        shClick = MathHelper.lerp(10.0F * dt, shClick, 0.0F);
        if (shClick < 0.001F) shClick = 0.0F;
        shareClick.put(item.name, shClick);

        int shBg = ColorMath.interpolate(ColorMath.rgba(16, 20, 28, 160), UiColorUtils.getAccent(), shHovAnim * 0.45F);
        Render2D.rect(shareX, actionBtnY, actionBtnSize, actionBtnSize, ColorMath.withAlpha(shBg, alpha), 3.0F);
        Render2D.outline(shareX, actionBtnY, actionBtnSize, actionBtnSize, 0.5F,
                ColorMath.withAlpha(ColorMath.interpolate(UiColorUtils.getCardBorder(), UiColorUtils.getAccent(), shHovAnim), alpha), 3.0F);
        int shIconCol = ColorMath.withAlpha(ColorMath.interpolate(UiColorUtils.getTextMuted(), ColorMath.WHITE, shHovAnim), alpha);
        Render2D.outline(shareX + 4.0F, actionBtnY + 5.2F, 5.0F, 5.5F, 0.65F, shIconCol, 1.0F);
        Render2D.outline(shareX + 6.0F, actionBtnY + 3.5F, 5.0F, 5.5F, 0.65F, shIconCol, 1.0F);
        if (shClick > 0.01F) {
            Render2D.rect(shareX, actionBtnY, actionBtnSize, actionBtnSize, ColorMath.withAlpha(ColorMath.WHITE, 0.25F * shClick * alpha), 3.0F);
        }

        if (delHov) {
            activeTipTitle = delConfirm ? "Confirm Delete" : "Delete Config";
            activeTipDesc = delConfirm ? "Click again to permanently delete " + item.name : "Permanently delete " + item.name + ".json";
            activeTipAnchorX = delX;
            activeTipAnchorY = actionBtnY;
            activeTipAnchorW = actionBtnSize;
            activeTipAnchorH = actionBtnSize;
            activeTipSide = TooltipRenderer.TooltipSide.TOP;
        } else if (sHov) {
            activeTipTitle = saveConfirm ? "Confirm Overwrite" : "Overwrite Config";
            activeTipDesc = saveConfirm ? "Click again to overwrite " + item.name : "Save current client settings into " + item.name;
            activeTipAnchorX = saveX;
            activeTipAnchorY = actionBtnY;
            activeTipAnchorW = actionBtnSize;
            activeTipAnchorH = actionBtnSize;
            activeTipSide = TooltipRenderer.TooltipSide.TOP;
        } else if (lHov) {
            activeTipTitle = "Load Config";
            activeTipDesc = "Load and apply settings from " + item.name;
            activeTipAnchorX = loadX;
            activeTipAnchorY = actionBtnY;
            activeTipAnchorW = actionBtnSize;
            activeTipAnchorH = actionBtnSize;
            activeTipSide = TooltipRenderer.TooltipSide.TOP;
        } else if (shHov) {
            activeTipTitle = "Share Config";
            activeTipDesc = "Copy shareable config code for " + item.name + " to clipboard";
            activeTipAnchorX = shareX;
            activeTipAnchorY = actionBtnY;
            activeTipAnchorW = actionBtnSize;
            activeTipAnchorH = actionBtnSize;
            activeTipSide = TooltipRenderer.TooltipSide.TOP;
        }
    }

    private void renderFooterBar(float x, float y, float w, float h, float alpha) {
        if (notificationAlpha > 0.01F && notificationText != null) {
            float nAlpha = alpha * notificationAlpha;
            int notifBg = notificationSuccess
                    ? ColorMath.withAlpha(ColorMath.rgba(20, 90, 45, 210), nAlpha)
                    : ColorMath.withAlpha(ColorMath.rgba(110, 30, 30, 210), nAlpha);
            Render2D.rect(x, y, w, h, notifBg, 3.5F);

            int notifBorder = notificationSuccess
                    ? ColorMath.withAlpha(ColorMath.rgba(60, 200, 100, 230), nAlpha)
                    : ColorMath.withAlpha(ColorMath.rgba(220, 60, 60, 230), nAlpha);
            Render2D.outline(x, y, w, h, 0.6F, notifBorder, 3.5F);

            float is = 7.5F;
            float ix = x + 6.0F;
            float iy = y + (h - is) / 2.0F;
            Render2D.textureLinear(notificationSuccess ? GuiTextures.IC_DOWNLOAD : GuiTextures.IC_TRASH, ix, iy, is, is,
                    ColorMath.withAlpha(ColorMath.WHITE, nAlpha));

            Fonts.INTER_MEDIUM.draw(notificationText, ix + is + 5.0F, y + (h - 5.0F) / 2.0F, 5.0F,
                    ColorMath.withAlpha(ColorMath.WHITE, nAlpha));
        } else {
            int hintBg = ColorMath.withAlpha(ColorMath.rgba(16, 20, 28, 140), alpha);
            Render2D.rect(x, y, w, h, hintBg, 3.5F);
            Render2D.outline(x, y, w, h, 0.5F, ColorMath.withAlpha(UiColorUtils.getCardBorder(), 0.7F * alpha), 3.5F);

            float iconSize = 7.5F;
            float iconX = x + 6.0F;
            float iconY = y + (h - iconSize) / 2.0F;
            Render2D.textureLinear(GuiTextures.IC_DOWNLOAD, iconX, iconY, iconSize, iconSize,
                    ColorMath.withAlpha(UiColorUtils.getAccent(), alpha));

            String hintText = "Drag & drop .json files directly into the window to import configs";
            Fonts.INTER_REGULAR.draw(hintText, iconX + iconSize + 5.0F, y + (h - 5.0F) / 2.0F, 5.0F,
                    ColorMath.withAlpha(UiColorUtils.getTextMuted(), alpha));
        }
    }

    private void updateNotification(float dt) {
        if (notificationText != null) {
            if (System.currentTimeMillis() - notificationTimer < 2500L) {
                notificationAlpha = Math.min(1.0F, notificationAlpha + dt * 6.0F);
            } else {
                notificationAlpha = Math.max(0.0F, notificationAlpha - dt * 4.0F);
                if (notificationAlpha <= 0.01F) {
                    notificationText = null;
                }
            }
        }
    }

    public void showNotification(String text, boolean success) {
        this.notificationText = text;
        this.notificationSuccess = success;
        this.notificationAlpha = 0.0F;
        this.notificationTimer = System.currentTimeMillis();
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button, float x, float y, float w, float h) {
        if (button != 0) return false;

        float openProg = (float) openAnim.getValue();
        if (openProg < 0.2F) return false;

        float btnH = 14.0F;
        String createText = creating ? "Cancel" : "New Config";
        float createTextW = Fonts.INTER_MEDIUM.getWidth(createText, 5.5F);
        float createBtnW = createTextW + 19.5F;
        float createBtnX = x + w - createBtnW;
        float createBtnY = y + 2.0F;

        if (isInside(mouseX, mouseY, createBtnX, createBtnY, createBtnW, btnH)) {
            toggleCreating();
            return true;
        }

        String folderText = "Open Folder";
        float folderTextW = Fonts.INTER_MEDIUM.getWidth(folderText, 5.5F);
        float folderBtnW = folderTextW + 19.5F;
        float folderBtnX = createBtnX - folderBtnW - 4.0F;
        float folderBtnY = createBtnY;

        if (isInside(mouseX, mouseY, folderBtnX, folderBtnY, folderBtnW, btnH)) {
            openFolder();
            return true;
        }

        float subY = y + 21.0F;
        float subH = 15.0F;
        String importText = "Import";
        float importBtnW = Fonts.INTER_MEDIUM.getWidth(importText, 5.5F) + 18.5F;
        float importBtnX = x + w - importBtnW;
        float searchW = w - importBtnW - 4.0F;

        if (isInside(mouseX, mouseY, importBtnX, subY, importBtnW, subH)) {
            importFromClipboard();
            return true;
        }

        if (isInside(mouseX, mouseY, x, subY, searchW, subH)) {
            if (!searchQuery.isEmpty() && mouseX >= x + searchW - 12.0F) {
                searchQuery = "";
                scrollState.setScroll(0.0F);
            }
            searchFocused = true;
            creating = false;
            createBoxAnim.animate(0.0, 0.25, EasingFunctions.expoOut);
            return true;
        } else {
            searchFocused = false;
        }

        float headerH = 42.0F;
        float createAnim = (float) createBoxAnim.getValue();
        float createBoxH = createAnim * 30.0F;

        if (creating && createAnim > 0.5F) {
            float boxY = y + headerH;
            float inputY = boxY + 3.0F;
            float inputH = 16.0F;

            float saveW = 34.0F;
            float saveX = x + w - 68.0F;
            if (isInside(mouseX, mouseY, saveX, inputY, saveW, inputH)) {
                saveNewConfig();
                return true;
            }

            float cancelW = 30.0F;
            float cancelX = saveX + saveW + 3.0F;
            if (isInside(mouseX, mouseY, cancelX, inputY, cancelW, inputH)) {
                creating = false;
                createBoxAnim.animate(0.0, 0.25, EasingFunctions.expoOut);
                return true;
            }
        }

        float footerH = 18.0F;
        float listY = y + headerH + createBoxH;
        float listH = h - headerH - createBoxH - footerH;

        if (isInside(mouseX, mouseY, x, listY, w, listH)) {
            float scroll = scrollState.getScroll();
            float curY = listY + scroll;
            List<ConfigItem> visibleConfigs = getFilteredConfigs();

            for (int i = 0; i < visibleConfigs.size(); i++) {
                ConfigItem item = visibleConfigs.get(i);
                float cy = curY + i * (CARD_H + CARD_GAP);

                if (cy + CARD_H >= listY && cy <= listY + listH && isInside(mouseX, mouseY, x, cy, w, CARD_H)) {
                    float actionBtnSize = 15.0F;
                    float actionBtnY = cy + (CARD_H - actionBtnSize) / 2.0F;

                    float delX = x + w - actionBtnSize - 4.0F;
                    float saveX = delX - actionBtnSize - 3.0F;
                    float loadX = saveX - actionBtnSize - 3.0F;
                    float shareX = loadX - actionBtnSize - 3.0F;

                    if (isInside(mouseX, mouseY, shareX, actionBtnY, actionBtnSize, actionBtnSize)) {
                        shareClick.put(item.name, 1.0F);
                        shareConfigToClipboard(item.name);
                        return true;
                    }

                    if (isInside(mouseX, mouseY, loadX, actionBtnY, actionBtnSize, actionBtnSize)) {
                        loadClick.put(item.name, 1.0F);
                        itemClick.put(item.name, 1.0F);
                        pendingAction = null;
                        loadConfig(item.name);
                        return true;
                    }

                    if (isInside(mouseX, mouseY, saveX, actionBtnY, actionBtnSize, actionBtnSize)) {
                        saveClick.put(item.name, 1.0F);
                        String key = "save:" + item.name;
                        if (key.equals(pendingAction)) {
                            pendingAction = null;
                            itemClick.put(item.name, 1.0F);
                            overwriteConfig(item.name);
                        } else {
                            pendingAction = key;
                            pendingActionTime = System.currentTimeMillis();
                        }
                        return true;
                    }

                    if (isInside(mouseX, mouseY, delX, actionBtnY, actionBtnSize, actionBtnSize)) {
                        deleteClick.put(item.name, 1.0F);
                        String key = "delete:" + item.name;
                        if (key.equals(pendingAction)) {
                            pendingAction = null;
                            deleteConfig(item.name);
                        } else {
                            pendingAction = key;
                            pendingActionTime = System.currentTimeMillis();
                        }
                        return true;
                    }

                    selectedConfig = item.name.equals(selectedConfig) ? null : item.name;
                    itemClick.put(item.name, 1.0F);
                    return true;
                }
            }
        }

        return false;
    }

    public boolean mouseDragged(double mouseX, double mouseY, int button, float x, float y, float w, float h) {
        return false;
    }

    public boolean mouseReleased(int button) {
        return false;
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        scrollState.scroll(amount);
        return true;
    }

    public boolean keyPressed(int keyCode) {
        if (searchFocused) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                searchFocused = false;
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                if (!searchQuery.isEmpty()) {
                    searchQuery = searchQuery.substring(0, searchQuery.length() - 1);
                    scrollState.setScroll(0.0F);
                }
                return true;
            }
            return false;
        }

        if (!creating) return false;

        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            saveNewConfig();
            return true;
        }

        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            creating = false;
            createBoxAnim.animate(0.0, 0.25, EasingFunctions.expoOut);
            return true;
        }

        if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
            if (!newConfigName.isEmpty()) {
                newConfigName = newConfigName.substring(0, newConfigName.length() - 1);
            }
            return true;
        }

        return false;
    }

    public boolean charTyped(char chr) {
        if (searchFocused) {
            if (searchQuery.length() < 30 && (Character.isLetterOrDigit(chr) || chr == '_' || chr == '-' || chr == ' ')) {
                searchQuery += chr;
                scrollState.setScroll(0.0F);
                return true;
            }
            return false;
        }

        if (!creating) return false;

        if (newConfigName.length() < 30 && (Character.isLetterOrDigit(chr) || chr == '_' || chr == '-' || chr == ' ')) {
            newConfigName += chr;
            return true;
        }
        return false;
    }

    public boolean isTyping() {
        return creating || searchFocused;
    }

    public void handleFilesDropped(List<Path> paths) {
        if (paths == null || paths.isEmpty()) return;
        Path configDir = ConfigPath.getConfigDirectory();
        try {
            if (!Files.exists(configDir)) {
                Files.createDirectories(configDir);
            }
            int imported = 0;
            String lastImported = "";
            for (Path path : paths) {
                String fileName = path.getFileName().toString();
                if (fileName.toLowerCase(Locale.ROOT).endsWith(".json")) {
                    Path target = configDir.resolve(fileName);
                    Files.copy(path, target, StandardCopyOption.REPLACE_EXISTING);
                    imported++;
                    lastImported = fileName.substring(0, fileName.length() - 5);
                }
            }
            if (imported > 0) {
                refresh();
                String msg = imported == 1 ? "Imported config: " + lastImported : "Imported " + imported + " configs";
                showNotification(msg, true);
                if (Notifications.getInstance() != null) {
                    Notifications.getInstance().addNotification(msg, 3000L);
                }
            }
        } catch (Exception e) {
            showNotification("Failed to import config: " + e.getMessage(), false);
        }
    }

    private void toggleCreating() {
        creating = !creating;
        if (creating) {
            newConfigName = "";
            configInputAnim.reset("");
            createBoxAnim.animate(1.0, 0.32, EasingFunctions.expoOut);
        } else {
            createBoxAnim.animate(0.0, 0.25, EasingFunctions.expoOut);
        }
    }

    private void saveNewConfig() {
        String trimmed = newConfigName.trim();
        if (trimmed.isEmpty()) {
            showNotification("Please enter a config name", false);
            return;
        }

        if (trimmed.equalsIgnoreCase("autoconfig")) {
            showNotification("Name 'autoconfig' is reserved", false);
            return;
        }

        try {
            Path configDir = ConfigPath.getConfigDirectory();
            Path target = configDir.resolve(trimmed + ".json");

            if (!ConfigSystem.getInstance().saveTo(target)) {
                showNotification("Failed to save config", false);
                return;
            }

            selectedConfig = trimmed;
            itemSelect.put(trimmed, 1.0F);
            itemClick.put(trimmed, 1.0F);
            creating = false;
            createBoxAnim.animate(0.0, 0.25, EasingFunctions.expoOut);
            refresh();

            showNotification("Saved config: " + trimmed, true);
            if (Notifications.getInstance() != null) {
                Notifications.getInstance().addNotification("Config saved: " + trimmed, 3000L);
            }
            ConfigSystem.notifySensitiveDataWarning();
        } catch (Exception e) {
            showNotification("Failed to save config: " + e.getMessage(), false);
        }
    }

    private void loadConfig(String name) {
        try {
            Path configDir = ConfigPath.getConfigDirectory();
            Path configFile = configDir.resolve(name + ".json");
            if (Files.exists(configFile)) {
                if (!ConfigSystem.getInstance().loadFrom(configFile)) {
                    showNotification("Failed to parse config: " + name, false);
                    return;
                }
                ClickGui.INSTANCE.applyScalePreset(null);
                selectedConfig = name;
                itemSelect.put(name, 1.0F);
                itemClick.put(name, 1.0F);
                showNotification("Loaded config: " + name, true);
                if (Notifications.getInstance() != null) {
                    Notifications.getInstance().addNotification("Config loaded: " + name, 3000L);
                }
            } else {
                showNotification("Config file not found", false);
            }
        } catch (Exception e) {
            showNotification("Failed to load: " + e.getMessage(), false);
        }
    }

    private void overwriteConfig(String name) {
        try {
            Path configDir = ConfigPath.getConfigDirectory();
            Path configFile = configDir.resolve(name + ".json");
            if (!ConfigSystem.getInstance().saveTo(configFile)) {
                showNotification("Failed to update config: " + name, false);
                return;
            }
            selectedConfig = name;
            itemSelect.put(name, 1.0F);
            itemClick.put(name, 1.0F);
            refresh();
            showNotification("Updated config: " + name, true);
            if (Notifications.getInstance() != null) {
                Notifications.getInstance().addNotification("Config updated: " + name, 3000L);
            }
            ConfigSystem.notifySensitiveDataWarning();
        } catch (Exception e) {
            showNotification("Failed to update: " + e.getMessage(), false);
        }
    }

    private void deleteConfig(String name) {
        try {
            Path configDir = ConfigPath.getConfigDirectory();
            Path configFile = configDir.resolve(name + ".json");
            if (Files.exists(configFile)) {
                Files.delete(configFile);
                if (name.equals(selectedConfig)) {
                    selectedConfig = null;
                }
                itemHover.remove(name);
                itemSelect.remove(name);
                itemClick.remove(name);
                loadHover.remove(name);
                loadClick.remove(name);
                saveHover.remove(name);
                saveClick.remove(name);
                deleteHover.remove(name);
                deleteClick.remove(name);
                refresh();
                showNotification("Deleted config: " + name, true);
                if (Notifications.getInstance() != null) {
                    Notifications.getInstance().addNotification("Config deleted: " + name, 3000L);
                }
            }
        } catch (Exception e) {
            showNotification("Failed to delete: " + e.getMessage(), false);
        }
    }

    private void shareConfigToClipboard(String name) {
        try {
            Path configDir = ConfigPath.getConfigDirectory();
            Path configFile = configDir.resolve(name + ".json");
            if (!Files.exists(configFile)) {
                showNotification("Config file not found", false);
                return;
            }
            byte[] bytes = Files.readAllBytes(configFile);
            String code = "EZDLC:" + java.util.Base64.getEncoder().encodeToString(bytes);
            net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
            if (mc != null && mc.keyboard != null) {
                mc.keyboard.setClipboard(code);
                showNotification("Copied share code: " + name, true);
                if (Notifications.getInstance() != null) {
                    Notifications.getInstance().addNotification("Copied share code: " + name, 2500L);
                }
                ConfigSystem.notifySensitiveDataWarning();
            }
        } catch (Exception e) {
            showNotification("Failed to export: " + e.getMessage(), false);
        }
    }

    private void importFromClipboard() {
        try {
            net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
            if (mc == null || mc.keyboard == null) {
                return;
            }
            String clip = mc.keyboard.getClipboard();
            if (clip == null || clip.trim().isEmpty()) {
                showNotification("Clipboard is empty", false);
                return;
            }
            String trimmed = clip.trim();
            String jsonContent;
            if (trimmed.startsWith("EZDLC:")) {
                String b64 = trimmed.substring(6).trim();
                jsonContent = new String(java.util.Base64.getDecoder().decode(b64), java.nio.charset.StandardCharsets.UTF_8);
            } else if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
                jsonContent = trimmed;
            } else {
                showNotification("Invalid config code in clipboard", false);
                return;
            }
            com.google.gson.JsonParser.parseString(jsonContent);

            Path configDir = ConfigPath.getConfigDirectory();
            if (!Files.exists(configDir)) {
                Files.createDirectories(configDir);
            }
            int idx = 1;
            String baseName = "imported";
            Path target = configDir.resolve(baseName + ".json");
            while (Files.exists(target)) {
                idx++;
                target = configDir.resolve(baseName + "_" + idx + ".json");
            }
            String finalName = target.getFileName().toString().replace(".json", "");
            Files.writeString(target, jsonContent, java.nio.charset.StandardCharsets.UTF_8);
            refresh();
            selectedConfig = finalName;
            itemSelect.put(finalName, 1.0F);
            itemClick.put(finalName, 1.0F);
            showNotification("Imported config: " + finalName, true);
            if (Notifications.getInstance() != null) {
                Notifications.getInstance().addNotification("Imported config: " + finalName, 3000L);
            }
        } catch (Exception e) {
            showNotification("Failed to import from clipboard", false);
        }
    }

    private void openFolder() {
        try {
            Path configDir = ConfigPath.getConfigDirectory();
            if (!Files.exists(configDir)) {
                Files.createDirectories(configDir);
            }
            String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);
            ProcessBuilder pb;
            if (os.contains("win")) {
                pb = new ProcessBuilder("explorer", configDir.toAbsolutePath().toString());
            } else if (os.contains("mac")) {
                pb = new ProcessBuilder("open", configDir.toAbsolutePath().toString());
            } else {
                pb = new ProcessBuilder("xdg-open", configDir.toAbsolutePath().toString());
            }
            pb.start();
            showNotification("Opened config folder", true);
        } catch (IOException e) {
            showNotification("Failed to open folder: " + e.getMessage(), false);
        }
    }

    private static String formatFileSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        int exp = (int) (Math.log(bytes) / Math.log(1024));
        char pre = "KMGTPE".charAt(exp - 1);
        return String.format(Locale.US, "%.1f %cB", bytes / Math.pow(1024, exp), pre);
    }

    private static boolean isInside(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }
}