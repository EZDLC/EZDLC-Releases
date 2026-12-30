package ezdlc.screens.clickgui;

import ezdlc.modules.impl.misc.NameProtect;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.setting.Setting;
import ezdlc.modules.module.setting.implement.*;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;
import ezdlc.util.string.KeyHelper;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public final class ClickGuiPanel {

    public static final float PANEL_WIDTH = 152.0F;
    private static final float HEADER_HEIGHT = 22.0F;
    private static final float MAX_CONTENT_HEIGHT = 230.0F;
    private static final float ITEM_SPACING = 3.5F;
    private static final float PADDING_TOP = 4.0F;
    private static final float PADDING_BOTTOM = 6.0F;

    private final AnimationTimeline openAnim = new AnimationTimeline();
    private final UiAnimationState scrollState = new UiAnimationState().setAutoHide(true);
    private final TooltipRenderer settingTooltip = new TooltipRenderer();

    private ModuleStructure module;
    private float x;
    private float y;
    private float width = PANEL_WIDTH;
    private float height;

    private final Map<Setting, Float> settingAnimations = new HashMap<>();
    private final Map<Setting, Float> bindBadgeAnim = new HashMap<>();
    private final Map<Setting, String> lastBindText = new HashMap<>();
    private final Map<Setting, Float> visibilityAnim = new HashMap<>();
    private final Map<Setting, Boolean> dropdownExpanded = new HashMap<>();
    private final Map<Setting, Float> switchHoverAnim = new HashMap<>();

    private final Map<Setting, Float> sliderVisualProg = new HashMap<>();
    private final Map<Setting, Float> sliderVisualVal = new HashMap<>();
    private final Map<Setting, Float> sliderHoverAnim = new HashMap<>();
    private final Map<Setting, Float> sliderBoxHoverAnim = new HashMap<>();
    private final Map<Setting, Float> sliderChangeAnim = new HashMap<>();
    private final Map<Setting, Float> sliderChangeDir = new HashMap<>();
    private final Map<Setting, Float> lastSliderValues = new HashMap<>();

    private final Map<Setting, Float> rangeVisualProg1 = new HashMap<>();
    private final Map<Setting, Float> rangeVisualProg2 = new HashMap<>();
    private final Map<Setting, Float> rangeVisualVal1 = new HashMap<>();
    private final Map<Setting, Float> rangeVisualVal2 = new HashMap<>();
    private final Map<Setting, Float> rangeHoverAnim1 = new HashMap<>();
    private final Map<Setting, Float> rangeHoverAnim2 = new HashMap<>();
    private final Map<Setting, Float> rangeChangeAnim = new HashMap<>();
    private final Map<Setting, Float> rangeChangeDir = new HashMap<>();
    private final Map<Setting, Float> lastRangeMinValues = new HashMap<>();
    private final Map<Setting, Float> lastRangeMaxValues = new HashMap<>();

    private final Map<Setting, Float> dropdownAnim = new HashMap<>();
    private final Map<Setting, Map<String, Float>> dropdownHoverAnim = new HashMap<>();
    private final Map<Setting, Map<String, Float>> dropdownSelectAnim = new HashMap<>();
    private final Map<Setting, Map<String, Float>> multiSelectCheckAnim = new HashMap<>();

    private final Map<Setting, Float> colorPickerAnim = new HashMap<>();
    private final Map<Setting, Float> colorChipHoverAnim = new HashMap<>();
    private final Map<Setting, Float> colorChipHoverTimer = new HashMap<>();
    private final Map<Setting, Float> colorHintAnim = new HashMap<>();
    private final Map<Setting, Float> hintWidthAnim = new HashMap<>();
    private final Map<Setting, Float> hintToggleAnim = new HashMap<>();
    private final Map<Setting, Boolean> lastHintClientColor = new HashMap<>();
    private ColorSetting hintSetting;
    private float hintChipX;
    private float hintChipY;
    private float hintChipW;
    private float hintChipH;
    private float hintAnimVal;

    private final Map<Setting, Float> bindHoverAnim = new HashMap<>();
    private final Map<Setting, Float> bindActiveAnim = new HashMap<>();
    private final Map<Setting, Float> buttonHoverAnim = new HashMap<>();
    private final Map<Setting, Long> buttonClickTimes = new HashMap<>();
    private final Map<Setting, Float> rowHoverAnim = new HashMap<>();
    private final Map<Setting, Float> dropdownBoxHoverAnim = new HashMap<>();
    private final Map<Setting, Float> textHoverAnim = new HashMap<>();
    private final Map<Setting, Float> textSpoilerAnim = new HashMap<>();
    private final Map<Setting, Float> textCursorAnim = new HashMap<>();
    private final Map<Setting, Float> textFocusAnim = new HashMap<>();
    private final Map<Setting, Float> textScrollAnim = new HashMap<>();

    private Setting activeSlider;
    private SliderSettings editingSlider;
    private String sliderEditText = "";
    private final TextInputAnimator sliderEditAnim = new TextInputAnimator();
    private float sliderDragTipAlpha = 0.0F;
    private float sliderDragTipX = 0.0F;
    private float sliderDragTipY = 0.0F;
    private String sliderDragTipText = "";
    private Setting activeRange;
    private int activeRangeKnob;
    private Setting activeColorPicker;
    private float activeColorPickerY;
    private Setting activeKeybind;
    private Setting activeTextSetting;
    private int textCursorPos = 0;
    private float textBlinkTimer = 0.0F;
    private float textActiveAnim = 0.0F;
    private float textTypeAnim = 0.0F;
    private float textDeleteAnim = 0.0F;

    private float colorPickerHue = 0.0F;
    private float colorPickerSat = 1.0F;
    private float colorPickerBri = 1.0F;
    private float colorPickerAlpha = 1.0F;
    private boolean draggingColorSv;
    private boolean draggingColorHue;
    private boolean draggingColorAlpha;

    private Setting highlightedSetting;
    private float highlightAnim = 0.0F;
    private final Map<Setting, Float> multiAllHoverAnim = new HashMap<>();
    private final Map<Setting, Float> multiNoneHoverAnim = new HashMap<>();
    private final Map<Setting, Float> colorRainbowAnim = new HashMap<>();
    private final Map<Setting, Float> colorCopyHoverAnim = new HashMap<>();
    private final Map<Setting, Float> colorPasteHoverAnim = new HashMap<>();

    public void open(ModuleStructure module, float anchorX, float anchorY, float anchorW) {
        open(module, anchorX, anchorY, anchorW, null);
    }

    public void open(ModuleStructure module, float anchorX, float anchorY, float anchorW, String searchQuery) {
        boolean reopened = (this.module != module || !isOpen());
        if (reopened) {
            this.module = module;
            this.activeSlider = null;
            this.activeRange = null;
            this.activeRangeKnob = 0;
            this.activeColorPicker = null;
            this.activeKeybind = null;
            this.activeTextSetting = null;
            this.textCursorPos = 0;
            this.dropdownExpanded.clear();
            this.dropdownAnim.clear();
            this.colorPickerAnim.clear();
            this.dropdownHoverAnim.clear();
            this.dropdownSelectAnim.clear();
            this.colorChipHoverTimer.clear();
            this.colorHintAnim.clear();
            this.textHoverAnim.clear();
            this.textSpoilerAnim.clear();
            this.textCursorAnim.clear();
            this.textFocusAnim.clear();
            this.textScrollAnim.clear();
            this.hintSetting = null;
            this.hintAnimVal = 0.0F;
            this.scrollState.reset();

            float screenW = Render2D.getFixedScaledWidth();
            float screenH = Render2D.getFixedScaledHeight();

            float targetX = anchorX + anchorW + 6.0F;
            if (targetX + PANEL_WIDTH > screenW - 4.0F) {
                targetX = anchorX - PANEL_WIDTH - 6.0F;
            }
            this.visibilityAnim.clear();
            if (module.settings() != null) {
                for (Setting s : module.settings()) {
                    this.visibilityAnim.put(s, s.isVisible() ? 1.0F : 0.0F);
                    if (s instanceof TextSetting textSetting) {
                        textSetting.resetSpoiler();
                    }
                }
            }
            this.x = GuiRenderUtils.clampScreenX(targetX, PANEL_WIDTH);

            recalculateHeight();
            this.y = GuiRenderUtils.clampScreenY(anchorY, this.height);

            this.openAnim.setValue(0.0);
            this.openAnim.animate(1.0, 0.3, EasingFunctions.expoInOut);
        }

        this.highlightedSetting = null;
        this.highlightAnim = 0.0F;
        if (searchQuery != null && !searchQuery.isEmpty() && module.settings() != null) {
            String q = searchQuery.toLowerCase(Locale.ROOT);
            float curY = 0.0F;
            float totalH = 0.0F;
            Setting matched = null;
            float matchedY = 0.0F;
            boolean first = true;
            for (Setting s : module.settings()) {
                if (!s.isVisible()) continue;
                float sh = getSettingHeight(s);
                if (!first) {
                    curY += ITEM_SPACING;
                    totalH += ITEM_SPACING;
                }
                if (matched == null) {
                    boolean nameMatch = s.getName() != null && s.getName().toLowerCase(Locale.ROOT).contains(q);
                    boolean descMatch = s.getDescription() != null && s.getDescription().toLowerCase(Locale.ROOT).contains(q);
                    if (nameMatch || descMatch) {
                        matched = s;
                        matchedY = curY;
                    }
                }
                curY += sh;
                totalH += sh;
                first = false;
            }
            if (matched != null) {
                float contentH = this.height - HEADER_HEIGHT - PADDING_TOP - PADDING_BOTTOM;
                this.scrollState.update(totalH, contentH);
                this.scrollState.scrollTo(-(matchedY - contentH * 0.30F));
                this.highlightedSetting = matched;
                this.highlightAnim = 1.0F;
            }
        }
    }

    public void close() {
        if (this.module != null && this.module.settings() != null) {
            for (Setting s : this.module.settings()) {
                if (s instanceof TextSetting textSetting) {
                    textSetting.resetSpoiler();
                }
            }
        }
        this.activeSlider = null;
        this.activeRange = null;
        this.activeRangeKnob = 0;
        this.activeColorPicker = null;
        this.activeKeybind = null;
        this.activeTextSetting = null;
        this.textCursorPos = 0;
        this.colorChipHoverTimer.clear();
        this.colorHintAnim.clear();
        this.textHoverAnim.clear();
        this.textSpoilerAnim.clear();
        this.textCursorAnim.clear();
        this.textFocusAnim.clear();
        this.textScrollAnim.clear();
        this.hintSetting = null;
        this.hintAnimVal = 0.0F;
        this.openAnim.animate(0.0, 0.2, EasingFunctions.quadIn);
    }

    public void closeImmediate() {
        close();
        this.module = null;
        this.openAnim.setValue(0.0);
    }

    public boolean isOpen() {
        return this.module != null && (this.openAnim.isRunning() || this.openAnim.getValue() > 0.001F);
    }

    public boolean isClosing() {
        return this.openAnim.isRunning() && this.openAnim.getTargetValue() <= 0.001;
    }

    public boolean isMouseOver(double mouseX, double mouseY) {
        return isOpen() && mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
    }

    public boolean isListeningKeybind() {
        return isOpen() && activeKeybind != null;
    }

    public boolean isTyping() {
        return isOpen() && activeTextSetting != null;
    }

    public ModuleStructure getModule() {
        return module;
    }

    private void recalculateHeight() {
        if (module == null || module.settings() == null || module.settings().isEmpty()) {
            this.height = HEADER_HEIGHT + 16.0F;
            return;
        }

        float contentH = 0.0F;
        boolean first = true;
        for (Setting s : module.settings()) {
            float vis = visibilityAnim.getOrDefault(s, s.isVisible() ? 1.0F : 0.0F);
            if (vis <= 0.001F) continue;
            float eased = (float) EasingFunctions.cubicOut.ease(vis);
            if (!first) {
                contentH += ITEM_SPACING * eased;
            }
            contentH += getSettingHeight(s) * eased;
            first = false;
        }
        float visibleContentH = Math.min(MAX_CONTENT_HEIGHT, contentH);
        this.height = HEADER_HEIGHT + PADDING_TOP + visibleContentH + PADDING_BOTTOM;
    }

    private float getSettingHeight(Setting s) {
        if (s instanceof SeparatorSetting sep) {
            String t = sep.getText();
            return (t != null && !t.isEmpty()) ? 14.0F : 8.0F;
        } else if (s instanceof BooleanSetting) {
            return 14.0F;
        } else if (s instanceof SliderSettings || s instanceof RangeSetting) {
            return 19.0F;
        } else if (s instanceof SelectSetting select) {
            float drop = dropdownAnim.getOrDefault(s, dropdownExpanded.getOrDefault(s, false) ? 1.0F : 0.0F);
            return 27.0F + (select.getList().size() * 13.0F + 3.0F) * drop;
        } else if (s instanceof MultiSelectSetting multi) {
            float drop = dropdownAnim.getOrDefault(s, dropdownExpanded.getOrDefault(s, false) ? 1.0F : 0.0F);
            return 27.0F + (14.0F + multi.getList().size() * 13.0F + 3.0F) * drop;
        } else if (s instanceof ColorSetting) {
            float picker = colorPickerAnim.getOrDefault(s, (activeColorPicker == s) ? 1.0F : 0.0F);
            return 14.0F + 102.5F * picker;
        } else if (s instanceof BindSetting) {
            return 14.0F;
        } else if (s instanceof ButtonSetting) {
            return 15.0F;
        } else if (s instanceof TextSetting) {
            return 27.0F;
        }
        return 14.0F;
    }

    public void render(DrawContext context, float mouseX, float mouseY, float delta, float alpha) {
        boolean wasPaused = NameProtect.isFilteringPaused();
        NameProtect.setFilteringPaused(true);
        try {
            renderInternal(context, mouseX, mouseY, delta, alpha);
        } finally {
            NameProtect.setFilteringPaused(wasPaused);
        }
    }

    private void renderInternal(DrawContext context, float mouseX, float mouseY, float delta, float alpha) {
        openAnim.update();
        float animProgress = openAnim.getValue();
        float animAlpha = animProgress * alpha;
        if (animAlpha <= 0.001F || module == null) {
            if (openAnim.isFinished() && openAnim.getValue() <= 0.001F) {
                module = null;
            }
            return;
        }

        textBlinkTimer += delta * 2.0F;
        if (textBlinkTimer > 1.0F) textBlinkTimer -= 1.0F;
        textTypeAnim = MathHelper.lerp(0.18F, textTypeAnim, 0.0F);
        textDeleteAnim = MathHelper.lerp(0.18F, textDeleteAnim, 0.0F);
        textActiveAnim = MathHelper.lerp(0.22F, textActiveAnim, activeTextSetting != null ? 1.0F : 0.0F);

        hintSetting = null;
        hintAnimVal = 0.0F;

        float frameDt = Math.min(0.05F, delta);
        for (Setting s : module.settings()) {
            float targetVis = s.isVisible() ? 1.0F : 0.0F;
            float curVis = visibilityAnim.getOrDefault(s, targetVis);
            float visStep = 5.5F * frameDt;
            if (curVis < targetVis) {
                curVis = Math.min(targetVis, curVis + visStep);
            } else if (curVis > targetVis) {
                curVis = Math.max(targetVis, curVis - visStep);
            }
            visibilityAnim.put(s, curVis);

            if (curVis <= 0.001F) continue;

            if (s instanceof SelectSetting || s instanceof MultiSelectSetting) {
                boolean exp = dropdownExpanded.getOrDefault(s, false);
                float cur = dropdownAnim.getOrDefault(s, 0.0F);
                float target = exp ? 1.0F : 0.0F;
                float dropSpeed = MathHelper.clamp(13.0F * delta, 0.04F, 0.30F);
                cur = MathHelper.lerp(dropSpeed, cur, target);
                if (Math.abs(cur - target) < 0.001F) cur = target;
                dropdownAnim.put(s, cur);
            } else if (s instanceof ColorSetting) {
                boolean exp = (activeColorPicker == s);
                float cur = colorPickerAnim.getOrDefault(s, 0.0F);
                float target = exp ? 1.0F : 0.0F;
                float pickerSpeed = MathHelper.clamp(14.0F * delta, 0.05F, 1.0F);
                cur = MathHelper.lerp(pickerSpeed, cur, target);
                if (Math.abs(cur - target) < 0.001F) cur = target;
                colorPickerAnim.put(s, cur);
            }
        }

        recalculateHeight();

        float scale = 0.9F + 0.1F * animProgress;
        float cx = x + width / 2.0F;
        float cy = y + height / 2.0F;

        context.getMatrices().pushMatrix();
        context.getMatrices().translate(cx, cy);
        context.getMatrices().scale(scale, scale);
        context.getMatrices().translate(-cx, -cy);

        int shadow = ColorMath.rgba(0, 0, 0, Math.round(90 * animAlpha));
        Render2D.shadow(x, y, width, height, 8.0F, 16.0F, shadow);

        if (animAlpha > 0.05F) {
            Render2D.blur(x, y, width, height, 34.0F * animAlpha, 8.0F, ColorMath.rgba(0, 0, 0, 0));
        }

        int bg = ColorMath.withAlpha(ColorMath.rgba(8, 10, 15, 174), animAlpha);
        Render2D.rect(x, y, width, height, bg, 8.0F);

        int border = ColorMath.withAlpha(ColorMath.rgba(35, 45, 65, 140), animAlpha);
        Render2D.outline(x, y, width, height, 0.75F, border, 8.0F);
        GuiRenderUtils.drawTopInnerHighlight(x, y, width, animAlpha, 8.0F);

        int titleCol = ColorMath.withAlpha(ColorMath.WHITE, animAlpha);
        Fonts.INTER_BOLD.draw(module.getName(), x + 8.0F, y + 6.0F, 7.5F, titleCol);

        int closeCol = ColorMath.withAlpha(UiColorUtils.getTextMuted(), animAlpha);
        Fonts.INTER_MEDIUM.draw("x", x + width - 14.0F, y + 5.5F, 7.0F, closeCol);

        GuiRenderUtils.drawSeparator(context, x + 6.0F, y + HEADER_HEIGHT, width - 12.0F, animAlpha);

        float contentX = x + 8.0F;
        float contentY = y + HEADER_HEIGHT + PADDING_TOP;
        float contentW = width - 16.0F;
        float contentH = height - HEADER_HEIGHT - PADDING_TOP - PADDING_BOTTOM;

        float totalSettingsH = 0.0F;
        boolean first = true;
        for (Setting s : module.settings()) {
            float vis = visibilityAnim.getOrDefault(s, s.isVisible() ? 1.0F : 0.0F);
            if (vis <= 0.001F) continue;
            float eased = (float) EasingFunctions.cubicOut.ease(vis);
            if (!first) {
                totalSettingsH += ITEM_SPACING * eased;
            }
            totalSettingsH += getSettingHeight(s) * eased;
            first = false;
        }

        scrollState.update(totalSettingsH, contentH);
        float uiScale = Render2D.getFixedGuiScale();
        float scrollOffset = Math.round(scrollState.getScroll() * uiScale) / uiScale;

        boolean scissored = ScissorStackUtils.push(context, contentX - 4.0F, contentY - 2.0F, contentW + 8.0F, contentH + 4.0F);
        Setting hoveredSetting = null;
        float globalDt = Math.min(0.05F, delta);
        if (highlightAnim > 0.0F) {
            highlightAnim = Math.max(0.0F, highlightAnim - globalDt * 0.65F);
            if (highlightAnim <= 0.001F) {
                highlightedSetting = null;
            }
        }
        if (scissored) {
            float curY = contentY + scrollOffset;
            for (Setting s : module.settings()) {
                float vis = visibilityAnim.getOrDefault(s, s.isVisible() ? 1.0F : 0.0F);
                if (vis <= 0.001F) continue;
                float eased = (float) EasingFunctions.cubicOut.ease(vis);
                float baseH = getSettingHeight(s);
                float sh = baseH * eased;
                if (curY + sh >= contentY && curY <= contentY + contentH) {
                    float settingAlpha = animAlpha * vis;
                    float boxX = contentX - 3.5F;
                    float boxW = contentW + 7.0F;
                    float boxY = curY - 1.5F;
                    float boxH = sh + 3.0F;
                    float boxRadius = 4.0F;

                    float dt = Math.min(0.05F, delta);
                    boolean rowHovered = !(s instanceof SeparatorSetting) &&
                            mouseX >= boxX && mouseX <= boxX + boxW &&
                            mouseY >= boxY && mouseY <= boxY + boxH &&
                            mouseY >= contentY && mouseY <= contentY + contentH;
                    if (rowHovered && activeSlider == null && activeRange == null &&
                            !draggingColorSv && !draggingColorHue && !draggingColorAlpha) {
                        hoveredSetting = s;
                        float clampedBoxY = Math.max(contentY, boxY);
                        float clampedBoxH = Math.min(contentY + contentH, boxY + boxH) - clampedBoxY;
                        settingTooltip.setHovered(x, clampedBoxY, width, Math.max(0.0F, clampedBoxH));
                    }
                    float curRowHov = rowHoverAnim.getOrDefault(s, 0.0F);
                    curRowHov = MathHelper.lerp(14.0F * dt, curRowHov, rowHovered ? 1.0F : 0.0F);
                    if (Math.abs(curRowHov - (rowHovered ? 1.0F : 0.0F)) < 0.001F) {
                        curRowHov = rowHovered ? 1.0F : 0.0F;
                    }
                    rowHoverAnim.put(s, curRowHov);

                    boolean bindActive = isSettingBindActive(s);
                    float curBindAct = bindActiveAnim.getOrDefault(s, bindActive ? 1.0F : 0.0F);
                    curBindAct = MathHelper.lerp(14.0F * dt, curBindAct, bindActive ? 1.0F : 0.0F);
                    if (Math.abs(curBindAct - (bindActive ? 1.0F : 0.0F)) < 0.001F) {
                        curBindAct = bindActive ? 1.0F : 0.0F;
                    }
                    bindActiveAnim.put(s, curBindAct);

                    float searchHighlight = (s == highlightedSetting) ? highlightAnim : 0.0F;
                    float combinedHighlight = Math.max(curRowHov, Math.max(curBindAct * 0.85F, searchHighlight));
                    if (combinedHighlight > 0.01F) {
                        int accent = UiColorUtils.getAccent();
                        float bgA = (0.045F * curRowHov + 0.045F * curBindAct + 0.14F * searchHighlight) * settingAlpha;
                        int hovBg = ColorMath.withAlpha(accent, Math.min(0.24F, bgA));
                        Render2D.rect(boxX, boxY, boxW, boxH, hovBg, boxRadius);
                        float borderA = (0.10F * curRowHov + 0.16F * curBindAct + 0.55F * searchHighlight) * settingAlpha;
                        int hovBorder = ColorMath.withAlpha(accent, Math.min(0.75F, borderA));
                        Render2D.outline(boxX, boxY, boxW, boxH, 0.75F, hovBorder, boxRadius);
                    }
                    if (curBindAct > 0.01F) {
                        float barH = Math.max(4.0F, (boxH - 4.0F) * curBindAct);
                        float barY = boxY + (boxH - barH) / 2.0F;
                        Render2D.rect(boxX + 0.5F, barY, 1.5F, barH, ColorMath.withAlpha(UiColorUtils.getAccent(), 0.90F * curBindAct * settingAlpha), 0.75F);
                    }

                    float bindShift = 2.5F * curBindAct;
                    float renderX = contentX + bindShift;
                    float renderW = contentW - bindShift;
                    if (vis < 0.999F) {
                        boolean innerScissor = ScissorStackUtils.push(context, renderX - 2.0F, curY, renderW + 4.0F, sh);
                        if (innerScissor) {
                            float slideY = (1.0F - eased) * -6.0F;
                            context.getMatrices().pushMatrix();
                            context.getMatrices().translate(0.0F, slideY);
                            renderSetting(context, s, renderX, curY, renderW, baseH, mouseX, mouseY, delta, settingAlpha);
                            context.getMatrices().popMatrix();
                            ScissorStackUtils.pop(context);
                        }
                    } else {
                        renderSetting(context, s, renderX, curY, renderW, sh, mouseX, mouseY, delta, settingAlpha);
                    }
                }
                curY += sh + ITEM_SPACING * eased;
            }
            GuiRenderUtils.drawScrollFade(contentX - 4.0F, contentY - 2.0F, contentW + 8.0F, contentH + 4.0F,
                    scrollOffset, scrollState.getMinScroll(), animAlpha, ColorMath.rgba(8, 10, 15, 174));
            ScissorStackUtils.pop(context);
        }

        if (totalSettingsH > contentH) {
            scrollState.render(context, x + width - 4.0F, contentY, contentH, totalSettingsH, animAlpha);
        }

        if (hintSetting != null && hintAnimVal > 0.001F) {
            renderColorHint(context, hintSetting, hintChipX, hintChipY, hintChipW, hintChipH, hintAnimVal, animAlpha, delta);
        }

        context.getMatrices().popMatrix();

        float tipTarget = (activeSlider instanceof SliderSettings || activeRange instanceof RangeSetting) ? 1.0F : 0.0F;
        sliderDragTipAlpha = MathHelper.lerp(Math.min(1.0F, 16.0F * frameDt), sliderDragTipAlpha, tipTarget);
        if (sliderDragTipAlpha > 0.01F && !sliderDragTipText.isEmpty()) {
            float tipPadH = 5.0F;
            float tipW = Fonts.INTER_BOLD.getWidth(sliderDragTipText, 5.5F) + tipPadH * 2.0F;
            float tipH = 11.5F;
            float tipX = GuiRenderUtils.clampScreenX(sliderDragTipX - tipW / 2.0F, tipW);
            float tipY = GuiRenderUtils.clampScreenY(sliderDragTipY - tipH - 3.0F, tipH);
            float tipA = sliderDragTipAlpha * animAlpha;
            Render2D.shadow(tipX, tipY, tipW, tipH, 3.5F, 6.0F, ColorMath.rgba(0, 0, 0, Math.round(80 * tipA)));
            Render2D.rect(tipX, tipY, tipW, tipH, ColorMath.withAlpha(ColorMath.rgba(16, 21, 31, 245), tipA), 3.5F);
            Render2D.outline(tipX, tipY, tipW, tipH, 0.6F, ColorMath.withAlpha(UiColorUtils.getAccent(), 0.7F * tipA), 3.5F);
            Fonts.INTER_BOLD.draw(sliderDragTipText, tipX + tipPadH, tipY + (tipH - 5.5F) / 2.0F, 5.5F, ColorMath.withAlpha(ColorMath.WHITE, tipA));
        }

        settingTooltip.update(
                hoveredSetting != null ? hoveredSetting.getName() : null,
                hoveredSetting != null ? hoveredSetting.getDescription() : null
        );
        settingTooltip.render(context, TooltipRenderer.TooltipSide.RIGHT, animAlpha);
    }

    public static String formatFloat(float val) {
        float rounded = Math.round(val * 100.0F) / 100.0F;
        if (Math.abs(rounded * 10.0F - Math.round(rounded * 10.0F)) < 0.001F) {
            return String.format(Locale.US, "%.1f", rounded);
        }
        return String.format(Locale.US, "%.2f", rounded);
    }

    private void renderSetting(DrawContext context, Setting s, float x, float y, float w, float h,
                                float mouseX, float mouseY, float delta, float alpha) {
        if (s instanceof SeparatorSetting sep) {
            String t = sep.getText();
            float lineY = y + h / 2.0F;
            if (t != null && !t.trim().isEmpty()) {
                float textW = Fonts.INTER_BOLD.getWidth(t, 6.5F);
                int titleColor = ColorMath.withAlpha(ColorMath.WHITE, alpha);
                if (UiColorUtils.isGradient()) {
                    Render2D.gradientRect(x, lineY - 3.5F, 2.0F, 7.0F, UiColorUtils.getGradientV(alpha), 1.0F);
                } else {
                    Render2D.rect(x, lineY - 3.5F, 2.0F, 7.0F, ColorMath.withAlpha(UiColorUtils.getAccent(), alpha), 1.0F);
                }
                Fonts.INTER_BOLD.draw(t, x + 5.0F, y + (h - 6.5F) / 2.0F, 6.5F, titleColor);
                float lineStartX = x + 5.0F + textW + 6.0F;
                if (lineStartX < x + w) {
                    if (UiColorUtils.isGradient()) {
                        Render2D.gradientRect(lineStartX, lineY - 0.5F, (x + w) - lineStartX, 1.0F, UiColorUtils.getGradient(0.40F * alpha), 0.5F);
                    } else {
                        int lineCol = ColorMath.withAlpha(UiColorUtils.getAccent(), 0.40F * alpha);
                        Render2D.rect(lineStartX, lineY - 0.5F, (x + w) - lineStartX, 1.0F, lineCol, 0.5F);
                    }
                }
            } else {
                if (UiColorUtils.isGradient()) {
                    Render2D.gradientRect(x, lineY - 0.5F, w, 1.0F, UiColorUtils.getGradient(0.40F * alpha), 0.5F);
                } else {
                    int lineCol = ColorMath.withAlpha(UiColorUtils.getAccent(), 0.40F * alpha);
                    Render2D.rect(x, lineY - 0.5F, w, 1.0F, lineCol, 0.5F);
                }
            }

        } else if (s instanceof BooleanSetting bool) {
            float curAnim = settingAnimations.getOrDefault(bool, bool.isValue() ? 1.0F : 0.0F);
            curAnim = MathHelper.lerp(0.22F, curAnim, bool.isValue() ? 1.0F : 0.0F);
            if (Math.abs(curAnim - (bool.isValue() ? 1.0F : 0.0F)) < 0.001F) {
                curAnim = bool.isValue() ? 1.0F : 0.0F;
            }
            settingAnimations.put(bool, curAnim);

            float dt = Math.min(0.05F, delta);
            boolean hovered = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
            float curHov = switchHoverAnim.getOrDefault(bool, 0.0F);
            curHov = MathHelper.lerp(14.0F * dt, curHov, hovered ? 1.0F : 0.0F);
            if (Math.abs(curHov - (hovered ? 1.0F : 0.0F)) < 0.001F) {
                curHov = hovered ? 1.0F : 0.0F;
            }
            switchHoverAnim.put(bool, curHov);

            int labelCol = ColorMath.interpolate(UiColorUtils.getTextSoft(), ColorMath.WHITE, Math.max(curAnim, Math.max(curHov, rowHoverAnim.getOrDefault(bool, 0.0F))));
            Fonts.INTER_MEDIUM.draw(bool.getName(), x, y + (h - 6.5F) / 2.0F, 6.5F, ColorMath.withAlpha(labelCol, alpha));

            float switchW = SettingControlRenderer.SWITCH_WIDTH;
            float switchH = SettingControlRenderer.SWITCH_HEIGHT;
            float switchX = x + w - switchW;
            float switchY = y + (h - switchH) / 2.0F;
            if (bool.getKey() != GLFW.GLFW_KEY_UNKNOWN) {
                String bindTxt = KeyHelper.getBindName(bool.getKey(), bool.getType());
                float badgeW = Fonts.INTER_MEDIUM.getWidth(bindTxt, 5.0F) + 7.5F;
                renderInlineBindBadge(context, bool, bool.getKey(), bool.getType(), bool.isValue(),
                        switchX - badgeW - 4.0F, y + (h - 8.5F) / 2.0F, dt, alpha);
            } else {
                renderInlineBindBadge(context, bool, bool.getKey(), bool.getType(), false,
                        switchX - 18.0F, y + (h - 8.5F) / 2.0F, dt, alpha);
            }
            SettingControlRenderer.renderSwitch(context, switchX, switchY, curAnim, curHov, alpha);

        } else if (s instanceof SliderSettings slider) {
            float min = slider.getMin();
            float max = slider.getMax();
            float val = slider.getValue();
            float targetProg = (max > min) ? MathHelper.clamp((val - min) / (max - min), 0.0F, 1.0F) : 0.0F;

            float curProg = sliderVisualProg.getOrDefault(slider, targetProg);
            float speed = (activeSlider == slider) ? 0.50F : 0.22F;
            curProg = MathHelper.lerp(speed, curProg, targetProg);
            if (Math.abs(curProg - targetProg) < 0.0005F) curProg = targetProg;
            sliderVisualProg.put(slider, curProg);

            float sliderH = 9.0F;
            float sliderY = y + 11.0F;
            float dt = Math.min(0.05F, delta);
            boolean hovered = mouseX >= x && mouseX <= x + w && mouseY >= sliderY - 2.0F && mouseY <= sliderY + sliderH + 2.0F;
            float curHov = sliderHoverAnim.getOrDefault(slider, 0.0F);
            float targetHov = (hovered || activeSlider == slider) ? 1.0F : 0.0F;
            curHov = MathHelper.lerp(14.0F * dt, curHov, targetHov);
            if (Math.abs(curHov - targetHov) < 0.001F) curHov = targetHov;
            sliderHoverAnim.put(slider, curHov);

            float lastVal = lastSliderValues.getOrDefault(slider, val);
            float curChange = sliderChangeAnim.getOrDefault(slider, 0.0F);
            float curDir = sliderChangeDir.getOrDefault(slider, 0.0F);
            if (Math.abs(val - lastVal) > 0.0001F) {
                curChange = 1.0F;
                curDir = (val > lastVal) ? 1.0F : -1.0F;
                sliderChangeDir.put(slider, curDir);
                lastSliderValues.put(slider, val);
            }
            curChange = MathHelper.lerp(12.0F * dt, curChange, 0.0F);
            if (curChange < 0.001F) curChange = 0.0F;
            sliderChangeAnim.put(slider, curChange);

            float curVisVal = sliderVisualVal.getOrDefault(slider, val);
            float visSpeed = (activeSlider == slider) ? 28.0F * dt : 18.0F * dt;
            curVisVal = MathHelper.lerp(Math.min(1.0F, visSpeed), curVisVal, val);
            if (Math.abs(curVisVal - val) < 0.002F) curVisVal = val;
            sliderVisualVal.put(slider, curVisVal);

            int labelCol = ColorMath.withAlpha(UiColorUtils.getTextSoft(), alpha);
            Fonts.INTER_MEDIUM.draw(slider.getName(), x, y + 1.0F, 6.5F, labelCol);

            renderInlineBindBadge(context, slider, slider.getKey(), slider.getType(), slider.isBindActive(),
                    x + Fonts.INTER_MEDIUM.getWidth(slider.getName(), 6.5F) + 4.0F, y + 0.5F, dt, alpha);

            boolean isEditing = (editingSlider == slider);
            float displayVal = (activeSlider == slider && Math.abs(curVisVal - val) > 0.01F) ? curVisVal : val;
            String valStr = isEditing ? sliderEditText : (slider.isInteger() ? String.valueOf(Math.round(displayVal)) : formatFloat(displayVal));
            float valW = Fonts.INTER_MEDIUM.getWidth(valStr, 6.0F);
            float boxW = Math.max(16.0F, valW + 6.0F);
            float boxH = 9.0F;
            float boxX = x + w - boxW;
            float boxY = y - 0.5F;
            boolean boxHovered = mouseX >= boxX && mouseX <= boxX + boxW && mouseY >= boxY && mouseY <= boxY + boxH;
            float curBoxHov = sliderBoxHoverAnim.getOrDefault(slider, 0.0F);
            float targetBoxHov = (boxHovered || isEditing) ? 1.0F : 0.0F;
            curBoxHov = MathHelper.lerp(Math.min(1.0F, 14.0F * dt), curBoxHov, targetBoxHov);
            if (Math.abs(curBoxHov - targetBoxHov) < 0.001F) curBoxHov = targetBoxHov;
            sliderBoxHoverAnim.put(slider, curBoxHov);

            int boxBg = ColorMath.withAlpha(ColorMath.interpolate(
                    ColorMath.rgba(18, 23, 34, 140),
                    ColorMath.rgba(22, 30, 44, isEditing ? 230 : 210),
                    curBoxHov), alpha);
            int boxBorder = ColorMath.withAlpha(
                    ColorMath.interpolate(UiColorUtils.getCardBorder(), UiColorUtils.getAccent(), isEditing ? curBoxHov : curBoxHov * 0.65F),
                    alpha * (0.7F + 0.3F * curBoxHov));
            Render2D.rect(boxX, boxY, boxW, boxH, boxBg, 2.5F);
            Render2D.outline(boxX, boxY, boxW, boxH, 0.55F, boxBorder, 2.5F);

            int valCol = isEditing
                    ? sliderEditAnim.getTextColor(ColorMath.WHITE, alpha)
                    : ColorMath.withAlpha(ColorMath.interpolate(ColorMath.WHITE, UiColorUtils.getAccent(), Math.max(curHov, curChange)), alpha);
            float textDrawX = boxX + (boxW - valW) / 2.0F;
            float textDrawY = boxY + (boxH - 6.0F) / 2.0F + (isEditing ? sliderEditAnim.getTextYOffset() : 0.0F);
            Fonts.INTER_MEDIUM.draw(valStr, textDrawX, textDrawY, 6.0F, valCol);

            if (isEditing) {
                sliderEditAnim.update(dt, true, boxHovered, sliderEditText);
                sliderEditAnim.drawCursor(textDrawX + 0.5F, boxY + 2.0F, boxH - 4.0F, valW, alpha);
            }

            if (activeSlider == slider) {
                sliderDragTipX = x + curProg * w;
                sliderDragTipY = sliderY;
                sliderDragTipText = slider.isInteger() ? String.valueOf(Math.round(displayVal)) : formatFloat(displayVal);
            }

            SettingControlRenderer.renderSlider(context, x, sliderY, w, sliderH, curProg, Math.max(curHov, curChange), alpha);

        } else if (s instanceof RangeSetting range) {
            float minBound = range.getRangeMin();
            float maxBound = range.getRangeMax();
            float val1 = range.getMin();
            float val2 = range.getMax();
            float targetProg1 = (maxBound > minBound) ? MathHelper.clamp((val1 - minBound) / (maxBound - minBound), 0.0F, 1.0F) : 0.0F;
            float targetProg2 = (maxBound > minBound) ? MathHelper.clamp((val2 - minBound) / (maxBound - minBound), 0.0F, 1.0F) : 0.0F;

            float curProg1 = rangeVisualProg1.getOrDefault(range, targetProg1);
            float speed1 = (activeRange == range && activeRangeKnob == 1) ? 0.50F : 0.22F;
            curProg1 = MathHelper.lerp(speed1, curProg1, targetProg1);
            if (Math.abs(curProg1 - targetProg1) < 0.0005F) curProg1 = targetProg1;
            rangeVisualProg1.put(range, curProg1);

            float curProg2 = rangeVisualProg2.getOrDefault(range, targetProg2);
            float speed2 = (activeRange == range && activeRangeKnob == 2) ? 0.50F : 0.22F;
            curProg2 = MathHelper.lerp(speed2, curProg2, targetProg2);
            if (Math.abs(curProg2 - targetProg2) < 0.0005F) curProg2 = targetProg2;
            rangeVisualProg2.put(range, curProg2);

            float sliderH = 9.0F;
            float sliderY = y + 11.0F;
            float k1X = x + 1.5F + (w - 3.0F) * curProg1;
            float k2X = x + 1.5F + (w - 3.0F) * curProg2;
            boolean trackHovered = mouseX >= x && mouseX <= x + w && mouseY >= sliderY - 2.0F && mouseY <= sliderY + sliderH + 2.0F;
            int hoveredKnob = trackHovered ? RangeSetting.pickKnob(k1X, k2X, val1, val2, minBound, maxBound, mouseX) : 0;
            boolean h1 = trackHovered && hoveredKnob == 1;
            boolean h2 = trackHovered && hoveredKnob == 2;

            float dt = Math.min(0.05F, delta);
            float curH1 = rangeHoverAnim1.getOrDefault(range, 0.0F);
            float targetH1 = (h1 || (activeRange == range && activeRangeKnob == 1)) ? 1.0F : 0.0F;
            curH1 = MathHelper.lerp(14.0F * dt, curH1, targetH1);
            if (Math.abs(curH1 - targetH1) < 0.001F) curH1 = targetH1;
            rangeHoverAnim1.put(range, curH1);

            float curH2 = rangeHoverAnim2.getOrDefault(range, 0.0F);
            float targetH2 = (h2 || (activeRange == range && activeRangeKnob == 2)) ? 1.0F : 0.0F;
            curH2 = MathHelper.lerp(14.0F * dt, curH2, targetH2);
            if (Math.abs(curH2 - targetH2) < 0.001F) curH2 = targetH2;
            rangeHoverAnim2.put(range, curH2);

            float lastMin = lastRangeMinValues.getOrDefault(range, val1);
            float lastMax = lastRangeMaxValues.getOrDefault(range, val2);
            float curRangeChange = rangeChangeAnim.getOrDefault(range, 0.0F);
            float curRangeDir = rangeChangeDir.getOrDefault(range, 0.0F);
            if (Math.abs(val1 - lastMin) > 0.0001F || Math.abs(val2 - lastMax) > 0.0001F) {
                curRangeChange = 1.0F;
                curRangeDir = (val1 > lastMin || val2 > lastMax) ? 1.0F : -1.0F;
                rangeChangeDir.put(range, curRangeDir);
                lastRangeMinValues.put(range, val1);
                lastRangeMaxValues.put(range, val2);
            }
            curRangeChange = MathHelper.lerp(12.0F * dt, curRangeChange, 0.0F);
            if (curRangeChange < 0.001F) curRangeChange = 0.0F;
            rangeChangeAnim.put(range, curRangeChange);

            float curVisVal1 = rangeVisualVal1.getOrDefault(range, val1);
            float curVisVal2 = rangeVisualVal2.getOrDefault(range, val2);
            float visSpeedRange = (activeRange == range) ? 28.0F * dt : 18.0F * dt;
            curVisVal1 = MathHelper.lerp(Math.min(1.0F, visSpeedRange), curVisVal1, val1);
            curVisVal2 = MathHelper.lerp(Math.min(1.0F, visSpeedRange), curVisVal2, val2);
            if (Math.abs(curVisVal1 - val1) < 0.002F) curVisVal1 = val1;
            if (Math.abs(curVisVal2 - val2) < 0.002F) curVisVal2 = val2;
            rangeVisualVal1.put(range, curVisVal1);
            rangeVisualVal2.put(range, curVisVal2);

            int labelCol = ColorMath.withAlpha(UiColorUtils.getTextSoft(), alpha);
            Fonts.INTER_MEDIUM.draw(range.getName(), x, y + 1.0F, 6.5F, labelCol);

            renderInlineBindBadge(context, range, range.getKey(), range.getType(), range.isBindActive(),
                    x + Fonts.INTER_MEDIUM.getWidth(range.getName(), 6.5F) + 4.0F, y + 0.5F, dt, alpha);

            float dispVal1 = (activeRange == range && Math.abs(curVisVal1 - val1) > 0.01F) ? curVisVal1 : val1;
            float dispVal2 = (activeRange == range && Math.abs(curVisVal2 - val2) > 0.01F) ? curVisVal2 : val2;

            if (activeRange == range) {
                float tipKnobVal = activeRangeKnob == 1 ? dispVal1 : dispVal2;
                sliderDragTipX = activeRangeKnob == 1 ? k1X : k2X;
                sliderDragTipY = sliderY;
                sliderDragTipText = range.isInteger() ? String.valueOf(Math.round(tipKnobVal)) : formatFloat(tipKnobVal);
            }

            String valStr = range.isInteger()
                    ? String.format(Locale.US, "%d - %d", Math.round(dispVal1), Math.round(dispVal2))
                    : (formatFloat(dispVal1) + " - " + formatFloat(dispVal2));
            float valW = Fonts.INTER_MEDIUM.getWidth(valStr, 6.5F);
            int valCol = ColorMath.interpolate(ColorMath.WHITE, UiColorUtils.getAccent(), Math.max(Math.max(curH1, curH2), curRangeChange));

            if (curRangeChange > 0.005F) {
                float bounce = (float) Math.sin(curRangeChange * Math.PI);
                float textScale = 1.0F + 0.25F * bounce;
                float slideY = -2.0F * curRangeDir * bounce;
                float tx = x + w - valW / 2.0F;
                float ty = y + 1.0F + 3.25F;
                context.getMatrices().pushMatrix();
                context.getMatrices().translate(tx, ty);
                context.getMatrices().scale(textScale, textScale);
                context.getMatrices().translate(-tx, -ty);
                Fonts.INTER_MEDIUM.draw(valStr, x + w - valW, y + 1.0F + slideY, 6.5F, ColorMath.withAlpha(valCol, alpha));
                context.getMatrices().popMatrix();
            } else {
                Fonts.INTER_MEDIUM.draw(valStr, x + w - valW, y + 1.0F, 6.5F, ColorMath.withAlpha(valCol, alpha));
            }

            SettingControlRenderer.renderRangeSlider(context, x, sliderY, w, sliderH, curProg1, curProg2,
                    Math.max(curH1, curRangeChange), Math.max(curH2, curRangeChange), alpha);

        } else if (s instanceof SelectSetting select) {
            int labelCol = ColorMath.withAlpha(UiColorUtils.getTextSoft(), alpha);
            Fonts.INTER_MEDIUM.draw(select.getName(), x, y + 1.5F, 6.5F, labelCol);

            float boxH = 13.0F;
            float boxY = y + 12.0F;
            boolean boxHovered = mouseX >= x && mouseX <= x + w && mouseY >= boxY && mouseY <= boxY + boxH;

            float dt = Math.min(0.05F, delta);
            renderInlineBindBadge(context, select, select.getKey(), select.getType(), select.isBindActive(),
                    x + Fonts.INTER_MEDIUM.getWidth(select.getName(), 6.5F) + 4.0F, y + 1.0F, dt, alpha);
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

                boolean dropScissored = ScissorStackUtils.push(context, x - 1.0F, dropY, w + 2.0F, curExpandedH);
                if (dropScissored) {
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
                        if (Math.abs(optHov - (optHovered ? 1.0F : 0.0F)) < 0.001F) {
                            optHov = optHovered ? 1.0F : 0.0F;
                        }
                        hoverMap.put(opt, optHov);

                        boolean isSel = opt.equals(select.getSelected());
                        float targetSel = isSel ? 1.0F : 0.0F;
                        float curSel = selectMap.getOrDefault(opt, targetSel);
                        curSel = MathHelper.lerp(13.0F * dt, curSel, targetSel);
                        if (Math.abs(curSel - targetSel) < 0.001F) {
                            curSel = targetSel;
                        }
                        selectMap.put(opt, curSel);

                        if (curSel > 0.01F) {
                            if (UiColorUtils.isGradient()) {
                                Render2D.gradientRect(x + 1.0F, optY, w - 2.0F, 12.0F,
                                        UiColorUtils.getGradient(0.20F * curSel * alpha * curDrop, x, optY, w, 12.0F), 2.0F);
                                Render2D.gradientRect(x + 2.0F, optY + 2.5F + (7.0F - 7.0F * curSel) / 2.0F, 2.0F, 7.0F * curSel,
                                        UiColorUtils.getGradientV(curSel * alpha * curDrop, x, optY, 2.0F, 7.0F), 1.0F);
                            } else {
                                Render2D.rect(x + 1.0F, optY, w - 2.0F, 12.0F, ColorMath.withAlpha(UiColorUtils.getAccent(), 0.18F * curSel * alpha * curDrop), 2.0F);
                                float barH = 7.0F * curSel;
                                float barY = optY + 2.5F + (7.0F - barH) / 2.0F;
                                Render2D.rect(x + 2.0F, barY, 2.0F, barH, ColorMath.withAlpha(UiColorUtils.getAccent(), curSel * alpha * curDrop), 1.0F);
                            }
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

        } else if (s instanceof MultiSelectSetting multi) {
            int labelCol = ColorMath.withAlpha(UiColorUtils.getTextSoft(), alpha);
            Fonts.INTER_MEDIUM.draw(multi.getName(), x, y + 1.5F, 6.5F, labelCol);

            float boxH = 13.0F;
            float boxY = y + 12.0F;
            boolean boxHovered = mouseX >= x && mouseX <= x + w && mouseY >= boxY && mouseY <= boxY + boxH;

            float dt = Math.min(0.05F, delta);
            renderInlineBindBadge(context, multi, multi.getKey(), multi.getType(), multi.isBindActive(),
                    x + Fonts.INTER_MEDIUM.getWidth(multi.getName(), 6.5F) + 4.0F, y + 1.0F, dt, alpha);
            float curBoxHov = dropdownBoxHoverAnim.getOrDefault(multi, 0.0F);
            curBoxHov = MathHelper.lerp(16.0F * dt, curBoxHov, boxHovered ? 1.0F : 0.0F);
            if (Math.abs(curBoxHov - (boxHovered ? 1.0F : 0.0F)) < 0.001F) curBoxHov = boxHovered ? 1.0F : 0.0F;
            dropdownBoxHoverAnim.put(multi, curBoxHov);

            float curDrop = dropdownAnim.getOrDefault(multi, 0.0F);

            int boxInactiveBg = ColorMath.interpolate(ColorMath.rgba(22, 28, 38, 255), ColorMath.rgba(28, 36, 48, 255), curBoxHov);
            int boxActiveBg = ColorMath.withAlpha(UiColorUtils.getAccent(), 0.18F);
            int boxBg = ColorMath.interpolate(boxInactiveBg, boxActiveBg, curDrop);
            Render2D.rect(x, boxY, w, boxH, ColorMath.withAlpha(boxBg, alpha), 3.0F);

            int boxBorder = ColorMath.interpolate(UiColorUtils.getCardBorder(), UiColorUtils.getAccent(), Math.max(curBoxHov * 0.45F, curDrop));
            Render2D.outline(x, boxY, w, boxH, 0.6F + 0.4F * curDrop, ColorMath.withAlpha(boxBorder, alpha), 3.0F);

            java.util.List<String> selectedList = multi.getSelected();
            String summary;
            if (selectedList.isEmpty()) {
                summary = "None";
            } else if (selectedList.size() <= 2) {
                String joined = String.join(", ", selectedList);
                summary = Fonts.INTER_MEDIUM.getWidth(joined, 6.2F) <= w - 20.0F ? joined : (selectedList.size() + " selected");
            } else {
                summary = selectedList.size() + " selected";
            }
            Fonts.INTER_MEDIUM.draw(summary, x + 5.0F, boxY + (boxH - 6.2F) / 2.0F, 6.2F,
                    ColorMath.withAlpha(selectedList.isEmpty() ? UiColorUtils.getTextMuted() : ColorMath.WHITE, alpha));

            int caretCol = ColorMath.interpolate(UiColorUtils.getTextMuted(), UiColorUtils.getAccent(), curDrop);
            GuiDrawContext.drawCaret(context, x + w - 8.0F, boxY + boxH / 2.0F, 4.0F, curDrop * 90.0F, ColorMath.withAlpha(caretCol, alpha));

            if (curDrop > 0.01F) {
                float headerExtra = 14.0F;
                float listTotalH = headerExtra + multi.getList().size() * 13.0F + 1.0F;
                float curExpandedH = listTotalH * curDrop;
                float dropY = boxY + boxH + 2.5F;

                boolean dropScissored = ScissorStackUtils.push(context, x - 1.0F, dropY, w + 2.0F, curExpandedH);
                if (dropScissored) {
                    Render2D.rect(x, dropY, w, curExpandedH, ColorMath.withAlpha(ColorMath.rgba(14, 18, 26, 225), alpha * curDrop), 3.0F);
                    Render2D.outline(x, dropY, w, curExpandedH, 0.6F, ColorMath.withAlpha(UiColorUtils.getAccent(), 0.35F * alpha * curDrop), 3.0F);

                    float slideY = (1.0F - curDrop) * -5.0F;
                    float btnY = dropY + 2.0F + slideY;
                    float btnH = 10.5F;
                    float halfW = (w - 6.0F) / 2.0F;
                    float allX = x + 2.0F;
                    float noneX = allX + halfW + 2.0F;

                    boolean allHov = mouseY >= dropY && mouseY <= dropY + curExpandedH
                            && mouseX >= allX && mouseX <= allX + halfW && mouseY >= btnY && mouseY <= btnY + btnH;
                    boolean noneHov = mouseY >= dropY && mouseY <= dropY + curExpandedH
                            && mouseX >= noneX && mouseX <= noneX + halfW && mouseY >= btnY && mouseY <= btnY + btnH;

                    float aHov = MathHelper.lerp(14.0F * dt, multiAllHoverAnim.getOrDefault(multi, 0.0F), allHov ? 1.0F : 0.0F);
                    float nHov = MathHelper.lerp(14.0F * dt, multiNoneHoverAnim.getOrDefault(multi, 0.0F), noneHov ? 1.0F : 0.0F);
                    multiAllHoverAnim.put(multi, aHov);
                    multiNoneHoverAnim.put(multi, nHov);

                    boolean allSelected = selectedList.size() >= multi.getList().size();
                    boolean noneSelected = selectedList.isEmpty();

                    int allBg = ColorMath.withAlpha(ColorMath.interpolate(ColorMath.rgba(22, 28, 40, 210), UiColorUtils.getAccent(), allSelected ? 0.25F : aHov * 0.22F), alpha * curDrop);
                    Render2D.rect(allX, btnY, halfW, btnH, allBg, 2.0F);
                    Render2D.outline(allX, btnY, halfW, btnH, 0.5F, ColorMath.withAlpha(ColorMath.interpolate(UiColorUtils.getCardBorder(), UiColorUtils.getAccent(), Math.max(aHov, allSelected ? 0.65F : 0.0F)), alpha * curDrop), 2.0F);
                    float allTw = Fonts.INTER_MEDIUM.getWidth("All", 5.2F);
                    Fonts.INTER_MEDIUM.draw("All", allX + (halfW - allTw) / 2.0F, btnY + (btnH - 5.2F) / 2.0F, 5.2F,
                            ColorMath.withAlpha(ColorMath.interpolate(UiColorUtils.getTextSoft(), ColorMath.WHITE, Math.max(aHov, allSelected ? 1.0F : 0.0F)), alpha * curDrop));

                    int noneBg = ColorMath.withAlpha(ColorMath.interpolate(ColorMath.rgba(22, 28, 40, 210), ColorMath.rgba(220, 80, 80, 255), nHov * 0.22F), alpha * curDrop);
                    Render2D.rect(noneX, btnY, halfW, btnH, noneBg, 2.0F);
                    Render2D.outline(noneX, btnY, halfW, btnH, 0.5F, ColorMath.withAlpha(ColorMath.interpolate(UiColorUtils.getCardBorder(), ColorMath.rgba(230, 90, 90, 255), nHov * 0.65F), alpha * curDrop), 2.0F);
                    float noneTw = Fonts.INTER_MEDIUM.getWidth("None", 5.2F);
                    Fonts.INTER_MEDIUM.draw("None", noneX + (halfW - noneTw) / 2.0F, btnY + (btnH - 5.2F) / 2.0F, 5.2F,
                            ColorMath.withAlpha(ColorMath.interpolate(noneSelected ? UiColorUtils.getTextMuted() : UiColorUtils.getTextSoft(), ColorMath.WHITE, nHov), alpha * curDrop));

                    float optY = btnY + btnH + 2.0F;
                    Map<String, Float> checkMap = multiSelectCheckAnim.computeIfAbsent(multi, k -> new HashMap<>());
                    Map<String, Float> hoverMap = dropdownHoverAnim.computeIfAbsent(multi, k -> new HashMap<>());

                    for (String opt : multi.getList()) {
                        boolean optHovered = (mouseY >= dropY && mouseY <= dropY + curExpandedH)
                                && (mouseX >= x && mouseX <= x + w && mouseY >= optY && mouseY <= optY + 12.0F);
                        float optHov = hoverMap.getOrDefault(opt, 0.0F);
                        optHov = MathHelper.lerp(14.0F * dt, optHov, optHovered ? 1.0F : 0.0F);
                        if (Math.abs(optHov - (optHovered ? 1.0F : 0.0F)) < 0.001F) {
                            optHov = optHovered ? 1.0F : 0.0F;
                        }
                        hoverMap.put(opt, optHov);

                        boolean isSel = multi.getSelected().contains(opt);
                        float targetCheck = isSel ? 1.0F : 0.0F;
                        float curCheck = checkMap.getOrDefault(opt, targetCheck);
                        curCheck = MathHelper.lerp(13.0F * dt, curCheck, targetCheck);
                        if (Math.abs(curCheck - targetCheck) < 0.001F) {
                            curCheck = targetCheck;
                        }
                        checkMap.put(opt, curCheck);

                        if (curCheck > 0.01F) {
                            if (UiColorUtils.isGradient()) {
                                Render2D.gradientRect(x + 1.0F, optY, w - 2.0F, 12.0F,
                                        UiColorUtils.getGradient(0.16F * curCheck * alpha * curDrop, x, optY, w, 12.0F), 2.0F);
                            } else {
                                Render2D.rect(x + 1.0F, optY, w - 2.0F, 12.0F, ColorMath.withAlpha(UiColorUtils.getAccent(), 0.12F * curCheck * alpha * curDrop), 2.0F);
                            }
                        }
                        if (optHov > 0.01F && curCheck < 0.99F) {
                            int bgCol = ColorMath.rgba(255, 255, 255, Math.round(18 * optHov * (1.0F - curCheck)));
                            Render2D.rect(x + 1.0F, optY, w - 2.0F, 12.0F, ColorMath.withAlpha(bgCol, alpha * curDrop), 2.0F);
                        }

                        SettingControlRenderer.renderCheckbox(context, x + 4.0F, optY + 2.0F, 8.0F, curCheck, optHov, alpha * curDrop);

                        int baseCol = ColorMath.interpolate(UiColorUtils.getTextSoft(), ColorMath.WHITE, curCheck);
                        int optTextCol = ColorMath.interpolate(baseCol, ColorMath.WHITE, optHov);
                        Fonts.INTER_MEDIUM.draw(opt, x + 16.0F, optY + 2.5F, 6.5F, ColorMath.withAlpha(optTextCol, alpha * curDrop));

                        optY += 13.0F;
                    }
                    ScissorStackUtils.pop(context);
                }
            }

        } else if (s instanceof ColorSetting colorSet) {
            float chipW = 16.0F;
            float chipH = 9.0F;
            float headerH = 14.0F;
            float chipX = x + w - chipW;
            float chipY = y + (headerH - chipH) / 2.0F;

            int labelCol = ColorMath.withAlpha(UiColorUtils.getTextSoft(), alpha);
            Fonts.INTER_MEDIUM.draw(colorSet.getName(), x, y + (headerH - 6.5F) / 2.0F, 6.5F, labelCol);

            float cY = this.y + HEADER_HEIGHT + 4.0F;
            float cH = this.height - HEADER_HEIGHT - 8.0F;
            boolean inContentArea = mouseY >= cY && mouseY <= cY + cH && mouseX >= x && mouseX <= x + w;
            boolean chipHovered = inContentArea && mouseX >= chipX - 2.0F && mouseX <= chipX + chipW + 2.0F && mouseY >= chipY - 2.0F && mouseY <= chipY + chipH + 2.0F;

            float dt = Math.min(0.05F, delta);
            float curChipHov = colorChipHoverAnim.getOrDefault(colorSet, 0.0F);
            curChipHov = MathHelper.lerp(14.0F * dt, curChipHov, chipHovered ? 1.0F : 0.0F);
            if (Math.abs(curChipHov - (chipHovered ? 1.0F : 0.0F)) < 0.001F) {
                curChipHov = chipHovered ? 1.0F : 0.0F;
            }
            colorChipHoverAnim.put(colorSet, curChipHov);

            float hoverTimer = colorChipHoverTimer.getOrDefault(colorSet, 0.0F);
            if (chipHovered && colorSet.isCanToggleClient()) {
                hoverTimer += delta;
            } else {
                hoverTimer = 0.0F;
            }
            colorChipHoverTimer.put(colorSet, hoverTimer);

            boolean showHint = colorSet.isCanToggleClient() && hoverTimer >= 0.5F;
            float curHintAnim = colorHintAnim.getOrDefault(colorSet, 0.0F);
            curHintAnim = MathHelper.lerp(14.0F * delta, curHintAnim, showHint ? 1.0F : 0.0F);
            if (Math.abs(curHintAnim - (showHint ? 1.0F : 0.0F)) < 0.001F) {
                curHintAnim = showHint ? 1.0F : 0.0F;
            }
            colorHintAnim.put(colorSet, curHintAnim);

            if (curHintAnim > 0.001F && curHintAnim >= hintAnimVal) {
                hintSetting = colorSet;
                hintChipX = chipX;
                hintChipY = chipY;
                hintChipW = chipW;
                hintChipH = chipH;
                hintAnimVal = curHintAnim;
            }

            Render2D.rect(chipX, chipY, chipW, chipH, ColorMath.withAlpha(ColorMath.rgba(20, 24, 32, 255), alpha), 2.5F);
            Render2D.rect(chipX, chipY, chipW, chipH, ColorMath.withAlpha(colorSet.getColor(), alpha), 2.5F);
            int outlineCol = ColorMath.interpolate(ColorMath.rgba(255, 255, 255, 75), UiColorUtils.getAccent(), curChipHov);
            Render2D.outline(chipX, chipY, chipW, chipH, 0.6F + 0.4F * curChipHov, ColorMath.withAlpha(outlineCol, alpha), 2.5F);

            float curAnim = colorPickerAnim.getOrDefault(colorSet, 0.0F);

            if (curAnim > 0.001F) {
                float pickerH = 101.0F * curAnim;
                float pickerY = y + 15.5F;
                if (activeColorPicker == colorSet) {
                    activeColorPickerY = pickerY;
                }
                boolean pickerScissored = ScissorStackUtils.push(context, x - 2.0F, pickerY, w + 4.0F, pickerH);
                if (pickerScissored) {
                    float slideY = (1.0F - curAnim) * -8.0F;
                    renderInlineColorPicker(context, x, pickerY + slideY, w, 101.0F, colorSet, alpha * curAnim, mouseX, mouseY);
                    ScissorStackUtils.pop(context);
                }
            }

        } else if (s instanceof BindSetting bind) {
            int labelCol = ColorMath.withAlpha(UiColorUtils.getTextSoft(), alpha);
            Fonts.INTER_MEDIUM.draw(bind.getName(), x, y + (h - 6.5F) / 2.0F, 6.5F, labelCol);

            boolean isListening = (activeKeybind == bind);
            float dt = Math.min(0.05F, delta);

            float curActive = bindActiveAnim.getOrDefault(bind, 0.0F);
            curActive = MathHelper.lerp(14.0F * dt, curActive, isListening ? 1.0F : 0.0F);
            if (Math.abs(curActive - (isListening ? 1.0F : 0.0F)) < 0.001F) {
                curActive = isListening ? 1.0F : 0.0F;
            }
            bindActiveAnim.put(bind, curActive);

            String boundName = KeyHelper.getBindName(bind.getKey(), bind.getType());
            String listenText = "...";

            float boundW = Math.max(28.0F, Fonts.INTER_MEDIUM.getWidth(boundName, 6.5F) + 10.0F);
            float listenW = Math.max(28.0F, Fonts.INTER_MEDIUM.getWidth(listenText, 6.5F) + 10.0F);
            float chipW = MathHelper.lerp(curActive, boundW, listenW);
            float chipH = 12.0F;
            float chipX = x + w - chipW;
            float chipY = y + (h - chipH) / 2.0F;

            boolean chipHovered = mouseX >= chipX && mouseX <= chipX + chipW && mouseY >= chipY && mouseY <= chipY + chipH;
            float curHov = bindHoverAnim.getOrDefault(bind, 0.0F);
            curHov = MathHelper.lerp(14.0F * dt, curHov, chipHovered ? 1.0F : 0.0F);
            if (Math.abs(curHov - (chipHovered ? 1.0F : 0.0F)) < 0.001F) {
                curHov = chipHovered ? 1.0F : 0.0F;
            }
            bindHoverAnim.put(bind, curHov);

            float pulse = curActive > 0.01F ? (float) (0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 140.0)) * curActive : 0.0F;

            int inactiveBg = ColorMath.rgba(24, 30, 42, 255);
            int hoverBg = ColorMath.rgba(34, 42, 58, 255);
            int normalBg = ColorMath.interpolate(inactiveBg, hoverBg, curHov);
            int activeBg = ColorMath.withAlpha(UiColorUtils.getAccent(), 0.40F + 0.25F * pulse);
            int bg = ColorMath.interpolate(normalBg, activeBg, curActive);
            Render2D.rect(chipX, chipY, chipW, chipH, ColorMath.withAlpha(bg, alpha), 2.5F);

            int inactiveBorder = UiColorUtils.getCardBorder();
            int hoverBorder = ColorMath.interpolate(inactiveBorder, UiColorUtils.getAccent(), 0.5F);
            int normalBorder = ColorMath.interpolate(inactiveBorder, hoverBorder, curHov);
            int activeBorder = ColorMath.withAlpha(UiColorUtils.getAccent(), 0.75F + 0.25F * pulse);
            int border = ColorMath.interpolate(normalBorder, activeBorder, curActive);
            Render2D.outline(chipX, chipY, chipW, chipH, 0.6F, ColorMath.withAlpha(border, alpha), 2.5F);

            if (curActive < 0.999F) {
                float offAlpha = (1.0F - curActive) * alpha;
                float kw = Fonts.INTER_MEDIUM.getWidth(boundName, 6.5F);
                int textCol = ColorMath.interpolate(UiColorUtils.getTextSoft(), ColorMath.WHITE, curHov);
                Fonts.INTER_MEDIUM.draw(boundName, chipX + (chipW - kw) / 2.0F, chipY + (chipH - 6.5F) / 2.0F, 6.5F, ColorMath.withAlpha(textCol, offAlpha));
            }
            if (curActive > 0.001F) {
                float onAlpha = curActive * alpha;
                float kw = Fonts.INTER_MEDIUM.getWidth(listenText, 6.5F);
                Fonts.INTER_MEDIUM.draw(listenText, chipX + (chipW - kw) / 2.0F, chipY + (chipH - 6.5F) / 2.0F, 6.5F, ColorMath.withAlpha(ColorMath.WHITE, onAlpha));
            }

        } else if (s instanceof ButtonSetting button) {
            boolean btnHovered = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
            float dt = Math.min(0.05F, delta);
            float curHov = buttonHoverAnim.getOrDefault(button, 0.0F);
            curHov = MathHelper.lerp(14.0F * dt, curHov, btnHovered ? 1.0F : 0.0F);
            if (Math.abs(curHov - (btnHovered ? 1.0F : 0.0F)) < 0.001F) {
                curHov = btnHovered ? 1.0F : 0.0F;
            }
            buttonHoverAnim.put(button, curHov);

            float clickAnim = 0.0F;
            Long clickTime = buttonClickTimes.get(button);
            if (clickTime != null) {
                long elapsed = System.currentTimeMillis() - clickTime;
                if (elapsed < 220L) {
                    clickAnim = 1.0F - (float) elapsed / 220.0F;
                } else {
                    buttonClickTimes.remove(button);
                }
            }

            SettingControlRenderer.renderChip(context, x, y, w, h, button.getName(), alpha, false, curHov, clickAnim);

        } else if (s instanceof TextSetting textSet) {
            boolean isActive = (activeTextSetting == textSet);
            int labelCol = ColorMath.withAlpha(UiColorUtils.getTextSoft(), alpha);
            Fonts.INTER_MEDIUM.drawRaw(textSet.getName(), x, y + 1.5F, 6.5F, labelCol);

            float boxH = 13.0F;
            float boxY = y + 12.0F;
            boolean textHovered = mouseX >= x && mouseX <= x + w && mouseY >= boxY && mouseY <= boxY + boxH;
            float dt = Math.min(0.05F, delta);

            float curHov = textHoverAnim.getOrDefault(textSet, 0.0F);
            curHov = MathHelper.lerp(14.0F * dt, curHov, textHovered ? 1.0F : 0.0F);
            if (Math.abs(curHov - (textHovered ? 1.0F : 0.0F)) < 0.001F) {
                curHov = textHovered ? 1.0F : 0.0F;
            }
            textHoverAnim.put(textSet, curHov);

            float curFocus = textFocusAnim.getOrDefault(textSet, 0.0F);
            curFocus = MathHelper.lerp(14.0F * dt, curFocus, isActive ? 1.0F : 0.0F);
            if (Math.abs(curFocus - (isActive ? 1.0F : 0.0F)) < 0.001F) {
                curFocus = isActive ? 1.0F : 0.0F;
            }
            textFocusAnim.put(textSet, curFocus);

            int normalBg = ColorMath.interpolate(ColorMath.rgba(22, 28, 38, 255), ColorMath.rgba(28, 36, 48, 255), curHov);
            int deleteFlashBg = ColorMath.rgba(55, 25, 30, 255);
            int activeBg = ColorMath.interpolate(ColorMath.rgba(20, 26, 40, 255), deleteFlashBg, textDeleteAnim);
            int boxBg = ColorMath.interpolate(normalBg, activeBg, curFocus);
            Render2D.rect(x, boxY, w, boxH, ColorMath.withAlpha(boxBg, alpha), 3.0F);

            int normalBorder = ColorMath.interpolate(UiColorUtils.getCardBorder(), UiColorUtils.getAccent(), curHov * 0.5F);
            int activeBorder = ColorMath.interpolate(UiColorUtils.getAccent(), ColorMath.rgba(255, 100, 100, 255), textDeleteAnim);
            int borderCol = ColorMath.interpolate(normalBorder, activeBorder, curFocus);
            float borderWidth = 0.6F + curFocus * 0.3F;
            Render2D.outline(x, boxY, w, boxH, borderWidth, ColorMath.withAlpha(borderCol, alpha), 3.0F);

            if (curFocus > 0.01F) {
                float barH = (boxH - 5.0F) * curFocus;
                float barY = boxY + (boxH - barH) / 2.0F;
                Render2D.rect(x + 1.5F, barY, 1.5F, barH, ColorMath.withAlpha(activeBorder, alpha * curFocus), 0.75F);
            }

            String txt = textSet.getText();
            String rawText = txt != null ? txt : "";

            boolean isSpoilerConfigured = textSet.isSpoiler() && !rawText.isEmpty();
            float targetSpoiler = (!isSpoilerConfigured || textSet.isRevealed() || isActive) ? 1.0F : 0.0F;
            float curSpoiler = textSpoilerAnim.getOrDefault(textSet, targetSpoiler);
            curSpoiler = MathHelper.lerp(12.0F * dt, curSpoiler, targetSpoiler);
            if (Math.abs(curSpoiler - targetSpoiler) < 0.001F) {
                curSpoiler = targetSpoiler;
            }
            textSpoilerAnim.put(textSet, curSpoiler);

            float textStartX = x + 5.0F + curFocus * 2.0F;
            float textStartY = boxY + (boxH - 6.5F) / 2.0F;

            boolean clipText = ScissorStackUtils.push(context, x + 3.0F, boxY, w - 6.0F, boxH);

            if (rawText.isEmpty() && curFocus < 0.01F) {
                Fonts.INTER_REGULAR.drawRaw("Type text...", textStartX, textStartY, 6.5F, ColorMath.withAlpha(UiColorUtils.getTextMuted(), 0.6F * alpha));
            } else {
                float fullTextWidth = Fonts.INTER_MEDIUM.getWidthRaw(rawText, 6.5F);
                int safeCursor = Math.max(0, Math.min(rawText.length(), textCursorPos));
                String beforeCursor = rawText.substring(0, safeCursor);
                float targetCursorW = Fonts.INTER_MEDIUM.getWidthRaw(beforeCursor, 6.5F);

                float curCursorW = textCursorAnim.getOrDefault(textSet, targetCursorW);
                curCursorW = MathHelper.lerp(18.0F * dt, curCursorW, targetCursorW);
                if (Math.abs(curCursorW - targetCursorW) < 0.001F) {
                    curCursorW = targetCursorW;
                }
                textCursorAnim.put(textSet, curCursorW);

                float availableW = w - 14.0F;
                float curScroll = textScrollAnim.getOrDefault(textSet, 0.0F);
                float targetScroll = 0.0F;
                if (fullTextWidth > availableW && isActive) {
                    if (targetCursorW - curScroll > availableW - 4.0F) {
                        targetScroll = targetCursorW - availableW + 4.0F;
                    } else if (targetCursorW - curScroll < 4.0F) {
                        targetScroll = Math.max(0.0F, targetCursorW - 4.0F);
                    } else {
                        targetScroll = curScroll;
                    }
                    targetScroll = MathHelper.clamp(targetScroll, 0.0F, fullTextWidth - availableW + 4.0F);
                }
                curScroll = MathHelper.lerp(14.0F * dt, curScroll, targetScroll);
                if (Math.abs(curScroll - targetScroll) < 0.001F) {
                    curScroll = targetScroll;
                }
                textScrollAnim.put(textSet, curScroll);

                if (curSpoiler < 0.99F && !rawText.isEmpty()) {
                    int dotCount = Math.max(6, Math.min(rawText.length(), 12));
                    float dotSize = 3.2F;
                    float dotSpacing = 5.5F;
                    float dotY = boxY + (boxH - dotSize) / 2.0F;
                    float dotAlpha = (1.0F - curSpoiler) * alpha;
                    int dotCol = ColorMath.withAlpha(UiColorUtils.getTextMuted(), dotAlpha * 0.85F);
                    for (int i = 0; i < dotCount; i++) {
                        float dx = textStartX + i * dotSpacing - curScroll;
                        Render2D.rect(dx, dotY, dotSize, dotSize, dotCol, dotSize / 2.0F);
                    }
                }

                if (curSpoiler > 0.01F || rawText.isEmpty()) {
                    float realTextAlpha = curSpoiler * alpha;
                    if (rawText.isEmpty() && curFocus > 0.001F) {
                        Fonts.INTER_REGULAR.drawRaw("Type text...", textStartX - curScroll, textStartY, 6.5F, ColorMath.withAlpha(UiColorUtils.getTextMuted(), 0.6F * alpha * (1.0F - curFocus * 0.4F)));
                    } else if (!rawText.isEmpty()) {
                        float slideY = (1.0F - curSpoiler) * 1.5F;
                        int textColor = ColorMath.withAlpha(ColorMath.WHITE, realTextAlpha);
                        Fonts.INTER_MEDIUM.drawRaw(rawText, textStartX - curScroll, textStartY - slideY, 6.5F, textColor);
                    }
                }

                if (isActive && curFocus > 0.1F) {
                    float blinkAlpha = MathHelper.clamp((float) Math.sin(textBlinkTimer * Math.PI * 2.0) * 0.5F + 0.5F, 0.0F, 1.0F);
                    if (blinkAlpha > 0.05F) {
                        float cursorX = textStartX + curCursorW - curScroll + 0.5F;
                        Render2D.rect(cursorX, boxY + 2.5F, 0.8F, boxH - 5.0F, ColorMath.withAlpha(UiColorUtils.getAccent(), alpha * blinkAlpha * curFocus));
                    }
                }
            }

            if (clipText) {
                ScissorStackUtils.pop(context);
            }
        }
    }

    private void renderInlineColorPicker(DrawContext context, float px, float py, float pw, float ph,
                                         ColorSetting setting, float alpha, float mouseX, float mouseY) {
        if (setting.isRainbow()) {
            colorPickerHue = setting.getEffectiveHue();
            colorPickerSat = setting.getSaturation();
            colorPickerBri = setting.getBrightness();
        }
        float svH = 50.0F;
        int pureHue = ColorMath.fromHsb(colorPickerHue, 1.0F, 1.0F);

        int[] satColors = new int[]{
                ColorMath.withAlpha(ColorMath.WHITE, alpha),
                ColorMath.withAlpha(pureHue, alpha),
                ColorMath.withAlpha(pureHue, alpha),
                ColorMath.withAlpha(ColorMath.WHITE, alpha)
        };
        Render2D.gradientRect(px, py, pw, svH, satColors, 3.0F);

        int[] briColors = new int[]{
                ColorMath.rgba(0, 0, 0, 0),
                ColorMath.rgba(0, 0, 0, 0),
                ColorMath.withAlpha(ColorMath.BLACK, alpha),
                ColorMath.withAlpha(ColorMath.BLACK, alpha)
        };
        Render2D.gradientRect(px, py, pw, svH, briColors, 3.0F);
        Render2D.outline(px, py, pw, svH, 0.6F, ColorMath.withAlpha(UiColorUtils.getCardBorder(), alpha), 3.0F);

        float svKnobR = draggingColorSv ? 3.5F : 2.75F;
        float cursorX = px + svKnobR + colorPickerSat * (pw - svKnobR * 2.0F);
        float cursorY = py + svKnobR + (1.0F - colorPickerBri) * (svH - svKnobR * 2.0F);
        Render2D.rect(cursorX - svKnobR - 0.75F, cursorY - svKnobR - 0.75F, (svKnobR + 0.75F) * 2.0F, (svKnobR + 0.75F) * 2.0F, ColorMath.withAlpha(ColorMath.rgba(0, 0, 0, 160), alpha), svKnobR + 0.75F);
        Render2D.rect(cursorX - svKnobR, cursorY - svKnobR, svKnobR * 2.0F, svKnobR * 2.0F, ColorMath.withAlpha(ColorMath.WHITE, alpha), svKnobR);
        int currentRgb = ColorMath.fromHsb(colorPickerHue, colorPickerSat, colorPickerBri);
        Render2D.rect(cursorX - (svKnobR - 1.0F), cursorY - (svKnobR - 1.0F), (svKnobR - 1.0F) * 2.0F, (svKnobR - 1.0F) * 2.0F, ColorMath.withAlpha(currentRgb, alpha), svKnobR - 1.0F);

        float hueY = py + svH + 4.0F;
        float barH = 7.0F;
        int[] hueColors = new int[7];
        for (int i = 0; i < 7; i++) {
            hueColors[i] = ColorMath.withAlpha(ColorMath.fromHsb(i / 6.0F, 1.0F, 1.0F), alpha);
        }
        for (int i = 0; i < 6; i++) {
            float segX0 = px + (i * pw) / 6.0F;
            float segX1 = px + ((i + 1) * pw) / 6.0F;
            float drawX = (i == 0) ? segX0 : (segX0 - 0.75F);
            float drawW = (i == 5) ? (segX1 - drawX) : (segX1 - drawX + 0.75F);
            float tl = (i == 0) ? 2.0F : 0.0F;
            float bl = (i == 0) ? 2.0F : 0.0F;
            float tr = (i == 5) ? 2.0F : 0.0F;
            float br = (i == 5) ? 2.0F : 0.0F;
            Render2D.gradientRect(drawX, hueY, drawW, barH, new int[]{hueColors[i], hueColors[i + 1], hueColors[i + 1], hueColors[i]}, tl, tr, br, bl);
        }
        Render2D.outline(px, hueY, pw, barH, 0.6F, ColorMath.withAlpha(UiColorUtils.getCardBorder(), alpha), 2.0F);

        float hueKnobW = draggingColorHue ? 4.0F : 3.0F;
        float hueKnobX = px + hueKnobW / 2.0F + colorPickerHue * (pw - hueKnobW);
        Render2D.rect(hueKnobX - hueKnobW / 2.0F - 0.5F, hueY - 1.0F, hueKnobW + 1.0F, barH + 2.0F, ColorMath.withAlpha(ColorMath.rgba(0, 0, 0, 160), alpha), 1.5F);
        Render2D.rect(hueKnobX - hueKnobW / 2.0F, hueY - 0.5F, hueKnobW, barH + 1.0F, ColorMath.withAlpha(ColorMath.WHITE, alpha), 1.0F);

        float alphaY = hueY + barH + 3.0F;
        Render2D.rect(px, alphaY, pw, barH, ColorMath.withAlpha(ColorMath.rgba(20, 24, 32, 255), alpha), 2.0F);
        int cNoAlpha = ColorMath.fromHsb(colorPickerHue, colorPickerSat, colorPickerBri);
        int[] alphaColors = new int[]{
                ColorMath.withAlpha(cNoAlpha, 0.0F),
                ColorMath.withAlpha(cNoAlpha, alpha),
                ColorMath.withAlpha(cNoAlpha, alpha),
                ColorMath.withAlpha(cNoAlpha, 0.0F)
        };
        Render2D.gradientRect(px, alphaY, pw, barH, alphaColors, 2.0F);
        Render2D.outline(px, alphaY, pw, barH, 0.6F, ColorMath.withAlpha(UiColorUtils.getCardBorder(), alpha), 2.0F);

        float alphaKnobW = draggingColorAlpha ? 4.0F : 3.0F;
        float alphaKnobX = px + alphaKnobW / 2.0F + colorPickerAlpha * (pw - alphaKnobW);
        Render2D.rect(alphaKnobX - alphaKnobW / 2.0F - 0.5F, alphaY - 1.0F, alphaKnobW + 1.0F, barH + 2.0F, ColorMath.withAlpha(ColorMath.rgba(0, 0, 0, 160), alpha), 1.5F);
        Render2D.rect(alphaKnobX - alphaKnobW / 2.0F, alphaY - 0.5F, alphaKnobW, barH + 1.0F, ColorMath.withAlpha(ColorMath.WHITE, alpha), 1.0F);

        float rowY = alphaY + barH + 4.0F;
        float rowH = 12.0F;
        String hexText = String.format(Locale.US, "#%06X", cNoAlpha & 0xFFFFFF);
        float hexW = 46.0F;
        boolean hexHov = mouseX >= px && mouseX <= px + hexW && mouseY >= rowY && mouseY <= rowY + rowH;
        Render2D.rect(px, rowY, hexW, rowH, ColorMath.withAlpha(ColorMath.rgba(16, 21, 30, hexHov ? 245 : 210), alpha), 2.5F);
        Render2D.outline(px, rowY, hexW, rowH, 0.55F, ColorMath.withAlpha(hexHov ? UiColorUtils.getAccent() : UiColorUtils.getCardBorder(), alpha), 2.5F);
        float hexTw = Fonts.INTER_MEDIUM.getWidth(hexText, 5.2F);
        Fonts.INTER_MEDIUM.draw(hexText, px + (hexW - hexTw) / 2.0F, rowY + (rowH - 5.2F) / 2.0F, 5.2F, ColorMath.withAlpha(ColorMath.WHITE, alpha));

        int[] presets = getEffectivePresets(setting);
        float swatchSize = 9.0F;
        float swatchGap = 3.0F;
        float curSwatchX = px + pw - swatchSize;
        for (int i = presets.length - 1; i >= 0 && curSwatchX >= px + hexW + 4.0F; i--) {
            int pCol = presets[i];
            float sy = rowY + (rowH - swatchSize) / 2.0F;
            boolean swHov = mouseX >= curSwatchX && mouseX <= curSwatchX + swatchSize && mouseY >= sy && mouseY <= sy + swatchSize;
            Render2D.rect(curSwatchX, sy, swatchSize, swatchSize, ColorMath.withAlpha(pCol | 0xFF000000, alpha), 2.0F);
            Render2D.outline(curSwatchX, sy, swatchSize, swatchSize, swHov ? 0.85F : 0.5F,
                    ColorMath.withAlpha(swHov ? ColorMath.WHITE : ColorMath.rgba(255, 255, 255, 70), alpha), 2.0F);
            curSwatchX -= (swatchSize + swatchGap);
        }

        float rbY = rowY + rowH + 3.0F;
        float rbH = 10.5F;
        float rbW = 46.0F;
        float rbProg = colorRainbowAnim.getOrDefault(setting, setting.isRainbow() ? 1.0F : 0.0F);
        rbProg = MathHelper.lerp(0.18F, rbProg, setting.isRainbow() ? 1.0F : 0.0F);
        colorRainbowAnim.put(setting, rbProg);
        boolean rbHov = mouseX >= px && mouseX <= px + rbW && mouseY >= rbY && mouseY <= rbY + rbH;

        int rbBg = ColorMath.withAlpha(ColorMath.interpolate(ColorMath.rgba(16, 21, 30, rbHov ? 240 : 205), UiColorUtils.getAccent(), rbProg * 0.25F), alpha);
        Render2D.rect(px, rbY, rbW, rbH, rbBg, 2.5F);
        Render2D.outline(px, rbY, rbW, rbH, 0.55F, ColorMath.withAlpha(ColorMath.interpolate(UiColorUtils.getCardBorder(), UiColorUtils.getAccent(), Math.max(rbProg, rbHov ? 0.5F : 0.0F)), alpha), 2.5F);

        float dotR = 2.0F;
        int rbDotCol = setting.isRainbow() ? setting.getColorNoAlpha() : ColorMath.rgba(150, 160, 180, 180);
        Render2D.rect(px + 4.0F, rbY + (rbH - dotR * 2.0F) / 2.0F, dotR * 2.0F, dotR * 2.0F, ColorMath.withAlpha(rbDotCol, alpha), dotR);
        Fonts.INTER_MEDIUM.draw("Rainbow", px + 10.5F, rbY + (rbH - 5.0F) / 2.0F, 5.0F,
                ColorMath.withAlpha(ColorMath.interpolate(UiColorUtils.getTextSoft(), ColorMath.WHITE, Math.max(rbProg, rbHov ? 0.7F : 0.0F)), alpha));

        float actBtnW = 26.0F;
        float pasteX = px + pw - actBtnW;
        float copyX = pasteX - actBtnW - 3.0F;

        boolean copyHov = mouseX >= copyX && mouseX <= copyX + actBtnW && mouseY >= rbY && mouseY <= rbY + rbH;
        boolean pasteHov = mouseX >= pasteX && mouseX <= pasteX + actBtnW && mouseY >= rbY && mouseY <= rbY + rbH;
        float cHov = MathHelper.lerp(0.22F, colorCopyHoverAnim.getOrDefault(setting, 0.0F), copyHov ? 1.0F : 0.0F);
        float pHov = MathHelper.lerp(0.22F, colorPasteHoverAnim.getOrDefault(setting, 0.0F), pasteHov ? 1.0F : 0.0F);
        colorCopyHoverAnim.put(setting, cHov);
        colorPasteHoverAnim.put(setting, pHov);

        Render2D.rect(copyX, rbY, actBtnW, rbH, ColorMath.withAlpha(ColorMath.interpolate(ColorMath.rgba(16, 21, 30, 205), ColorMath.rgba(28, 36, 52, 240), cHov), alpha), 2.5F);
        Render2D.outline(copyX, rbY, actBtnW, rbH, 0.55F, ColorMath.withAlpha(ColorMath.interpolate(UiColorUtils.getCardBorder(), UiColorUtils.getAccent(), cHov * 0.65F), alpha), 2.5F);
        float copyTw = Fonts.INTER_MEDIUM.getWidth("Copy", 5.0F);
        Fonts.INTER_MEDIUM.draw("Copy", copyX + (actBtnW - copyTw) / 2.0F, rbY + (rbH - 5.0F) / 2.0F, 5.0F,
                ColorMath.withAlpha(ColorMath.interpolate(UiColorUtils.getTextSoft(), ColorMath.WHITE, cHov), alpha));

        Render2D.rect(pasteX, rbY, actBtnW, rbH, ColorMath.withAlpha(ColorMath.interpolate(ColorMath.rgba(16, 21, 30, 205), ColorMath.rgba(28, 36, 52, 240), pHov), alpha), 2.5F);
        Render2D.outline(pasteX, rbY, actBtnW, rbH, 0.55F, ColorMath.withAlpha(ColorMath.interpolate(UiColorUtils.getCardBorder(), UiColorUtils.getAccent(), pHov * 0.65F), alpha), 2.5F);
        float pasteTw = Fonts.INTER_MEDIUM.getWidth("Paste", 5.0F);
        Fonts.INTER_MEDIUM.draw("Paste", pasteX + (actBtnW - pasteTw) / 2.0F, rbY + (rbH - 5.0F) / 2.0F, 5.0F,
                ColorMath.withAlpha(ColorMath.interpolate(UiColorUtils.getTextSoft(), ColorMath.WHITE, pHov), alpha));
    }

    private int[] getEffectivePresets(ColorSetting setting) {
        if (setting.getPresets() != null && setting.getPresets().length > 0) {
            return setting.getPresets();
        }
        return new int[]{0xFFFFFFFF, 0xFF38BDF8, 0xFF818CF8, 0xFF34D399, 0xFFF472B6, 0xFFEF4444};
    }

    private void renderColorHint(DrawContext context, ColorSetting colorSet, float chipX, float chipY,
                                 float chipW, float chipH, float hintAnim, float alpha, float delta) {
        String hintText = colorSet.isClientColor() ? "CMB - Desync with theme" : "CMB - Sync with theme";
        float fontSize = 5.5F;
        float textWidth = Fonts.INTER_MEDIUM.getWidth(hintText, fontSize);
        float padH = 5.0F;
        float padV = 2.5F;
        float targetBoxW = textWidth + padH * 2.0F;
        float boxH = fontSize + padV * 2.0F;

        float dt = Math.min(0.05F, delta);
        float curBoxW = hintWidthAnim.getOrDefault(colorSet, targetBoxW);
        curBoxW = MathHelper.lerp(12.0F * dt, curBoxW, targetBoxW);
        if (Math.abs(curBoxW - targetBoxW) < 0.1F) curBoxW = targetBoxW;
        hintWidthAnim.put(colorSet, curBoxW);

        boolean lastClient = lastHintClientColor.getOrDefault(colorSet, colorSet.isClientColor());
        float curToggleAnim = hintToggleAnim.getOrDefault(colorSet, 0.0F);
        if (lastClient != colorSet.isClientColor()) {
            curToggleAnim = 1.0F;
            lastHintClientColor.put(colorSet, colorSet.isClientColor());
        }
        curToggleAnim = MathHelper.lerp(12.0F * dt, curToggleAnim, 0.0F);
        if (curToggleAnim < 0.001F) curToggleAnim = 0.0F;
        hintToggleAnim.put(colorSet, curToggleAnim);

        float easeHint = (float) EasingFunctions.cubicOut.ease(hintAnim);
        float hintCenterX = chipX + chipW / 2.0F;
        float hintX = hintCenterX - curBoxW / 2.0F;
        float hintY = chipY - boxH - 3.0F - (1.0F - easeHint) * 2.5F;

        if (hintY < 4.0F) {
            hintY = chipY + chipH + 3.0F + (1.0F - easeHint) * 2.5F;
        }

        hintX = GuiRenderUtils.clampScreenX(hintX, curBoxW);
        hintY = GuiRenderUtils.clampScreenY(hintY, boxH);

        float effAlpha = MathHelper.clamp(alpha * easeHint, 0.0F, 1.0F);
        if (effAlpha <= 0.001F) return;

        float scale = 0.92F + 0.08F * easeHint + 0.06F * curToggleAnim;
        float hx = hintX + curBoxW / 2.0F;
        float hy = hintY + boxH / 2.0F;

        context.getMatrices().pushMatrix();
        context.getMatrices().translate(hx, hy);
        context.getMatrices().scale(scale, scale);
        context.getMatrices().translate(-hx, -hy);

        int shadow = ColorMath.rgba(0, 0, 0, Math.round(110 * effAlpha));
        Render2D.shadow(hintX, hintY, curBoxW, boxH, 2.5F, 5.0F, shadow);

        int bg = ColorMath.withAlpha(ColorMath.rgba(14, 18, 26, 245), effAlpha);
        Render2D.rect(hintX, hintY, curBoxW, boxH, bg, 3.0F);

        int targetBorder = colorSet.isClientColor()
                ? ColorMath.rgba(45, 55, 75, 220)
                : UiColorUtils.getAccent();
        int border = ColorMath.withAlpha(targetBorder, effAlpha);
        Render2D.outline(hintX, hintY, curBoxW, boxH, 0.6F, border, 3.0F);

        int textCol = colorSet.isClientColor()
                ? ColorMath.withAlpha(ColorMath.rgba(180, 180, 190, 255), effAlpha)
                : ColorMath.withAlpha(UiColorUtils.getAccent(), effAlpha);

        float textX = hintX + (curBoxW - textWidth) / 2.0F;
        float textY = hintY + (boxH - fontSize) / 2.0F;
        Fonts.INTER_MEDIUM.draw(hintText, textX, textY, fontSize, textCol);

        context.getMatrices().popMatrix();
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!isOpen()) {
            return false;
        }

        if (activeKeybind instanceof BindSetting bind && button != 0) {
            bind.setKey(button);
            bind.setType(0);
            activeKeybind = null;
            return true;
        }

        if (!isMouseOver(mouseX, mouseY)) {
            close();
            return false;
        }

        if (mouseY <= y + HEADER_HEIGHT) {
            if (mouseX >= x + width - 18.0F && mouseX <= x + width - 4.0F) {
                close();
                return true;
            }
            return true;
        }

        float contentX = x + 8.0F;
        float contentY = y + HEADER_HEIGHT + PADDING_TOP;
        float contentW = width - 16.0F;
        float contentH = height - HEADER_HEIGHT - PADDING_TOP - PADDING_BOTTOM;

        if (scrollState.mouseClicked(mouseX, mouseY)) {
            return true;
        }

        float curY = contentY + scrollState.getScroll();
        for (Setting s : module.settings()) {
            float vis = visibilityAnim.getOrDefault(s, s.isVisible() ? 1.0F : 0.0F);
            if (vis < 0.5F) continue;
            float eased = (float) EasingFunctions.cubicOut.ease(vis);
            float baseH = getSettingHeight(s);
            float sh = baseH * eased;
            if (mouseY >= curY && mouseY <= curY + sh && mouseX >= contentX && mouseX <= contentX + contentW) {
                float bindShift = 2.5F * bindActiveAnim.getOrDefault(s, isSettingBindActive(s) ? 1.0F : 0.0F);
                handleSettingClick(s, contentX + bindShift, curY, contentW - bindShift, baseH, mouseX, mouseY, button);
                return true;
            }
            curY += sh + ITEM_SPACING * eased;
        }

        return true;
    }

    private boolean isSettingBindActive(Setting s) {
        if (s instanceof BooleanSetting b) {
            return b.getKey() != GLFW.GLFW_KEY_UNKNOWN && b.isValue();
        }
        if (s instanceof SliderSettings sl) {
            return sl.getKey() != GLFW.GLFW_KEY_UNKNOWN && sl.isBindActive();
        }
        if (s instanceof RangeSetting r) {
            return r.getKey() != GLFW.GLFW_KEY_UNKNOWN && r.isBindActive();
        }
        if (s instanceof SelectSetting sel) {
            return sel.getKey() != GLFW.GLFW_KEY_UNKNOWN && sel.isBindActive();
        }
        if (s instanceof MultiSelectSetting m) {
            return m.getKey() != GLFW.GLFW_KEY_UNKNOWN && m.isBindActive();
        }
        return false;
    }

    private void renderInlineBindBadge(DrawContext context, Setting setting, int key, int type, boolean active,
                                       float badgeX, float badgeY, float dt, float alpha) {
        boolean hasBind = key != GLFW.GLFW_KEY_UNKNOWN;
        if (hasBind) {
            lastBindText.put(setting, KeyHelper.getBindName(key, type));
        }
        float bAnim = bindBadgeAnim.getOrDefault(setting, hasBind ? 1.0F : 0.0F);
        bAnim = MathHelper.lerp(Math.min(1.0F, 14.0F * dt), bAnim, hasBind ? 1.0F : 0.0F);
        if (Math.abs(bAnim - (hasBind ? 1.0F : 0.0F)) < 0.002F) bAnim = hasBind ? 1.0F : 0.0F;
        bindBadgeAnim.put(setting, bAnim);

        if (bAnim <= 0.005F) return;

        float actAnim = bindActiveAnim.getOrDefault(setting, active ? 1.0F : 0.0F);
        actAnim = MathHelper.lerp(Math.min(1.0F, 14.0F * dt), actAnim, active ? 1.0F : 0.0F);
        if (Math.abs(actAnim - (active ? 1.0F : 0.0F)) < 0.002F) actAnim = active ? 1.0F : 0.0F;
        bindActiveAnim.put(setting, actAnim);

        String bindTxt = lastBindText.getOrDefault(setting, "");
        float btw = Fonts.INTER_MEDIUM.getWidth(bindTxt, 5.0F);
        float badgeW = btw + 7.5F;
        float badgeH = 8.5F;
        float bScale = 0.75F + 0.25F * bAnim;
        float bcx = badgeX + badgeW / 2.0F;
        float bcy = badgeY + badgeH / 2.0F;
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(bcx, bcy);
        context.getMatrices().scale(bScale, bScale);
        context.getMatrices().translate(-bcx, -bcy);

        int accent = UiColorUtils.getAccent();
        float bgAlpha = 0.16F + 0.30F * actAnim;
        float borderAlpha = 0.42F + 0.48F * actAnim;
        Render2D.rect(badgeX, badgeY, badgeW, badgeH, ColorMath.withAlpha(accent, bgAlpha * alpha * bAnim), 2.5F);
        Render2D.outline(badgeX, badgeY, badgeW, badgeH, 0.5F + 0.25F * actAnim, ColorMath.withAlpha(accent, borderAlpha * alpha * bAnim), 2.5F);

        int dotCol = ColorMath.interpolate(UiColorUtils.getTextMuted(), ColorMath.WHITE, actAnim);
        Render2D.rect(badgeX + 2.0F, badgeY + (badgeH - 2.0F) / 2.0F - 0.5F, 2.0F, 2.0F, ColorMath.withAlpha(dotCol, (0.55F + 0.45F * actAnim) * alpha * bAnim), 1.0F);

        Fonts.INTER_MEDIUM.draw(bindTxt, badgeX + 5.0F, badgeY + (badgeH - 5.0F) / 2.0F - 1.0F, 5.0F,
                ColorMath.withAlpha(ColorMath.interpolate(UiColorUtils.getTextSoft(), ColorMath.WHITE, 0.5F + 0.5F * actAnim), alpha * bAnim));
        context.getMatrices().popMatrix();
    }

    private void handleSettingClick(Setting s, float x, float y, float w, float h,
                                    double mouseX, double mouseY, int button) {
        if (s instanceof BooleanSetting bool) {
            if (button == 1 || button == 2) {
                ClickGui.INSTANCE.openKeyPopup(bool, mouseX, mouseY);
            } else if (button == 0) {
                bool.setValue(!bool.isValue());
            }
        } else if (s instanceof SliderSettings slider) {
            if (button == 1 || button == 2) {
                editingSlider = null;
                ClickGui.INSTANCE.openKeyPopup(slider, mouseX, mouseY);
            } else if (button == 0) {
                String valStr = slider.isInteger() ? String.valueOf(Math.round(slider.getValue())) : formatFloat(slider.getValue());
                float valW = Fonts.INTER_MEDIUM.getWidth(valStr, 6.0F);
                float boxW = Math.max(12.0F, valW + 6.0F);
                float boxH = 9.0F;
                float boxX = x + w - boxW;
                float boxY = y - 0.5F;
                if (mouseX >= boxX && mouseX <= boxX + boxW && mouseY >= boxY && mouseY <= boxY + boxH) {
                    editingSlider = slider;
                    sliderEditText = valStr;
                    activeSlider = null;
                } else {
                    editingSlider = null;
                    activeSlider = slider;
                    updateSliderValue(slider, x, w, mouseX);
                }
            }
        } else if (s instanceof RangeSetting range) {
            if (button == 1 || button == 2) {
                ClickGui.INSTANCE.openKeyPopup(range, mouseX, mouseY);
                return;
            }
            float sliderH = 9.0F;
            float sliderY = y + 11.0F;
            if (button == 0 && mouseY >= sliderY - 3.0F && mouseY <= sliderY + sliderH + 3.0F) {
                float minBound = range.getRangeMin();
                float maxBound = range.getRangeMax();
                float p1 = (maxBound > minBound) ? (range.getMin() - minBound) / (maxBound - minBound) : 0.0F;
                float p2 = (maxBound > minBound) ? (range.getMax() - minBound) / (maxBound - minBound) : 0.0F;
                float k1X = x + 1.5F + (w - 3.0F) * p1;
                float k2X = x + 1.5F + (w - 3.0F) * p2;
                activeRange = range;
                activeRangeKnob = RangeSetting.pickKnob(k1X, k2X, range.getMin(), range.getMax(), minBound, maxBound, mouseX);
                updateRangeValue(range, x, w, mouseX, activeRangeKnob);
            }
        } else if (s instanceof SelectSetting select) {
            float boxH = 13.0F;
            float boxY = y + 12.0F;
            if (mouseY <= boxY + boxH) {
                if (button == 1 || button == 2) {
                    ClickGui.INSTANCE.openKeyPopup(select, mouseX, mouseY);
                    return;
                }
                if (button != 0) {
                    return;
                }
                boolean nextState = !dropdownExpanded.getOrDefault(select, false);
                if (nextState) {
                    dropdownExpanded.clear();
                }
                dropdownExpanded.put(select, nextState);
            } else {
                float curDrop = dropdownAnim.getOrDefault(select, 0.0F);
                if (curDrop > 0.2F) {
                    float listTotalH = select.getList().size() * 13.0F + 1.0F;
                    float curExpandedH = listTotalH * curDrop;
                    float dropY = boxY + boxH + 2.5F;
                    if (mouseY >= dropY && mouseY <= dropY + curExpandedH) {
                        float slideY = (1.0F - curDrop) * -5.0F;
                        float optY = dropY + 1.0F + slideY;
                        for (String opt : select.getList()) {
                            if (mouseY >= optY && mouseY <= optY + 12.0F) {
                                select.setSelected(opt);
                                dropdownExpanded.put(select, false);
                                break;
                            }
                            optY += 13.0F;
                        }
                    }
                }
            }
        } else if (s instanceof MultiSelectSetting multi) {
            float boxH = 13.0F;
            float boxY = y + 12.0F;
            if (mouseY <= boxY + boxH) {
                if (button == 1 || button == 2) {
                    ClickGui.INSTANCE.openKeyPopup(multi, mouseX, mouseY);
                    return;
                }
                if (button != 0) {
                    return;
                }
                boolean nextState = !dropdownExpanded.getOrDefault(multi, false);
                if (nextState) {
                    dropdownExpanded.clear();
                }
                dropdownExpanded.put(multi, nextState);
            } else {
                float curDrop = dropdownAnim.getOrDefault(multi, 0.0F);
                if (curDrop > 0.2F) {
                    float headerExtra = 14.0F;
                    float listTotalH = headerExtra + multi.getList().size() * 13.0F + 1.0F;
                    float curExpandedH = listTotalH * curDrop;
                    float dropY = boxY + boxH + 2.5F;
                    if (mouseY >= dropY && mouseY <= dropY + curExpandedH) {
                        float slideY = (1.0F - curDrop) * -5.0F;
                        float btnY = dropY + 2.0F + slideY;
                        float btnH = 10.5F;
                        float halfW = (w - 6.0F) / 2.0F;
                        float allX = x + 2.0F;
                        float noneX = allX + halfW + 2.0F;
                        if (mouseY >= btnY && mouseY <= btnY + btnH) {
                            if (mouseX >= allX && mouseX <= allX + halfW) {
                                for (String opt : multi.getList()) {
                                    if (!multi.isSelected(opt)) {
                                        multi.toggle(opt);
                                    }
                                }
                                return;
                            } else if (mouseX >= noneX && mouseX <= noneX + halfW) {
                                for (String opt : new java.util.ArrayList<>(multi.getSelected())) {
                                    multi.toggle(opt);
                                }
                                return;
                            }
                        }
                        float optY = btnY + btnH + 2.0F;
                        for (String opt : multi.getList()) {
                            if (mouseY >= optY && mouseY <= optY + 12.0F) {
                                multi.toggle(opt);
                                break;
                            }
                            optY += 13.0F;
                        }
                    }
                }
            }
        } else if (s instanceof ColorSetting colorSet) {
            float chipW = 16.0F;
            float chipH = 9.0F;
            float headerH = 14.0F;
            float chipX = x + w - chipW;
            float chipY = y + (headerH - chipH) / 2.0F;
            boolean chipClicked = mouseX >= chipX - 2.0F && mouseX <= chipX + chipW + 2.0F &&
                                  mouseY >= chipY - 2.0F && mouseY <= chipY + chipH + 2.0F;

            if (button == 2) {
                if ((chipClicked || mouseY <= y + headerH || activeColorPicker == colorSet) && colorSet.isCanToggleClient()) {
                    colorSet.toggleClientColor();
                    if (colorSet.isClientColor() && activeColorPicker == colorSet) {
                        activeColorPicker = null;
                    }
                }
                return;
            }

            if (button == 0 || button == 1) {
                if (button == 1 && mouseY <= y + headerH) {
                    net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
                    if (mc != null && mc.keyboard != null) {
                        int col = colorSet.getColorNoAlpha();
                        mc.keyboard.setClipboard(String.format(Locale.US, "#%06X", col & 0xFFFFFF));
                        if (ezdlc.screens.hud.Notifications.getInstance() != null) {
                            ezdlc.screens.hud.Notifications.getInstance().addNotification("Copied HEX color!", 1200, col | 0xFF000000);
                        }
                    }
                } else if (button == 0 && mouseY <= y + headerH) {
                    if (activeColorPicker == colorSet) {
                        activeColorPicker = null;
                    } else if (!colorSet.isClientColor()) {
                        dropdownExpanded.clear();
                        activeColorPicker = colorSet;
                        colorPickerHue = colorSet.getHue();
                        colorPickerSat = colorSet.getSaturation();
                        colorPickerBri = colorSet.getBrightness();
                        colorPickerAlpha = colorSet.getAlpha();
                    }
                } else if (activeColorPicker == colorSet && mouseY >= y + 15.5F) {
                    float curAnim = colorPickerAnim.getOrDefault(colorSet, 0.0F);
                    if (curAnim > 0.3F) {
                        activeColorPickerY = y + 15.5F;
                        handleColorPickerClick(colorSet, x, y + 15.5F, w, mouseX, mouseY, button);
                    }
                }
            }
        } else if (s instanceof BindSetting bind) {
            if (button == 1) {
                bind.setKey(GLFW.GLFW_KEY_UNKNOWN);
                bind.setType(1);
                activeKeybind = null;
            } else {
                activeKeybind = (activeKeybind == bind) ? null : bind;
            }
        } else if (s instanceof ButtonSetting btn) {
            if (button == 0) {
                buttonClickTimes.put(btn, System.currentTimeMillis());
                if (btn.getRunnable() != null) {
                    btn.getRunnable().run();
                }
            }
        } else if (s instanceof TextSetting textSet) {
            float boxH = 13.0F;
            float boxY = y + 12.0F;
            if (mouseY >= boxY && mouseY <= boxY + boxH) {
                if (textSet.isSpoiler()) {
                    textSet.setRevealed(true);
                }
                if (activeTextSetting == textSet) {
                    activeTextSetting = null;
                } else {
                    activeTextSetting = textSet;
                    activeKeybind = null;
                    activeSlider = null;
                    activeRange = null;
                    dropdownExpanded.clear();
                    String val = textSet.getText();
                    String rawVal = val != null ? val : "";
                    float startX = x + 7.0F;
                    float curScroll = textScrollAnim.getOrDefault(textSet, 0.0F);
                    float relX = (float) mouseX - (startX - curScroll);
                    if (relX <= 0 || rawVal.isEmpty()) {
                        textCursorPos = 0;
                    } else {
                        int bestPos = rawVal.length();
                        float lastW = 0.0F;
                        for (int i = 0; i < rawVal.length(); i++) {
                            float curW = Fonts.INTER_MEDIUM.getWidthRaw(rawVal.substring(0, i + 1), 6.5F);
                            if (relX < (lastW + curW) / 2.0F) {
                                bestPos = i;
                                break;
                            }
                            lastW = curW;
                        }
                        textCursorPos = bestPos;
                    }
                    textBlinkTimer = 0.0F;
                }
            }
        }
    }

    private void updateSliderValue(SliderSettings slider, float x, float w, double mouseX) {
        float min = slider.getMin();
        float max = slider.getMax();
        float prog = MathHelper.clamp((float) (mouseX - x) / w, 0.0F, 1.0F);
        float val = min + prog * (max - min);
        if (slider.isInteger()) {
            val = Math.round(val);
        } else {
            val = Math.round(val * 100.0F) / 100.0F;
        }
        slider.setValue(val);
    }

    private void updateRangeValue(RangeSetting range, float x, float w, double mouseX, int knob) {
        float minBound = range.getRangeMin();
        float maxBound = range.getRangeMax();
        float prog = MathHelper.clamp((float) (mouseX - x) / w, 0.0F, 1.0F);
        float val = minBound + prog * (maxBound - minBound);
        if (range.isInteger()) {
            val = Math.round(val);
        } else {
            val = Math.round(val * 100.0F) / 100.0F;
        }
        if (knob == 1) {
            range.setMin(Math.min(val, range.getMax()));
        } else {
            range.setMax(Math.max(val, range.getMin()));
        }
    }

    private void handleColorPickerClick(ColorSetting setting, float px, float py, float pw,
                                        double mouseX, double mouseY, int button) {
        float svH = 50.0F;
        float hueY = py + svH + 4.0F;
        float barH = 7.0F;
        float alphaY = hueY + barH + 3.0F;
        float rowY = alphaY + barH + 4.0F;
        float rowH = 12.0F;

        if (button == 0 && mouseY >= py && mouseY <= py + svH) {
            draggingColorSv = true;
            float svKnobR = 2.75F;
            colorPickerSat = MathHelper.clamp((float) (mouseX - (px + svKnobR)) / (pw - svKnobR * 2.0F), 0.0F, 1.0F);
            colorPickerBri = 1.0F - MathHelper.clamp((float) (mouseY - (py + svKnobR)) / (svH - svKnobR * 2.0F), 0.0F, 1.0F);
            applyColor(setting);
        } else if (button == 0 && mouseY >= hueY - 1.0F && mouseY <= hueY + barH + 1.0F) {
            draggingColorHue = true;
            float hueKnobW = 3.0F;
            colorPickerHue = MathHelper.clamp((float) (mouseX - (px + hueKnobW / 2.0F)) / (pw - hueKnobW), 0.0F, 1.0F);
            applyColor(setting);
        } else if (button == 0 && mouseY >= alphaY - 1.0F && mouseY <= alphaY + barH + 1.0F) {
            draggingColorAlpha = true;
            float alphaKnobW = 3.0F;
            colorPickerAlpha = MathHelper.clamp((float) (mouseX - (px + alphaKnobW / 2.0F)) / (pw - alphaKnobW), 0.0F, 1.0F);
            applyColor(setting);
        } else if (mouseY >= rowY && mouseY <= rowY + rowH) {
            float hexW = 46.0F;
            if (mouseX >= px && mouseX <= px + hexW) {
                net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
                if (button == 0 && mc != null && mc.keyboard != null) {
                    int rgb = ColorMath.fromHsb(colorPickerHue, colorPickerSat, colorPickerBri);
                    mc.keyboard.setClipboard(String.format(Locale.US, "#%06X", rgb & 0xFFFFFF));
                    if (ezdlc.screens.hud.Notifications.getInstance() != null) {
                        ezdlc.screens.hud.Notifications.getInstance().addNotification("Copied HEX color!", 1200, rgb | 0xFF000000);
                    }
                } else if (button == 1 && mc != null && mc.keyboard != null) {
                    String clip = mc.keyboard.getClipboard();
                    if (clip != null) {
                        String cleaned = clip.trim().replace("#", "");
                        if (cleaned.length() == 6 || cleaned.length() == 8) {
                            try {
                                int parsed = (int) Long.parseLong(cleaned, 16);
                                if (cleaned.length() == 6) {
                                    parsed |= 0xFF000000;
                                }
                                setting.setClientColor(false);
                                setting.setColor(parsed);
                                colorPickerHue = setting.getHue();
                                colorPickerSat = setting.getSaturation();
                                colorPickerBri = setting.getBrightness();
                                colorPickerAlpha = setting.getAlpha();
                            } catch (NumberFormatException ignored) {
                            }
                        }
                    }
                }
                return;
            }
            if (button == 0) {
                int[] presets = getEffectivePresets(setting);
                float swatchSize = 9.0F;
                float swatchGap = 3.0F;
                float curSwatchX = px + pw - swatchSize;
                for (int i = presets.length - 1; i >= 0 && curSwatchX >= px + hexW + 4.0F; i--) {
                    float sy = rowY + (rowH - swatchSize) / 2.0F;
                    if (mouseX >= curSwatchX && mouseX <= curSwatchX + swatchSize && mouseY >= sy && mouseY <= sy + swatchSize) {
                        setting.setClientColor(false);
                        setting.setRainbow(false);
                        setting.setColor(presets[i] | 0xFF000000);
                        colorPickerHue = setting.getHue();
                        colorPickerSat = setting.getSaturation();
                        colorPickerBri = setting.getBrightness();
                        colorPickerAlpha = setting.getAlpha();
                        return;
                    }
                    curSwatchX -= (swatchSize + swatchGap);
                }
            }
        } else if (mouseY >= rowY + rowH + 3.0F && mouseY <= rowY + rowH + 13.5F && button == 0) {
            float rbW = 46.0F;
            float actBtnW = 26.0F;
            float pasteX = px + pw - actBtnW;
            float copyX = pasteX - actBtnW - 3.0F;
            net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
            if (mouseX >= px && mouseX <= px + rbW) {
                setting.setClientColor(false);
                setting.toggleRainbow();
                colorPickerHue = setting.getEffectiveHue();
                colorPickerSat = setting.getSaturation();
                colorPickerBri = setting.getBrightness();
            } else if (mouseX >= copyX && mouseX <= copyX + actBtnW && mc != null && mc.keyboard != null) {
                int rgb = ColorMath.fromHsb(colorPickerHue, colorPickerSat, colorPickerBri);
                mc.keyboard.setClipboard(String.format(Locale.US, "#%06X", rgb & 0xFFFFFF));
                if (ezdlc.screens.hud.Notifications.getInstance() != null) {
                    ezdlc.screens.hud.Notifications.getInstance().addNotification("Copied HEX color!", 1200, rgb | 0xFF000000);
                }
            } else if (mouseX >= pasteX && mouseX <= pasteX + actBtnW && mc != null && mc.keyboard != null) {
                String clip = mc.keyboard.getClipboard();
                if (clip != null) {
                    String cleaned = clip.trim().replace("#", "");
                    if (cleaned.length() == 6 || cleaned.length() == 8) {
                        try {
                            int parsed = (int) Long.parseLong(cleaned, 16);
                            if (cleaned.length() == 6) {
                                parsed |= 0xFF000000;
                            }
                            setting.setClientColor(false);
                            setting.setRainbow(false);
                            setting.setColor(parsed);
                            colorPickerHue = setting.getHue();
                            colorPickerSat = setting.getSaturation();
                            colorPickerBri = setting.getBrightness();
                            colorPickerAlpha = setting.getAlpha();
                        } catch (NumberFormatException ignored) {
                        }
                    }
                }
            }
        }
    }

    private void applyColor(ColorSetting setting) {
        setting.setClientColor(false);
        setting.setRainbow(false);
        setting.setHue(colorPickerHue);
        setting.setSaturation(colorPickerSat);
        setting.setBrightness(colorPickerBri);
        setting.setAlpha(colorPickerAlpha);
    }

    public boolean mouseDragged(double mouseX, double mouseY, int button) {
        if (!isOpen()) {
            return false;
        }

        if (scrollState.mouseDragged(mouseX, mouseY)) {
            return true;
        }

        if (activeSlider instanceof SliderSettings slider) {
            float bindShift = 2.5F * bindActiveAnim.getOrDefault(slider, isSettingBindActive(slider) ? 1.0F : 0.0F);
            float contentX = x + 8.0F + bindShift;
            float contentW = width - 16.0F - bindShift;
            updateSliderValue(slider, contentX, contentW, mouseX);
            return true;
        }

        if (activeRange instanceof RangeSetting range) {
            float bindShift = 2.5F * bindActiveAnim.getOrDefault(range, isSettingBindActive(range) ? 1.0F : 0.0F);
            float contentX = x + 8.0F + bindShift;
            float contentW = width - 16.0F - bindShift;
            updateRangeValue(range, contentX, contentW, mouseX, activeRangeKnob);
            return true;
        }

        if (activeColorPicker instanceof ColorSetting colorSet) {
            float contentX = x + 8.0F;
            float contentW = width - 16.0F;
            float py = activeColorPickerY;
            float svH = 50.0F;
            float hueY = py + svH + 4.0F;
            float barH = 7.0F;
            float alphaY = hueY + barH + 3.0F;

            if (draggingColorSv) {
                float svKnobR = 2.75F;
                colorPickerSat = MathHelper.clamp((float) (mouseX - (contentX + svKnobR)) / (contentW - svKnobR * 2.0F), 0.0F, 1.0F);
                colorPickerBri = 1.0F - MathHelper.clamp((float) (mouseY - (py + svKnobR)) / (svH - svKnobR * 2.0F), 0.0F, 1.0F);
                applyColor(colorSet);
                return true;
            } else if (draggingColorHue) {
                float hueKnobW = 3.0F;
                colorPickerHue = MathHelper.clamp((float) (mouseX - (contentX + hueKnobW / 2.0F)) / (contentW - hueKnobW), 0.0F, 1.0F);
                applyColor(colorSet);
                return true;
            } else if (draggingColorAlpha) {
                float alphaKnobW = 3.0F;
                colorPickerAlpha = MathHelper.clamp((float) (mouseX - (contentX + alphaKnobW / 2.0F)) / (contentW - alphaKnobW), 0.0F, 1.0F);
                applyColor(colorSet);
                return true;
            }
        }

        return false;
    }

    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        scrollState.mouseReleased();
        activeSlider = null;
        activeRange = null;
        activeRangeKnob = 0;
        draggingColorSv = false;
        draggingColorHue = false;
        draggingColorAlpha = false;
        return false;
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (!isOpen()) {
            return false;
        }
        if (mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height) {
            scrollState.scroll(verticalAmount);
            return true;
        }
        return false;
    }

    public boolean keyPressed(KeyInput input) {
        if (!isOpen()) {
            return false;
        }

        if (editingSlider != null) {
            int key = input.key();
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                editingSlider = null;
                return true;
            }
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                commitSliderEdit();
                return true;
            }
            if (key == GLFW.GLFW_KEY_BACKSPACE) {
                if (!sliderEditText.isEmpty()) {
                    sliderEditText = sliderEditText.substring(0, sliderEditText.length() - 1);
                }
                return true;
            }
            return true;
        }

        if (activeKeybind instanceof BindSetting bind) {
            int key = input.key();
            if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE) {
                bind.setKey(GLFW.GLFW_KEY_UNKNOWN);
                bind.setType(1);
            } else {
                bind.setKey(key);
                bind.setType(1);
            }
            activeKeybind = null;
            return true;
        }

        if (activeTextSetting instanceof TextSetting textSet) {
            int key = input.key();
            String current = textSet.getText() != null ? textSet.getText() : "";

            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER || key == GLFW.GLFW_KEY_ESCAPE) {
                activeTextSetting = null;
                return true;
            }

            if (key == GLFW.GLFW_KEY_BACKSPACE) {
                if (!current.isEmpty() && textCursorPos > 0) {
                    int pos = Math.min(textCursorPos, current.length());
                    String updated = current.substring(0, pos - 1) + current.substring(pos);
                    textCursorPos = Math.max(0, pos - 1);
                    textSet.setText(updated);
                    textDeleteAnim = 1.0F;
                    textBlinkTimer = 0.0F;
                }
                return true;
            }

            if (key == GLFW.GLFW_KEY_DELETE) {
                if (textCursorPos < current.length()) {
                    String updated = current.substring(0, textCursorPos) + current.substring(textCursorPos + 1);
                    textSet.setText(updated);
                    textDeleteAnim = 1.0F;
                    textBlinkTimer = 0.0F;
                }
                return true;
            }

            if (key == GLFW.GLFW_KEY_LEFT) {
                textCursorPos = Math.max(0, textCursorPos - 1);
                textBlinkTimer = 0.0F;
                return true;
            }

            if (key == GLFW.GLFW_KEY_RIGHT) {
                textCursorPos = Math.min(current.length(), textCursorPos + 1);
                textBlinkTimer = 0.0F;
                return true;
            }

            if (key == GLFW.GLFW_KEY_HOME) {
                textCursorPos = 0;
                textBlinkTimer = 0.0F;
                return true;
            }

            if (key == GLFW.GLFW_KEY_END) {
                textCursorPos = current.length();
                textBlinkTimer = 0.0F;
                return true;
            }

            long window = net.minecraft.client.MinecraftClient.getInstance().getWindow().getHandle();
            boolean isCtrl = GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS ||
                             GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_CONTROL) == GLFW.GLFW_PRESS;

            if (isCtrl && key == GLFW.GLFW_KEY_V) {
                String clip = GLFW.glfwGetClipboardString(window);
                if (clip != null && !clip.isEmpty()) {
                    clip = clip.replaceAll("[\r\n\t]", "");
                    int max = textSet.getMax() > 0 ? textSet.getMax() : Integer.MAX_VALUE;
                    int available = max - current.length();
                    if (available > 0) {
                        if (clip.length() > available) clip = clip.substring(0, available);
                        int pos = Math.min(textCursorPos, current.length());
                        String updated = current.substring(0, pos) + clip + current.substring(pos);
                        textCursorPos = pos + clip.length();
                        textSet.setText(updated);
                        textTypeAnim = 1.0F;
                        textBlinkTimer = 0.0F;
                    }
                }
                return true;
            }

            if (isCtrl && key == GLFW.GLFW_KEY_C) {
                GLFW.glfwSetClipboardString(window, current);
                return true;
            }
        }

        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }

        return false;
    }

    private void commitSliderEdit() {
        if (editingSlider == null) return;
        try {
            float parsed = Float.parseFloat(sliderEditText.replace(',', '.'));
            float clamped = MathHelper.clamp(parsed, editingSlider.getMin(), editingSlider.getMax());
            if (editingSlider.isInteger()) {
                clamped = Math.round(clamped);
            } else {
                clamped = Math.round(clamped * 100.0F) / 100.0F;
            }
            editingSlider.setValue(clamped);
        } catch (NumberFormatException ignored) {
        }
        editingSlider = null;
    }

    public boolean charTyped(CharInput input) {
        if (!isOpen()) {
            return false;
        }

        if (editingSlider != null) {
            int codePoint = input.codepoint();
            char ch = (char) codePoint;
            if (Character.isDigit(ch)
                    || (ch == '.' && !editingSlider.isInteger() && !sliderEditText.contains("."))
                    || (ch == '-' && sliderEditText.isEmpty() && editingSlider.getMin() < 0.0F)) {
                if (sliderEditText.length() < 10) {
                    sliderEditText += ch;
                }
            }
            return true;
        }

        if (activeTextSetting == null) {
            return false;
        }

        if (activeTextSetting instanceof TextSetting textSet) {
            int codePoint = input.codepoint();
            if (Character.isISOControl(codePoint)) {
                return false;
            }
            String chr = Character.toString(codePoint);
            String current = textSet.getText() != null ? textSet.getText() : "";
            int max = textSet.getMax() > 0 ? textSet.getMax() : Integer.MAX_VALUE;
            if (current.length() < max) {
                int pos = Math.min(textCursorPos, current.length());
                String updated = current.substring(0, pos) + chr + current.substring(pos);
                textCursorPos = pos + chr.length();
                textSet.setText(updated);
                textTypeAnim = 1.0F;
                textBlinkTimer = 0.0F;
                return true;
            }
        }

        return false;
    }

    private static String getKeyName(int key) {
        if (key == -1) return "None";
        try {
            return InputUtil.Type.KEYSYM.createFromCode(key).getLocalizedText().getString();
        } catch (Exception e) {
            String name = GLFW.glfwGetKeyName(key, 0);
            return name != null ? name.toUpperCase() : "Key " + key;
        }
    }
}

