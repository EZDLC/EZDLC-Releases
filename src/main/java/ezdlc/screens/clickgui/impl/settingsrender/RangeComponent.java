package ezdlc.screens.clickgui.impl.settingsrender;

import ezdlc.modules.module.setting.implement.RangeSetting;
import ezdlc.util.interfaces.AbstractSettingComponent;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;
import ezdlc.util.sounds.SoundManager;

import net.minecraft.client.gui.DrawContext;
import org.lwjgl.glfw.GLFW;

import java.awt.*;
import java.util.Locale;

public class RangeComponent extends AbstractSettingComponent {
    private final RangeSetting rangeSetting;

    private boolean draggingMin = false;
    private boolean draggingMax = false;

    private float animatedMinPerc = 0f;
    private float animatedMaxPerc = 1f;

    private float knobAnimMin = 0f;
    private float knobAnimMax = 0f;

    private float hoverAnimation = 0f;

    private long lastUpdateTime = System.currentTimeMillis();

    private static final float ANIMATION_SPEED = 8f;
    private static final float FAST_ANIMATION_SPEED = 12f;
    private static final float KNOB_RADIUS = 2.5f;

    public RangeComponent(RangeSetting setting) {
        super(setting);
        this.rangeSetting = setting;

        float range = rangeSetting.getRangeMax() - rangeSetting.getRangeMin();
        if (range > 0) {
            animatedMinPerc = (rangeSetting.getMin() - rangeSetting.getRangeMin()) / range;
            animatedMaxPerc = (rangeSetting.getMax() - rangeSetting.getRangeMin()) / range;
        }
    }

    private float getDeltaTime() {
        long currentTime = System.currentTimeMillis();
        float deltaTime = Math.min((currentTime - lastUpdateTime) / 1000f, 0.1f);
        lastUpdateTime = currentTime;
        return deltaTime;
    }

    private float lerp(float current, float target, float speed) {
        float diff = target - current;
        if (Math.abs(diff) < 0.001f) return target;
        return current + diff * Math.min(speed, 1f);
    }

    private int clampAlpha(float alpha) {
        return Math.max(0, Math.min(255, (int) alpha));
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        if (draggingMin || draggingMax) {
            updateValue(mouseX);
        }

        float deltaTime = getDeltaTime();
        updateAnimations(mouseX, mouseY, deltaTime);

        int iconAlpha = (int)(200 * alphaMultiplier);
        Fonts.GUI_ICONS.draw("H", x - 0.5f, y + 0.5f, 9,
                new Color(210, 210, 210, iconAlpha).getRGB());

        Fonts.BOLD.draw(rangeSetting.getName(), x + 9.5f, y + 1f, 6,
                applyAlpha(new Color(210, 210, 220, 200)).getRGB());

        renderValueText(mouseX, mouseY);
        renderSliderTrack();
    }

    private void updateAnimations(int mouseX, int mouseY, float deltaTime) {
        float range = rangeSetting.getRangeMax() - rangeSetting.getRangeMin();
        float targetMinPerc = range > 0 ? (rangeSetting.getMin() - rangeSetting.getRangeMin()) / range : 0f;
        float targetMaxPerc = range > 0 ? (rangeSetting.getMax() - rangeSetting.getRangeMin()) / range : 1f;

        animatedMinPerc = lerp(animatedMinPerc, targetMinPerc, deltaTime * ANIMATION_SPEED);
        animatedMaxPerc = lerp(animatedMaxPerc, targetMaxPerc, deltaTime * ANIMATION_SPEED);

        float targetKnobMin = draggingMin ? 1f : 0f;
        float targetKnobMax = draggingMax ? 1f : 0f;
        knobAnimMin = lerp(knobAnimMin, targetKnobMin, deltaTime * FAST_ANIMATION_SPEED);
        knobAnimMax = lerp(knobAnimMax, targetKnobMax, deltaTime * FAST_ANIMATION_SPEED);

        boolean hoverValue = isValueHover(mouseX, mouseY);
        float hoverTarget = hoverValue ? 1f : 0f;
        hoverAnimation = lerp(hoverAnimation, hoverTarget, deltaTime * ANIMATION_SPEED);
    }

    private void renderValueText(int mouseX, int mouseY) {
        String minText = rangeSetting.isInteger()
                ? String.valueOf(rangeSetting.getMinInt())
                : ezdlc.screens.clickgui.ClickGuiPanel.formatFloat(rangeSetting.getMin());
        String maxText = rangeSetting.isInteger()
                ? String.valueOf(rangeSetting.getMaxInt())
                : ezdlc.screens.clickgui.ClickGuiPanel.formatFloat(rangeSetting.getMax());
        String fullText = minText + "-" + maxText;

        float textWidth = Fonts.BOLD.getWidth(fullText, 5);
        float baseX = x + width - textWidth - 4;
        float textY = y + 2f;

        if (hoverAnimation > 0.01f) {
            int outlineAlpha = clampAlpha(120 * hoverAnimation * alphaMultiplier);
            Render2D.outline(baseX - 2, textY - 1, textWidth + 4, 8, 0.1f,
                    new Color(180, 180, 180, outlineAlpha).getRGB(), 2f);
        }

        int textAlpha = clampAlpha(160 * alphaMultiplier);
        Fonts.BOLD.draw(fullText, baseX, textY, 5,
                new Color(100, 100, 105, textAlpha).getRGB());
    }

    private void renderSliderTrack() {
        float sliderY = y + 11;
        float sliderHeight = 2.5f;
        float sliderPadding = 1f;
        float trackWidth = width - 2;

        Render2D.rect(x + sliderPadding, sliderY, trackWidth, sliderHeight,
                applyAlpha(new Color(60, 60, 65, 220)).getRGB(), 2f);

        float startX = x + sliderPadding + trackWidth * animatedMinPerc;
        float endX = x + sliderPadding + trackWidth * animatedMaxPerc;
        if (endX - startX > 0) {
            Render2D.rect(startX, sliderY, endX - startX, sliderHeight,
                    applyAlpha(new Color(130, 130, 135, 230)).getRGB(), 2f);
        }

        renderKnob(startX, sliderY, sliderHeight, knobAnimMin, draggingMin);
        renderKnob(endX, sliderY, sliderHeight, knobAnimMax, draggingMax);
    }

    private void renderKnob(float knobCenterX, float trackCenterY, float trackHeight,
                            float anim, boolean isDragging) {
        float baseSize = 5f;
        float knobSize = baseSize + anim * 1f;
        float knobX = knobCenterX - knobSize / 2f;
        float knobY = trackCenterY + trackHeight / 2f - knobSize / 2f;

        float minX = x + 1f - knobSize / 2f;
        float maxX = x + width - 1f - knobSize / 2f;
        knobX = Math.max(minX, Math.min(knobX, maxX));

        Render2D.rect(knobX, knobY, knobSize, knobSize,
                applyAlpha(new Color(180, 180, 185, 255)).getRGB(),
                knobSize / 2f);
    }

    private boolean isValueHover(double mouseX, double mouseY) {
        String minText = rangeSetting.isInteger()
                ? String.valueOf(rangeSetting.getMinInt())
                : String.format(Locale.US, "%.1f", rangeSetting.getMin());
        String maxText = rangeSetting.isInteger()
                ? String.valueOf(rangeSetting.getMaxInt())
                : String.format(Locale.US, "%.1f", rangeSetting.getMax());
        String fullText = minText + "-" + maxText;

        float textWidth = Fonts.BOLD.getWidth(fullText, 5);
        float boxX = x + width - textWidth - 6;
        return mouseX >= boxX && mouseX <= boxX + textWidth + 6 &&
                mouseY >= y && mouseY <= y + 10;
    }

    private boolean isSliderTrackHover(double mouseX, double mouseY) {
        float sliderY = y + 11;
        return mouseX >= x && mouseX <= x + width &&
                mouseY >= sliderY - 2 && mouseY <= sliderY + 4;
    }

    private void startDragging(double mouseX) {
        float trackPadding = 1f;
        float trackWidth = width - 2;
        float minKnobX = x + trackPadding + trackWidth * animatedMinPerc;
        float maxKnobX = x + trackPadding + trackWidth * animatedMaxPerc;

        float distToMin = (float) Math.abs(mouseX - minKnobX);
        float distToMax = (float) Math.abs(mouseX - maxKnobX);

        if (distToMin < distToMax) {
            draggingMin = true;
            draggingMax = false;
        } else if (distToMax < distToMin) {
            draggingMin = false;
            draggingMax = true;
        } else {
            if (mouseX < minKnobX) {
                draggingMin = true;
                draggingMax = false;
            } else {
                draggingMin = false;
                draggingMax = true;
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return false;

        if (isSliderTrackHover(mouseX, mouseY)) {
            startDragging(mouseX);
            updateValue(mouseX);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) {
            if (draggingMin || draggingMax) {
                draggingMin = false;
                draggingMax = false;
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (button == 0 && (draggingMin || draggingMax)) {
            updateValue(mouseX);
            return true;
        }
        return false;
    }

    private void updateValue(double mouseX) {
        float trackPadding = 1f;
        float trackWidth = width - 2;
        float percentage = (float) ((mouseX - x - trackPadding) / trackWidth);
        percentage = Math.max(0f, Math.min(1f, percentage));

        float range = rangeSetting.getRangeMax() - rangeSetting.getRangeMin();
        float newValue = rangeSetting.getRangeMin() + percentage * range;

        if (rangeSetting.isInteger()) {
            newValue = Math.round(newValue);
        } else {
            newValue = Math.round(newValue * 100.0F) / 100.0F;
        }

        boolean changed = false;

        if (draggingMin) {
            float oldMin = rangeSetting.getMin();
            if (newValue > rangeSetting.getMax()) {
                newValue = rangeSetting.getMax();
            }
            rangeSetting.setMin(newValue);
            if (rangeSetting.getMin() != oldMin) changed = true;
        } else if (draggingMax) {
            float oldMax = rangeSetting.getMax();
            if (newValue < rangeSetting.getMin()) {
                newValue = rangeSetting.getMin();
            }
            rangeSetting.setMax(newValue);
            if (rangeSetting.getMax() != oldMax) changed = true;
        }

        if (changed) {
            SoundManager.playSound(SoundManager.SLIDER);
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return false;
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        return false;
    }

    @Override
    public void tick() {}

    @Override
    public boolean isHover(double mouseX, double mouseY) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
    }
}