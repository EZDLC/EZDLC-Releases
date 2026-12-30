package ezdlc.screens.menu;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerWarningScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;
import ezdlc.Initialization;
import ezdlc.screens.account.AccountEntry;
import ezdlc.screens.account.AccountRenderer;
import ezdlc.util.config.impl.account.AccountConfig;
import ezdlc.util.interfaces.IGameRenderer;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;
import ezdlc.util.session.SessionChanger;
import ezdlc.util.sounds.SoundManager;
import ezdlc.util.update.AutoUpdater;
import ezdlc.util.window.StreamproofManager;

import java.awt.*;
import java.net.URI;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

public class MainMenuScreen extends Screen {

    private static final Identifier BACKGROUND_TEXTURE = Identifier.of("ezdlc", "textures/menu/backmenu.png");
    private static final Identifier STEVE_SKIN = Identifier.of("minecraft", "textures/entity/player/wide/steve.png");

    private static final float FIXED_GUI_SCALE = 2.0f;

    private static final int BUTTON_SIZE = 42;
    private static final int BUTTON_SPACING = 16;
    private static final float BLUR_RADIUS = 15f;
    private static final float OUTLINE_THICKNESS = 1f;
    private static final String[] BUTTON_ICONS = {"a", "b", "x", "s", "i"};

    private static final float LEFT_PANEL_WIDTH = 100;
    private static final float LEFT_PANEL_TOP_HEIGHT = 100;
    private static final float LEFT_PANEL_BOTTOM_HEIGHT = 58;
    private static final float RIGHT_PANEL_WIDTH = 300;
    private static final float RIGHT_PANEL_HEIGHT = 165;
    private static final float GAP = 5;

    private static final long MENU_APPEAR_DURATION = 800L;
    private static final long MENU_APPEAR_DELAY = 0L;
    private static final long VIEW_FADE_OUT_DURATION = 200L;
    private static final long VIEW_FADE_IN_DURATION = 250L;
    private static final float SLIDE_DISTANCE = 40f;

    private static final float ZOOM_NORMAL = 1.0f;

    private enum View { MAIN_MENU, ALT_SCREEN }
    private enum TransitionPhase { NONE, FADE_OUT, FADE_IN }

    private View currentView = View.MAIN_MENU;
    private View targetView = View.MAIN_MENU;
    private TransitionPhase transitionPhase = TransitionPhase.NONE;
    private long transitionStart = 0L;

    private long screenStartTime = 0L;
    private boolean initialized = false;
    private long lastRenderTime = 0L;

    private float[] buttonScales = new float[5];
    private float[] buttonHoverProgress = new float[5];
    private int hoveredButton = -1;
    private float exitButtonRedProgress = 0f;

    private boolean welcomeSoundPlayed = false;
    private float currentZoom = ZOOM_NORMAL;

    private final AccountRenderer accountRenderer;
    private final AccountConfig accountConfig;
    private String nicknameText = "";
    private boolean nicknameFieldFocused = false;
    private float scrollOffset = 0f;
    private float targetScrollOffset = 0f;
    private Screen returnScreen;

    private float checkUpdatesHover = 0f;
    private float showChangelogHover = 0f;

    public MainMenuScreen() {
        super(Text.literal("Main Menu"));
        for (int i = 0; i < 5; i++) {
            buttonScales[i] = 1f;
            buttonHoverProgress[i] = 0f;
        }
        this.accountRenderer = new AccountRenderer();
        this.accountConfig = AccountConfig.getInstance();
        this.accountConfig.load();
    }

    public MainMenuScreen(Screen returnScreen) {
        this();
        this.returnScreen = returnScreen;
        this.currentView = View.ALT_SCREEN;
        this.targetView = View.ALT_SCREEN;
        this.welcomeSoundPlayed = true;
    }

    @Override
    protected void init() {
        initialized = false;
        if (returnScreen != null && client != null) {
            returnScreen.resize(this.width, this.height);
        }
    }

    private int getFixedScaledWidth() {
        return Render2D.getFixedScaledWidth();
    }

    private int getFixedScaledHeight() {
        return Render2D.getFixedScaledHeight();
    }

    private float getScaleMultiplier() {
        float currentScale = (float) client.getWindow().getScaleFactor();
        return currentScale / Render2D.getFixedGuiScale();
    }

    private float toFixedCoord(double coord) {
        return Render2D.toFixedCoord(coord);
    }

    private float getMenuProgress(long currentTime) {
        long elapsed = currentTime - screenStartTime - MENU_APPEAR_DELAY;
        if (elapsed < 0) return 0f;
        return MathHelper.clamp((float) elapsed / MENU_APPEAR_DURATION, 0f, 1f);
    }

    private float easeOutCubic(float x) {
        return 1f - (float) Math.pow(1f - x, 3);
    }

    private float easeInCubic(float x) {
        return x * x * x;
    }

    private float easeOutQuart(float x) {
        return 1f - (float) Math.pow(1f - x, 4);
    }

    private void switchToView(View view) {
        if (currentView != view && transitionPhase == TransitionPhase.NONE) {
            targetView = view;
            transitionPhase = TransitionPhase.FADE_OUT;
            transitionStart = Util.getMeasuringTimeMs();
        }
    }

    private void updateTransition(long currentTime) {
        if (transitionPhase == TransitionPhase.NONE) return;

        long elapsed = currentTime - transitionStart;

        if (transitionPhase == TransitionPhase.FADE_OUT) {
            if (elapsed >= VIEW_FADE_OUT_DURATION) {
                currentView = targetView;
                if (currentView == View.ALT_SCREEN) {
                    accountRenderer.onAltScreenOpened();
                }
                transitionPhase = TransitionPhase.FADE_IN;
                transitionStart = currentTime;
            }
        } else if (transitionPhase == TransitionPhase.FADE_IN) {
            if (elapsed >= VIEW_FADE_IN_DURATION) {
                transitionPhase = TransitionPhase.NONE;
            }
        }
    }

    private float getMainMenuAlpha(long currentTime) {
        if (currentView == View.ALT_SCREEN && transitionPhase == TransitionPhase.NONE) {
            return 0f;
        }
        if (currentView == View.MAIN_MENU && transitionPhase == TransitionPhase.NONE) {
            return 1f;
        }

        long elapsed = currentTime - transitionStart;

        if (transitionPhase == TransitionPhase.FADE_OUT) {
            if (currentView == View.MAIN_MENU) {
                return 1f - easeInCubic(MathHelper.clamp((float) elapsed / VIEW_FADE_OUT_DURATION, 0f, 1f));
            } else {
                return 0f;
            }
        } else if (transitionPhase == TransitionPhase.FADE_IN) {
            if (currentView == View.MAIN_MENU) {
                return easeOutCubic(MathHelper.clamp((float) elapsed / VIEW_FADE_IN_DURATION, 0f, 1f));
            } else {
                return 0f;
            }
        }

        return currentView == View.MAIN_MENU ? 1f : 0f;
    }

    private float getAltScreenAlpha(long currentTime) {
        if (currentView == View.MAIN_MENU && transitionPhase == TransitionPhase.NONE) {
            return 0f;
        }
        if (currentView == View.ALT_SCREEN && transitionPhase == TransitionPhase.NONE) {
            return 1f;
        }

        long elapsed = currentTime - transitionStart;

        if (transitionPhase == TransitionPhase.FADE_OUT) {
            if (currentView == View.ALT_SCREEN) {
                return 1f - easeInCubic(MathHelper.clamp((float) elapsed / VIEW_FADE_OUT_DURATION, 0f, 1f));
            } else {
                return 0f;
            }
        } else if (transitionPhase == TransitionPhase.FADE_IN) {
            if (currentView == View.ALT_SCREEN) {
                return easeOutCubic(MathHelper.clamp((float) elapsed / VIEW_FADE_IN_DURATION, 0f, 1f));
            } else {
                return 0f;
            }
        }

        return currentView == View.ALT_SCREEN ? 1f : 0f;
    }

    private void drawBackground() {
        int screenWidth = getFixedScaledWidth();
        int screenHeight = getFixedScaledHeight();

        float zoomedWidth = screenWidth * currentZoom;
        float zoomedHeight = screenHeight * currentZoom;
        float offsetX = (screenWidth - zoomedWidth) / 2f;
        float offsetY = (screenHeight - zoomedHeight) / 2f;

        int[] colors = {0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF};
        float[] radii = {0, 0, 0, 0};

        Initialization.getInstance().getManager().getRenderCore().getTexturePipeline()
                .drawTexture(BACKGROUND_TEXTURE, offsetX, offsetY, zoomedWidth, zoomedHeight,
                        0, 0, 1, 1, colors, radii, 1f);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        long currentTime = Util.getMeasuringTimeMs();

        if (!initialized) {
            screenStartTime = currentTime;
            lastRenderTime = currentTime;
            initialized = true;
        }

        float deltaTime = (currentTime - lastRenderTime) / 1000f;
        lastRenderTime = currentTime;
        deltaTime = MathHelper.clamp(deltaTime, 0f, 0.1f);

        updateTransition(currentTime);

        float scrollSpeed = 12f;
        float scrollDiff = targetScrollOffset - scrollOffset;
        scrollOffset += scrollDiff * Math.min(1f, deltaTime * scrollSpeed);
        if (Math.abs(scrollDiff) < 0.1f) {
            scrollOffset = targetScrollOffset;
        }

        float menuProgress = easeOutQuart(getMenuProgress(currentTime));

        float mainAlpha = getMainMenuAlpha(currentTime);
        float altAlpha = getAltScreenAlpha(currentTime);

        if (!welcomeSoundPlayed && menuProgress > 0.1f) {
            SoundManager.playSoundDirect(SoundManager.WELCOME, 1.0f, 1.0f);
            welcomeSoundPlayed = true;
        }

        float scaledMouseX = toFixedCoord(mouseX);
        float scaledMouseY = toFixedCoord(mouseY);

        int fixedWidth = getFixedScaledWidth();
        int fixedHeight = getFixedScaledHeight();

        boolean canInteractMain = currentView == View.MAIN_MENU && transitionPhase == TransitionPhase.NONE && menuProgress > 0.8f;
        boolean canInteractAlt = currentView == View.ALT_SCREEN && transitionPhase == TransitionPhase.NONE;

        hoveredButton = canInteractMain ? getHoveredButton(scaledMouseX, scaledMouseY, fixedWidth, fixedHeight, menuProgress) : -1;
        updateButtonAnimations(deltaTime);
        updateTopButtonsAnimation(deltaTime, canInteractMain, scaledMouseX, scaledMouseY, fixedWidth);

        StreamproofManager streamproof = StreamproofManager.getInstance();
        if (returnScreen != null && streamproof.isActive()) {
            returnScreen.render(context, -9999, -9999, delta);
            if (client.gameRenderer instanceof IGameRenderer gr) {
                gr.ezdlcFlushGui();
            }
            streamproof.beginCapture();
            try {
                Render2D.beginOverlay();
                Render2D.rect(0, 0, fixedWidth, fixedHeight, 0x99080A10);
                if (altAlpha > 0.01f) {
                    renderAltScreenContent(fixedWidth, fixedHeight, scaledMouseX, scaledMouseY, altAlpha, currentTime);
                }
                ezdlc.util.render.UiScaleManager.renderPreviewBanner();

        Render2D.endOverlay();
            } finally {
                streamproof.endCapture();
            }
            return;
        }

        Render2D.beginOverlay();

        drawBackground();

        if (mainAlpha > 0.01f) {
            renderMainMenuContent(fixedWidth, fixedHeight, scaledMouseX, scaledMouseY, menuProgress, mainAlpha, currentTime);
            renderTopUpdateButtons(fixedWidth, mainAlpha);
        }

        if (altAlpha > 0.01f) {
            renderAltScreenContent(fixedWidth, fixedHeight, scaledMouseX, scaledMouseY, altAlpha, currentTime);
        }

        Render2D.blur(scaledMouseX, scaledMouseY, 1, 1, BLUR_RADIUS, 1, new Color(128, 128, 128, 0).getRGB());

        Fonts.TEST.drawCentered("EZDLC © All Rights Reserved", fixedWidth / 2f, fixedHeight - 6, 5f, new Color(128, 128, 128, 128).getRGB());

        Render2D.blur(scaledMouseX, scaledMouseY, 1, 1, BLUR_RADIUS, 1, new Color(128, 128, 128, 0).getRGB());

        ezdlc.util.render.UiScaleManager.renderPreviewBanner();

        Render2D.endOverlay();
    }

    private String getCheckUpdatesLabel() {
        return switch (AutoUpdater.getStatus()) {
            case CHECKING -> "Checking...";
            case UP_TO_DATE -> "Up to date";
            case DOWNLOADING -> "Downloading...";
            case UPDATE_READY -> "Restart to apply";
            case IDLE -> "Check updates";
        };
    }

    private float[] getTopButtonsLayout(int screenWidth) {
        float fontSize = 6.5f;
        String checkLabel = getCheckUpdatesLabel();
        String clLabel = "Show change-log";
        float checkW = Math.max(70f, Fonts.INTER_MEDIUM.getWidth(checkLabel, fontSize) + 16f);
        float clW = Math.max(76f, Fonts.INTER_MEDIUM.getWidth(clLabel, fontSize) + 16f);
        float gap = 6f;
        float h = 18f;
        float y = 10f;
        float totalW = checkW + gap + clW;
        float startX = (screenWidth - totalW) / 2f;
        return new float[]{startX, y, checkW, h, startX + checkW + gap, y, clW, h};
    }

    private void updateTopButtonsAnimation(float deltaTime, boolean canInteract, float mouseX, float mouseY, int screenWidth) {
        float[] layout = getTopButtonsLayout(screenWidth);
        boolean overCheck = canInteract && mouseX >= layout[0] && mouseX <= layout[0] + layout[2] && mouseY >= layout[1] && mouseY <= layout[1] + layout[3];
        boolean overCl = canInteract && mouseX >= layout[4] && mouseX <= layout[4] + layout[6] && mouseY >= layout[5] && mouseY <= layout[5] + layout[7];

        float speed = 10f;
        checkUpdatesHover += ((overCheck ? 1f : 0f) - checkUpdatesHover) * Math.min(1f, deltaTime * speed);
        showChangelogHover += ((overCl ? 1f : 0f) - showChangelogHover) * Math.min(1f, deltaTime * speed);
    }

    private void renderTopUpdateButtons(int screenWidth, float alpha) {
        float[] layout = getTopButtonsLayout(screenWidth);
        AutoUpdater.Status st = AutoUpdater.getStatus();
        int checkBorderRgb = switch (st) {
            case UPDATE_READY -> 0x4ADE80;
            case DOWNLOADING, CHECKING -> 0x60A5FA;
            default -> 0xFFFFFF;
        };

        drawTopPillButton(layout[0], layout[1], layout[2], layout[3], getCheckUpdatesLabel(), checkUpdatesHover, checkBorderRgb, alpha);
        drawTopPillButton(layout[4], layout[5], layout[6], layout[7], "Show change-log", showChangelogHover, 0xFFFFFF, alpha);
    }

    private void drawTopPillButton(float x, float y, float w, float h, String label, float hover, int accentRgb, float alpha) {
        float fontSize = 6.5f;
        int bgAlpha = Math.round((130 + 50 * hover) * alpha);
        int borderAlpha = Math.round((80 + 110 * hover) * alpha);
        int textAlpha = Math.round((215 + 40 * hover) * alpha);

        int bgColor = (bgAlpha << 24) | 0x0E1118;
        int borderColor = (borderAlpha << 24) | accentRgb;
        int textColor = (textAlpha << 24) | 0xFFFFFF;

        Render2D.blur(x, y, w, h, 10f, 5f, bgColor);
        Render2D.rect(x, y, w, h, bgColor, 5f);
        Render2D.outline(x, y, w, h, 0.8f, borderColor, 5f);
        float textY = y + (h - Fonts.INTER_MEDIUM.getHeight(fontSize)) / 2f;
        Fonts.INTER_MEDIUM.drawCentered(label, x + w / 2f, textY, fontSize, textColor);
    }

    private void renderMainMenuContent(int screenWidth, int screenHeight, float mouseX, float mouseY, float menuProgress, float alpha, long currentTime) {
        float slideOffset = (1f - alpha) * 20f;

        if (menuProgress > 0.01f) {
            renderTime(menuProgress * alpha, screenWidth, screenHeight, menuProgress, slideOffset);
            renderButtons(mouseX, mouseY, menuProgress * alpha, screenWidth, screenHeight, menuProgress, slideOffset);
        }
    }

    private void renderAltScreenContent(int screenWidth, int screenHeight, float mouseX, float mouseY, float alpha, long currentTime) {
        float totalWidth = LEFT_PANEL_WIDTH + GAP + RIGHT_PANEL_WIDTH;
        float totalHeight = LEFT_PANEL_TOP_HEIGHT + GAP + LEFT_PANEL_BOTTOM_HEIGHT;

        float centerX = screenWidth / 2f;
        float centerY = screenHeight / 2f;

        float startX = centerX - totalWidth / 2f;
        float startY = centerY - totalHeight / 2f;

        float leftPanelX = startX;
        float leftPanelTopY = startY;

        float accountPanelOffsetX = (1f - alpha) * -SLIDE_DISTANCE;

        if (alpha > 0.01f) {
            accountRenderer.renderLeftPanelTop(leftPanelX + accountPanelOffsetX, leftPanelTopY, LEFT_PANEL_WIDTH, LEFT_PANEL_TOP_HEIGHT,
                    alpha, nicknameText, nicknameFieldFocused, mouseX - accountPanelOffsetX, mouseY, currentTime);
        }

        float leftPanelBottomY = startY + LEFT_PANEL_TOP_HEIGHT + GAP;
        float activeSessionOffsetY = (1f - alpha) * SLIDE_DISTANCE;

        if (alpha > 0.01f) {
            accountRenderer.renderLeftPanelBottom(leftPanelX, leftPanelBottomY + activeSessionOffsetY, LEFT_PANEL_WIDTH, LEFT_PANEL_BOTTOM_HEIGHT,
                    alpha, accountConfig.getActiveAccountName(), accountConfig.getActiveAccountDate(), accountConfig.getActiveAccountSkin());
        }

        float rightPanelX = startX + LEFT_PANEL_WIDTH + GAP;
        float rightPanelY = startY;

        float guiScale = Render2D.getFixedGuiScale();

        List<AccountEntry> sortedAccounts = accountConfig.getSortedAccounts();
        float accountsListOffsetX = (1f - alpha) * SLIDE_DISTANCE;

        if (alpha > 0.01f) {
            accountRenderer.renderRightPanel(rightPanelX + accountsListOffsetX, rightPanelY, RIGHT_PANEL_WIDTH, RIGHT_PANEL_HEIGHT,
                    alpha, sortedAccounts, scrollOffset, mouseX - accountsListOffsetX, mouseY, 1f, guiScale, accountConfig.getActiveAccountName());
        }
    }

    private void updateButtonAnimations(float deltaTime) {
        for (int i = 0; i < 5; i++) {
            float targetHover = (hoveredButton == i) ? 1f : 0f;
            buttonHoverProgress[i] = MathHelper.lerp(deltaTime * 10f, buttonHoverProgress[i], targetHover);

            float targetScale = (hoveredButton == i) ? 1.08f : 1f;
            buttonScales[i] = MathHelper.lerp(deltaTime * 12f, buttonScales[i], targetScale);
        }

        float targetRed = (hoveredButton == 4) ? 1f : 0f;
        exitButtonRedProgress = MathHelper.lerp(deltaTime * 8f, exitButtonRedProgress, targetRed);
    }

    private void renderTime(float opacity, int screenWidth, int screenHeight, float menuProgress, float extraSlideOffset) {
        float centerX = screenWidth / 2f;

        float slideOffset = (1f - menuProgress) * 40f + extraSlideOffset;
        float centerY = screenHeight / 2f - 55 + slideOffset;

        LocalTime now = LocalTime.now();
        String timeText = now.format(DateTimeFormatter.ofPattern("HH:mm"));

        int textAlpha = (int) (opacity * 255);
        float fontSize = 48f;
        float textHeight = Fonts.BOLD.getHeight(fontSize);

        Fonts.BOLD.drawCentered(timeText, centerX, centerY - textHeight / 2f, fontSize, withAlpha(0xFFFFFF, textAlpha));

        String dateText = java.time.LocalDate.now().format(
                java.time.format.DateTimeFormatter.ofPattern("EEEE, MMMM d", java.util.Locale.ENGLISH)
        );
        int dateAlpha = (int) (opacity * 200);
        Fonts.BOLD.drawCentered(dateText, centerX, centerY + textHeight / 2f + 4, 12f, withAlpha(0xFFFFFF, dateAlpha));
    }

    private void renderButtons(float mouseX, float mouseY, float opacity, int screenWidth, int screenHeight, float menuProgress, float extraSlideOffset) {
        float totalWidth = BUTTON_SIZE * 5 + BUTTON_SPACING * 4;
        float startX = (screenWidth - totalWidth) / 2f;

        float slideOffset = (1f - menuProgress) * 60f + extraSlideOffset;
        float centerY = screenHeight / 2f + 30 + slideOffset;

        for (int i = 0; i < 5; i++) {
            float buttonDelay = i * 0.12f;
            float buttonProgress = MathHelper.clamp((menuProgress - buttonDelay) / (1f - buttonDelay * 0.5f), 0f, 1f);
            float easedProgress = easeOutCubic(buttonProgress);

            float buttonX = startX + i * (BUTTON_SIZE + BUTTON_SPACING);
            float buttonOpacity = opacity * easedProgress;

            renderCircleButton(i, buttonX, centerY, buttonOpacity);
        }
    }

    private void renderCircleButton(int index, float x, float y, float opacity) {
        if (opacity < 0.01f) return;

        float scaleVal = buttonScales[index];
        float hoverProgress = buttonHoverProgress[index];

        float size = BUTTON_SIZE * scaleVal;
        float halfSize = size / 2f;
        float centerX = x + BUTTON_SIZE / 2f;
        float centerY = y + BUTTON_SIZE / 2f;
        float drawX = centerX - halfSize;
        float drawY = centerY - halfSize;
        float radius = size / 2f;

        int bgAlpha = (int) (opacity * 120);
        int headerAlpha = (int) (opacity * (150 + hoverProgress * 50));
        int outlineAlpha = (int) (opacity * (150 + hoverProgress * 80));
        int blurAlpha = (int) (opacity * 80);

        int bgTopLeft, bgTopRight, bgBottomLeft, bgBottomRight;
        int outlineColor;
        int iconColor;
        int blurTint;

        if (index == 4) {
            // Кнопка выхода - Красная
            int redBase = 140;
            int greenBase = 30;
            int blueBase = 40;

            bgTopLeft = withAlpha((redBase << 16) | (greenBase << 8) | blueBase, headerAlpha);
            bgTopRight = withAlpha(((redBase + 10) << 16) | ((greenBase + 5) << 8) | (blueBase + 5), headerAlpha);
            bgBottomLeft = withAlpha(((redBase - 10) << 16) | ((greenBase - 5) << 8) | (blueBase - 5), headerAlpha);
            bgBottomRight = withAlpha((redBase << 16) | (greenBase << 8) | blueBase, headerAlpha);

            int outlineR = 180 + (int)(hoverProgress * 75);
            int outlineG = 60 + (int)(hoverProgress * 40);
            int outlineB = 70 + (int)(hoverProgress * 40);
            outlineColor = withAlpha((outlineR << 16) | (outlineG << 8) | outlineB, outlineAlpha);

            int iconR = 255;
            int iconG = 180 + (int)(hoverProgress * 75);
            int iconB = 180 + (int)(hoverProgress * 75);
            iconColor = withAlpha((iconR << 16) | (iconG << 8) | iconB, (int) (opacity * 255));
            blurTint = withAlpha(0x2a0a10, blurAlpha);
        } else {
            // Остальные кнопки - Серые
            int rBg = (int) MathHelper.lerp(hoverProgress, 0x14, 0x2a);
            int gBg = (int) MathHelper.lerp(hoverProgress, 0x17, 0x14);
            int bBg = (int) MathHelper.lerp(hoverProgress, 0x1f, 0x14);

            bgTopLeft = withAlpha((rBg << 16) | (gBg << 8) | bBg, headerAlpha);
            bgTopRight = withAlpha((rBg + 4 << 16) | (gBg + 4 << 8) | bBg + 5, headerAlpha);
            bgBottomLeft = withAlpha((rBg - 4 << 16) | (gBg - 4 << 8) | bBg - 5, headerAlpha);
            bgBottomRight = withAlpha((rBg << 16) | (gBg << 8) | bBg, headerAlpha);

            int outR = (int) MathHelper.lerp(hoverProgress, 0x25, 0x5a);
            int outG = (int) MathHelper.lerp(hoverProgress, 0x2a, 0x3a);
            int outB = (int) MathHelper.lerp(hoverProgress, 0x36, 0x3a);
            outlineColor = withAlpha((outR << 16) | (outG << 8) | outB, outlineAlpha);

            int iconR = 255;
            int iconG = (int) MathHelper.lerp(hoverProgress, 255, 140);
            int iconB = (int) MathHelper.lerp(hoverProgress, 255, 140);
            iconColor = withAlpha((iconR << 16) | (iconG << 8) | iconB, (int) (opacity * 255));
            blurTint = withAlpha(0x12151c, blurAlpha);
        }

        Render2D.blur(drawX, drawY, size, size, BLUR_RADIUS, radius, blurTint);

        int[] bgColors = {bgTopLeft, bgTopRight, bgBottomRight, bgBottomLeft};
        Render2D.gradientRect(drawX, drawY, size, size, bgColors, radius);

        Render2D.outline(drawX, drawY, size, size, OUTLINE_THICKNESS, outlineColor, radius);

        float iconSize = 17f * scaleVal;
        String icon = BUTTON_ICONS[index];
        float iconWidth = Fonts.MAINMENUSCREEN.getWidth(icon, iconSize);
        float iconHeight = Fonts.MAINMENUSCREEN.getHeight(iconSize);

        Fonts.MAINMENUSCREEN.draw(icon, centerX - iconWidth / 2f + 0.5f, centerY - iconHeight / 2f, iconSize, iconColor);
    }

    private int getHoveredButton(float mouseX, float mouseY, int screenWidth, int screenHeight, float menuProgress) {
        float totalWidth = BUTTON_SIZE * 5 + BUTTON_SPACING * 4;
        float startX = (screenWidth - totalWidth) / 2f;

        float slideOffset = (1f - menuProgress) * 60f;
        float centerY = screenHeight / 2f + 30 + slideOffset;

        for (int i = 0; i < 5; i++) {
            float buttonX = startX + i * (BUTTON_SIZE + BUTTON_SPACING);
            float buttonCenterX = buttonX + BUTTON_SIZE / 2f;
            float buttonCenterY = centerY + BUTTON_SIZE / 2f;

            float dx = mouseX - buttonCenterX;
            float dy = mouseY - buttonCenterY;

            if (dx * dx + dy * dy <= (BUTTON_SIZE / 2f) * (BUTTON_SIZE / 2f)) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (transitionPhase != TransitionPhase.NONE) return false;

        float scaledMouseX = toFixedCoord(click.x());
        float scaledMouseY = toFixedCoord(click.y());

        if (currentView == View.MAIN_MENU) {
            if (click.button() == 0) {
                float[] layout = getTopButtonsLayout(getFixedScaledWidth());
                if (scaledMouseX >= layout[0] && scaledMouseX <= layout[0] + layout[2]
                        && scaledMouseY >= layout[1] && scaledMouseY <= layout[1] + layout[3]) {
                    AutoUpdater.checkNow();
                    return true;
                }
                if (scaledMouseX >= layout[4] && scaledMouseX <= layout[4] + layout[6]
                        && scaledMouseY >= layout[5] && scaledMouseY <= layout[5] + layout[7]) {
                    Util.getOperatingSystem().open(URI.create("https://github.com/EZDLC/EZDLC-Releases/releases/latest"));
                    return true;
                }

                if (hoveredButton >= 0) {
                    handleMainMenuButtonClick(hoveredButton);
                    return true;
                }
            }
        } else if (currentView == View.ALT_SCREEN) {
            return handleAltScreenClick(scaledMouseX, scaledMouseY, click);
        }

        return super.mouseClicked(click, doubled);
    }

    private void handleMainMenuButtonClick(int index) {
        switch (index) {
            case 0 -> this.client.setScreen(new SelectWorldScreen(this));
            case 1 -> {
                Screen screen = this.client.options.skipMultiplayerWarning
                        ? new MultiplayerScreen(this)
                        : new MultiplayerWarningScreen(this);
                this.client.setScreen(screen);
            }
            case 2 -> switchToView(View.ALT_SCREEN);
            case 3 -> this.client.setScreen(new OptionsScreen(this, this.client.options));
            case 4 -> this.client.scheduleStop();
        }
    }

    private boolean handleAltScreenClick(float mouseX, float mouseY, Click click) {
        int screenWidth = getFixedScaledWidth();
        int screenHeight = getFixedScaledHeight();

        float totalWidth = LEFT_PANEL_WIDTH + GAP + RIGHT_PANEL_WIDTH;
        float totalHeight = LEFT_PANEL_TOP_HEIGHT + GAP + LEFT_PANEL_BOTTOM_HEIGHT;

        float centerX = screenWidth / 2f;
        float centerY = screenHeight / 2f;

        float startX = centerX - totalWidth / 2f;
        float startY = centerY - totalHeight / 2f;

        float leftPanelX = startX;
        float leftPanelTopY = startY;

        float fieldX = leftPanelX + 5;
        float fieldY = leftPanelTopY + 38;
        float fieldHeight = 14;
        float addButtonSize = 14;
        float buttonGap = 3;
        float fieldWidth = LEFT_PANEL_WIDTH - 10 - addButtonSize - buttonGap;

        if (accountRenderer.isMouseOver(mouseX, mouseY, fieldX, fieldY, fieldWidth, fieldHeight)) {
            nicknameFieldFocused = true;
            return true;
        } else {
            nicknameFieldFocused = false;
        }

        float addButtonX = fieldX + fieldWidth + buttonGap;
        float addButtonY = fieldY;

        if (accountRenderer.isMouseOver(mouseX, mouseY, addButtonX, addButtonY, addButtonSize, addButtonSize)) {
            if (!nicknameText.isEmpty()) {
                addAccount(nicknameText);
                nicknameText = "";
            }
            return true;
        }

        float buttonWidth = LEFT_PANEL_WIDTH - 10;
        float buttonHeight = 16;

        float randomButtonX = leftPanelX + 5;
        float randomButtonY = fieldY + fieldHeight + 6;

        if (accountRenderer.isMouseOver(mouseX, mouseY, randomButtonX, randomButtonY, buttonWidth, buttonHeight)) {
            addRandomAccountAsync();
            nicknameText = "";
            return true;
        }

        float clearButtonX = leftPanelX + 5;
        float clearButtonY = randomButtonY + buttonHeight + 5;

        if (accountRenderer.isMouseOver(mouseX, mouseY, clearButtonX, clearButtonY, buttonWidth, buttonHeight)) {
            accountConfig.clearAllAccounts();
            targetScrollOffset = 0f;
            scrollOffset = 0f;
            return true;
        }

        float rightPanelX = startX + LEFT_PANEL_WIDTH + GAP;
        float rightPanelY = startY;

        float accountListX = rightPanelX + 5;
        float accountListY = rightPanelY + 28;
        float accountListWidth = RIGHT_PANEL_WIDTH - 10;
        float accountListHeight = RIGHT_PANEL_HEIGHT - 31;

        if (!accountRenderer.isMouseOver(mouseX, mouseY, accountListX, accountListY, accountListWidth, accountListHeight)) {
            return false;
        }

        float cardWidth = (accountListWidth - 5) / 2f;
        float cardHeight = 40;
        float cardGap = 5;

        List<AccountEntry> sortedAccounts = accountConfig.getSortedAccounts();

        for (int i = 0; i < sortedAccounts.size(); i++) {
            int col = i % 2;
            int row = i / 2;

            float cardX = accountListX + col * (cardWidth + cardGap);
            float cardY = accountListY + row * (cardHeight + cardGap) - scrollOffset;

            if (cardY + cardHeight < accountListY || cardY > accountListY + accountListHeight) {
                continue;
            }

            float btnSize = 12;
            float buttonYPos = cardY + cardHeight - btnSize - 5;
            float pinButtonX = cardX + cardWidth - btnSize * 2 - 8;
            float deleteButtonX = cardX + cardWidth - btnSize - 5;

            if (accountRenderer.isMouseOver(mouseX, mouseY, pinButtonX, buttonYPos, btnSize, btnSize)) {
                AccountEntry entry = sortedAccounts.get(i);
                entry.togglePinned();
                if (entry.isPinned()) {
                    setActiveAccount(entry);
                }
                accountConfig.save();
                return true;
            }

            if (accountRenderer.isMouseOver(mouseX, mouseY, deleteButtonX, buttonYPos, btnSize, btnSize)) {
                accountConfig.removeAccountByIndex(i);
                return true;
            }

            if (accountRenderer.isMouseOver(mouseX, mouseY, cardX, cardY, cardWidth, cardHeight)) {
                setActiveAccount(sortedAccounts.get(i));
                return true;
            }
        }

        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (currentView != View.ALT_SCREEN || transitionPhase != TransitionPhase.NONE) return false;

        float scaledMouseX = toFixedCoord(mouseX);
        float scaledMouseY = toFixedCoord(mouseY);
        int screenWidth = getFixedScaledWidth();
        int screenHeight = getFixedScaledHeight();

        float totalWidth = LEFT_PANEL_WIDTH + GAP + RIGHT_PANEL_WIDTH;
        float totalHeight = LEFT_PANEL_TOP_HEIGHT + GAP + LEFT_PANEL_BOTTOM_HEIGHT;

        float centerX = screenWidth / 2f;
        float centerY = screenHeight / 2f;

        float startX = centerX - totalWidth / 2f;
        float startY = centerY - totalHeight / 2f;

        float rightPanelX = startX + LEFT_PANEL_WIDTH + GAP;
        float rightPanelY = startY;

        if (accountRenderer.isMouseOver(scaledMouseX, scaledMouseY, rightPanelX, rightPanelY, RIGHT_PANEL_WIDTH, RIGHT_PANEL_HEIGHT)) {
            float cardHeight = 40;
            float cardGap = 5;
            float accountListHeight = RIGHT_PANEL_HEIGHT - 31;
            int rows = (int) Math.ceil(accountConfig.getSortedAccounts().size() / 2.0);
            float maxScroll = Math.max(0, rows * (cardHeight + cardGap) - accountListHeight);

            targetScrollOffset -= (float) verticalAmount * 25;
            targetScrollOffset = MathHelper.clamp(targetScrollOffset, 0, maxScroll);
            return true;
        }

        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (transitionPhase != TransitionPhase.NONE) return false;

        if (currentView == View.ALT_SCREEN) {
            if (nicknameFieldFocused) {
                int keyCode = input.key();

                if (keyCode == 259) {
                    if (!nicknameText.isEmpty()) {
                        nicknameText = nicknameText.substring(0, nicknameText.length() - 1);
                    }
                    return true;
                }

                if (keyCode == 256) {
                    nicknameFieldFocused = false;
                    return true;
                }

                if (keyCode == 257 || keyCode == 335) {
                    if (!nicknameText.isEmpty()) {
                        addAccount(nicknameText);
                        nicknameText = "";
                    }
                    nicknameFieldFocused = false;
                    return true;
                }
            }

            if (input.key() == 256) {
                accountConfig.save();
                if (returnScreen != null) {
                    this.client.setScreen(returnScreen);
                } else {
                    switchToView(View.MAIN_MENU);
                }
                return true;
            }
        }

        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (currentView == View.ALT_SCREEN && nicknameFieldFocused && transitionPhase == TransitionPhase.NONE) {
            int codepoint = input.codepoint();
            if (Character.isLetterOrDigit(codepoint) || codepoint == '_') {
                if (nicknameText.length() < 16) {
                    nicknameText += Character.toString(codepoint);
                }
                return true;
            }
        }
        return super.charTyped(input);
    }

    private void setActiveAccount(AccountEntry account) {
        accountConfig.setActiveAccount(account.getName(), account.getDate(), account.getSkin());
        SessionChanger.changeUsername(account.getName());
        SoundManager.playSound(SoundManager.ACCOUNT_SWITCH);
    }

    private void addAccount(String nickname) {
        LocalDateTime now = LocalDateTime.now();
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");
        String date = now.format(formatter);

        AccountEntry entry = new AccountEntry(nickname, date, null);
        accountConfig.addAccount(entry);
        setActiveAccount(entry);
        SessionChanger.changeUsername(nickname);
    }

    private void addRandomAccountAsync() {
        LocalDateTime now = LocalDateTime.now();
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");
        AccountEntry loadingEntry = new AccountEntry("Loading-" + UUID.randomUUID().toString().substring(0, 8), now.format(formatter), null);
        loadingEntry.setLoading(true);
        accountConfig.addAccountWithoutSave(loadingEntry);
        System.out.println("[EZDLC] Added loading account: " + loadingEntry.getName() + ", total accounts: " + accountConfig.getAccounts().size());

        float cardHeight = 40;
        float cardGap = 5;
        int rows = (int) Math.ceil(accountConfig.getSortedAccounts().size() / 2.0);
        float accountListHeight = RIGHT_PANEL_HEIGHT - 31;
        float maxScroll = Math.max(0, rows * (cardHeight + cardGap) - accountListHeight);
        targetScrollOffset = maxScroll;
        scrollOffset = maxScroll;
        System.out.println("[EZDLC] Updated scroll offset to: " + maxScroll);

        Thread thread = new Thread(() -> {
            String finalNickname = generateRandomNickname();
            if (client != null) {
                client.execute(() -> finishRandomAccountLoading(loadingEntry, finalNickname));
            }
        }, "EZDLC-Random-Nickname");
        thread.setDaemon(true);
        thread.start();
    }

    private void finishRandomAccountLoading(AccountEntry entry, String nickname) {
        entry.setName(nickname);
        entry.setLoading(false);
        accountConfig.save();
        setActiveAccount(entry);
    }

    private String generateRandomNickname() {
        java.util.Random random = new java.util.Random();
        StringBuilder username = new StringBuilder();
        char[] vowels = {'a', 'e', 'i', 'o', 'u'};
        char[] consonants = {'b', 'c', 'd', 'f', 'g', 'h', 'j', 'k', 'l', 'm', 'n', 'p', 'r', 's', 't', 'v', 'w', 'x', 'y', 'z'};

        String finalUsername = null;
        int attempts = 0;
        final int MAX_ATTEMPTS = 10;

        List<AccountEntry> existingAccounts = accountConfig.getAccounts();

        do {
            username.setLength(0);
            int length = 6 + random.nextInt(5);
            boolean startWithVowel = random.nextBoolean();

            for (int i = 0; i < length; i++) {
                if (i % 2 == 0) {
                    username.append(startWithVowel ? vowels[random.nextInt(vowels.length)] : consonants[random.nextInt(consonants.length)]);
                } else {
                    username.append(startWithVowel ? consonants[random.nextInt(consonants.length)] : vowels[random.nextInt(vowels.length)]);
                }
            }

            if (random.nextInt(100) < 30) {
                username.append(random.nextInt(100));
            }

            String tempUsername = username.substring(0, 1).toUpperCase() + username.substring(1);
            attempts++;

            boolean exists = false;
            for (AccountEntry account : existingAccounts) {
                if (account.getName().equalsIgnoreCase(tempUsername)) {
                    exists = true;
                    break;
                }
            }

            if (!exists) {
                finalUsername = tempUsername;
                break;
            }

        } while (attempts < MAX_ATTEMPTS);

        if (finalUsername == null) {
            finalUsername = username.substring(0, 1).toUpperCase() + username.substring(1) + (System.currentTimeMillis() % 1000);
        }

        return finalUsername;
    }

    private Identifier getSkinTexturePath(SkinTextures skinTextures) {
        if (skinTextures == null || skinTextures.body() == null) {
            return STEVE_SKIN;
        }
        try {
            return skinTextures.body().texturePath();
        } catch (Exception e) {
            return STEVE_SKIN;
        }
    }

    private Identifier getSkinForPlayer(String playerName) {
        if (client == null || client.player == null || client.player.networkHandler == null) {
            return STEVE_SKIN;
        }
        for (PlayerListEntry entry : client.player.networkHandler.getPlayerList()) {
            if (entry.getProfile() != null && entry.getProfile().name().equalsIgnoreCase(playerName)) {
                try {
                    SkinTextures skinTextures = entry.getSkinTextures();
                    Identifier skin = getSkinTexturePath(skinTextures);
                    if (skin != null && !skin.equals(STEVE_SKIN)) {
                        return skin;
                    }
                } catch (Exception ignored) {
                }
            }
        }
        return STEVE_SKIN;
    }

    private Identifier getLocalPlayerSkin() {
        if (client == null || client.player == null || client.player.networkHandler == null) {
            return STEVE_SKIN;
        }
        try {
            PlayerListEntry entry = client.player.networkHandler.getPlayerListEntry(client.player.getUuid());
            if (entry != null) {
                SkinTextures skinTextures = entry.getSkinTextures();
                return getSkinTexturePath(skinTextures);
            }
        } catch (Exception ignored) {
        }
        return STEVE_SKIN;
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        drawBackground();
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (MathHelper.clamp(alpha, 0, 255) << 24);
    }
}   