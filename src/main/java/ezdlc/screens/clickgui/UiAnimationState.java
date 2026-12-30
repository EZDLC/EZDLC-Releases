package ezdlc.screens.clickgui;

import net.minecraft.client.gui.DrawContext;

public final class UiAnimationState {

    private float targetScroll;
    private float currentScroll;
    private float minScroll;
    private final AnimationTimeline scrollAnim = new AnimationTimeline();
    private final AnimationTimeline scrollbarAnim = new AnimationTimeline();
    private final AnimationTimeline thumbHoverAnim = new AnimationTimeline();

    private float barX;
    private float barY;
    private float barHeight;
    private float thumbY;
    private float thumbHeight;

    private boolean scrollable;
    private boolean dragging;
    private boolean hovered;
    private float dragStartMouseY;
    private float dragStartScroll;
    private boolean autoHide = false;
    private long lastScrollTime;
    private float minThumbHeight = 18.0F;

    public UiAnimationState setAutoHide(boolean autoHide) {
        this.autoHide = autoHide;
        return this;
    }

    public UiAnimationState setMinThumbHeight(float minThumbHeight) {
        this.minThumbHeight = minThumbHeight;
        return this;
    }

    public void update(float contentHeight, float viewportHeight) {
        float oldMin = this.minScroll;
        float oldTarget = this.targetScroll;
        boolean wasAtBottom = this.minScroll < 0.0F && this.targetScroll <= this.minScroll + 0.5F;
        this.minScroll = Math.min(0.0F, viewportHeight - contentHeight);

        if (wasAtBottom && this.minScroll < oldMin) {
            this.targetScroll = this.minScroll;
        } else {
            this.targetScroll = clamp(this.targetScroll, this.minScroll, 0.0F);
        }

        if (this.dragging) {
            this.scrollAnim.setValue(this.targetScroll);
        } else if (this.minScroll != oldMin && this.targetScroll != oldTarget && !this.scrollAnim.isRunning()) {
            this.scrollAnim.setValue(this.targetScroll);
        } else {
            this.scrollAnim.update();
            this.scrollAnim.animate(this.targetScroll, 0.18F, EasingFunctions.expoOut);
        }

        this.currentScroll = this.scrollAnim.getValue();

        boolean needsScroll = contentHeight > viewportHeight + 0.5F || Math.abs(this.currentScroll - this.targetScroll) > 0.5F;
        boolean showBar = needsScroll;
        if (this.autoHide) {
            showBar = needsScroll && (this.dragging || this.hovered || System.currentTimeMillis() - this.lastScrollTime < 800L);
        }

        this.scrollbarAnim.update();
        this.scrollbarAnim.animate(showBar ? 1.0 : 0.0, 0.25, EasingFunctions.quadOut, true);

        float hoverTarget = this.dragging ? 1.0F : (this.hovered ? 0.55F : 0.0F);
        this.thumbHoverAnim.update();
        this.thumbHoverAnim.animate(hoverTarget, 0.18F, EasingFunctions.quadOut, true);
    }

    public void scroll(double delta) {
        if (this.minScroll >= 0.0F) {
            this.targetScroll = 0.0F;
        } else {
            float step = (float) (delta * 22.0);
            this.targetScroll = clamp(this.targetScroll + step, this.minScroll, 0.0F);
            this.lastScrollTime = System.currentTimeMillis();
        }
    }

    public void scrollTo(float offset) {
        if (this.minScroll >= 0.0F) {
            this.targetScroll = 0.0F;
        } else {
            this.targetScroll = clamp(offset, this.minScroll, 0.0F);
            this.lastScrollTime = System.currentTimeMillis();
        }
    }

    public boolean mouseClicked(double mouseX, double mouseY) {
        if (!this.scrollable || this.minScroll >= 0.0F) {
            return false;
        }

        if (!isMouseOver(mouseX, mouseY)) {
            return false;
        }

        this.lastScrollTime = System.currentTimeMillis();
        boolean overThumb = mouseY >= this.thumbY - 4.0F && mouseY <= this.thumbY + this.thumbHeight + 4.0F;
        if (overThumb) {
            this.dragging = true;
            this.dragStartMouseY = (float) mouseY;
            this.dragStartScroll = this.targetScroll;
            return true;
        }

        float availableTrack = this.barHeight - this.thumbHeight;
        if (availableTrack > 0.0F) {
            float relativeY = (float) mouseY - this.barY - this.thumbHeight / 2.0F;
            float factor = clamp(relativeY / availableTrack, 0.0F, 1.0F);
            this.targetScroll = this.minScroll * factor;
            this.dragging = true;
            this.dragStartMouseY = (float) mouseY;
            this.dragStartScroll = this.targetScroll;
        }

        return true;
    }

    public boolean mouseDragged(double mouseX, double mouseY) {
        if (!this.dragging) {
            return false;
        }

        float availableTrack = this.barHeight - this.thumbHeight;
        if (availableTrack <= 0.0F) {
            return true;
        }

        float deltaY = (float) mouseY - this.dragStartMouseY;
        float factor = this.minScroll / availableTrack;
        this.targetScroll = clamp(this.dragStartScroll + deltaY * factor, this.minScroll, 0.0F);
        this.lastScrollTime = System.currentTimeMillis();
        return true;
    }

    public void mouseReleased() {
        this.dragging = false;
    }

    public void updateHover(double mouseX, double mouseY) {
        this.hovered = this.scrollable && isMouseOver(mouseX, mouseY);
    }

    public boolean isDragging() {
        return this.dragging;
    }

    private boolean isMouseOver(double mouseX, double mouseY) {
        boolean inX = mouseX >= this.barX - 4.0F && mouseX <= this.barX + 2.0F + 4.0F;
        boolean inY = mouseY >= this.barY && mouseY <= this.barY + this.barHeight;
        return inX && inY;
    }

    public void render(DrawContext context, float x, float y, float height, float contentHeight, float alpha) {
        boolean canScroll = contentHeight > height + 0.5F || Math.abs(this.currentScroll - this.targetScroll) > 0.5F;
        this.scrollable = canScroll;
        this.barX = x;
        this.barY = y;
        this.barHeight = height;

        float totalSpan = Math.max(contentHeight, height + Math.abs(this.currentScroll));
        float calculatedThumbHeight = Math.min(height, Math.max(this.minThumbHeight, height * (height / totalSpan)));
        float progress = this.minScroll == 0.0F ? (this.currentScroll < 0.0F ? 1.0F : 0.0F) : this.currentScroll / this.minScroll;
        progress = clamp(progress, 0.0F, 1.0F);

        float calculatedThumbY = y + (height - calculatedThumbHeight) * progress;
        this.thumbY = calculatedThumbY;
        this.thumbHeight = calculatedThumbHeight;

        float barAlpha = alpha * this.scrollbarAnim.getValue();
        if (barAlpha <= 0.001F || !canScroll) {
            return;
        }

        float hoverProgress = this.thumbHoverAnim.getValue();
        float thumbAlpha = 0.55F + 0.4F * hoverProgress;
        float expand = hoverProgress * 0.6F;
        float drawX = x - expand * 0.5F;
        float drawW = 2.0F + expand;
        float radius = 1.5F + expand * 0.25F;

        new GuiDrawContext(context, x, y, 2.0F, height)
                .fill(UiColorUtils.withAlpha(UiColorUtils.getCardBackground(), 0.3F * barAlpha), CornerRadius.of(1.5F));

        new GuiDrawContext(context, drawX, calculatedThumbY, drawW, calculatedThumbHeight)
                .fill(UiColorUtils.withAlpha(UiColorUtils.getAccent(), thumbAlpha * barAlpha), CornerRadius.of(radius));
    }

    public float getScroll() {
        return this.currentScroll;
    }

    public float getMinScroll() {
        return this.minScroll;
    }

    public float getTargetScroll() {
        return this.targetScroll;
    }

    public void setScroll(float scroll) {
        this.targetScroll = scroll;
        this.currentScroll = scroll;
        this.scrollAnim.setValue(scroll);
    }

    public void reset() {
        this.targetScroll = 0.0F;
        this.currentScroll = 0.0F;
        this.minScroll = 0.0F;
        this.dragging = false;
        this.hovered = false;
        this.scrollAnim.setValue(0.0);
        this.scrollbarAnim.setValue(0.0);
        this.thumbHoverAnim.setValue(0.0);
    }

    private float clamp(float val, float min, float max) {
        return Math.max(min, Math.min(max, val));
    }
}
