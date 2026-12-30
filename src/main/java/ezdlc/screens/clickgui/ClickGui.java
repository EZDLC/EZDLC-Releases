package ezdlc.screens.clickgui;

import ezdlc.IMinecraft;
import ezdlc.Initialization;
import ezdlc.UserProfile;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.category.ModuleSubcategory;
import ezdlc.modules.module.setting.Setting;
import ezdlc.screens.clickgui.GuiTextures;
import ezdlc.screens.clickgui.newgui.ThemeManager;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;
import ezdlc.util.render.gif.GifRender;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.util.*;

public class ClickGui extends Screen implements IMinecraft {

    public static final ClickGui INSTANCE = new ClickGui();

    public static final float DEFAULT_WINDOW_WIDTH = 440.0F;
    public static final float DEFAULT_WINDOW_HEIGHT = 310.0F;
    public static final float SIDEBAR_WIDTH = 82.0F;
    public static final float HEADER_HEIGHT = 28.0F;

    private float windowWidth = DEFAULT_WINDOW_WIDTH;
    private float windowHeight = DEFAULT_WINDOW_HEIGHT;
    private float targetWindowWidth = DEFAULT_WINDOW_WIDTH;
    private float targetWindowHeight = DEFAULT_WINDOW_HEIGHT;
    private boolean resizingWindow;
    private float resizeStartW;
    private float resizeStartH;
    private float resizeStartMouseX;
    private float resizeStartMouseY;
    private float resizeHoverAnim = 0.0F;

    private final World world = new World(this);
    private final ClickGuiPanel settingsPanel = new ClickGuiPanel();
    private final SafeModePanel safeModePanel = new SafeModePanel();
    private final KeyPopup keyPopup = new KeyPopup();
    private final TooltipRenderer moduleTooltip = new TooltipRenderer();
    private ModuleStructure hoveredModule;
    private final UiAnimationState scrollState = new UiAnimationState();
    private final ThemeEditor themeEditor = new ThemeEditor();
    private final ConfigsEditor configsEditor = new ConfigsEditor();
    private final SkinChangerEditor skinChangerEditor = new SkinChangerEditor();
    private final WeaponsEditor weaponsEditor = new WeaponsEditor();

    private final AnimationTimeline openAnim = new AnimationTimeline();
    private final AnimationTimeline categorySwitchAnim = new AnimationTimeline();
    private final AnimationTimeline chevronAnim = new AnimationTimeline();
    private final AnimationTimeline cardHoverAnim = new AnimationTimeline();
    private boolean closing;

    private static final float MODULE_SWITCH_DURATION_MS = 160.0F;
    private static final float MODULE_SWITCH_MAX_STAGGER_MS = 100.0F;
    private static final float MODULE_SWITCH_STEP_MS = 12.0F;
    private static final float MODULE_SWITCH_SLIDE_X = 9.0F;
    private long categorySwitchStartTime = 0L;

    private float windowX;
    private float windowY;
    private boolean positionInitialized;

    private boolean draggingWindow;
    private float dragOffsetX;
    private float dragOffsetY;

    private String searchQuery = "";
    private boolean searchFocused;
    private float searchScrollAnim = 0.0F;
    private float headerSaveHover = 0.0F;
    private float headerSaveClick = 0.0F;
    private float headerCfgHover = 0.0F;
    private final TextInputAnimator searchInputAnim = new TextInputAnimator();

    private final List<ModuleListEntry> allEntries = new ArrayList<>();
    private final Map<ModuleStructure, ModuleListEntry> entryMap = new IdentityHashMap<>();
    private final Map<ModuleCategory, List<ModuleListLayout>> categoryLayouts = new EnumMap<>(ModuleCategory.class);
    private List<ModuleListLayout> activeLayouts = List.of();

    private long lastRenderTime = System.currentTimeMillis();
    private Runnable contextFlusher;

    public void setContextFlusher(Runnable flusher) {
        this.contextFlusher = flusher;
    }

    public void flushContext() {
        if (contextFlusher != null) {
            contextFlusher.run();
            Render2D.beginOverlay();
        }
    }

    public ClickGui() {
        super(Text.of("EZDLC"));
    }

    @Override
    protected void init() {
        super.init();
        if (returnScreen != null && mc != null) {
            returnScreen.resize(this.width, this.height);
        }
        closing = false;
        draggingWindow = false;
        resizingWindow = false;
        searchFocused = false;
        openAnim.setValue(0.0);
        openAnim.animate(1.0, 0.25, EasingFunctions.expoOut);
        categorySwitchAnim.setValue(1.0);
        categorySwitchStartTime = 0L;
        chevronAnim.setValue(0.0);
        cardHoverAnim.setValue(0.0);
        safeModePanel.close();

        initModules();
        syncWindowSizeFromSettings(false);

        if (!positionInitialized) {
            float screenW = Render2D.getFixedScaledWidth();
            float screenH = Render2D.getFixedScaledHeight();
            windowX = Math.max(0.0F, (screenW - windowWidth) / 2.0F);
            windowY = Math.max(0.0F, (screenH - windowHeight) / 2.0F);
            positionInitialized = true;
        }

        if (world != null && world.getCategory() == ModuleCategory.THEMES) {
            themeEditor.open();
        }
        if (world != null && world.getCategory() == ModuleCategory.CONFIGS) {
            configsEditor.open();
        }
        if (world != null && world.getCategory() == ModuleCategory.SKINCHANGER) {
            skinChangerEditor.open();
        }
        if (world != null && world.getCategory() == ModuleCategory.WEAPONS) {
            weaponsEditor.open();
        }

        centerCursor();
    }

    public void openGui() {
        net.minecraft.client.gui.screen.Screen current = mc.currentScreen;
        if (current == null
                || current instanceof net.minecraft.client.gui.screen.TitleScreen
                || current instanceof ezdlc.screens.menu.MainMenuScreen) {
            this.returnScreen = current;
            closing = false;
            draggingWindow = false;
            searchFocused = false;
            openAnim.setValue(0.0);
            openAnim.animate(1.0, 0.25, EasingFunctions.expoOut);
            categorySwitchAnim.setValue(1.0);
            categorySwitchStartTime = 0L;
            if (world != null && world.getCategory() == ModuleCategory.THEMES) {
                themeEditor.open();
            }
            if (world != null && world.getCategory() == ModuleCategory.CONFIGS) {
                configsEditor.open();
            }
            if (world != null && world.getCategory() == ModuleCategory.SKINCHANGER) {
                skinChangerEditor.open();
            }
            if (world != null && world.getCategory() == ModuleCategory.WEAPONS) {
                weaponsEditor.open();
            }
            mc.setScreen(this);
        }
    }

    private void centerCursor() {
        if (mc.getWindow() != null) {
            long handle = mc.getWindow().getHandle();
            GLFW.glfwSetCursorPos(handle, mc.getWindow().getWidth() / 2.0, mc.getWindow().getHeight() / 2.0);
        }
    }

    public boolean isClosing() {
        return closing;
    }

    public boolean isSearchFocused() {
        return searchFocused;
    }

    public boolean isKeyListening() {
        return (keyPopup != null && keyPopup.isListening())
                || (settingsPanel != null && (settingsPanel.isListeningKeybind() || settingsPanel.isTyping()))
                || (world != null && world.getCategory() == ModuleCategory.THEMES && themeEditor.isTyping())
                || (world != null && world.getCategory() == ModuleCategory.CONFIGS && configsEditor.isTyping())
                || (world != null && world.getCategory() == ModuleCategory.SKINCHANGER && skinChangerEditor.isTyping());
    }

    public boolean canMove() {
        return !isSearchFocused() && !isKeyListening();
    }

    private net.minecraft.client.gui.screen.Screen returnScreen;

    public void finishClose() {
        closing = false;
        settingsPanel.close();
        safeModePanel.close();
        keyPopup.close();
        net.minecraft.client.gui.screen.Screen target = returnScreen;
        returnScreen = null;
        mc.setScreen(target);
    }

    @Override
    public void close() {
        if (!closing) {
            closing = true;
            chevronAnim.animate(0.0, 0.25, EasingFunctions.expoOut);
            openAnim.animate(0.0, 0.25, EasingFunctions.expoOut);
        }
    }

    @Override
    public void removed() {
        super.removed();
        closing = false;
        settingsPanel.close();
        safeModePanel.close();
        chevronAnim.setValue(0.0);
        keyPopup.close();
    }

    public void initModules() {
        if (!allEntries.isEmpty()) {
            updateActiveLayouts();
            return;
        }

        allEntries.clear();
        entryMap.clear();

        List<ModuleStructure> modules = Initialization.getInstance().getManager().getModuleRepository().modules();
        for (ModuleStructure module : modules) {
            ModuleListEntry entry = new ModuleListEntry(module, this);
            allEntries.add(entry);
            entryMap.put(module, entry);
        }

        rebuildCategoryLayouts();
        updateActiveLayouts();
    }

    private void rebuildCategoryLayouts() {
        categoryLayouts.clear();

        for (ModuleCategory cat : ModuleCategory.values()) {
            List<ModuleListLayout> layouts = new ArrayList<>();
            Map<ModuleSubcategory, ModuleListLayout> subMap = new EnumMap<>(ModuleSubcategory.class);

            for (ModuleSubcategory sub : ModuleSubcategory.getSubcategories(cat)) {
                ModuleListLayout l = new ModuleListLayout(sub);
                subMap.put(sub, l);
                layouts.add(l);
            }

            ModuleListLayout fallbackLayout = new ModuleListLayout((String) null);

            for (ModuleListEntry entry : allEntries) {
                if (entry.getModule().getCategory() == cat) {
                    ModuleSubcategory sub = entry.getModule().getSubcategory();
                    ModuleListLayout target = subMap.get(sub);
                    if (target != null) {
                        target.addEntry(entry);
                    } else {
                        fallbackLayout.addEntry(entry);
                    }
                }
            }

            layouts.removeIf(l -> l.getEntries().isEmpty());
            if (!fallbackLayout.getEntries().isEmpty()) {
                layouts.add(fallbackLayout);
            }
            categoryLayouts.put(cat, layouts);
        }
    }

    public void onCategoryChanged(ModuleCategory oldCat, ModuleCategory newCat) {
        settingsPanel.close();
        safeModePanel.close();
        chevronAnim.animate(0.0, 0.2, EasingFunctions.quadIn);
        keyPopup.close();
        scrollState.setScroll(0.0F);
        categorySwitchAnim.setValue(0.0);
        categorySwitchAnim.animate(1.0, 0.32, EasingFunctions.expoOut);
        categorySwitchStartTime = System.currentTimeMillis();
        if (newCat == ModuleCategory.THEMES) {
            themeEditor.open();
        }
        if (newCat == ModuleCategory.CONFIGS) {
            configsEditor.open();
        }
        if (newCat == ModuleCategory.SKINCHANGER) {
            skinChangerEditor.open();
        }
        if (newCat == ModuleCategory.WEAPONS) {
            weaponsEditor.open();
        }
        updateActiveLayouts();
    }

    public void onWorldModeChanged(World.WorldMode mode) {
        settingsPanel.close();
        safeModePanel.close();
        chevronAnim.animate(0.0, 0.2, EasingFunctions.quadIn);
        keyPopup.close();
        scrollState.setScroll(0.0F);
        categorySwitchAnim.setValue(0.0);
        categorySwitchAnim.animate(1.0, 0.30, EasingFunctions.expoOut);
        categorySwitchStartTime = System.currentTimeMillis();
        updateActiveLayouts();
    }

    private void updateActiveLayouts() {
        ModuleCategory currentCat = world.getCategory();
        List<ModuleListLayout> rawLayouts = categoryLayouts.getOrDefault(currentCat, List.of());

        if (currentCat == ModuleCategory.RENDER) {
            boolean isPlayer = (world.getWorldMode() == World.WorldMode.PLAYER);
            List<ModuleListLayout> filtered = new ArrayList<>();
            for (ModuleListLayout layout : rawLayouts) {
                ModuleSubcategory sub = layout.getSubcategory();
                if (sub != null) {
                    if (sub.isPlayerMode() == isPlayer) {
                        filtered.add(layout);
                    }
                } else {
                    filtered.add(layout);
                }
            }
            rawLayouts = filtered;
        }

        if (searchQuery.trim().isEmpty()) {
            activeLayouts = rawLayouts;
            return;
        }

        String query = searchQuery.trim().toLowerCase(Locale.ROOT);
        List<ModuleListLayout> filteredLayouts = new ArrayList<>();
        ModuleListLayout searchGroup = new ModuleListLayout("Search Results");

        for (ModuleListEntry entry : allEntries) {
            ModuleStructure mod = entry.getModule();
            if (matchesQuery(mod, query)) {
                searchGroup.addEntry(entry);
            }
        }

        if (!searchGroup.getEntries().isEmpty()) {
            filteredLayouts.add(searchGroup);
        }
        activeLayouts = filteredLayouts;
    }

    private boolean matchesQuery(ModuleStructure mod, String query) {
        if (mod.getName().toLowerCase(Locale.ROOT).contains(query)) return true;
        String modDesc = mod.getDescription();
        if (modDesc != null && modDesc.toLowerCase(Locale.ROOT).contains(query)) return true;
        return matchesSettingsQuery(mod.settings(), query);
    }

    private boolean matchesSettingsQuery(List<Setting> settings, String query) {
        if (settings == null) return false;
        for (Setting s : settings) {
            if (s.getName() != null && s.getName().toLowerCase(Locale.ROOT).contains(query)) {
                return true;
            }
            if (s.getDescription() != null && s.getDescription().toLowerCase(Locale.ROOT).contains(query)) {
                return true;
            }
            if (s instanceof ezdlc.modules.module.setting.implement.GroupSetting group
                    && matchesSettingsQuery(group.getSubSettings(), query)) {
                return true;
            }
        }
        return false;
    }

    public float getWindowX() {
        return windowX;
    }

    public float getWindowY() {
        return windowY;
    }

    public float getWindowWidth() {
        return windowWidth;
    }

    public float getWindowHeight() {
        return windowHeight;
    }

    public void applyScalePreset(String preset) {
        ezdlc.util.render.UiScaleManager.syncFromSettings();
    }

    public void onUiScaleChanged(boolean animate) {
        syncWindowSizeFromSettings(animate);
        float screenW = Render2D.getFixedScaledWidth();
        float screenH = Render2D.getFixedScaledHeight();
        if (positionInitialized && screenW > 0.0F && screenH > 0.0F) {
            windowX = Math.max(0.0F, Math.min(screenW - targetWindowWidth, windowX));
            windowY = Math.max(0.0F, Math.min(screenH - targetWindowHeight, windowY));
        }
        if (safeModePanel.isOpen()) {
            safeModePanel.reanchor(windowX + 5.0F, windowY + targetWindowHeight - 28.0F, SIDEBAR_WIDTH - 10.0F);
        }
    }

    public void restoreWindowGeometry(float x, float y, float w, float h) {
        this.windowX = x;
        this.windowY = y;
        this.targetWindowWidth = w;
        this.targetWindowHeight = h;
        this.windowWidth = w;
        this.windowHeight = h;
        if (safeModePanel.isOpen()) {
            safeModePanel.reanchor(windowX + 5.0F, windowY + windowHeight - 28.0F, SIDEBAR_WIDTH - 10.0F);
        }
    }

    private void syncWindowSizeFromSettings(boolean animate) {
        float w = DEFAULT_WINDOW_WIDTH;
        float h = DEFAULT_WINDOW_HEIGHT;
        float screenW = Render2D.getFixedScaledWidth();
        float screenH = Render2D.getFixedScaledHeight();
        if (screenW > 100.0F && screenH > 100.0F) {
            w = Math.min(w, screenW - 12.0F);
            h = Math.min(h, screenH - 12.0F);
        }
        float minW = Math.min(350.0F, Math.max(200.0F, screenW - 12.0F));
        float minH = Math.min(240.0F, Math.max(160.0F, screenH - 12.0F));
        this.targetWindowWidth = Math.max(minW, w);
        this.targetWindowHeight = Math.max(minH, h);
        if (!animate) {
            this.windowWidth = this.targetWindowWidth;
            this.windowHeight = this.targetWindowHeight;
        }
    }

    public void openSettingsPanel(ModuleStructure module, ModuleListEntry entry) {
        if (settingsPanel.isOpen() && !settingsPanel.isClosing() && settingsPanel.getModule() == module) {
            settingsPanel.close();
            return;
        }
        keyPopup.close();
        safeModePanel.close();
        chevronAnim.animate(0.0, 0.2, EasingFunctions.quadIn);
        settingsPanel.open(module, entry.getX(), entry.getY(), entry.getWidth(), searchQuery.trim());
    }

    public void openKeyPopup(ModuleStructure module, double mouseX, double mouseY) {
        settingsPanel.close();
        safeModePanel.close();
        chevronAnim.animate(0.0, 0.2, EasingFunctions.quadIn);
        keyPopup.open(module, mouseX, mouseY);
    }

    public void openKeyPopup(Setting setting, double mouseX, double mouseY) {
        safeModePanel.close();
        chevronAnim.animate(0.0, 0.2, EasingFunctions.quadIn);
        keyPopup.open(setting, mouseX, mouseY);
    }

    public void renderOverlay(DrawContext context, RenderTickCounter tickCounter) {
        if (mc.getWindow() == null) {
            return;
        }

        long now = System.currentTimeMillis();
        float delta = Math.min(0.05F, (now - lastRenderTime) / 1000.0F);
        lastRenderTime = now;

        openAnim.update();
        categorySwitchAnim.update();
        chevronAnim.update();

        if (closing && openAnim.isFinished()) {
            finishClose();
            return;
        }

        float alpha = openAnim.getValue();
        if (alpha <= 0.001F) {
            return;
        }

        float screenW = Render2D.getFixedScaledWidth();
        float screenH = Render2D.getFixedScaledHeight();

        if (!resizingWindow) {
            float dtSize = Math.min(0.05F, delta);
            windowWidth = MathHelper.lerp(Math.min(1.0F, 14.0F * dtSize), windowWidth, targetWindowWidth);
            windowHeight = MathHelper.lerp(Math.min(1.0F, 14.0F * dtSize), windowHeight, targetWindowHeight);
            if (Math.abs(windowWidth - targetWindowWidth) < 0.25F) windowWidth = targetWindowWidth;
            if (Math.abs(windowHeight - targetWindowHeight) < 0.25F) windowHeight = targetWindowHeight;
        }

        windowX = Math.max(0.0F, Math.min(screenW - windowWidth, windowX));
        windowY = Math.max(0.0F, Math.min(screenH - windowHeight, windowY));

        double rawMouseX = mc.mouse.getX();
        double rawMouseY = mc.mouse.getY();
        float mouseX = (float) (rawMouseX / Render2D.getFixedGuiScale());
        float mouseY = (float) (rawMouseY / Render2D.getFixedGuiScale());

        Render2D.beginOverlay();

        renderWindow(context, mouseX, mouseY, delta, alpha);

        Render2D.endOverlay();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        if (returnScreen != null) {
            returnScreen.render(context, -9999, -9999, delta);
        }
    }

    private void renderWindow(DrawContext context, float mouseX, float mouseY, float delta, float alpha) {
        GuiRenderUtils.drawWindow(context, windowX, windowY, windowWidth, windowHeight, alpha, CornerRadius.of(10.0F));

        boolean overKeyPopup = keyPopup.isOpen() && keyPopup.isMouseOver(mouseX, mouseY);
        boolean overSafeMode = safeModePanel.isOpen() && safeModePanel.isMouseOver(mouseX, mouseY);
        boolean overSettings = settingsPanel.isOpen() && settingsPanel.isMouseOver(mouseX, mouseY);

        boolean baseCovered = overKeyPopup || overSafeMode || overSettings;
        float baseMouseX = baseCovered ? -9999.0F : mouseX;
        float baseMouseY = baseCovered ? -9999.0F : mouseY;

        renderSidebar(context, baseMouseX, baseMouseY, delta, alpha);

        GuiRenderUtils.drawVerticalSeparator(context, windowX + SIDEBAR_WIDTH, windowY, windowHeight, alpha);

        renderHeader(context, baseMouseX, baseMouseY, delta, alpha);

        hoveredModule = null;
        renderContent(context, baseMouseX, baseMouseY, delta, alpha);

        float dt = Math.min(0.05F, delta);
        boolean resizeHov = !baseCovered && (resizingWindow || (baseMouseX >= windowX + windowWidth - 12.0F && baseMouseX <= windowX + windowWidth
                && baseMouseY >= windowY + windowHeight - 12.0F && baseMouseY <= windowY + windowHeight));
        resizeHoverAnim = MathHelper.lerp(12.0F * dt, resizeHoverAnim, resizeHov ? 1.0F : 0.0F);
        int gripCol = ColorMath.withAlpha(ColorMath.interpolate(UiColorUtils.getTextMuted(), UiColorUtils.getAccent(), resizeHoverAnim), (0.45F + 0.50F * resizeHoverAnim) * alpha);
        float gx = windowX + windowWidth - 4.5F;
        float gy = windowY + windowHeight - 4.5F;
        Render2D.rect(gx - 3.5F, gy, 3.5F, 0.85F, gripCol, 0.4F);
        Render2D.rect(gx - 0.85F, gy - 2.65F, 0.85F, 3.5F, gripCol, 0.4F);

        boolean hideModuleTooltip = settingsPanel.isOpen() || keyPopup.isOpen() || safeModePanel.isOpen();
        moduleTooltip.update(
                (!hideModuleTooltip && hoveredModule != null) ? hoveredModule.getName() : null,
                (!hideModuleTooltip && hoveredModule != null) ? hoveredModule.getDescription() : null
        );
        moduleTooltip.render(context, TooltipRenderer.TooltipSide.RIGHT, alpha);

        flushContext();

        if (settingsPanel.isOpen()) {
            boolean settingsCovered = overKeyPopup || overSafeMode;
            float settingsMouseX = settingsCovered ? -9999.0F : mouseX;
            float settingsMouseY = settingsCovered ? -9999.0F : mouseY;
            settingsPanel.render(context, settingsMouseX, settingsMouseY, delta, alpha);
        }

        if (safeModePanel.isOpen()) {
            boolean safeCovered = overKeyPopup;
            float safeMouseX = safeCovered ? -9999.0F : mouseX;
            float safeMouseY = safeCovered ? -9999.0F : mouseY;
            safeModePanel.render(context, safeMouseX, safeMouseY, delta, alpha);
        }

        if (keyPopup.isOpen()) {
            keyPopup.render(context, mouseX, mouseY, alpha);
        }

        ezdlc.util.render.UiScaleManager.renderPreviewBanner();
    }

    private void renderSidebar(DrawContext context, float mouseX, float mouseY, float delta, float alpha) {
        float logoW = 28.0F;
        float logoH = 14.5F;
        float logoY = windowY + (HEADER_HEIGHT - logoH) / 2.0F;
        String versionText = "1.21.11";
        float verFontSize = 5.5F;
        float verTextW = Fonts.INTER_REGULAR.getWidth(versionText, verFontSize);
        float spacing = 5.0F;
        float totalHeaderW = logoW + spacing + verTextW;
        float startX = windowX + (SIDEBAR_WIDTH - totalHeaderW) / 2.0F;

        int accent = ThemeManager.get().currentAccent();
        Render2D.textureLinear(GuiTextures.IC_LOGOTYPE, startX, logoY, logoW, logoH, ColorMath.withAlpha(accent, (int) (255 * alpha)));
        Fonts.INTER_REGULAR.draw(versionText, startX + logoW + spacing, logoY + (logoH - verFontSize) / 2.0F + 1.0F, verFontSize, ColorMath.withAlpha(UiColorUtils.getTextMuted(), alpha));

        float sepY = windowY + HEADER_HEIGHT + 2.0F;
        GuiRenderUtils.drawSeparator(context, windowX + 8.0F, sepY, SIDEBAR_WIDTH - 16.0F, alpha);

        float catY = sepY + 8.0F;
        float catW = SIDEBAR_WIDTH - 16.0F;
        float catH = windowHeight - HEADER_HEIGHT - 48.0F;
        world.render(context, mouseX, mouseY, delta, windowX + 8.0F, catY, catW, catH, alpha);

        float profY = windowY + windowHeight - 28.0F;
        GuiRenderUtils.drawSeparator(context, windowX + 8.0F, profY - 3.0F, SIDEBAR_WIDTH - 16.0F, alpha);

        float cardX = windowX + 5.0F;
        float cardY = profY;
        float cardW = SIDEBAR_WIDTH - 10.0F;
        float cardH = 24.0F;
        float cardRadius = 5.0F;

        cardHoverAnim.update();
        boolean cardHovered = mouseX >= cardX && mouseX <= cardX + cardW && mouseY >= cardY && mouseY <= cardY + cardH;
        cardHoverAnim.animate(cardHovered ? 1.0 : 0.0, 0.18, EasingFunctions.quadOut);

        boolean safeModeActive = safeModePanel.isOpen() && !safeModePanel.isClosing();
        if (safeModeActive && chevronAnim.getTargetValue() < 0.5) {
            chevronAnim.animate(1.0, 0.25, EasingFunctions.expoOut);
        } else if (!safeModeActive && chevronAnim.getTargetValue() > 0.5) {
            chevronAnim.animate(0.0, 0.22, EasingFunctions.expoOut);
        }

        float selProg = (float) chevronAnim.getValue();
        float hovProg = (float) cardHoverAnim.getValue();

        if (selProg > 0.001F || hovProg > 0.001F) {
            float bgAlpha = (0.07F * hovProg * (1.0F - selProg) + 0.18F * selProg) * alpha;
            if (UiColorUtils.isGradient()) {
                Render2D.gradientRect(cardX, cardY, cardW, cardH,
                        UiColorUtils.getGradient(bgAlpha, cardX, cardY, cardW, cardH), cardRadius);
            } else {
                int cardHoverBg = ColorMath.withAlpha(accent, bgAlpha);
                Render2D.rect(cardX, cardY, cardW, cardH, cardHoverBg, cardRadius);
            }

            float borderAlpha = (0.14F * hovProg * (1.0F - selProg) + 0.32F * selProg) * alpha;
            int cardHoverBorder = ColorMath.withAlpha(accent, borderAlpha);
            Render2D.outline(cardX, cardY, cardW, cardH, 0.75F, cardHoverBorder, cardRadius);
        }

        float avatarSize = 14.0F;
        float avatarX = cardX + 3.0F;
        float avatarY = profY + 5.0F;
        Render2D.rect(avatarX, avatarY, avatarSize, avatarSize, ColorMath.withAlpha(ColorMath.rgba(30, 36, 48, 255), alpha), avatarSize / 2.0F);
        GifRender.drawAvatar(avatarX, avatarY, avatarSize, avatarSize, avatarSize / 2.0F, ColorMath.withAlpha(ColorMath.WHITE, alpha));

        UserProfile userProfile = UserProfile.getInstance();
        String discordUsername = userProfile.profile("username");
        String rawUsername = (discordUsername != null && !discordUsername.isEmpty() && !discordUsername.equals("Unknown"))
                ? discordUsername
                : (mc.getSession() != null ? mc.getSession().getUsername() : "User");
        String username = ezdlc.modules.impl.misc.NameProtect.isEnabled()
                ? ezdlc.modules.impl.misc.NameProtect.getReplaceName()
                : rawUsername;

        float chevronBtnW = 10.0F;
        float chevronBtnH = 10.0F;
        float chevronX = cardX + cardW - chevronBtnW - 3.0F;
        float chevronY = cardY + (cardH - chevronBtnH) / 2.0F;

        float textX = avatarX + avatarSize + 5.0F;
        float maxTextW = chevronX - textX - 3.0F;
        float textW = Fonts.INTER_MEDIUM.getWidth(username, 6.0F);
        float drawX = textX;
        if (textW > maxTextW) {
            float overflow = textW - maxTextW;
            float scrollDuration = Math.max(1200.0F, overflow * 60.0F);
            float pauseDuration = 1000.0F;
            float totalPeriod = (scrollDuration + pauseDuration) * 2.0F;
            float t = (System.currentTimeMillis() % (long) totalPeriod);
            float progress;
            if (t < pauseDuration) {
                progress = 0.0F;
            } else if (t < pauseDuration + scrollDuration) {
                float p = (t - pauseDuration) / scrollDuration;
                progress = (float) (0.5 - 0.5 * Math.cos(p * Math.PI));
            } else if (t < pauseDuration * 2.0F + scrollDuration) {
                progress = 1.0F;
            } else {
                float p = (t - (pauseDuration * 2.0F + scrollDuration)) / scrollDuration;
                progress = (float) (0.5 + 0.5 * Math.cos(p * Math.PI));
            }
            drawX = textX - progress * overflow;
        }

        boolean scissored = ScissorStackUtils.push(context, textX, profY, maxTextW, 28.0F);
        int userCol = ColorMath.interpolate(UiColorUtils.getTextSoft(), ColorMath.WHITE, Math.max(hovProg, selProg));
        Fonts.INTER_MEDIUM.draw(username, drawX, profY + 3.5F, 6.0F, ColorMath.withAlpha(userCol, alpha));
        if (scissored) {
            ScissorStackUtils.pop(context);
        }

        int greenDot = ColorMath.withAlpha(ColorMath.rgba(46, 204, 113, 255), alpha);
        Render2D.rect(avatarX + avatarSize + 5.0F, profY + 13.5F, 3.0F, 3.0F, greenDot, 1.5F);
        Fonts.INTER_REGULAR.draw("CM-2 Edition", avatarX + avatarSize + 11.0F, profY + 12F, 5.0F, ColorMath.withAlpha(UiColorUtils.getTextMuted(), alpha));

        float chevronAngle = selProg * 90.0F;
        int normalChevronCol = ColorMath.interpolate(UiColorUtils.getTextSoft(), ColorMath.WHITE, hovProg * 0.75F);
        int chevronCol = ColorMath.interpolate(normalChevronCol, accent, selProg);
        float iconSize = 7.0F;
        float iconX = chevronX + (chevronBtnW - iconSize) / 2.0F + 2.0F;
        float iconY = chevronY + (chevronBtnH - iconSize) / 2.0F;
        Render2D.textureLinear(GuiTextures.IC_CHEVRON_RIGHT, iconX, iconY, iconSize, iconSize, chevronAngle, ColorMath.withAlpha(chevronCol, alpha));
    }

    private void renderHeader(DrawContext context, float mouseX, float mouseY, float delta, float alpha) {
        float headerX = windowX + SIDEBAR_WIDTH + 8.0F;
        float headerY = windowY + 6.0F;
        float headerW = windowWidth - SIDEBAR_WIDTH - 16.0F;
        float dt = Math.min(0.05F, delta);

        boolean searching = !searchQuery.trim().isEmpty();
        String catTitle = searching ? "Search" : world.getCategory().getReadableName();
        float titleAlpha = alpha;
        if (!searching && world.getCategory() == ModuleCategory.SKINCHANGER) {
            titleAlpha = alpha * MathHelper.clamp(skinChangerEditor.getTeamSwitchProgress(), 0.0F, 1.0F);
        }
        Fonts.INTER_BOLD.draw(catTitle, headerX + 4.0F, headerY + 3.0F, 9.0F, ColorMath.withAlpha(ColorMath.WHITE, titleAlpha));

        float searchW = 112.0F;
        float searchH = 15.0F;
        float searchX = headerX + headerW - searchW - 4.0F;
        float searchY = headerY + 2.0F;

        float saveTextW = Fonts.INTER_MEDIUM.getWidth("Save", 5.8F);
        float saveW = 5.5F + 7.5F + 3.0F + saveTextW + 5.5F;
        float saveX = searchX - saveW - 5.0F;
        float cfgBtnSize = 15.0F;
        float cfgBtnX = saveX - cfgBtnSize - 4.0F;

        boolean cfgActive = !searching && world.getCategory() == ModuleCategory.CONFIGS;
        boolean cfgHov = mouseX >= cfgBtnX && mouseX <= cfgBtnX + cfgBtnSize && mouseY >= searchY && mouseY <= searchY + searchH;
        headerCfgHover = MathHelper.lerp(12.0F * dt, headerCfgHover, cfgHov ? 1.0F : 0.0F);
        int cfgBg = cfgActive
                ? ColorMath.withAlpha(UiColorUtils.getAccent(), 0.25F * alpha)
                : ColorMath.withAlpha(ColorMath.interpolate(ColorMath.rgba(12, 16, 24, 220), ColorMath.rgba(22, 28, 40, 240), headerCfgHover), alpha);
        int cfgBorder = cfgActive
                ? ColorMath.withAlpha(UiColorUtils.getAccent(), 0.75F * alpha)
                : ColorMath.withAlpha(ColorMath.interpolate(UiColorUtils.getCardBorder(), UiColorUtils.getAccent(), headerCfgHover * 0.5F), alpha);
        Render2D.rect(cfgBtnX, searchY, cfgBtnSize, searchH, cfgBg, 4.0F);
        Render2D.outline(cfgBtnX, searchY, cfgBtnSize, searchH, 0.7F, cfgBorder, 4.0F);
        int cfgIconCol = ColorMath.withAlpha(cfgActive ? ColorMath.WHITE : ColorMath.interpolate(UiColorUtils.getTextMuted(), ColorMath.WHITE, headerCfgHover), alpha);
        Render2D.textureLinear(GuiTextures.IC_CONFIGS, cfgBtnX + (cfgBtnSize - 8.0F) / 2.0F, searchY + (searchH - 8.0F) / 2.0F, 8.0F, 8.0F, cfgIconCol);

        boolean saveHov = mouseX >= saveX && mouseX <= saveX + saveW && mouseY >= searchY && mouseY <= searchY + searchH;
        headerSaveHover = MathHelper.lerp(12.0F * dt, headerSaveHover, saveHov ? 1.0F : 0.0F);
        headerSaveClick = MathHelper.lerp(10.0F * dt, headerSaveClick, 0.0F);
        int saveBg = ColorMath.withAlpha(ColorMath.interpolate(
                ColorMath.interpolate(ColorMath.rgba(12, 16, 24, 220), ColorMath.rgba(22, 28, 40, 240), headerSaveHover),
                UiColorUtils.getAccent(), headerSaveClick * 0.35F), alpha);
        int saveBorder = ColorMath.withAlpha(ColorMath.interpolate(UiColorUtils.getCardBorder(), UiColorUtils.getAccent(), Math.max(headerSaveHover * 0.55F, headerSaveClick)), alpha);
        Render2D.rect(saveX, searchY, saveW, searchH, saveBg, 4.0F);
        Render2D.outline(saveX, searchY, saveW, searchH, 0.7F, saveBorder, 4.0F);
        int saveCol = ColorMath.withAlpha(ColorMath.interpolate(UiColorUtils.getTextSoft(), ColorMath.WHITE, Math.max(headerSaveHover, headerSaveClick)), alpha);
        Render2D.textureLinear(GuiTextures.IC_FLOPPY, saveX + 5.5F, searchY + (searchH - 7.5F) / 2.0F, 7.5F, 7.5F, saveCol);
        Fonts.INTER_MEDIUM.draw("Save", saveX + 16.0F, searchY + (searchH - 5.8F) / 2.0F, 5.8F, saveCol);

        boolean searchHov = mouseX >= searchX && mouseX <= searchX + searchW && mouseY >= searchY && mouseY <= searchY + searchH;
        searchInputAnim.update(dt, searchFocused, searchHov, searchQuery);
        float sFocus = searchInputAnim.getFocusAnim();
        float sHover = searchInputAnim.getHoverAnim();

        int searchBg = ColorMath.withAlpha(ColorMath.interpolate(
                ColorMath.interpolate(ColorMath.rgba(12, 16, 24, 220), ColorMath.rgba(18, 24, 34, 235), sHover),
                ColorMath.rgba(18, 24, 34, 255), sFocus), alpha);
        Render2D.rect(searchX, searchY, searchW, searchH, searchBg, 4.0F);

        int searchBorder = ColorMath.withAlpha(ColorMath.interpolate(
                ColorMath.interpolate(UiColorUtils.getCardBorder(), UiColorUtils.getAccent(), sHover * 0.45F),
                UiColorUtils.getAccent(), sFocus), alpha);
        Render2D.outline(searchX, searchY, searchW, searchH, 0.7F, searchBorder, 4.0F);

        int searchIconCol = ColorMath.withAlpha(ColorMath.interpolate(
                ColorMath.interpolate(UiColorUtils.getTextMuted(), ColorMath.WHITE, sHover * 0.6F),
                UiColorUtils.getAccent(), Math.max(sFocus, searchInputAnim.getTypeAnim())), alpha);
        Render2D.textureLinear(GuiTextures.IC_SEARCH, searchX + 5.0F, searchY + (searchH - 7.5F) / 2.0F, 7.5F, 7.5F, searchIconCol);

        float textAreaX = searchX + 15.5F;
        float textAreaW = searchW - (searchQuery.isEmpty() ? 20.0F : 28.0F);
        float textDrawY = searchY + (searchH - 6.0F) / 2.0F - 0.3F;
        float tw = Fonts.INTER_MEDIUM.getWidth(searchQuery, 6.0F);
        float targetScroll = (!searchQuery.isEmpty() && tw > textAreaW - 4.0F) ? (tw - (textAreaW - 4.0F)) : 0.0F;
        searchScrollAnim = MathHelper.lerp(Math.min(1.0F, 14.0F * dt), searchScrollAnim, targetScroll);
        if (Math.abs(searchScrollAnim - targetScroll) < 0.05F) {
            searchScrollAnim = targetScroll;
        }

        boolean scissored = ScissorStackUtils.push(context, textAreaX, searchY, textAreaW, searchH);
        if (searchQuery.isEmpty()) {
            float phAlpha = (0.72F - sFocus * 0.32F) * alpha;
            Fonts.INTER_REGULAR.draw("Search...", textAreaX, textDrawY, 6.0F, ColorMath.withAlpha(UiColorUtils.getTextMuted(), phAlpha));
        } else {
            float typeP = searchInputAnim.getTypeAnim();
            if (typeP > 0.01F && searchQuery.length() >= 1) {
                String prefix = searchQuery.substring(0, searchQuery.length() - 1);
                String lastCh = searchQuery.substring(searchQuery.length() - 1);
                float prefixW = prefix.isEmpty() ? 0.0F : Fonts.INTER_MEDIUM.getWidth(prefix, 6.0F);
                if (!prefix.isEmpty()) {
                    Fonts.INTER_MEDIUM.draw(prefix, textAreaX - searchScrollAnim, textDrawY, 6.0F, ColorMath.withAlpha(ColorMath.WHITE, alpha));
                }
                float charEase = 1.0F - typeP;
                float charSlideY = (1.0F - charEase) * 2.5F;
                float charAlpha = MathHelper.clamp(0.25F + 0.75F * charEase, 0.0F, 1.0F) * alpha;
                Fonts.INTER_MEDIUM.draw(lastCh, textAreaX + prefixW - searchScrollAnim, textDrawY + charSlideY, 6.0F, ColorMath.withAlpha(ColorMath.WHITE, charAlpha));
            } else {
                Fonts.INTER_MEDIUM.draw(searchQuery, textAreaX - searchScrollAnim, textDrawY, 6.0F, ColorMath.withAlpha(ColorMath.WHITE, alpha));
            }
        }
        searchInputAnim.drawCursor(textAreaX - searchScrollAnim + 0.8F, searchY + 3.5F, 8.0F, tw, alpha);
        if (scissored) {
            ScissorStackUtils.pop(context);
        }

        if (!searchQuery.isEmpty()) {
            Fonts.INTER_MEDIUM.draw("x", searchX + searchW - 9.0F, searchY + 3.8F, 5.8F, ColorMath.withAlpha(UiColorUtils.getTextMuted(), alpha));
        }

        GuiRenderUtils.drawSeparator(context, headerX, windowY + HEADER_HEIGHT + 2.0F, headerW, alpha);
    }

    private void renderContent(DrawContext context, float mouseX, float mouseY, float delta, float alpha) {
        float contentX = windowX + SIDEBAR_WIDTH + 8.0F;
        float contentY = windowY + HEADER_HEIGHT + 6.0F;
        float contentW = windowWidth - SIDEBAR_WIDTH - 16.0F;
        float contentH = windowHeight - HEADER_HEIGHT - 12.0F;

        if (searchQuery.trim().isEmpty()) {
            if (world.getCategory() == ModuleCategory.THEMES) {
            float switchProg = (float) categorySwitchAnim.getValue();
            float switchOffset = (1.0F - switchProg) * 12.0F;
            float switchAlpha = alpha * Math.min(1.0F, switchProg * 1.6F);
            context.getMatrices().pushMatrix();
            context.getMatrices().translate(0.0F, switchOffset);
            themeEditor.render(context, mouseX, mouseY - switchOffset, delta, switchAlpha, contentX, contentY, contentW, contentH);
            context.getMatrices().popMatrix();
            return;
        }

        if (world.getCategory() == ModuleCategory.CONFIGS) {
            float switchProg = (float) categorySwitchAnim.getValue();
            float switchOffset = (1.0F - switchProg) * 12.0F;
            float switchAlpha = alpha * Math.min(1.0F, switchProg * 1.6F);
            context.getMatrices().pushMatrix();
            context.getMatrices().translate(0.0F, switchOffset);
            configsEditor.render(context, mouseX, mouseY - switchOffset, delta, switchAlpha, contentX, contentY, contentW, contentH);
            context.getMatrices().popMatrix();
            return;
        }

        if (world.getCategory() == ModuleCategory.SKINCHANGER) {
            float switchProg = (float) categorySwitchAnim.getValue();
            float switchOffset = (1.0F - switchProg) * 12.0F;
            float switchAlpha = alpha * Math.min(1.0F, switchProg * 1.6F);
            context.getMatrices().pushMatrix();
            context.getMatrices().translate(0.0F, switchOffset);
            skinChangerEditor.render(context, mouseX, mouseY - switchOffset, delta, switchAlpha, contentX, contentY, contentW, contentH);
            context.getMatrices().popMatrix();
            return;
        }

        if (world.getCategory() == ModuleCategory.WEAPONS) {
            float switchProg = (float) categorySwitchAnim.getValue();
            float switchOffset = (1.0F - switchProg) * 12.0F;
            float switchAlpha = alpha * Math.min(1.0F, switchProg * 1.6F);
            context.getMatrices().pushMatrix();
            context.getMatrices().translate(0.0F, switchOffset);
            weaponsEditor.render(context, mouseX, mouseY - switchOffset, delta, switchAlpha, contentX, contentY, contentW, contentH);
            context.getMatrices().popMatrix();
            return;
        }
        }

        float colGap = 8.0F;
        float colW = (contentW - colGap) / 2.0F;

        float[] colHeights = new float[]{0.0F, 0.0F};
        int[] layoutColumns = new int[activeLayouts.size()];

        for (int i = 0; i < activeLayouts.size(); i++) {
            ModuleListLayout layout = activeLayouts.get(i);
            int targetCol = (colHeights[0] <= colHeights[1]) ? 0 : 1;
            layoutColumns[i] = targetCol;
            colHeights[targetCol] += layout.getHeight() + 10.0F;
        }

        float totalHeight = Math.max(colHeights[0], colHeights[1]);

        scrollState.update(totalHeight, contentH);
        scrollState.updateHover(mouseX, mouseY);
        float scrollOffset = scrollState.getScroll();

        long switchElapsed = categorySwitchStartTime > 0L
                ? System.currentTimeMillis() - categorySwitchStartTime
                : Long.MAX_VALUE;
        boolean switchAnimating = categorySwitchStartTime > 0L
                && switchElapsed < (long) (MODULE_SWITCH_MAX_STAGGER_MS + MODULE_SWITCH_DURATION_MS);

        float[][] entryOffsetsX = null;
        float[][] entryAlphas = null;
        if (switchAnimating) {
            entryOffsetsX = new float[activeLayouts.size()][];
            entryAlphas = new float[activeLayouts.size()][];
            List<float[]> sortableEntries = new ArrayList<>();
            float[] tempColY = new float[]{contentY + scrollOffset, contentY + scrollOffset};
            for (int i = 0; i < activeLayouts.size(); i++) {
                ModuleListLayout layout = activeLayouts.get(i);
                int col = layoutColumns[i];
                int count = layout.getEntries().size();
                entryOffsetsX[i] = new float[count];
                entryAlphas[i] = new float[count];
                float cardY = tempColY[col] + layout.getHeaderHeight();
                for (int j = 0; j < count; j++) {
                    float ey = cardY + j * ModuleListEntry.ROW_HEIGHT;
                    sortableEntries.add(new float[]{ey, col, i, j});
                }
                tempColY[col] += layout.getHeight() + 10.0F;
            }
            sortableEntries.sort((a, b) -> {
                int cmpY = Float.compare(a[0], b[0]);
                return cmpY != 0 ? cmpY : Float.compare(a[1], b[1]);
            });
            int totalEntries = sortableEntries.size();
            float step = totalEntries > 1
                    ? Math.min(MODULE_SWITCH_STEP_MS, MODULE_SWITCH_MAX_STAGGER_MS / (totalEntries - 1))
                    : 0.0F;
            for (int rank = 0; rank < totalEntries; rank++) {
                float[] item = sortableEntries.get(rank);
                int li = (int) item[2];
                int ei = (int) item[3];
                float delay = rank * step;
                float rawT = MathHelper.clamp((switchElapsed - delay) / MODULE_SWITCH_DURATION_MS, 0.0F, 1.0F);
                float moveT = (float) EasingFunctions.expoOut.ease(rawT);
                entryOffsetsX[li][ei] = -(1.0F - moveT) * MODULE_SWITCH_SLIDE_X;
                entryAlphas[li][ei] = alpha * rawT;
            }
        }

        boolean scissored = ScissorStackUtils.push(context, contentX - 2.0F, contentY - 1.0F, contentW + 4.0F, contentH + 2.0F);
        if (scissored) {
            float[] colY = new float[]{contentY + scrollOffset, contentY + scrollOffset};
            HudFadeController.setFade(contentY, contentY + 14.0F, 1.0F, contentY + contentH - 14.0F, contentY + contentH, 1.0F);

            for (int i = 0; i < activeLayouts.size(); i++) {
                ModuleListLayout layout = activeLayouts.get(i);
                int col = layoutColumns[i];
                float lx = contentX + col * (colW + colGap);
                float ly = colY[col];
                float lh = layout.getHeight();

                if (ly + lh >= contentY && ly <= contentY + contentH) {
                    ModuleStructure selMod = (settingsPanel.isOpen() && !settingsPanel.isClosing()) ? settingsPanel.getModule() : null;
                    if (switchAnimating && !layout.getEntries().isEmpty()) {
                        layout.render(context, lx, ly, colW, mouseX, mouseY, alpha, selMod,
                                entryOffsetsX[i][0], entryAlphas[i][0], entryOffsetsX[i], entryAlphas[i]);
                    } else {
                        layout.render(context, lx, ly, colW, mouseX, mouseY, alpha, selMod);
                    }

                    if (!draggingWindow && mouseY >= contentY && mouseY <= contentY + contentH) {
                        for (ModuleListEntry entry : layout.getEntries()) {
                            if (entry.isMouseOver(mouseX, mouseY)) {
                                hoveredModule = entry.getModule();
                                moduleTooltip.setHovered(entry.getX(), entry.getY(), entry.getWidth(), ModuleListEntry.ROW_HEIGHT);
                                break;
                            }
                        }
                    }
                }

                colY[col] += lh + 10.0F;
            }

            HudFadeController.clear();
            ScissorStackUtils.pop(context);
        }

        if (totalHeight > contentH) {
            scrollState.render(context, contentX + contentW + 2.0F, contentY, contentH, totalHeight, alpha);
        }
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (closing) {
            return false;
        }

        float mx = Render2D.toFixedCoord(click.x());
        float my = Render2D.toFixedCoord(click.y());
        int button = click.button();

        if (keyPopup.isOpen() && keyPopup.mouseClicked(mx, my, button)) {
            return true;
        }

        if (settingsPanel.isOpen() && settingsPanel.isMouseOver(mx, my)) {
            return settingsPanel.mouseClicked(mx, my, button);
        }

        if (button == 0 && mx >= windowX + windowWidth - 12.0F && mx <= windowX + windowWidth
                && my >= windowY + windowHeight - 12.0F && my <= windowY + windowHeight) {
            resizingWindow = true;
            resizeStartW = windowWidth;
            resizeStartH = windowHeight;
            resizeStartMouseX = mx;
            resizeStartMouseY = my;
            settingsPanel.close();
            safeModePanel.close();
            return true;
        }

        float profY = windowY + windowHeight - 28.0F;
        float cardX = windowX + 5.0F;
        float cardY = profY;
        float cardW = SIDEBAR_WIDTH - 10.0F;
        float cardH = 24.0F;

        if (button == 0 && mx >= cardX && mx <= cardX + cardW && my >= cardY && my <= cardY + cardH) {
            if (safeModePanel.isOpen() && !safeModePanel.isClosing()) {
                safeModePanel.close();
                chevronAnim.animate(0.0, 0.22, EasingFunctions.expoOut);
            } else {
                settingsPanel.close();
                keyPopup.close();
                safeModePanel.open(cardX, cardY, cardW);
                chevronAnim.animate(1.0, 0.25, EasingFunctions.expoOut);
            }
            return true;
        }

        if (safeModePanel.isOpen() && safeModePanel.isMouseOver(mx, my)) {
            return safeModePanel.mouseClicked(mx, my, button);
        }

        float headerX = windowX + SIDEBAR_WIDTH + 8.0F;
        float headerW = windowWidth - SIDEBAR_WIDTH - 16.0F;
        float searchW = 112.0F;
        float searchH = 15.0F;
        float searchX = headerX + headerW - searchW - 4.0F;
        float searchY = windowY + 8.0F;

        float saveTextW = Fonts.INTER_MEDIUM.getWidth("Save", 5.8F);
        float saveW = 5.5F + 7.5F + 3.0F + saveTextW + 5.5F;
        float saveX = searchX - saveW - 5.0F;
        float cfgBtnSize = 15.0F;
        float cfgBtnX = saveX - cfgBtnSize - 4.0F;

        if (button == 0 && mx >= cfgBtnX && mx <= cfgBtnX + cfgBtnSize && my >= searchY && my <= searchY + searchH) {
            searchFocused = false;
            searchQuery = "";
            world.setCategory(ModuleCategory.CONFIGS);
            return true;
        }

        if (button == 0 && mx >= saveX && mx <= saveX + saveW && my >= searchY && my <= searchY + searchH) {
            headerSaveClick = 1.0F;
            ezdlc.util.config.ConfigSystem.getInstance().save();
            if (ezdlc.screens.hud.Notifications.getInstance() != null) {
                ezdlc.screens.hud.Notifications.getInstance().addNotification("Config saved!", 1500, 0xFF50DC78);
            }
            ezdlc.util.config.ConfigSystem.notifySensitiveDataWarning();
            return true;
        }

        if (mx >= searchX && mx <= searchX + searchW && my >= searchY && my <= searchY + searchH) {
            if (!searchQuery.isEmpty() && mx >= searchX + searchW - 12.0F) {
                searchQuery = "";
                updateActiveLayouts();
            }
            searchFocused = true;
            return true;
        } else {
            searchFocused = false;
        }

        if (button == 0 && mx >= windowX && mx <= windowX + windowWidth && my >= windowY && my <= windowY + HEADER_HEIGHT) {
            draggingWindow = true;
            settingsPanel.close();
            safeModePanel.close();
            dragOffsetX = mx - windowX;
            dragOffsetY = my - windowY;
            return true;
        }

        if (world.mouseClicked(mx, my, button)) {
            return true;
        }

        if (scrollState.mouseClicked(mx, my)) {
            return true;
        }

        float contentX = windowX + SIDEBAR_WIDTH + 8.0F;
        float contentY = windowY + HEADER_HEIGHT + 6.0F;
        float contentW = windowWidth - SIDEBAR_WIDTH - 16.0F;
        float contentH = windowHeight - HEADER_HEIGHT - 12.0F;

        if (searchQuery.trim().isEmpty()) {
            if (world.getCategory() == ModuleCategory.THEMES) {
            float switchProg = (float) categorySwitchAnim.getValue();
            float switchOffset = (1.0F - switchProg) * 12.0F;
            if (themeEditor.mouseClicked(mx, my - switchOffset, button, contentX, contentY, contentW, contentH)) {
                return true;
            }
        } else if (world.getCategory() == ModuleCategory.CONFIGS) {
            float switchProg = (float) categorySwitchAnim.getValue();
            float switchOffset = (1.0F - switchProg) * 12.0F;
            if (configsEditor.mouseClicked(mx, my - switchOffset, button, contentX, contentY, contentW, contentH)) {
                return true;
            }
        } else if (world.getCategory() == ModuleCategory.SKINCHANGER) {
            if (skinChangerEditor.mouseClicked(mx, my, button, contentX, contentY, contentW, contentH)) {
                return true;
            }
        } else if (world.getCategory() == ModuleCategory.WEAPONS) {
            float switchProg = (float) categorySwitchAnim.getValue();
            float switchOffset = (1.0F - switchProg) * 12.0F;
            if (weaponsEditor.mouseClicked(mx, my - switchOffset, button, contentX, contentY, contentW, contentH)) {
                return true;
            }
        }
        }
        if (mx >= contentX && mx <= contentX + contentW && my >= contentY && my <= contentY + contentH) {
            for (ModuleListLayout layout : activeLayouts) {
                if (layout.mouseClicked(mx, my, button)) {
                    return true;
                }
            }
        }

        if (settingsPanel.isOpen()) {
            settingsPanel.close();
        }
        if (safeModePanel.isOpen()) {
            safeModePanel.close();
            chevronAnim.animate(0.0, 0.22, EasingFunctions.expoOut);
        }

        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (closing) {
            return false;
        }

        float mx = Render2D.toFixedCoord(click.x());
        float my = Render2D.toFixedCoord(click.y());
        int button = click.button();

        draggingWindow = false;
        resizingWindow = false;
        scrollState.mouseReleased();
        keyPopup.mouseReleased(button);
        settingsPanel.mouseReleased(mx, my, button);
        if (searchQuery.trim().isEmpty()) {
            if (world.getCategory() == ModuleCategory.THEMES) {
            themeEditor.mouseReleased(button);
        } else if (world.getCategory() == ModuleCategory.CONFIGS) {
            configsEditor.mouseReleased(button);
        } else if (world.getCategory() == ModuleCategory.SKINCHANGER) {
            skinChangerEditor.mouseReleased(button);
        } else if (world.getCategory() == ModuleCategory.WEAPONS) {
            weaponsEditor.mouseReleased(button);
        }
        }
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseDragged(Click click, double offsetX, double offsetY) {
        if (closing) {
            return false;
        }

        float mx = Render2D.toFixedCoord(click.x());
        float my = Render2D.toFixedCoord(click.y());
        int button = click.button();

        if (keyPopup.isOpen() && keyPopup.mouseDragged(mx, my, button)) {
            return true;
        }

        if (settingsPanel.isOpen() && settingsPanel.mouseDragged(mx, my, button)) {
            return true;
        }

        if (searchQuery.trim().isEmpty()) {
            if (world.getCategory() == ModuleCategory.THEMES) {
            float contentX = windowX + SIDEBAR_WIDTH + 8.0F;
            float contentY = windowY + HEADER_HEIGHT + 6.0F;
            float contentW = windowWidth - SIDEBAR_WIDTH - 16.0F;
            float contentH = windowHeight - HEADER_HEIGHT - 12.0F;
            float switchProg = (float) categorySwitchAnim.getValue();
            float switchOffset = (1.0F - switchProg) * 12.0F;
            if (themeEditor.mouseDragged(mx, my - switchOffset, button, contentX, contentY, contentW, contentH)) {
                return true;
            }
        } else if (world.getCategory() == ModuleCategory.CONFIGS) {
            float contentX = windowX + SIDEBAR_WIDTH + 8.0F;
            float contentY = windowY + HEADER_HEIGHT + 6.0F;
            float contentW = windowWidth - SIDEBAR_WIDTH - 16.0F;
            float contentH = windowHeight - HEADER_HEIGHT - 12.0F;
            float switchProg = (float) categorySwitchAnim.getValue();
            float switchOffset = (1.0F - switchProg) * 12.0F;
            if (configsEditor.mouseDragged(mx, my - switchOffset, button, contentX, contentY, contentW, contentH)) {
                return true;
            }
        } else if (world.getCategory() == ModuleCategory.SKINCHANGER) {
            float contentX = windowX + SIDEBAR_WIDTH + 8.0F;
            float contentY = windowY + HEADER_HEIGHT + 6.0F;
            float contentW = windowWidth - SIDEBAR_WIDTH - 16.0F;
            float contentH = windowHeight - HEADER_HEIGHT - 12.0F;
            float switchProg = (float) categorySwitchAnim.getValue();
            float switchOffset = (1.0F - switchProg) * 12.0F;
            if (skinChangerEditor.mouseDragged(mx, my - switchOffset, button, contentX, contentY, contentW, contentH)) {
                return true;
            }
        } else if (world.getCategory() == ModuleCategory.WEAPONS) {
            float contentX = windowX + SIDEBAR_WIDTH + 8.0F;
            float contentY = windowY + HEADER_HEIGHT + 6.0F;
            float contentW = windowWidth - SIDEBAR_WIDTH - 16.0F;
            float contentH = windowHeight - HEADER_HEIGHT - 12.0F;
            float switchProg = (float) categorySwitchAnim.getValue();
            float switchOffset = (1.0F - switchProg) * 12.0F;
            if (weaponsEditor.mouseDragged(mx, my - switchOffset, button, contentX, contentY, contentW, contentH)) {
                return true;
            }
        }
        }

        if (scrollState.mouseDragged(mx, my)) {
            return true;
        }

        if (resizingWindow && button == 0) {
            float screenW = Render2D.getFixedScaledWidth();
            float screenH = Render2D.getFixedScaledHeight();
            float maxW = Math.min(760.0F, screenW - windowX - 4.0F);
            float maxH = Math.min(540.0F, screenH - windowY - 4.0F);
            windowWidth = MathHelper.clamp(resizeStartW + (mx - resizeStartMouseX), 350.0F, Math.max(350.0F, maxW));
            windowHeight = MathHelper.clamp(resizeStartH + (my - resizeStartMouseY), 240.0F, Math.max(240.0F, maxH));
            targetWindowWidth = windowWidth;
            targetWindowHeight = windowHeight;
            return true;
        }

        if (draggingWindow && button == 0) {
            windowX = mx - dragOffsetX;
            windowY = my - dragOffsetY;
            return true;
        }

        return super.mouseDragged(click, offsetX, offsetY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (closing) {
            return false;
        }

        float mx = Render2D.toFixedCoord(mouseX);
        float my = Render2D.toFixedCoord(mouseY);

        if (keyPopup.isOpen() && keyPopup.isMouseOver(mx, my)) {
            return true;
        }

        if (safeModePanel.isOpen() && safeModePanel.isMouseOver(mx, my)) {
            return true;
        }

        if (settingsPanel.isOpen() && settingsPanel.mouseScrolled(mx, my, horizontalAmount, verticalAmount)) {
            return true;
        }

        if (world.mouseScrolled(mx, my, verticalAmount)) {
            return true;
        }

        float contentX = windowX + SIDEBAR_WIDTH + 8.0F;
        float contentY = windowY + HEADER_HEIGHT + 6.0F;
        float contentW = windowWidth - SIDEBAR_WIDTH - 16.0F;
        float contentH = windowHeight - HEADER_HEIGHT - 12.0F;

        if (searchQuery.trim().isEmpty()) {
            if (world.getCategory() == ModuleCategory.THEMES) {
            if (mx >= contentX && mx <= contentX + contentW && my >= contentY && my <= contentY + contentH) {
                themeEditor.mouseScrolled(mx, my, verticalAmount);
                return true;
            }
        } else if (world.getCategory() == ModuleCategory.CONFIGS) {
            if (mx >= contentX && mx <= contentX + contentW && my >= contentY && my <= contentY + contentH) {
                configsEditor.mouseScrolled(mx, my, verticalAmount);
                return true;
            }
        } else if (world.getCategory() == ModuleCategory.SKINCHANGER) {
            if (mx >= contentX && mx <= contentX + contentW && my >= contentY && my <= contentY + contentH) {
                float switchProg = (float) categorySwitchAnim.getValue();
                float switchOffset = (1.0F - switchProg) * 12.0F;
                skinChangerEditor.mouseScrolled(mx, my - switchOffset, verticalAmount, contentX, contentY, contentW, contentH);
                return true;
            }
        } else if (world.getCategory() == ModuleCategory.WEAPONS) {
            if (mx >= contentX && mx <= contentX + contentW && my >= contentY && my <= contentY + contentH) {
                float switchProg = (float) categorySwitchAnim.getValue();
                float switchOffset = (1.0F - switchProg) * 12.0F;
                weaponsEditor.mouseScrolled(mx, my - switchOffset, verticalAmount, contentX, contentY, contentW, contentH);
                return true;
            }
        }
        }
        if (mx >= contentX && mx <= contentX + contentW && my >= contentY && my <= contentY + contentH) {
            scrollState.scroll(verticalAmount);
            return true;
        }

        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (closing) {
            return false;
        }

        if (ezdlc.util.render.UiScaleManager.handleKey(input.key(), GLFW.GLFW_PRESS)) {
            return true;
        }

        if (world.getCategory() == ModuleCategory.THEMES && themeEditor.keyPressed(input.key())) {
            return true;
        }

        if (world.getCategory() == ModuleCategory.CONFIGS && configsEditor.keyPressed(input.key())) {
            return true;
        }

        if (world.getCategory() == ModuleCategory.SKINCHANGER && skinChangerEditor.keyPressed(input.key())) {
            return true;
        }

        if (keyPopup.isOpen() && keyPopup.keyPressed(input)) {
            return true;
        }

        if (settingsPanel.isOpen() && settingsPanel.keyPressed(input)) {
            return true;
        }

        if (safeModePanel.isOpen() && safeModePanel.keyPressed(input)) {
            chevronAnim.animate(0.0, 0.22, EasingFunctions.expoOut);
            return true;
        }

        long winHandle = mc.getWindow().getHandle();
        boolean isCtrl = GLFW.glfwGetKey(winHandle, GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(winHandle, GLFW.GLFW_KEY_RIGHT_CONTROL) == GLFW.GLFW_PRESS;

        if (isCtrl && input.key() == GLFW.GLFW_KEY_F) {
            keyPopup.close();
            settingsPanel.close();
            safeModePanel.close();
            chevronAnim.animate(0.0, 0.2, EasingFunctions.quadIn);
            searchFocused = true;
            return true;
        }

        if (isCtrl && input.key() == GLFW.GLFW_KEY_S) {
            headerSaveClick = 1.0F;
            ezdlc.util.config.ConfigSystem.getInstance().save();
            if (ezdlc.screens.hud.Notifications.getInstance() != null) {
                ezdlc.screens.hud.Notifications.getInstance().addNotification("Config saved!", 1500, 0xFF50DC78);
            }
            ezdlc.util.config.ConfigSystem.notifySensitiveDataWarning();
            return true;
        }

        if (searchFocused) {
            if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
                searchFocused = false;
                return true;
            } else if (input.key() == GLFW.GLFW_KEY_ENTER) {
                searchFocused = false;
                return true;
            } else if (input.key() == GLFW.GLFW_KEY_BACKSPACE) {
                if (!searchQuery.isEmpty()) {
                    searchQuery = searchQuery.substring(0, searchQuery.length() - 1);
                    updateActiveLayouts();
                }
                return true;
            }
        }

        if (input.key() == GLFW.GLFW_KEY_ESCAPE && !searchQuery.isEmpty()) {
            searchQuery = "";
            updateActiveLayouts();
            return true;
        }

        int bindKey = ezdlc.util.config.impl.bind.BindConfig.getInstance().getBindKey();
        if (input.key() == bindKey || input.key() == GLFW.GLFW_KEY_RIGHT_SHIFT || input.key() == GLFW.GLFW_KEY_INSERT || input.key() == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }

        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (closing) {
            return false;
        }

        if (settingsPanel.isOpen() && settingsPanel.charTyped(input)) {
            return true;
        }

        if (world.getCategory() == ModuleCategory.THEMES && themeEditor.charTyped((char) input.codepoint())) {
            return true;
        }

        if (world.getCategory() == ModuleCategory.CONFIGS && configsEditor.charTyped((char) input.codepoint())) {
            return true;
        }

        if (world.getCategory() == ModuleCategory.SKINCHANGER && skinChangerEditor.charTyped((char) input.codepoint())) {
            return true;
        }

        if (searchFocused) {
            searchQuery += Character.toString(input.codepoint());
            updateActiveLayouts();
            return true;
        }

        return super.charTyped(input);
    }

    @Override
    public void onFilesDropped(List<java.nio.file.Path> paths) {
        configsEditor.handleFilesDropped(paths);
        super.onFilesDropped(paths);
    }
}

