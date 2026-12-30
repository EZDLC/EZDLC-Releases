package ezdlc.screens.clickgui;

import ezdlc.screens.clickgui.newgui.Theme;
import ezdlc.screens.clickgui.newgui.ThemeManager;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.awt.Color;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class ThemeEditor {

    private static final int COLS = 4;
    private static final float CARD_GAP = 6.0F;
    private static final float CARD_H = 38.0F;

    private static final int DRAG_NONE = -1;
    private static final int DRAG_SPEED = 0;
    private static final int DRAG_SAT = 1;
    private static final int DRAG_R = 2;
    private static final int DRAG_G = 3;
    private static final int DRAG_B = 4;
    private static final int DRAG_PALETTE = 5;
    private static final int DRAG_HUE = 6;
    private static final int DRAG_GRAD_SPEED = 7;

    private int draggingSlider = DRAG_NONE;
    private float sliderTrackX;
    private float sliderTrackW;

    private int activeCustomTab = 0;

    private final UiAnimationState scrollState = new UiAnimationState().setAutoHide(true);
    private final AnimationTimeline openAnim = new AnimationTimeline();
    private final Map<Integer, Float> cardHover = new HashMap<>();
    private final Map<Integer, Float> cardSelectAnim = new HashMap<>();
    private final Map<String, Float> sliderVisualFrac = new HashMap<>();
    private final Map<String, Float> sliderHoverAnim = new HashMap<>();
    private final Map<String, Float> sliderChangeAnim = new HashMap<>();
    private final Map<String, String> sliderLastText = new HashMap<>();
    private float currentMouseX = -9999.0F;
    private float currentMouseY = -9999.0F;
    private float currentDt = 0.016F;

    private float rainbowToggleHoverAnim = 0.0F;
    private float gradToggleHoverAnim = 0.0F;
    private float tab1HoverAnim = 0.0F;
    private float tab2HoverAnim = 0.0F;

    private float tab1Hue = 0.58F, tab1Sat = 1.0F, tab1Bri = 0.90F;
    private float tab2Hue = 0.52F, tab2Sat = 1.0F, tab2Bri = 0.92F;
    private boolean hsbInitialized = false;

    private boolean hexFocused = false;
    private String hexText = "";
    private float hexHoverAnim = 0.0F;
    private float hexFocusAnim = 0.0F;
    private float hexBlinkTime = 0.0F;
    private float hexTypeAnim = 0.0F;
    private final TextInputAnimator hexInputAnim = new TextInputAnimator();

    private long lastTime = System.currentTimeMillis();

    private float presetsStartY;
    private float rainbowToggleX, rainbowToggleY, rainbowToggleW, rainbowToggleH;
    private float speedSliderX, speedSliderY, speedSliderW, speedSliderH;
    private float satSliderX, satSliderY, satSliderW, satSliderH;
    private float gradToggleX, gradToggleY, gradToggleW, gradToggleH;
    private float tab1X, tab1Y, tab1W, tab1H;
    private float tab2X, tab2Y, tab2W, tab2H;
    private float paletteX, paletteY, paletteW, paletteH;
    private float hueBarX, hueBarY, hueBarW, hueBarH;
    private float rSliderX, rSliderY, rSliderW, rSliderH;
    private float gSliderX, gSliderY, gSliderW, gSliderH;
    private float bSliderX, bSliderY, bSliderW, bSliderH;
    private float swatchX, swatchY, swatchW, swatchH;
    private float hexX, hexY, hexW, hexH;
    private float gradSpeedX, gradSpeedY, gradSpeedW, gradSpeedH;
    private float totalCalculatedHeight;

    public void open() {
        this.scrollState.setScroll(0.0F);
        this.hexFocused = false;
        this.activeCustomTab = 0;
        this.draggingSlider = DRAG_NONE;
        syncHsbFromRgb(0);
        syncHsbFromRgb(1);
        this.hsbInitialized = true;
        this.openAnim.setValue(0.0);
        this.openAnim.animate(1.0, 0.40, EasingFunctions.expoOut);
    }

    private float getDeltaTime() {
        long now = System.currentTimeMillis();
        float dt = Math.min((now - lastTime) / 1000.0F, 0.1F);
        lastTime = now;
        return dt;
    }

    private void computeLayout(float x, float y, float width, float scroll, float slideY, int presetCount) {
        float curY = y + scroll;
        curY += 22.0F;

        int rows = (presetCount + COLS - 1) / COLS;
        presetsStartY = curY;
        curY += rows * (CARD_H + CARD_GAP) + 6.0F;

        curY += 8.0F;
        curY += 14.0F;

        rainbowToggleX = x;
        rainbowToggleY = curY;
        rainbowToggleW = 120.0F;
        rainbowToggleH = 30.0F;

        float rightSlidersX = x + rainbowToggleW + 14.0F;
        float rightSlidersW = width - rainbowToggleW - 14.0F;

        speedSliderX = rightSlidersX;
        speedSliderY = curY;
        speedSliderW = rightSlidersW;
        speedSliderH = 13.0F;

        satSliderX = rightSlidersX;
        satSliderY = curY + 16.0F;
        satSliderW = rightSlidersW;
        satSliderH = 13.0F;

        curY += rainbowToggleH + 10.0F;
        curY += 8.0F;

        float customTitleY = curY + slideY;
        gradToggleW = 68.0F;
        gradToggleH = 16.0F;
        gradToggleX = x + width - gradToggleW;
        gradToggleY = customTitleY - 1.0F;

        curY += 18.0F;

        float tabsY = curY + slideY;
        float tabW = 74.0F;
        float tabH = 18.0F;

        tab1X = x;
        tab1Y = tabsY;
        tab1W = tabW;
        tab1H = tabH;

        tab2X = x + tabW + 6.0F;
        tab2Y = tabsY;
        tab2W = tabW;
        tab2H = tabH;

        curY += tabH + 8.0F;

        float pickerRowY = curY + slideY;
        paletteX = x;
        paletteY = pickerRowY;
        paletteW = 124.0F;
        paletteH = 72.0F;

        hueBarX = paletteX + paletteW + 6.0F;
        hueBarY = pickerRowY;
        hueBarW = 12.0F;
        hueBarH = 72.0F;

        float rightColX = hueBarX + hueBarW + 14.0F;
        float rightColW = (x + width) - rightColX;

        rSliderX = rightColX;
        rSliderY = pickerRowY;
        rSliderW = rightColW;
        rSliderH = 22.0F;

        gSliderX = rightColX;
        gSliderY = pickerRowY + 25.0F;
        gSliderW = rightColW;
        gSliderH = 22.0F;

        bSliderX = rightColX;
        bSliderY = pickerRowY + 50.0F;
        bSliderW = rightColW;
        bSliderH = 22.0F;

        curY += 72.0F + 10.0F;

        float bottomRowY = curY + slideY;
        swatchX = x;
        swatchY = bottomRowY;
        swatchW = 44.0F;
        swatchH = 18.0F;

        hexX = swatchX + swatchW + 8.0F;
        hexY = bottomRowY;
        hexW = 100.0F;
        hexH = 18.0F;

        gradSpeedX = hexX + hexW + 16.0F;
        gradSpeedY = bottomRowY + 2.0F;
        gradSpeedW = (x + width) - gradSpeedX;
        gradSpeedH = 14.0F;

        curY += 18.0F + 14.0F;

        totalCalculatedHeight = curY - (y + scroll);
    }

    private float[] getCardBounds(float x, float w, int index) {
        int col = index % COLS;
        int row = index / COLS;
        float cardW = (w - CARD_GAP * (COLS - 1)) / COLS;
        float cx = x + col * (cardW + CARD_GAP);
        float cy = presetsStartY + row * (CARD_H + CARD_GAP);
        return new float[]{cx, cy, cardW, CARD_H};
    }

    private void syncHsbFromRgb(int tab) {
        ThemeManager tm = ThemeManager.get();
        float r = (tab == 0) ? tm.getCustomR() : tm.getCustomR2();
        float g = (tab == 0) ? tm.getCustomG() : tm.getCustomG2();
        float b = (tab == 0) ? tm.getCustomB() : tm.getCustomB2();
        float[] hsb = Color.RGBtoHSB(Math.round(r), Math.round(g), Math.round(b), null);
        if (tab == 0) {
            if (hsb[1] > 0.001F || hsb[2] > 0.001F) tab1Hue = hsb[0];
            tab1Sat = hsb[1];
            tab1Bri = hsb[2];
        } else {
            if (hsb[1] > 0.001F || hsb[2] > 0.001F) tab2Hue = hsb[0];
            tab2Sat = hsb[1];
            tab2Bri = hsb[2];
        }
    }

    private void updateColorFromHsb(int tab) {
        float h = (tab == 0) ? tab1Hue : tab2Hue;
        float s = (tab == 0) ? tab1Sat : tab2Sat;
        float b = (tab == 0) ? tab1Bri : tab2Bri;
        int rgb = Color.HSBtoRGB(h, s, b);
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int bl = rgb & 0xFF;
        ThemeManager tm = ThemeManager.get();
        if (tab == 0) {
            tm.setCustom(r, g, bl, tm.getCustomR2(), tm.getCustomG2(), tm.getCustomB2(), tm.isCustomGradient());
        } else {
            tm.setCustom(tm.getCustomR(), tm.getCustomG(), tm.getCustomB(), r, g, bl, tm.isCustomGradient());
        }
    }

    private void applyPalette(float mouseX, float mouseY) {
        float sat = MathHelper.clamp((mouseX - paletteX) / paletteW, 0.0F, 1.0F);
        float bri = 1.0F - MathHelper.clamp((mouseY - paletteY) / paletteH, 0.0F, 1.0F);
        if (activeCustomTab == 0) {
            tab1Sat = sat;
            tab1Bri = bri;
        } else {
            tab2Sat = sat;
            tab2Bri = bri;
        }
        updateColorFromHsb(activeCustomTab);
    }

    private void applyHue(float mouseY) {
        float hue = MathHelper.clamp((mouseY - hueBarY) / hueBarH, 0.0F, 1.0F);
        if (activeCustomTab == 0) {
            tab1Hue = hue;
        } else {
            tab2Hue = hue;
        }
        updateColorFromHsb(activeCustomTab);
    }

    public void render(DrawContext context, float mouseX, float mouseY, float delta, float alpha,
                       float x, float y, float width, float height) {
        openAnim.update();
        float openProg = (float) openAnim.getValue();
        float effectiveAlpha = alpha * Math.min(1.0F, openProg * 1.5F);

        float dt = getDeltaTime();
        this.currentMouseX = mouseX;
        this.currentMouseY = mouseY;
        this.currentDt = dt;
        ThemeManager tm = ThemeManager.get();
        List<ThemeManager.Preset> presets = tm.presets();

        if (!hsbInitialized) {
            syncHsbFromRgb(0);
            syncHsbFromRgb(1);
            hsbInitialized = true;
        }

        float customProg = MathHelper.clamp((openProg - 0.20F) / 0.70F, 0.0F, 1.0F);
        float customEased = (float) EasingFunctions.expoOut.ease(customProg);
        float customAlpha = effectiveAlpha * customProg;
        float customSlideY = (1.0F - customEased) * 12.0F;

        float scroll = scrollState.getScroll();
        computeLayout(x, y, width, scroll, customSlideY, presets.size());

        for (int i = 0; i < presets.size(); i++) {
            float[] r = getCardBounds(x, width, i);
            boolean hov = isInside(mouseX, mouseY, r[0], r[1], r[2], r[3]);
            float cur = cardHover.getOrDefault(i, 0.0F);
            cardHover.put(i, MathHelper.lerp(12.0F * dt, cur, hov ? 1.0F : 0.0F));
        }

        rainbowToggleHoverAnim = MathHelper.lerp(12.0F * dt, rainbowToggleHoverAnim,
                isInside(mouseX, mouseY, rainbowToggleX, rainbowToggleY, rainbowToggleW, rainbowToggleH) ? 1.0F : 0.0F);
        gradToggleHoverAnim = MathHelper.lerp(12.0F * dt, gradToggleHoverAnim,
                isInside(mouseX, mouseY, gradToggleX, gradToggleY, gradToggleW, gradToggleH) ? 1.0F : 0.0F);
        tab1HoverAnim = MathHelper.lerp(12.0F * dt, tab1HoverAnim,
                isInside(mouseX, mouseY, tab1X, tab1Y, tab1W, tab1H) ? 1.0F : 0.0F);
        tab2HoverAnim = MathHelper.lerp(12.0F * dt, tab2HoverAnim,
                isInside(mouseX, mouseY, tab2X, tab2Y, tab2W, tab2H) ? 1.0F : 0.0F);

        boolean hexHovered = isInside(mouseX, mouseY, hexX, hexY, hexW, hexH);
        hexHoverAnim = MathHelper.lerp(12.0F * dt, hexHoverAnim, hexHovered ? 1.0F : 0.0F);
        hexFocusAnim = MathHelper.lerp(10.0F * dt, hexFocusAnim, hexFocused ? 1.0F : 0.0F);
        hexTypeAnim = MathHelper.lerp(8.0F * dt, hexTypeAnim, 0.0F);
        hexInputAnim.update(dt, hexFocused, hexHovered, hexText);

        if (hexFocused) {
            hexBlinkTime += dt * 2.0F;
            if (hexBlinkTime > 1.0F) hexBlinkTime -= 1.0F;
        }

        scrollState.update(totalCalculatedHeight, height);
        scroll = scrollState.getScroll();
        computeLayout(x, y, width, scroll, customSlideY, presets.size());

        boolean scissored = ScissorStackUtils.push(context, x - 2.0F, y - 1.0F, width + 4.0F, height + 2.0F);
        if (scissored) {
            float headerSlideY = (1.0F - (float) EasingFunctions.expoOut.ease(openProg)) * 10.0F;

            Fonts.INTER_BOLD.draw("Theme Presets", x + 2.0F, y + scroll + 2.0F + headerSlideY, 7.5F, ColorMath.withAlpha(ColorMath.WHITE, effectiveAlpha));
            Fonts.INTER_REGULAR.draw("Choose a preconfigured color palette or gradient", x + 2.0F, y + scroll + 11.0F + headerSlideY, 5.5F, ColorMath.withAlpha(UiColorUtils.getTextMuted(), effectiveAlpha));

            int rows = (presets.size() + COLS - 1) / COLS;
            float cardW = (width - CARD_GAP * (COLS - 1)) / COLS;

            for (int i = 0; i < presets.size(); i++) {
                ThemeManager.Preset p = presets.get(i);
                int col = i % COLS;
                int row = i / COLS;
                float cx = x + col * (cardW + CARD_GAP);
                float cy = presetsStartY + row * (CARD_H + CARD_GAP);

                float cardDelay = (row * 0.03F) + (col * 0.015F);
                float cardProg = MathHelper.clamp((openProg - cardDelay) / 0.70F, 0.0F, 1.0F);
                float cardEased = (float) EasingFunctions.expoOut.ease(cardProg);
                float cardAlpha = effectiveAlpha * cardProg;
                float actualCy = cy + (1.0F - cardEased) * 12.0F;

                boolean active = !tm.isRainbow() && tm.getSelected() == i;
                float hov = cardHover.getOrDefault(i, 0.0F);
                float selAnim = cardSelectAnim.getOrDefault(i, active ? 1.0F : 0.0F);
                selAnim = MathHelper.lerp(12.0F * dt, selAnim, active ? 1.0F : 0.0F);
                cardSelectAnim.put(i, selAnim);

                int c1 = p.getColor1();
                int c2 = p.getColor2();

                float cardScale = 1.0F + 0.025F * hov + 0.015F * selAnim;
                float ccx = cx + cardW / 2.0F;
                float ccy = actualCy + CARD_H / 2.0F;
                context.getMatrices().pushMatrix();
                context.getMatrices().translate(ccx, ccy);
                context.getMatrices().scale(cardScale, cardScale);
                context.getMatrices().translate(-ccx, -ccy);

                int cardBg = active
                        ? ColorMath.withAlpha(c1, 0.20F * cardAlpha)
                        : ColorMath.interpolate(ColorMath.rgba(20, 24, 34, 230), ColorMath.rgba(28, 34, 48, 255), hov);
                Render2D.rect(cx, actualCy, cardW, CARD_H, ColorMath.withAlpha(cardBg, cardAlpha), 5.0F);

                float swatchH = 14.0F;
                float t = (System.currentTimeMillis() % 3600000L) / 1000.0F * 2.2F * tm.getGradientSpeed();
                float p1 = p.gradient ? (float) (0.5 + 0.5 * Math.sin(t + i * 0.45F)) : 0.0F;
                float p2 = p.gradient ? (float) (0.5 + 0.5 * Math.sin(t + i * 0.45F + 1.25F)) : 1.0F;
                int gc1 = ColorMath.withAlpha(ColorMath.interpolate(c1, c2, p1), cardAlpha);
                int gc2 = ColorMath.withAlpha(ColorMath.interpolate(c1, c2, p2), cardAlpha);
                int[] swatchGrad = new int[]{gc1, gc2, gc2, gc1};
                Render2D.gradientRect(cx + 3.0F, actualCy + 3.0F, cardW - 6.0F, swatchH, swatchGrad, 3.5F);

                int borderCol = active
                        ? ColorMath.withAlpha(c1, 0.90F * cardAlpha)
                        : ColorMath.interpolate(UiColorUtils.getCardBorder(), ColorMath.rgba(255, 255, 255, 60), hov);
                Render2D.outline(cx, actualCy, cardW, CARD_H, active ? 1.0F : 0.6F, ColorMath.withAlpha(borderCol, cardAlpha), 5.0F);

                if (active) {
                    Render2D.rect(cx + cardW - 6.5F, actualCy + 3.5F, 3.0F, 3.0F, ColorMath.withAlpha(ColorMath.WHITE, cardAlpha), 1.5F);
                }

                float nameW = Fonts.INTER_MEDIUM.getWidth(p.name, 5.5F);
                int nameCol = active ? ColorMath.WHITE : ColorMath.interpolate(UiColorUtils.getTextSoft(), ColorMath.WHITE, hov);
                Fonts.INTER_MEDIUM.draw(p.name, cx + (cardW - nameW) / 2.0F, actualCy + CARD_H - 10.0F, 5.5F, ColorMath.withAlpha(nameCol, cardAlpha));
                context.getMatrices().popMatrix();
            }

            float rainbowProg = MathHelper.clamp((openProg - 0.12F) / 0.70F, 0.0F, 1.0F);
            float rainbowEased = (float) EasingFunctions.expoOut.ease(rainbowProg);
            float rainbowAlpha = effectiveAlpha * rainbowProg;
            float rainbowSlideY = (1.0F - rainbowEased) * 12.0F;

            float sep1Y = presetsStartY + rows * (CARD_H + CARD_GAP) + 6.0F;
            GuiRenderUtils.drawSeparator(context, x, sep1Y, width, 0.4F * effectiveAlpha);

            Fonts.INTER_BOLD.draw("Dynamic RGB Flow", x + 2.0F, rainbowToggleY - 12.0F + rainbowSlideY, 7.5F, ColorMath.withAlpha(ColorMath.WHITE, rainbowAlpha));

            boolean rainbowOn = tm.isRainbow();
            int toggleBg = rainbowOn
                    ? ColorMath.withAlpha(UiColorUtils.getAccent(), 0.22F * rainbowAlpha)
                    : ColorMath.interpolate(ColorMath.rgba(20, 24, 34, 230), ColorMath.rgba(28, 34, 48, 255), rainbowToggleHoverAnim);
            Render2D.rect(rainbowToggleX, rainbowToggleY + rainbowSlideY, rainbowToggleW, rainbowToggleH, ColorMath.withAlpha(toggleBg, rainbowAlpha), 5.0F);

            int toggleBorder = rainbowOn
                    ? ColorMath.withAlpha(UiColorUtils.getAccent(), 0.85F * rainbowAlpha)
                    : ColorMath.interpolate(UiColorUtils.getCardBorder(), ColorMath.rgba(255, 255, 255, 60), rainbowToggleHoverAnim);
            Render2D.outline(rainbowToggleX, rainbowToggleY + rainbowSlideY, rainbowToggleW, rainbowToggleH, rainbowOn ? 1.0F : 0.6F, ColorMath.withAlpha(toggleBorder, rainbowAlpha), 5.0F);

            drawRainbowBar(rainbowToggleX + 6.0F, rainbowToggleY + rainbowSlideY + rainbowToggleH - 7.0F, rainbowToggleW - 12.0F, 3.5F, rainbowAlpha);

            Fonts.INTER_MEDIUM.draw("Rainbow", rainbowToggleX + 6.0F, rainbowToggleY + rainbowSlideY + 6.0F, 6.0F, ColorMath.withAlpha(ColorMath.WHITE, rainbowAlpha));
            String stateStr = rainbowOn ? "ON" : "OFF";
            float stateW = Fonts.INTER_BOLD.getWidth(stateStr, 6.0F);
            int stateCol = rainbowOn ? UiColorUtils.getAccent() : UiColorUtils.getTextMuted();
            Fonts.INTER_BOLD.draw(stateStr, rainbowToggleX + rainbowToggleW - 6.0F - stateW, rainbowToggleY + rainbowSlideY + 6.0F, 6.0F, ColorMath.withAlpha(stateCol, rainbowAlpha));

            renderLabeledSlider(context, DRAG_SPEED, "rainbow_speed", speedSliderX, speedSliderY + rainbowSlideY, speedSliderW, "Speed",
                    normalize(tm.getRainbowSpeed(), 0.02F, 1.5F),
                    String.format(Locale.US, "%.2fx", tm.getRainbowSpeed()),
                    UiColorUtils.getAccent(), rainbowAlpha);

            renderLabeledSlider(context, DRAG_SAT, "rainbow_sat", satSliderX, satSliderY + rainbowSlideY, satSliderW, "Saturation",
                    normalize(tm.getSaturation(), 0.1F, 1.0F),
                    String.format("%d%%", Math.round(tm.getSaturation() * 100.0F)),
                    UiColorUtils.getAccent(), rainbowAlpha);

            float sep2Y = rainbowToggleY + rainbowToggleH + 10.0F;
            GuiRenderUtils.drawSeparator(context, x, sep2Y, width, 0.4F * effectiveAlpha);

            float customTitleY = sep2Y + 8.0F + customSlideY;
            Fonts.INTER_BOLD.draw("Custom Theme", x + 2.0F, customTitleY + 2.0F, 7.5F, ColorMath.withAlpha(ColorMath.WHITE, customAlpha));

            boolean gradOn = tm.isCustomGradient();
            int gradBg = gradOn
                    ? ColorMath.withAlpha(UiColorUtils.getAccent(), 0.22F * customAlpha)
                    : ColorMath.interpolate(ColorMath.rgba(20, 24, 34, 230), ColorMath.rgba(28, 34, 48, 255), gradToggleHoverAnim);
            Render2D.rect(gradToggleX, gradToggleY, gradToggleW, gradToggleH, ColorMath.withAlpha(gradBg, customAlpha), 4.0F);

            int gradBorder = gradOn
                    ? ColorMath.withAlpha(UiColorUtils.getAccent(), 0.85F * customAlpha)
                    : ColorMath.interpolate(UiColorUtils.getCardBorder(), ColorMath.rgba(255, 255, 255, 60), gradToggleHoverAnim);
            Render2D.outline(gradToggleX, gradToggleY, gradToggleW, gradToggleH, gradOn ? 1.0F : 0.6F, ColorMath.withAlpha(gradBorder, customAlpha), 4.0F);

            Fonts.INTER_MEDIUM.draw("Gradient", gradToggleX + 5.0F, gradToggleY + 5.0F, 5.5F, ColorMath.withAlpha(ColorMath.WHITE, customAlpha));
            String gradStateStr = gradOn ? "ON" : "OFF";
            float gsW = Fonts.INTER_BOLD.getWidth(gradStateStr, 5.5F);
            int gsCol = gradOn ? UiColorUtils.getAccent() : UiColorUtils.getTextMuted();
            Fonts.INTER_BOLD.draw(gradStateStr, gradToggleX + gradToggleW - 5.0F - gsW, gradToggleY + 5.0F, 5.5F, ColorMath.withAlpha(gsCol, customAlpha));

            int tab1Bg = (activeCustomTab == 0)
                    ? ColorMath.withAlpha(UiColorUtils.getAccent(), 0.22F * customAlpha)
                    : ColorMath.interpolate(ColorMath.rgba(20, 24, 34, 230), ColorMath.rgba(28, 34, 48, 255), tab1HoverAnim);
            Render2D.rect(tab1X, tab1Y, tab1W, tab1H, ColorMath.withAlpha(tab1Bg, customAlpha), 4.0F);

            int tab1Border = (activeCustomTab == 0)
                    ? ColorMath.withAlpha(UiColorUtils.getAccent(), 0.85F * customAlpha)
                    : ColorMath.interpolate(UiColorUtils.getCardBorder(), ColorMath.rgba(255, 255, 255, 60), tab1HoverAnim);
            Render2D.outline(tab1X, tab1Y, tab1W, tab1H, (activeCustomTab == 0) ? 1.0F : 0.6F, ColorMath.withAlpha(tab1Border, customAlpha), 4.0F);

            int dot1 = ColorMath.rgba((int) tm.getCustomR(), (int) tm.getCustomG(), (int) tm.getCustomB(), 255);
            Render2D.rect(tab1X + 5.0F, tab1Y + 6.0F, 6.0F, 6.0F, ColorMath.withAlpha(dot1, customAlpha), 3.0F);
            Fonts.INTER_MEDIUM.draw("Color 1", tab1X + 15.0F, tab1Y + 5.5F, 5.5F, ColorMath.withAlpha(ColorMath.WHITE, customAlpha));

            float tab2Dim = gradOn ? 1.0F : 0.55F;
            int tab2Bg = (activeCustomTab == 1)
                    ? ColorMath.withAlpha(UiColorUtils.getAccent2(), 0.22F * customAlpha)
                    : ColorMath.interpolate(ColorMath.rgba(20, 24, 34, 230), ColorMath.rgba(28, 34, 48, 255), tab2HoverAnim);
            Render2D.rect(tab2X, tab2Y, tab2W, tab2H, ColorMath.withAlpha(tab2Bg, customAlpha * tab2Dim), 4.0F);

            int tab2Border = (activeCustomTab == 1)
                    ? ColorMath.withAlpha(UiColorUtils.getAccent2(), 0.85F * customAlpha)
                    : ColorMath.interpolate(UiColorUtils.getCardBorder(), ColorMath.rgba(255, 255, 255, 60), tab2HoverAnim);
            Render2D.outline(tab2X, tab2Y, tab2W, tab2H, (activeCustomTab == 1) ? 1.0F : 0.6F, ColorMath.withAlpha(tab2Border, customAlpha * tab2Dim), 4.0F);

            int dot2 = ColorMath.rgba((int) tm.getCustomR2(), (int) tm.getCustomG2(), (int) tm.getCustomB2(), 255);
            Render2D.rect(tab2X + 5.0F, tab2Y + 6.0F, 6.0F, 6.0F, ColorMath.withAlpha(dot2, customAlpha * tab2Dim), 3.0F);
            Fonts.INTER_MEDIUM.draw("Color 2", tab2X + 15.0F, tab2Y + 5.5F, 5.5F, ColorMath.withAlpha(ColorMath.WHITE, customAlpha * tab2Dim));

            float activeHue = (activeCustomTab == 0) ? tab1Hue : tab2Hue;
            float activeSat = (activeCustomTab == 0) ? tab1Sat : tab2Sat;
            float activeBri = (activeCustomTab == 0) ? tab1Bri : tab2Bri;

            int pureColor = Color.HSBtoRGB(activeHue, 1.0F, 1.0F);
            int[] gradColors = {
                    ColorMath.withAlpha(ColorMath.WHITE, customAlpha),
                    ColorMath.withAlpha(pureColor, customAlpha),
                    ColorMath.withAlpha(pureColor, customAlpha),
                    ColorMath.withAlpha(ColorMath.WHITE, customAlpha)
            };
            Render2D.gradientRect(paletteX, paletteY, paletteW, paletteH, gradColors, 4.0F);

            int[] blackGrad = {
                    ColorMath.rgba(0, 0, 0, 0),
                    ColorMath.rgba(0, 0, 0, 0),
                    ColorMath.withAlpha(ColorMath.BLACK, customAlpha),
                    ColorMath.withAlpha(ColorMath.BLACK, customAlpha)
            };
            Render2D.gradientRect(paletteX, paletteY, paletteW, paletteH, blackGrad, 4.0F);
            Render2D.outline(paletteX, paletteY, paletteW, paletteH, 0.6F, ColorMath.withAlpha(ColorMath.rgba(255, 255, 255, 60), customAlpha), 4.0F);

            float handleX = paletteX + paletteW * MathHelper.clamp(activeSat, 0.0F, 1.0F);
            float handleY = paletteY + paletteH * (1.0F - MathHelper.clamp(activeBri, 0.0F, 1.0F));
            Render2D.drawCircleFilled(handleX, handleY, 3.5F, ColorMath.withAlpha(ColorMath.WHITE, customAlpha));
            Render2D.drawCircle(handleX, handleY, 3.5F, 0.8F, ColorMath.withAlpha(ColorMath.BLACK, customAlpha * 0.7F));

            drawHueBar(hueBarX, hueBarY, hueBarW, hueBarH, customAlpha);
            float knobY = hueBarY + hueBarH * MathHelper.clamp(activeHue, 0.0F, 1.0F);
            Render2D.rect(hueBarX - 1.0F, knobY - 1.5F, hueBarW + 2.0F, 3.0F, ColorMath.withAlpha(ColorMath.WHITE, customAlpha), 1.5F);
            Render2D.outline(hueBarX - 1.0F, knobY - 1.5F, hueBarW + 2.0F, 3.0F, 0.5F, ColorMath.withAlpha(ColorMath.BLACK, customAlpha * 0.7F), 1.5F);

            float curR = (activeCustomTab == 0) ? tm.getCustomR() : tm.getCustomR2();
            float curG = (activeCustomTab == 0) ? tm.getCustomG() : tm.getCustomG2();
            float curB = (activeCustomTab == 0) ? tm.getCustomB() : tm.getCustomB2();

            renderLabeledSlider(context, DRAG_R, "custom_r", rSliderX, rSliderY, rSliderW, "Red",
                    curR / 255.0F, String.valueOf((int) curR),
                    ColorMath.rgba(240, 70, 70, 255), customAlpha);

            renderLabeledSlider(context, DRAG_G, "custom_g", gSliderX, gSliderY, gSliderW, "Green",
                    curG / 255.0F, String.valueOf((int) curG),
                    ColorMath.rgba(70, 220, 100, 255), customAlpha);

            renderLabeledSlider(context, DRAG_B, "custom_b", bSliderX, bSliderY, bSliderW, "Blue",
                    curB / 255.0F, String.valueOf((int) curB),
                    ColorMath.rgba(70, 140, 255, 255), customAlpha);

            int c1 = ColorMath.rgba((int) tm.getCustomR(), (int) tm.getCustomG(), (int) tm.getCustomB(), 255);
            int c2 = ColorMath.rgba((int) tm.getCustomR2(), (int) tm.getCustomG2(), (int) tm.getCustomB2(), 255);

            if (tm.isCustomGradient()) {
                float t = (System.currentTimeMillis() % 3600000L) / 1000.0F * 2.2F * tm.getGradientSpeed();
                float p1 = (float) (0.5 + 0.5 * Math.sin(t));
                float p2 = (float) (0.5 + 0.5 * Math.sin(t + 1.25F));
                int sc1 = ColorMath.withAlpha(ColorMath.interpolate(c1, c2, p1), customAlpha);
                int sc2 = ColorMath.withAlpha(ColorMath.interpolate(c1, c2, p2), customAlpha);
                int[] swatchColors = new int[]{sc1, sc2, sc2, sc1};
                Render2D.gradientRect(swatchX, swatchY, swatchW, swatchH, swatchColors, 4.0F);
            } else {
                int activeSolid = (activeCustomTab == 0) ? c1 : c2;
                Render2D.rect(swatchX, swatchY, swatchW, swatchH, ColorMath.withAlpha(activeSolid, customAlpha), 4.0F);
            }
            Render2D.outline(swatchX, swatchY, swatchW, swatchH, 0.8F, ColorMath.withAlpha(ColorMath.rgba(255, 255, 255, 60), customAlpha), 4.0F);

            int hexBg = ColorMath.interpolate(
                    ColorMath.rgba(20, 24, 34, 230),
                    ColorMath.rgba(28, 36, 52, 255),
                    Math.max(hexHoverAnim, hexFocusAnim)
            );
            Render2D.rect(hexX, hexY, hexW, hexH, ColorMath.withAlpha(hexBg, customAlpha), 4.0F);

            int activeAccent = (activeCustomTab == 0) ? UiColorUtils.getAccent() : UiColorUtils.getAccent2();
            int idleBorder = ColorMath.interpolate(UiColorUtils.getCardBorder(), ColorMath.rgba(255, 255, 255, 90), hexHoverAnim);
            int hexBorder = ColorMath.interpolate(idleBorder, activeAccent, hexFocusAnim);
            Render2D.outline(hexX, hexY, hexW, hexH, 0.6F + 0.4F * hexFocusAnim, ColorMath.withAlpha(hexBorder, customAlpha), 4.0F);

            if (hexFocusAnim > 0.01F) {
                Render2D.rect(hexX + 1.5F, hexY + 3.0F, 1.5F, hexH - 6.0F, ColorMath.withAlpha(activeAccent, hexFocusAnim * customAlpha), 0.75F);
            }

            int hexLabelCol = ColorMath.interpolate(UiColorUtils.getTextMuted(), ColorMath.WHITE, Math.max(hexHoverAnim * 0.8F, hexFocusAnim));
            Fonts.INTER_SEMIBOLD.draw("HEX", hexX + 6.0F, hexY + 5.5F, 5.5F, ColorMath.withAlpha(hexLabelCol, customAlpha));

            String displayHex = hexFocused ? hexText : String.format("#%02X%02X%02X", (int) curR, (int) curG, (int) curB);
            float hexValW = Fonts.INTER_MEDIUM.getWidth(displayHex, 6.0F);
            int hexValCol = hexFocused ? hexInputAnim.getTextColor(ColorMath.WHITE, customAlpha) : ColorMath.withAlpha(ColorMath.WHITE, customAlpha);
            Fonts.INTER_MEDIUM.draw(displayHex, hexX + 28.0F, hexY + 5.0F + (hexFocused ? hexInputAnim.getTextYOffset() : 0.0F), 6.0F, hexValCol);
            hexInputAnim.drawCursor(hexX + 29.0F, hexY + 4.5F, 9.0F, hexValW, customAlpha);

            float gradSpeedAlpha = customAlpha * (tm.isCustomGradient() ? 1.0F : 0.4F);
            renderLabeledSlider(context, DRAG_GRAD_SPEED, "grad_speed", gradSpeedX, gradSpeedY, gradSpeedW, "Speed",
                    normalize(tm.getGradientSpeed(), 0.1F, 3.0F),
                    String.format(Locale.US, "%.2fx", tm.getGradientSpeed()),
                    UiColorUtils.getAccent(), gradSpeedAlpha);

            ScissorStackUtils.pop(context);
        }

        if (totalCalculatedHeight > height) {
            scrollState.render(context, x + width + 2.0F, y, height, totalCalculatedHeight, effectiveAlpha);
        }
    }

    private void drawHueBar(float x, float y, float w, float h, float alpha) {
        int seg = 6;
        float sh = h / seg;
        for (int i = 0; i < seg; i++) {
            int c0 = Color.HSBtoRGB((float) i / seg, 1.0F, 1.0F);
            int c1 = Color.HSBtoRGB((float) (i + 1) / seg, 1.0F, 1.0F);
            int[] g = {
                    ColorMath.withAlpha(c0, alpha),
                    ColorMath.withAlpha(c0, alpha),
                    ColorMath.withAlpha(c1, alpha),
                    ColorMath.withAlpha(c1, alpha)
            };
            float r0 = (i == 0) ? 3.0F : 0.0F;
            float r1 = (i == seg - 1) ? 3.0F : 0.0F;
            Render2D.gradientRect(x, y + i * sh, w, sh + 0.5F, g, r0, r0, r1, r1);
        }
        Render2D.outline(x, y, w, h, 0.6F, ColorMath.withAlpha(ColorMath.rgba(255, 255, 255, 60), alpha), 3.0F);
    }

    private void renderLabeledSlider(DrawContext context, int sliderId, String key, float sx, float sy, float sw, String label,
                                     float frac, String valueStr, int color, float alpha) {
        float clampedFrac = MathHelper.clamp(frac, 0.0F, 1.0F);
        boolean isDraggingThis = draggingSlider == sliderId
                || ((draggingSlider == DRAG_PALETTE || draggingSlider == DRAG_HUE)
                && (sliderId == DRAG_R || sliderId == DRAG_G || sliderId == DRAG_B));
        float visFrac;
        if (isDraggingThis) {
            visFrac = clampedFrac;
        } else {
            visFrac = sliderVisualFrac.getOrDefault(key, clampedFrac);
            visFrac = MathHelper.lerp(Math.min(1.0F, 24.0F * currentDt), visFrac, clampedFrac);
            if (Math.abs(visFrac - clampedFrac) < 0.001F) visFrac = clampedFrac;
        }
        sliderVisualFrac.put(key, visFrac);

        float trackY = sy + 8.5F;
        float trackH = 3.5F;
        boolean hov = draggingSlider == sliderId
                || (draggingSlider == DRAG_NONE && isInside(currentMouseX, currentMouseY, sx - 2.0F, sy - 1.0F, sw + 4.0F, 15.0F));
        float hovAnim = sliderHoverAnim.getOrDefault(key, 0.0F);
        hovAnim = MathHelper.lerp(Math.min(1.0F, 14.0F * currentDt), hovAnim, hov ? 1.0F : 0.0F);
        sliderHoverAnim.put(key, hovAnim);

        String lastTxt = sliderLastText.get(key);
        float chgAnim = sliderChangeAnim.getOrDefault(key, 0.0F);
        if (lastTxt != null && !lastTxt.equals(valueStr)) {
            chgAnim = 1.0F;
        }
        sliderLastText.put(key, valueStr);
        chgAnim = MathHelper.lerp(Math.min(1.0F, 10.0F * currentDt), chgAnim, 0.0F);
        if (chgAnim < 0.002F) chgAnim = 0.0F;
        sliderChangeAnim.put(key, chgAnim);

        int labelCol = ColorMath.interpolate(UiColorUtils.getTextSoft(), ColorMath.WHITE, hovAnim * 0.7F);
        Fonts.INTER_MEDIUM.draw(label, sx, sy, 5.5F, ColorMath.withAlpha(labelCol, alpha));

        float vw = Fonts.INTER_MEDIUM.getWidth(valueStr, 5.5F);
        int valCol = ColorMath.interpolate(ColorMath.WHITE, color, Math.max(hovAnim * 0.5F, chgAnim));
        float bounce = (float) Math.sin(chgAnim * Math.PI);
        float textScale = 1.0F + 0.18F * bounce;
        float vtx = sx + sw - vw / 2.0F;
        float vty = sy + 2.75F;
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(vtx, vty);
        context.getMatrices().scale(textScale, textScale);
        context.getMatrices().translate(-vtx, -vty);
        Fonts.INTER_MEDIUM.draw(valueStr, sx + sw - vw, sy - 1.2F * bounce, 5.5F, ColorMath.withAlpha(valCol, alpha));
        context.getMatrices().popMatrix();

        Render2D.rect(sx, trackY, sw, trackH, ColorMath.withAlpha(ColorMath.rgba(20, 24, 34, 255), alpha), 1.75F);

        float fillW = Math.max(trackH, sw * visFrac);
        Render2D.rect(sx, trackY, fillW, trackH, ColorMath.withAlpha(color, alpha), 1.75F);

        float knobX = sx + sw * visFrac;
        float knobR = 3.2F + 0.9F * Math.max(hovAnim, chgAnim * 0.7F);
        if (hovAnim > 0.01F) {
            Render2D.rect(knobX - knobR - 1.5F, trackY + trackH / 2.0F - knobR - 1.5F, (knobR + 1.5F) * 2.0F, (knobR + 1.5F) * 2.0F,
                    ColorMath.withAlpha(color, 0.28F * hovAnim * alpha), knobR + 1.5F);
        }
        Render2D.rect(knobX - knobR, trackY + trackH / 2.0F - knobR, knobR * 2.0F, knobR * 2.0F, ColorMath.withAlpha(ColorMath.WHITE, alpha), knobR);
    }

    private void drawRainbowBar(float x, float y, float w, float h, float alpha) {
        int seg = 7;
        float sw = w / seg;
        for (int i = 0; i < seg; i++) {
            int c0 = Color.HSBtoRGB((float) i / seg, 0.85F, 1.0F);
            int c1 = Color.HSBtoRGB((float) (i + 1) / seg, 0.85F, 1.0F);
            int[] g = {
                    ColorMath.withAlpha(c0, alpha),
                    ColorMath.withAlpha(c1, alpha),
                    ColorMath.withAlpha(c1, alpha),
                    ColorMath.withAlpha(c0, alpha)
            };
            float r0 = (i == 0) ? h / 2.0F : 0.0F;
            float r1 = (i == seg - 1) ? h / 2.0F : 0.0F;
            Render2D.gradientRect(x + i * sw, y, sw + 0.5F, h, g, r0, r1, r1, r0);
        }
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button, float x, float y, float w, float h) {
        if (button != 0) return false;

        float scroll = scrollState.getScroll();
        ThemeManager tm = ThemeManager.get();
        List<ThemeManager.Preset> presets = tm.presets();
        computeLayout(x, y, w, scroll, 0.0F, presets.size());

        for (int i = 0; i < presets.size(); i++) {
            float[] r = getCardBounds(x, w, i);
            if (isInside(mouseX, mouseY, r[0], r[1], r[2], r[3])) {
                tm.apply(i);
                syncHsbFromRgb(0);
                syncHsbFromRgb(1);
                hexFocused = false;
                return true;
            }
        }

        if (isInside(mouseX, mouseY, rainbowToggleX, rainbowToggleY, rainbowToggleW, rainbowToggleH)) {
            tm.toggleRainbow();
            hexFocused = false;
            return true;
        }

        if (isInside(mouseX, mouseY, speedSliderX - 4.0F, speedSliderY - 2.0F, speedSliderW + 8.0F, speedSliderH + 4.0F)) {
            draggingSlider = DRAG_SPEED;
            sliderTrackX = speedSliderX;
            sliderTrackW = speedSliderW;
            applySlider(DRAG_SPEED, (float) mouseX);
            hexFocused = false;
            return true;
        }

        if (isInside(mouseX, mouseY, satSliderX - 4.0F, satSliderY - 2.0F, satSliderW + 8.0F, satSliderH + 4.0F)) {
            draggingSlider = DRAG_SAT;
            sliderTrackX = satSliderX;
            sliderTrackW = satSliderW;
            applySlider(DRAG_SAT, (float) mouseX);
            hexFocused = false;
            return true;
        }

        if (isInside(mouseX, mouseY, gradToggleX, gradToggleY, gradToggleW, gradToggleH)) {
            tm.setCustomGradient(!tm.isCustomGradient());
            tm.persist();
            hexFocused = false;
            return true;
        }

        if (isInside(mouseX, mouseY, tab1X, tab1Y, tab1W, tab1H)) {
            activeCustomTab = 0;
            syncHsbFromRgb(0);
            hexFocused = false;
            return true;
        }

        if (isInside(mouseX, mouseY, tab2X, tab2Y, tab2W, tab2H)) {
            activeCustomTab = 1;
            syncHsbFromRgb(1);
            hexFocused = false;
            return true;
        }

        if (isInside(mouseX, mouseY, paletteX, paletteY, paletteW, paletteH)) {
            draggingSlider = DRAG_PALETTE;
            applyPalette((float) mouseX, (float) mouseY);
            hexFocused = false;
            return true;
        }

        if (isInside(mouseX, mouseY, hueBarX - 2.0F, hueBarY, hueBarW + 4.0F, hueBarH)) {
            draggingSlider = DRAG_HUE;
            applyHue((float) mouseY);
            hexFocused = false;
            return true;
        }

        if (isInside(mouseX, mouseY, rSliderX - 4.0F, rSliderY - 2.0F, rSliderW + 8.0F, rSliderH + 4.0F)) {
            draggingSlider = DRAG_R;
            sliderTrackX = rSliderX;
            sliderTrackW = rSliderW;
            applySlider(DRAG_R, (float) mouseX);
            hexFocused = false;
            return true;
        }

        if (isInside(mouseX, mouseY, gSliderX - 4.0F, gSliderY - 2.0F, gSliderW + 8.0F, gSliderH + 4.0F)) {
            draggingSlider = DRAG_G;
            sliderTrackX = gSliderX;
            sliderTrackW = gSliderW;
            applySlider(DRAG_G, (float) mouseX);
            hexFocused = false;
            return true;
        }

        if (isInside(mouseX, mouseY, bSliderX - 4.0F, bSliderY - 2.0F, bSliderW + 8.0F, bSliderH + 4.0F)) {
            draggingSlider = DRAG_B;
            sliderTrackX = bSliderX;
            sliderTrackW = bSliderW;
            applySlider(DRAG_B, (float) mouseX);
            hexFocused = false;
            return true;
        }

        if (isInside(mouseX, mouseY, gradSpeedX - 4.0F, gradSpeedY - 2.0F, gradSpeedW + 8.0F, gradSpeedH + 4.0F)) {
            draggingSlider = DRAG_GRAD_SPEED;
            sliderTrackX = gradSpeedX;
            sliderTrackW = gradSpeedW;
            applySlider(DRAG_GRAD_SPEED, (float) mouseX);
            hexFocused = false;
            return true;
        }

        if (isInside(mouseX, mouseY, swatchX, swatchY, swatchW, swatchH)) {
            activeCustomTab = (activeCustomTab == 0 ? 1 : 0);
            syncHsbFromRgb(activeCustomTab);
            hexFocused = false;
            return true;
        }

        if (isInside(mouseX, mouseY, hexX, hexY, hexW, hexH)) {
            hexFocused = true;
            float r = (activeCustomTab == 0) ? tm.getCustomR() : tm.getCustomR2();
            float g = (activeCustomTab == 0) ? tm.getCustomG() : tm.getCustomG2();
            float b = (activeCustomTab == 0) ? tm.getCustomB() : tm.getCustomB2();
            hexText = String.format("%02X%02X%02X", (int) r, (int) g, (int) b);
            hexBlinkTime = 0.0F;
            return true;
        } else if (hexFocused) {
            applyHexText();
            hexFocused = false;
        }

        return false;
    }

    public boolean mouseDragged(double mouseX, double mouseY, int button, float x, float y, float w, float h) {
        if (button == 0 && draggingSlider >= 0) {
            if (draggingSlider == DRAG_PALETTE) {
                applyPalette((float) mouseX, (float) mouseY);
                return true;
            } else if (draggingSlider == DRAG_HUE) {
                applyHue((float) mouseY);
                return true;
            } else {
                applySlider(draggingSlider, (float) mouseX);
                return true;
            }
        }
        return false;
    }

    public boolean mouseReleased(int button) {
        if (button == 0 && draggingSlider >= 0) {
            draggingSlider = DRAG_NONE;
            ThemeManager.get().persist();
            return true;
        }
        return false;
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        scrollState.scroll(amount);
        return true;
    }

    public boolean keyPressed(int keyCode) {
        if (!hexFocused) return false;

        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            applyHexText();
            hexFocused = false;
            return true;
        }

        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            hexFocused = false;
            return true;
        }

        if (isControlDown() && keyCode == GLFW.GLFW_KEY_V) {
            long handle = MinecraftClient.getInstance().getWindow().getHandle();
            String clip = GLFW.glfwGetClipboardString(handle);
            if (clip != null) {
                clip = clip.trim().replace("#", "").toUpperCase(Locale.US);
                if (clip.matches("^[0-9A-F]{6}$")) {
                    hexText = clip;
                    hexTypeAnim = 1.0F;
                    applyHexText();
                    return true;
                }
            }
        }

        if (isControlDown() && keyCode == GLFW.GLFW_KEY_C) {
            long handle = MinecraftClient.getInstance().getWindow().getHandle();
            if (!hexText.isEmpty()) {
                GLFW.glfwSetClipboardString(handle, "#" + hexText);
                return true;
            }
        }

        if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
            if (!hexText.isEmpty()) {
                hexText = hexText.substring(0, hexText.length() - 1);
                hexTypeAnim = 1.0F;
            }
            return true;
        }

        return false;
    }

    public boolean charTyped(char chr) {
        if (!hexFocused) return false;

        char upper = Character.toUpperCase(chr);
        if ((upper >= '0' && upper <= '9') || (upper >= 'A' && upper <= 'F')) {
            if (hexText.length() < 6) {
                hexText += upper;
                hexTypeAnim = 1.0F;
                if (hexText.length() == 6) {
                    applyHexText();
                }
                return true;
            }
        }
        return false;
    }

    public boolean isTyping() {
        return hexFocused;
    }

    private void applySlider(int id, float mx) {
        float t = MathHelper.clamp((mx - sliderTrackX) / sliderTrackW, 0.0F, 1.0F);
        ThemeManager tm = ThemeManager.get();
        switch (id) {
            case DRAG_SPEED -> {
                tm.setRainbow(true);
                tm.setRainbowSpeed(MathHelper.lerp(t, 0.02F, 1.5F));
            }
            case DRAG_SAT -> {
                tm.setRainbow(true);
                tm.setSaturation(MathHelper.lerp(t, 0.1F, 1.0F));
            }
            case DRAG_R -> {
                if (activeCustomTab == 0) tm.setCustomR(t * 255.0F);
                else tm.setCustomR2(t * 255.0F);
                syncHsbFromRgb(activeCustomTab);
            }
            case DRAG_G -> {
                if (activeCustomTab == 0) tm.setCustomG(t * 255.0F);
                else tm.setCustomG2(t * 255.0F);
                syncHsbFromRgb(activeCustomTab);
            }
            case DRAG_B -> {
                if (activeCustomTab == 0) tm.setCustomB(t * 255.0F);
                else tm.setCustomB2(t * 255.0F);
                syncHsbFromRgb(activeCustomTab);
            }
            case DRAG_GRAD_SPEED -> {
                tm.setGradientSpeed(MathHelper.lerp(t, 0.1F, 3.0F));
            }
        }
    }

    private void applyHexText() {
        if (hexText.length() == 6) {
            try {
                int r = Integer.parseInt(hexText.substring(0, 2), 16);
                int g = Integer.parseInt(hexText.substring(2, 4), 16);
                int b = Integer.parseInt(hexText.substring(4, 6), 16);
                ThemeManager tm = ThemeManager.get();
                if (activeCustomTab == 0) {
                    tm.setCustom(r, g, b, tm.getCustomR2(), tm.getCustomG2(), tm.getCustomB2(), tm.isCustomGradient());
                } else {
                    tm.setCustom(tm.getCustomR(), tm.getCustomG(), tm.getCustomB(), r, g, b, tm.isCustomGradient());
                }
                syncHsbFromRgb(activeCustomTab);
                tm.persist();
            } catch (Exception ignored) {}
        }
    }

    private static boolean isInside(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private static boolean isControlDown() {
        long handle = MinecraftClient.getInstance().getWindow().getHandle();
        return GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS ||
                GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_RIGHT_CONTROL) == GLFW.GLFW_PRESS;
    }

    private static float normalize(float val, float min, float max) {
        return MathHelper.clamp((val - min) / (max - min), 0.0F, 1.0F);
    }
}
