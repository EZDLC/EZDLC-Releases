package ezdlc.screens.clickgui;

import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.setting.Setting;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.MultiSelectSetting;
import ezdlc.modules.module.setting.implement.RangeSetting;
import ezdlc.modules.module.setting.implement.SelectSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.move.KeyBindUtil;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;
import ezdlc.util.string.KeyHelper;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.input.KeyInput;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;

public final class KeyPopup {

    private final AnimationTimeline openAnim = new AnimationTimeline();
    private final AnimationTimeline listeningAnim = new AnimationTimeline();
    private final AnimationTimeline visibleSwitchAnim = new AnimationTimeline();
    private ModuleStructure module;
    private Setting settingTarget;
    private float x;
    private float y;
    private float width = 114.0F;
    private float height = 78.0F;
    private boolean listening;
    private boolean closing;
    private boolean draggingOverride;
    private int draggingOverrideKnob = 0;
    private boolean selectExpanded;
    private float selectDropdownAnim = 0.0F;
    private float overrideProg = 0.0F;
    private float overrideRangeProg1 = 0.0F;
    private float overrideRangeProg2 = 1.0F;
    private float overrideHover = 0.0F;
    private float overrideHover2 = 0.0F;
    private float overrideChange = 0.0F;
    private float overrideChangeDir = 0.0F;
    private float overrideLastVal = 0.0F;
    private float overrideLastVal2 = 0.0F;
    private float overrideVisualVal = 0.0F;
    private float overrideVisualVal2 = 0.0F;
    private float selectHover = 0.0F;
    private float bindHover = 0.0F;
    private float modeAnim = 0.0F;
    private float toggleHover = 0.0F;
    private float holdHover = 0.0F;
    private float visibleHover = 0.0F;
    private float deleteHover = 0.0F;
    private float overrideTipAlpha = 0.0F;
    private final java.util.Map<String, Float> selectOptionHover = new java.util.HashMap<>();
    private final java.util.Map<String, Float> multiHover = new java.util.HashMap<>();
    private final java.util.Map<String, Float> multiActive = new java.util.HashMap<>();
    private long lastRenderTime = System.currentTimeMillis();

    public void open(ModuleStructure module, double mouseX, double mouseY) {
        this.module = module;
        this.settingTarget = null;
        this.height = 88.0F;
        this.x = GuiRenderUtils.clampScreenX((float) mouseX, width);
        this.y = GuiRenderUtils.clampScreenY((float) mouseY, height);
        this.listening = false;
        this.closing = false;
        this.draggingOverride = false;
        this.draggingOverrideKnob = 0;
        this.selectExpanded = false;
        this.selectDropdownAnim = 0.0F;
        this.bindHover = 0.0F;
        this.modeAnim = isTargetHoldMode() ? 1.0F : 0.0F;
        this.toggleHover = 0.0F;
        this.holdHover = 0.0F;
        this.visibleHover = 0.0F;
        this.deleteHover = 0.0F;
        this.overrideTipAlpha = 0.0F;
        this.openAnim.setValue(0.0);
        this.openAnim.animate(1.0, 0.22, EasingFunctions.quadOut);
        this.listeningAnim.setValue(0.0);
        this.visibleSwitchAnim.setValue(isTargetBindVisible() ? 1.0 : 0.0);
    }

    public void open(Setting setting, double mouseX, double mouseY) {
        if (!(setting instanceof BooleanSetting)
                && !(setting instanceof SliderSettings)
                && !(setting instanceof RangeSetting)
                && !(setting instanceof SelectSetting)
                && !(setting instanceof MultiSelectSetting)) {
            return;
        }
        this.module = null;
        this.settingTarget = setting;
        if (setting instanceof SliderSettings || setting instanceof RangeSetting) {
            this.height = 112.0F;
        } else if (setting instanceof SelectSetting) {
            this.height = 114.0F;
        } else if (setting instanceof MultiSelectSetting multi) {
            int count = multi.getList() != null ? multi.getList().size() : 1;
            this.height = 98.0F + Math.max(1, count) * 14.0F;
        } else {
            this.height = 88.0F;
        }
        this.x = GuiRenderUtils.clampScreenX((float) mouseX, width);
        this.y = GuiRenderUtils.clampScreenY((float) mouseY, height);
        this.listening = false;
        this.closing = false;
        this.draggingOverride = false;
        this.draggingOverrideKnob = 0;
        this.selectExpanded = false;
        this.selectDropdownAnim = 0.0F;
        this.bindHover = 0.0F;
        this.modeAnim = isTargetHoldMode() ? 1.0F : 0.0F;
        this.toggleHover = 0.0F;
        this.holdHover = 0.0F;
        this.visibleHover = 0.0F;
        this.deleteHover = 0.0F;
        this.overrideTipAlpha = 0.0F;
        this.openAnim.setValue(0.0);
        this.openAnim.animate(1.0, 0.22, EasingFunctions.quadOut);
        this.listeningAnim.setValue(0.0);
        this.visibleSwitchAnim.setValue(isTargetBindVisible() ? 1.0 : 0.0);
        if (setting instanceof SliderSettings slider) {
            float min = slider.getMin();
            float max = slider.getMax();
            float val = slider.getBindValue();
            this.overrideProg = (max > min) ? MathHelper.clamp((val - min) / (max - min), 0.0F, 1.0F) : 0.0F;
            this.overrideHover = 0.0F;
            this.overrideChange = 0.0F;
            this.overrideChangeDir = 0.0F;
            this.overrideLastVal = val;
            this.overrideVisualVal = val;
        } else if (setting instanceof RangeSetting range) {
            float minBound = range.getRangeMin();
            float maxBound = range.getRangeMax();
            float v1 = range.getBindMin();
            float v2 = range.getBindMax();
            this.overrideRangeProg1 = (maxBound > minBound) ? MathHelper.clamp((v1 - minBound) / (maxBound - minBound), 0.0F, 1.0F) : 0.0F;
            this.overrideRangeProg2 = (maxBound > minBound) ? MathHelper.clamp((v2 - minBound) / (maxBound - minBound), 0.0F, 1.0F) : 1.0F;
            this.overrideHover = 0.0F;
            this.overrideHover2 = 0.0F;
            this.overrideChange = 0.0F;
            this.overrideChangeDir = 0.0F;
            this.overrideLastVal = v1;
            this.overrideLastVal2 = v2;
            this.overrideVisualVal = v1;
            this.overrideVisualVal2 = v2;
        }
    }

    public void close() {
        if (!this.closing) {
            this.closing = true;
            this.listening = false;
            this.draggingOverride = false;
            this.openAnim.animate(0.0, 0.16, EasingFunctions.quadIn);
        }
    }

    public boolean isOpen() {
        return (this.module != null || this.settingTarget != null)
                && (this.openAnim.isRunning() || this.openAnim.getValue() > 0.001F);
    }

    public boolean isListening() {
        return isOpen() && listening;
    }

    public boolean isMouseOver(double mouseX, double mouseY) {
        if (!isOpen()) {
            return false;
        }
        long now = System.currentTimeMillis();
        float dt = Math.min(0.05F, Math.max(0.001F, (now - lastRenderTime) / 1000.0F));
        lastRenderTime = now;

        float curH = height + getExtraSelectHeight();
        return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + curH;
    }

    public ModuleStructure getModule() {
        return module;
    }

    public Setting getSettingTarget() {
        return settingTarget;
    }

    private boolean hasTarget() {
        return module != null || settingTarget != null;
    }

    private String getTargetName() {
        if (module != null) return module.getName();
        if (settingTarget != null) return settingTarget.getName();
        return "";
    }

    private int getTargetKey() {
        if (module != null) return module.getKey();
        if (settingTarget instanceof BooleanSetting b) return b.getKey();
        if (settingTarget instanceof SliderSettings s) return s.getKey();
        if (settingTarget instanceof RangeSetting r) return r.getKey();
        if (settingTarget instanceof SelectSetting sel) return sel.getKey();
        if (settingTarget instanceof MultiSelectSetting m) return m.getKey();
        return GLFW.GLFW_KEY_UNKNOWN;
    }

    private int getTargetType() {
        if (module != null) return module.getType();
        if (settingTarget instanceof BooleanSetting b) return b.getType();
        if (settingTarget instanceof SliderSettings s) return s.getType();
        if (settingTarget instanceof RangeSetting r) return r.getType();
        if (settingTarget instanceof SelectSetting sel) return sel.getType();
        if (settingTarget instanceof MultiSelectSetting m) return m.getType();
        return 1;
    }

    private void setTargetKey(int key, int type) {
        if (module != null) {
            module.setKey(key);
            module.setType(type);
        } else if (settingTarget instanceof BooleanSetting b) {
            b.setKey(key);
            b.setType(type);
        } else if (settingTarget instanceof SliderSettings s) {
            s.setKey(key);
            s.setType(type);
            if (key == GLFW.GLFW_KEY_UNKNOWN) {
                s.setBindActive(false);
            }
        } else if (settingTarget instanceof RangeSetting r) {
            r.setKey(key);
            r.setType(type);
            if (key == GLFW.GLFW_KEY_UNKNOWN) {
                r.setBindActive(false);
            }
        } else if (settingTarget instanceof SelectSetting sel) {
            sel.setKey(key);
            sel.setType(type);
            if (key == GLFW.GLFW_KEY_UNKNOWN) {
                sel.setBindActive(false);
            }
        } else if (settingTarget instanceof MultiSelectSetting m) {
            m.setKey(key);
            m.setType(type);
            if (key == GLFW.GLFW_KEY_UNKNOWN) {
                m.setBindActive(false);
            }
        }
    }

    private boolean isTargetBindVisible() {
        if (module != null) return module.isBindVisible();
        if (settingTarget != null) return settingTarget.isBindVisible();
        return true;
    }

    private void setTargetBindVisible(boolean visible) {
        if (module != null) {
            module.setBindVisible(visible);
        } else if (settingTarget != null) {
            settingTarget.setBindVisible(visible);
        }
    }

    private float getExtraSelectHeight() {
        if (settingTarget instanceof SelectSetting sel && sel.getList() != null && !sel.getList().isEmpty()) {
            return (sel.getList().size() * 12.0F + 4.0F) * selectDropdownAnim;
        }
        return 0.0F;
    }

    private float getVisibleRowY() {
        if (settingTarget instanceof SliderSettings || settingTarget instanceof RangeSetting) {
            return y + 78.0F;
        }
        if (settingTarget instanceof SelectSetting) {
            return y + 81.0F + getExtraSelectHeight();
        }
        if (settingTarget instanceof MultiSelectSetting multi) {
            int count = multi.getList() != null ? multi.getList().size() : 1;
            return y + 64.0F + Math.max(1, count) * 14.0F;
        }
        return y + 55.0F;
    }

    private float getDeleteRowY() {
        return getVisibleRowY() + 15.0F;
    }

    private boolean isTargetHoldMode() {
        if (module != null) return module.isHoldMode();
        if (settingTarget instanceof BooleanSetting b) return b.isHoldMode();
        if (settingTarget instanceof SliderSettings s) return s.isHoldMode();
        if (settingTarget instanceof RangeSetting r) return r.isHoldMode();
        if (settingTarget instanceof SelectSetting sel) return sel.isHoldMode();
        if (settingTarget instanceof MultiSelectSetting m) return m.isHoldMode();
        return false;
    }

    private void setTargetHoldMode(boolean hold) {
        if (module != null) {
            module.setHoldMode(hold);
        } else if (settingTarget instanceof BooleanSetting b) {
            b.setHoldMode(hold);
        } else if (settingTarget instanceof SliderSettings s) {
            s.setHoldMode(hold);
        } else if (settingTarget instanceof RangeSetting r) {
            r.setHoldMode(hold);
        } else if (settingTarget instanceof SelectSetting sel) {
            sel.setHoldMode(hold);
        } else if (settingTarget instanceof MultiSelectSetting m) {
            m.setHoldMode(hold);
        }
    }

    public void render(DrawContext context, float mouseX, float mouseY, float alpha) {
        openAnim.update();
        float animVal = openAnim.getValue();
        float animAlpha = animVal * alpha;
        if (animAlpha <= 0.001F || !hasTarget()) {
            if (openAnim.isFinished() && openAnim.getValue() <= 0.001F) {
                module = null;
                settingTarget = null;
                closing = false;
                draggingOverride = false;
            }
            return;
        }

        long now = System.currentTimeMillis();
        float dt = Math.min(0.05F, Math.max(0.001F, (now - lastRenderTime) / 1000.0F));
        lastRenderTime = now;

        float curH = height + getExtraSelectHeight();
        float scale = 0.88F + 0.12F * animVal;
        float cx = x + width / 2.0F;
        float cy = y + curH / 2.0F;
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(cx, cy);
        context.getMatrices().scale(scale, scale);
        context.getMatrices().translate(-cx, -cy);

        int shadow = ColorMath.rgba(0, 0, 0, Math.round(90 * animAlpha));
        Render2D.shadow(x, y, width, curH, 8.0F, 16.0F, shadow);

        if (animAlpha > 0.05F) {
            Render2D.blur(x, y, width, curH, 34.0F * animAlpha, 8.0F, ColorMath.rgba(0, 0, 0, 0));
        }

        int bg = ColorMath.withAlpha(ColorMath.rgba(8, 10, 15, 174), animAlpha);
        Render2D.rect(x, y, width, curH, bg, 8.0F);

        int border = ColorMath.withAlpha(ColorMath.rgba(35, 45, 65, 140), animAlpha);
        Render2D.outline(x, y, width, curH, 0.75F, border, 8.0F);
        GuiRenderUtils.drawTopInnerHighlight(x, y, width, animAlpha, 8.0F);

        int titleCol = ColorMath.withAlpha(ColorMath.WHITE, animAlpha);
        String title = trimText(Fonts.INTER_BOLD, "Bind: " + getTargetName(), width - 16.0F, 6.5F);
        Fonts.INTER_BOLD.draw(title, x + 8.0F, y + 6.0F, 6.5F, titleCol);

        float bindW = width - 16.0F;
        float bindH = 14.0F;
        float bindX = x + 8.0F;
        float bindY = y + 18.0F;

        boolean bindHov = !closing && mouseX >= bindX && mouseX <= bindX + bindW && mouseY >= bindY && mouseY <= bindY + bindH;
        bindHover = MathHelper.lerp(12.0F * dt, bindHover, bindHov ? 1.0F : 0.0F);

        listeningAnim.animate(listening ? 1.0 : 0.0, 0.20, EasingFunctions.quadOut);
        listeningAnim.update();
        float listProg = listeningAnim.getValue();

        int baseBg = ColorMath.interpolate(ColorMath.rgba(24, 30, 42, 255), ColorMath.rgba(30, 38, 54, 255), bindHover);
        int activeBg = ColorMath.withAlpha(UiColorUtils.getAccent(), 0.35F);
        int bindBg = ColorMath.withAlpha(ColorMath.interpolate(baseBg, activeBg, listProg), animAlpha);
        Render2D.rect(bindX, bindY, bindW, bindH, bindBg, 3.5F);

        int baseBorder = ColorMath.interpolate(UiColorUtils.getCardBorder(), UiColorUtils.getAccent(), bindHover * 0.45F);
        int activeBorder = UiColorUtils.getAccent();
        int bindBorder = ColorMath.withAlpha(ColorMath.interpolate(baseBorder, activeBorder, listProg), animAlpha);
        Render2D.outline(bindX, bindY, bindW, bindH, 0.65F, bindBorder, 3.5F);

        int kbIconCol = ColorMath.interpolate(UiColorUtils.getTextMuted(), ColorMath.WHITE, Math.max(bindHover * 0.85F, listProg));
        Render2D.textureLinear(GuiTextures.IC_KEYBOARD, bindX + 4.5F, bindY + (bindH - 6.5F) / 2.0F, 8.5F, 6.5F,
                ColorMath.withAlpha(kbIconCol, animAlpha));

        String boundName = KeyHelper.getBindName(getTargetKey(), getTargetType());
        String listenText = "Press a key...";
        if (listProg < 0.999F) {
            float offAlpha = (1.0F - listProg) * animAlpha;
            float kw = Fonts.INTER_MEDIUM.getWidth(boundName, 6.0F);
            Fonts.INTER_MEDIUM.draw(boundName, bindX + 8.0F + (bindW - 8.0F - kw) / 2.0F, bindY + (bindH - 6.0F) / 2.0F, 6.0F, ColorMath.withAlpha(titleCol, offAlpha));
        }
        if (listProg > 0.001F) {
            float onAlpha = listProg * animAlpha;
            float kw = Fonts.INTER_MEDIUM.getWidth(listenText, 6.0F);
            Fonts.INTER_MEDIUM.draw(listenText, bindX + 8.0F + (bindW - 8.0F - kw) / 2.0F, bindY + (bindH - 6.0F) / 2.0F, 6.0F, ColorMath.withAlpha(titleCol, onAlpha));
        }

        float modeY = y + 38.0F;
        float modeW = (width - 20.0F) / 2.0F;
        float modeH = 14.0F;

        boolean isHold = isTargetHoldMode();
        modeAnim = MathHelper.lerp(Math.min(1.0F, 26.0F * dt), modeAnim, isHold ? 1.0F : 0.0F);
        if (Math.abs(modeAnim - (isHold ? 1.0F : 0.0F)) < 0.002F) modeAnim = isHold ? 1.0F : 0.0F;

        boolean togHov = !closing && mouseX >= x + 8.0F && mouseX <= x + 8.0F + modeW && mouseY >= modeY && mouseY <= modeY + modeH;
        boolean holdHov = !closing && mouseX >= x + 12.0F + modeW && mouseX <= x + 12.0F + modeW * 2.0F && mouseY >= modeY && mouseY <= modeY + modeH;
        toggleHover = MathHelper.lerp(12.0F * dt, toggleHover, togHov ? 1.0F : 0.0F);
        holdHover = MathHelper.lerp(12.0F * dt, holdHover, holdHov ? 1.0F : 0.0F);

        float togActive = 1.0F - modeAnim;
        float holdActive = modeAnim;

        int togIdleBg = ColorMath.interpolate(ColorMath.rgba(24, 30, 42, 255), ColorMath.rgba(30, 38, 54, 255), toggleHover);
        int togBg = ColorMath.withAlpha(ColorMath.interpolate(togIdleBg, ColorMath.withAlpha(UiColorUtils.getAccent(), 0.35F), togActive), animAlpha);
        int togOl = ColorMath.withAlpha(ColorMath.interpolate(
                ColorMath.interpolate(UiColorUtils.getCardBorder(), UiColorUtils.getAccent(), toggleHover * 0.45F),
                UiColorUtils.getAccent(), togActive), animAlpha);
        Render2D.rect(x + 8.0F, modeY, modeW, modeH, togBg, 3.0F);
        Render2D.outline(x + 8.0F, modeY, modeW, modeH, 0.6F, togOl, 3.0F);
        float tw = Fonts.INTER_MEDIUM.getWidth("Toggle", 6.0F);
        int togTextCol = ColorMath.withAlpha(ColorMath.interpolate(UiColorUtils.getTextSoft(), ColorMath.WHITE, Math.max(togActive, toggleHover * 0.75F)), animAlpha);
        Fonts.INTER_MEDIUM.draw("Toggle", x + 8.0F + (modeW - tw) / 2.0F, modeY + (modeH - 6.0F) / 2.0F, 6.0F, togTextCol);

        int holdIdleBg = ColorMath.interpolate(ColorMath.rgba(24, 30, 42, 255), ColorMath.rgba(30, 38, 54, 255), holdHover);
        int holdBg = ColorMath.withAlpha(ColorMath.interpolate(holdIdleBg, ColorMath.withAlpha(UiColorUtils.getAccent(), 0.35F), holdActive), animAlpha);
        int holdOl = ColorMath.withAlpha(ColorMath.interpolate(
                ColorMath.interpolate(UiColorUtils.getCardBorder(), UiColorUtils.getAccent(), holdHover * 0.45F),
                UiColorUtils.getAccent(), holdActive), animAlpha);
        Render2D.rect(x + 12.0F + modeW, modeY, modeW, modeH, holdBg, 3.0F);
        Render2D.outline(x + 12.0F + modeW, modeY, modeW, modeH, 0.6F, holdOl, 3.0F);
        float hw = Fonts.INTER_MEDIUM.getWidth("Hold", 6.0F);
        int holdTextCol = ColorMath.withAlpha(ColorMath.interpolate(UiColorUtils.getTextSoft(), ColorMath.WHITE, Math.max(holdActive, holdHover * 0.75F)), animAlpha);
        Fonts.INTER_MEDIUM.draw("Hold", x + 12.0F + modeW + (modeW - hw) / 2.0F, modeY + (modeH - 6.0F) / 2.0F, 6.0F, holdTextCol);

        if (settingTarget instanceof SliderSettings slider) {
            float labelY = y + 57.0F;
            float slX = x + 8.0F;
            float slW = width - 16.0F;
            float slY = y + 66.0F;
            float slH = 8.0F;

            float min = slider.getMin();
            float max = slider.getMax();
            float val = slider.getBindValue();
            float targetProg = (max > min) ? MathHelper.clamp((val - min) / (max - min), 0.0F, 1.0F) : 0.0F;

            float speed = draggingOverride ? 0.50F : 0.22F;
            overrideProg = MathHelper.lerp(speed, overrideProg, targetProg);
            if (Math.abs(overrideProg - targetProg) < 0.0005F) overrideProg = targetProg;

            boolean hovered = mouseX >= slX && mouseX <= slX + slW && mouseY >= slY - 2.0F && mouseY <= slY + slH + 2.0F;
            float targetHov = (hovered || draggingOverride) ? 1.0F : 0.0F;
            overrideHover = MathHelper.lerp(14.0F * dt, overrideHover, targetHov);
            if (Math.abs(overrideHover - targetHov) < 0.001F) overrideHover = targetHov;

            if (Math.abs(val - overrideLastVal) > 0.0001F) {
                overrideChange = 1.0F;
                overrideChangeDir = (val > overrideLastVal) ? 1.0F : -1.0F;
                overrideLastVal = val;
            }
            overrideChange = MathHelper.lerp(12.0F * dt, overrideChange, 0.0F);
            if (overrideChange < 0.001F) overrideChange = 0.0F;

            float visSpeed = draggingOverride ? 28.0F * dt : 18.0F * dt;
            overrideVisualVal = MathHelper.lerp(Math.min(1.0F, visSpeed), overrideVisualVal, val);
            if (Math.abs(overrideVisualVal - val) < 0.002F) overrideVisualVal = val;

            Fonts.INTER_MEDIUM.draw("Value", slX, labelY, 5.5F, ColorMath.withAlpha(UiColorUtils.getTextSoft(), animAlpha));
            float displayVal = (draggingOverride && Math.abs(overrideVisualVal - val) > 0.01F) ? overrideVisualVal : val;
            String valStr = slider.isInteger() ? String.valueOf(Math.round(displayVal)) : String.format(Locale.US, "%.2f", displayVal);
            float vw = Fonts.INTER_MEDIUM.getWidth(valStr, 5.5F);
            int valCol = ColorMath.interpolate(ColorMath.WHITE, UiColorUtils.getAccent(), Math.max(overrideHover, overrideChange));

            Fonts.INTER_MEDIUM.draw(valStr, slX + slW - vw, labelY, 5.5F, ColorMath.withAlpha(valCol, animAlpha));

            SettingControlRenderer.renderSlider(context, slX, slY, slW, slH, overrideProg, Math.max(overrideHover, overrideChange), animAlpha);

            overrideTipAlpha = MathHelper.lerp(Math.min(1.0F, 16.0F * dt), overrideTipAlpha, draggingOverride ? 1.0F : 0.0F);
            if (overrideTipAlpha > 0.01F) {
                float tipW = vw + 9.0F;
                float tipH = 11.0F;
                float knobX = slX + overrideProg * slW;
                float tipX = MathHelper.clamp(knobX - tipW / 2.0F, slX - 4.0F, slX + slW - tipW + 4.0F);
                float tipY = slY - tipH - 2.0F;
                float tipA = animAlpha * overrideTipAlpha;
                Render2D.shadow(tipX, tipY, tipW, tipH, 3.0F, 5.0F, ColorMath.rgba(0, 0, 0, Math.round(80 * tipA)));
                Render2D.rect(tipX, tipY, tipW, tipH, ColorMath.withAlpha(ColorMath.rgba(16, 21, 31, 245), tipA), 3.0F);
                Render2D.outline(tipX, tipY, tipW, tipH, 0.55F, ColorMath.withAlpha(UiColorUtils.getAccent(), 0.7F * tipA), 3.0F);
                Fonts.INTER_BOLD.draw(valStr, tipX + (tipW - vw) / 2.0F, tipY + (tipH - 5.5F) / 2.0F, 5.5F, ColorMath.withAlpha(ColorMath.WHITE, tipA));
            }
        } else if (settingTarget instanceof RangeSetting range) {
            float labelY = y + 57.0F;
            float slX = x + 8.0F;
            float slW = width - 16.0F;
            float slY = y + 66.0F;
            float slH = 8.0F;

            float minBound = range.getRangeMin();
            float maxBound = range.getRangeMax();
            float v1 = range.getBindMin();
            float v2 = range.getBindMax();
            float targetP1 = (maxBound > minBound) ? MathHelper.clamp((v1 - minBound) / (maxBound - minBound), 0.0F, 1.0F) : 0.0F;
            float targetP2 = (maxBound > minBound) ? MathHelper.clamp((v2 - minBound) / (maxBound - minBound), 0.0F, 1.0F) : 1.0F;

            float speed1 = (draggingOverride && draggingOverrideKnob == 1) ? 0.50F : 0.22F;
            float speed2 = (draggingOverride && draggingOverrideKnob == 2) ? 0.50F : 0.22F;
            overrideRangeProg1 = MathHelper.lerp(speed1, overrideRangeProg1, targetP1);
            overrideRangeProg2 = MathHelper.lerp(speed2, overrideRangeProg2, targetP2);
            if (Math.abs(overrideRangeProg1 - targetP1) < 0.0005F) overrideRangeProg1 = targetP1;
            if (Math.abs(overrideRangeProg2 - targetP2) < 0.0005F) overrideRangeProg2 = targetP2;

            float k1X = slX + 1.5F + (slW - 3.0F) * overrideRangeProg1;
            float k2X = slX + 1.5F + (slW - 3.0F) * overrideRangeProg2;
            boolean h1 = Math.abs(mouseX - k1X) <= 6.0F && Math.abs(mouseY - (slY + slH / 2.0F)) <= 6.0F;
            boolean h2 = Math.abs(mouseX - k2X) <= 6.0F && Math.abs(mouseY - (slY + slH / 2.0F)) <= 6.0F;
            overrideHover = MathHelper.lerp(14.0F * dt, overrideHover, (h1 || (draggingOverride && draggingOverrideKnob == 1)) ? 1.0F : 0.0F);
            overrideHover2 = MathHelper.lerp(14.0F * dt, overrideHover2, (h2 || (draggingOverride && draggingOverrideKnob == 2)) ? 1.0F : 0.0F);

            if (Math.abs(v1 - overrideLastVal) > 0.0001F || Math.abs(v2 - overrideLastVal2) > 0.0001F) {
                overrideChange = 1.0F;
                overrideLastVal = v1;
                overrideLastVal2 = v2;
            }
            overrideChange = MathHelper.lerp(12.0F * dt, overrideChange, 0.0F);
            if (overrideChange < 0.001F) overrideChange = 0.0F;

            float visSpeed = draggingOverride ? 28.0F * dt : 18.0F * dt;
            overrideVisualVal = MathHelper.lerp(Math.min(1.0F, visSpeed), overrideVisualVal, v1);
            overrideVisualVal2 = MathHelper.lerp(Math.min(1.0F, visSpeed), overrideVisualVal2, v2);
            if (Math.abs(overrideVisualVal - v1) < 0.002F) overrideVisualVal = v1;
            if (Math.abs(overrideVisualVal2 - v2) < 0.002F) overrideVisualVal2 = v2;

            Fonts.INTER_MEDIUM.draw("Value", slX, labelY, 5.5F, ColorMath.withAlpha(UiColorUtils.getTextSoft(), animAlpha));
            float disp1 = (draggingOverride && Math.abs(overrideVisualVal - v1) > 0.01F) ? overrideVisualVal : v1;
            float disp2 = (draggingOverride && Math.abs(overrideVisualVal2 - v2) > 0.01F) ? overrideVisualVal2 : v2;
            String valStr = range.isInteger()
                    ? String.format(Locale.US, "%d - %d", Math.round(disp1), Math.round(disp2))
                    : String.format(Locale.US, "%.1f - %.1f", disp1, disp2);
            float vw = Fonts.INTER_MEDIUM.getWidth(valStr, 5.5F);
            int valCol = ColorMath.interpolate(ColorMath.WHITE, UiColorUtils.getAccent(), Math.max(Math.max(overrideHover, overrideHover2), overrideChange));
            Fonts.INTER_MEDIUM.draw(valStr, slX + slW - vw, labelY, 5.5F, ColorMath.withAlpha(valCol, animAlpha));

            SettingControlRenderer.renderRangeSlider(context, slX, slY, slW, slH, overrideRangeProg1, overrideRangeProg2,
                    Math.max(overrideHover, overrideChange), Math.max(overrideHover2, overrideChange), animAlpha);
        } else if (settingTarget instanceof SelectSetting sel) {
            float labelY = y + 55.0F;
            float boxX = x + 8.0F;
            float boxW = width - 16.0F;
            float boxY = y + 64.0F;
            float boxH = 14.0F;

            Fonts.INTER_MEDIUM.draw("Override", boxX, labelY, 5.5F, ColorMath.withAlpha(UiColorUtils.getTextSoft(), animAlpha));
            boolean hov = mouseX >= boxX && mouseX <= boxX + boxW && mouseY >= boxY && mouseY <= boxY + boxH;

            selectHover = MathHelper.lerp(14.0F * dt, selectHover, hov ? 1.0F : 0.0F);
            selectDropdownAnim = MathHelper.lerp(MathHelper.clamp(13.0F * dt, 0.04F, 0.30F), selectDropdownAnim, selectExpanded ? 1.0F : 0.0F);
            if (Math.abs(selectDropdownAnim - (selectExpanded ? 1.0F : 0.0F)) < 0.001F) {
                selectDropdownAnim = selectExpanded ? 1.0F : 0.0F;
            }

            int selBg = ColorMath.interpolate(ColorMath.rgba(24, 30, 42, 255), ColorMath.rgba(30, 38, 54, 255), selectHover);
            int selOl = ColorMath.interpolate(UiColorUtils.getCardBorder(), UiColorUtils.getAccent(), selectExpanded ? 0.90F : 0.45F * selectHover);
            Render2D.rect(boxX, boxY, boxW, boxH, ColorMath.withAlpha(selBg, animAlpha), 3.5F);
            Render2D.outline(boxX, boxY, boxW, boxH, 0.6F, ColorMath.withAlpha(selOl, animAlpha), 3.5F);

            String curOpt = sel.getBindSelected() != null ? sel.getBindSelected() : sel.getSelected();
            String disp = trimText(Fonts.INTER_MEDIUM, curOpt, boxW - 18.0F, 6.0F);
            Fonts.INTER_MEDIUM.draw(disp, boxX + 5.0F, boxY + (boxH - 6.0F) / 2.0F, 6.0F, ColorMath.withAlpha(ColorMath.WHITE, animAlpha));

            String arrow = selectExpanded ? "^" : "v";
            int arrowCol = ColorMath.interpolate(UiColorUtils.getTextMuted(), ColorMath.WHITE, Math.max(selectHover, selectExpanded ? 1.0F : 0.0F));
            Fonts.INTER_BOLD.draw(arrow, boxX + boxW - 9.0F, boxY + (boxH - 5.5F) / 2.0F, 5.5F, ColorMath.withAlpha(arrowCol, animAlpha));
        } else if (settingTarget instanceof MultiSelectSetting multi && multi.getList() != null) {
            float labelY = y + 55.0F;
            float boxX = x + 8.0F;
            float boxW = width - 16.0F;
            Fonts.INTER_MEDIUM.draw("Override", boxX, labelY, 5.5F, ColorMath.withAlpha(UiColorUtils.getTextSoft(), animAlpha));
            float oy = y + 64.0F;
            for (String opt : multi.getList()) {
                boolean active = multi.getBindSelected().contains(opt);
                boolean hov = mouseX >= boxX && mouseX <= boxX + boxW && mouseY >= oy && mouseY <= oy + 12.0F;
                float curAct = MathHelper.lerp(14.0F * dt, multiActive.getOrDefault(opt, active ? 1.0F : 0.0F), active ? 1.0F : 0.0F);
                float curHov = MathHelper.lerp(14.0F * dt, multiHover.getOrDefault(opt, 0.0F), hov ? 1.0F : 0.0F);
                multiActive.put(opt, curAct);
                multiHover.put(opt, curHov);

                int baseOptBg = ColorMath.interpolate(ColorMath.rgba(24, 30, 42, 255), ColorMath.rgba(30, 38, 54, 255), curHov * (1.0F - curAct));
                int optBg = ColorMath.interpolate(baseOptBg, ColorMath.withAlpha(UiColorUtils.getAccent(), 0.30F), curAct);
                int ol = ColorMath.interpolate(UiColorUtils.getCardBorder(), UiColorUtils.getAccent(), curAct);
                Render2D.rect(boxX, oy, boxW, 12.0F, ColorMath.withAlpha(optBg, animAlpha), 3.0F);
                Render2D.outline(boxX, oy, boxW, 12.0F, 0.55F, ColorMath.withAlpha(ol, animAlpha), 3.0F);
                String disp = trimText(Fonts.INTER_MEDIUM, opt, boxW - 8.0F, 5.8F);
                int tc = ColorMath.interpolate(UiColorUtils.getTextSoft(), ColorMath.WHITE, Math.max(curAct, curHov * 0.8F));
                Fonts.INTER_MEDIUM.draw(disp, boxX + 5.0F, oy + 3.0F, 5.8F, ColorMath.withAlpha(tc, animAlpha));
                oy += 14.0F;
            }
        }

        float visY = getVisibleRowY();
        float visX = x + 8.0F;
        float visW = width - 16.0F;
        float visH = 14.0F;
        boolean visHov = !closing && mouseX >= visX - 2.0F && mouseX <= visX + visW + 2.0F && mouseY >= visY && mouseY <= visY + visH;
        visibleHover = MathHelper.lerp(12.0F * dt, visibleHover, visHov ? 1.0F : 0.0F);

        if (visibleHover > 0.01F) {
            Render2D.rect(visX - 2.0F, visY, visW + 4.0F, visH, ColorMath.withAlpha(ColorMath.rgba(255, 255, 255, 14), visibleHover * animAlpha), 3.0F);
        }

        boolean bindVisible = isTargetBindVisible();
        visibleSwitchAnim.animate(bindVisible ? 1.0 : 0.0, 0.25, EasingFunctions.quartOut);
        visibleSwitchAnim.update();
        float visProg = visibleSwitchAnim.getValue();

        int eyeCol = ColorMath.withAlpha(ColorMath.interpolate(UiColorUtils.getTextMuted(), ColorMath.WHITE, Math.max(visProg * 0.7F, visibleHover * 0.85F)), animAlpha);
        float eyeX = visX;
        float eyeY = visY + (visH - 5.0F) / 2.0F;
        Render2D.outline(eyeX, eyeY, 8.0F, 5.0F, 0.7F, eyeCol, 2.5F);
        Render2D.rect(eyeX + 3.0F, eyeY + 1.5F, 2.0F, 2.0F, eyeCol, 1.0F);

        int visLabelCol = ColorMath.withAlpha(ColorMath.interpolate(UiColorUtils.getTextSoft(), ColorMath.WHITE, Math.max(visProg * 0.65F, visibleHover * 0.85F)), animAlpha);
        Fonts.INTER_MEDIUM.draw("Visible", visX + 12.0F, visY + (visH - 5.8F) / 2.0F, 5.8F, visLabelCol);

        float switchW = SettingControlRenderer.SWITCH_WIDTH;
        float switchH = SettingControlRenderer.SWITCH_HEIGHT;
        float switchX = visX + visW - switchW;
        float switchY = visY + (visH - switchH) / 2.0F;
        SettingControlRenderer.renderSwitch(context, switchX, switchY, visProg, animAlpha);

        float delY = getDeleteRowY();
        boolean delHov = !closing && mouseX >= visX - 2.0F && mouseX <= visX + visW + 2.0F && mouseY >= delY && mouseY <= delY + visH;
        deleteHover = MathHelper.lerp(12.0F * dt, deleteHover, delHov ? 1.0F : 0.0F);

        if (deleteHover > 0.01F) {
            Render2D.rect(visX - 2.0F, delY, visW + 4.0F, visH, ColorMath.withAlpha(ColorMath.rgba(239, 68, 68, 35), deleteHover * animAlpha), 3.0F);
        }
        int delCol = ColorMath.withAlpha(ColorMath.interpolate(ColorMath.rgba(220, 75, 75, 255), ColorMath.rgba(255, 95, 95, 255), deleteHover), animAlpha);
        Render2D.textureLinear(GuiTextures.IC_TRASH, visX, delY + (visH - 7.5F) / 2.0F, 7.5F, 7.5F, delCol);
        Fonts.INTER_MEDIUM.draw("Delete", visX + 12.0F, delY + (visH - 5.8F) / 2.0F, 5.8F, delCol);

        if (settingTarget instanceof SelectSetting sel && sel.getList() != null && !sel.getList().isEmpty() && selectDropdownAnim > 0.01F) {
            float dropX = x + 8.0F;
            float dropW = width - 16.0F;
            float dropY = y + 64.0F + 14.0F + 2.0F;
            float itemH = 12.0F;
            float dropH = (sel.getList().size() * itemH + 4.0F) * selectDropdownAnim;
            float dropAlpha = animAlpha * selectDropdownAnim;

            int dropShadow = ColorMath.rgba(0, 0, 0, Math.round(90 * dropAlpha));
            Render2D.shadow(dropX, dropY, dropW, dropH, 3.5F, 8.0F, dropShadow);

            float sx = cx + (dropX - 1.0F - cx) * scale;
            float sy = cy + (dropY - 1.0F - cy) * scale;
            float sw = (dropW + 2.0F) * scale;
            float sh = (dropH + 2.0F) * scale;
            boolean scissored = ScissorStackUtils.push(context, sx, sy, sw, sh);
            if (scissored) {
                int dropBg = ColorMath.withAlpha(ColorMath.rgba(16, 21, 31, 248), dropAlpha);
                Render2D.rect(dropX, dropY, dropW, dropH, dropBg, 3.5F);
                int dropOl = ColorMath.withAlpha(UiColorUtils.getCardBorder(), dropAlpha);
                Render2D.outline(dropX, dropY, dropW, dropH, 0.6F, dropOl, 3.5F);

                float slideY = (1.0F - selectDropdownAnim) * -4.0F;
                float textAlpha = animAlpha * MathHelper.clamp((selectDropdownAnim - 0.12F) / 0.88F, 0.0F, 1.0F);
                String curOpt = sel.getBindSelected() != null ? sel.getBindSelected() : sel.getSelected();
                float oy = dropY + 2.0F + slideY;
                for (String opt : sel.getList()) {
                    boolean active = opt.equals(curOpt);
                    boolean optHov = selectExpanded
                            && mouseY >= dropY && mouseY <= dropY + dropH
                            && mouseX >= dropX + 2.0F && mouseX <= dropX + dropW - 2.0F
                            && mouseY >= oy && mouseY <= oy + itemH;
                    float curHov = MathHelper.lerp(14.0F * dt, selectOptionHover.getOrDefault(opt, 0.0F), optHov ? 1.0F : 0.0F);
                    selectOptionHover.put(opt, curHov);

                    if ((active || curHov > 0.01F) && textAlpha > 0.01F) {
                        int itemBg = active
                                ? ColorMath.withAlpha(UiColorUtils.getAccent(), 0.25F * textAlpha)
                                : ColorMath.withAlpha(ColorMath.rgba(255, 255, 255, 18), curHov * textAlpha);
                        Render2D.rect(dropX + 2.0F, oy, dropW - 4.0F, itemH, itemBg, 2.5F);
                    }
                    if (textAlpha > 0.01F) {
                        String disp = trimText(Fonts.INTER_MEDIUM, opt, dropW - 10.0F, 5.6F);
                        int tc = active ? ColorMath.WHITE : ColorMath.interpolate(UiColorUtils.getTextSoft(), ColorMath.WHITE, curHov);
                        Fonts.INTER_MEDIUM.draw(disp, dropX + 5.0F, oy + (itemH - 5.6F) / 2.0F, 5.6F, ColorMath.withAlpha(tc, textAlpha));
                    }
                    oy += itemH;
                }
                ScissorStackUtils.pop(context);
            }
        }

        context.getMatrices().popMatrix();
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!isOpen() || closing) {
            return false;
        }

        if (listening) {
            if (button != 0) {
                setTargetKey(button, 0);
                listening = false;
                return true;
            }
        }

        if (selectExpanded && settingTarget instanceof SelectSetting sel && sel.getList() != null && !sel.getList().isEmpty()) {
            float dropX = x + 8.0F;
            float dropW = width - 16.0F;
            float dropY = y + 64.0F + 14.0F + 2.0F;
            float itemH = 12.0F;
            float dropH = sel.getList().size() * itemH + 4.0F;
            if (mouseX >= dropX && mouseX <= dropX + dropW && mouseY >= dropY && mouseY <= dropY + dropH) {
                if (button == 0) {
                    float oy = dropY + 2.0F;
                    for (String opt : sel.getList()) {
                        if (mouseY >= oy && mouseY <= oy + itemH) {
                            sel.setBindSelected(opt);
                            selectExpanded = false;
                            return true;
                        }
                        oy += itemH;
                    }
                }
                return true;
            }
            selectExpanded = false;
            float boxX = x + 8.0F;
            float boxW = width - 16.0F;
            float boxY = y + 64.0F;
            float boxH = 14.0F;
            if (mouseX >= boxX && mouseX <= boxX + boxW && mouseY >= boxY && mouseY <= boxY + boxH) {
                return true;
            }
        }

        if (!isMouseOver(mouseX, mouseY)) {
            close();
            return true;
        }

        float visY = getVisibleRowY();
        float visX = x + 8.0F;
        float visW = width - 16.0F;
        float visH = 14.0F;
        if (button == 0 && mouseX >= visX && mouseX <= visX + visW && mouseY >= visY && mouseY <= visY + visH) {
            setTargetBindVisible(!isTargetBindVisible());
            return true;
        }

        float delY = getDeleteRowY();
        if (button == 0 && mouseX >= visX && mouseX <= visX + visW && mouseY >= delY && mouseY <= delY + visH) {
            setTargetKey(GLFW.GLFW_KEY_UNKNOWN, 1);
            close();
            return true;
        }

        float bindW = width - 16.0F;
        float bindH = 14.0F;
        float bindX = x + 8.0F;
        float bindY = y + 18.0F;
        if (mouseX >= bindX && mouseX <= bindX + bindW && mouseY >= bindY && mouseY <= bindY + bindH) {
            if (button == 1) {
                setTargetKey(GLFW.GLFW_KEY_UNKNOWN, 1);
                listening = false;
                return true;
            }
            listening = !listening;
            return true;
        }

        float modeY = y + 38.0F;
        float modeW = (width - 20.0F) / 2.0F;
        float modeH = 14.0F;
        if (mouseX >= x + 8.0F && mouseX <= x + 8.0F + modeW && mouseY >= modeY && mouseY <= modeY + modeH) {
            setTargetHoldMode(false);
            return true;
        }

        if (mouseX >= x + 12.0F + modeW && mouseX <= x + 12.0F + modeW * 2.0F && mouseY >= modeY && mouseY <= modeY + modeH) {
            setTargetHoldMode(true);
            return true;
        }

        if (settingTarget instanceof SliderSettings slider && button == 0) {
            float slX = x + 8.0F;
            float slW = width - 16.0F;
            float slY = y + 64.0F;
            float slH = 12.0F;
            if (mouseX >= slX && mouseX <= slX + slW && mouseY >= slY && mouseY <= slY + slH) {
                draggingOverride = true;
                updateOverrideSlider(slider, slX, slW, mouseX);
                return true;
            }
        } else if (settingTarget instanceof RangeSetting range && button == 0) {
            float slX = x + 8.0F;
            float slW = width - 16.0F;
            float slY = y + 64.0F;
            float slH = 12.0F;
            if (mouseX >= slX && mouseX <= slX + slW && mouseY >= slY && mouseY <= slY + slH) {
                float minBound = range.getRangeMin();
                float maxBound = range.getRangeMax();
                float p1 = (maxBound > minBound) ? (range.getBindMin() - minBound) / (maxBound - minBound) : 0.0F;
                float p2 = (maxBound > minBound) ? (range.getBindMax() - minBound) / (maxBound - minBound) : 1.0F;
                float k1X = slX + 1.5F + (slW - 3.0F) * p1;
                float k2X = slX + 1.5F + (slW - 3.0F) * p2;
                draggingOverride = true;
                draggingOverrideKnob = RangeSetting.pickKnob(k1X, k2X, range.getBindMin(), range.getBindMax(), minBound, maxBound, mouseX);
                updateOverrideRange(range, slX, slW, mouseX, draggingOverrideKnob);
                return true;
            }
        } else if (settingTarget instanceof SelectSetting sel && sel.getList() != null && !sel.getList().isEmpty() && button == 0) {
            float boxX = x + 8.0F;
            float boxW = width - 16.0F;
            float boxY = y + 64.0F;
            float boxH = 14.0F;
            if (mouseX >= boxX && mouseX <= boxX + boxW && mouseY >= boxY && mouseY <= boxY + boxH) {
                selectExpanded = !selectExpanded;
                return true;
            }
        } else if (settingTarget instanceof MultiSelectSetting multi && multi.getList() != null && button == 0) {
            float boxX = x + 8.0F;
            float boxW = width - 16.0F;
            float oy = y + 64.0F;
            for (String opt : multi.getList()) {
                if (mouseX >= boxX && mouseX <= boxX + boxW && mouseY >= oy && mouseY <= oy + 12.0F) {
                    if (multi.getBindSelected().contains(opt)) {
                        multi.getBindSelected().remove(opt);
                    } else {
                        multi.getBindSelected().add(opt);
                    }
                    return true;
                }
                oy += 14.0F;
            }
        }

        return true;
    }

    public boolean mouseDragged(double mouseX, double mouseY, int button) {
        if (!isOpen() || closing || !draggingOverride || button != 0) {
            return false;
        }
        if (settingTarget instanceof SliderSettings slider) {
            updateOverrideSlider(slider, x + 8.0F, width - 16.0F, mouseX);
            return true;
        }
        if (settingTarget instanceof RangeSetting range) {
            updateOverrideRange(range, x + 8.0F, width - 16.0F, mouseX, draggingOverrideKnob);
            return true;
        }
        return false;
    }

    public void mouseReleased(int button) {
        if (button == 0) {
            draggingOverride = false;
            draggingOverrideKnob = 0;
        }
    }

    private void updateOverrideRange(RangeSetting range, float slX, float slW, double mouseX, int knob) {
        float minBound = range.getRangeMin();
        float maxBound = range.getRangeMax();
        float t = MathHelper.clamp((float) ((mouseX - slX) / slW), 0.0F, 1.0F);
        float val = minBound + t * (maxBound - minBound);
        if (range.isInteger()) {
            val = Math.round(val);
        } else {
            val = Math.round(val * 100.0F) / 100.0F;
        }
        if (knob == 1) {
            range.setBindMin(Math.min(val, range.getBindMax()));
        } else {
            range.setBindMax(Math.max(val, range.getBindMin()));
        }
    }

    private void updateOverrideSlider(SliderSettings slider, float slX, float slW, double mouseX) {
        float min = slider.getMin();
        float max = slider.getMax();
        float t = MathHelper.clamp((float) ((mouseX - slX) / slW), 0.0F, 1.0F);
        float val = min + t * (max - min);
        if (slider.isInteger()) {
            val = Math.round(val);
        } else {
            val = Math.round(val * 100.0F) / 100.0F;
        }
        slider.setBindValue(val);
    }

    public boolean keyPressed(KeyInput input) {
        if (!isOpen()) {
            return false;
        }

        if (listening) {
            int key = input.key();
            if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE) {
                setTargetKey(GLFW.GLFW_KEY_UNKNOWN, 1);
            } else {
                setTargetKey(key, 1);
            }
            listening = false;
            return true;
        }

        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }

        return false;
    }

    private static String trimText(ezdlc.util.render.font.Font font, String text, float maxW, float size) {
        if (font.getWidth(text, size) <= maxW) return text;
        StringBuilder sb = new StringBuilder(text);
        while (sb.length() > 1 && font.getWidth(sb + "...", size) > maxW) {
            sb.setLength(sb.length() - 1);
        }
        return sb + "...";
    }

    private static String getKeyName(int key) {
        if (key == GLFW.GLFW_KEY_UNKNOWN || key == -1) return "None";
        try {
            return net.minecraft.client.util.InputUtil.Type.KEYSYM.createFromCode(key).getLocalizedText().getString();
        } catch (Exception e) {
            String name = GLFW.glfwGetKeyName(key, 0);
            return name != null ? name.toUpperCase() : "Key " + key;
        }
    }
}
