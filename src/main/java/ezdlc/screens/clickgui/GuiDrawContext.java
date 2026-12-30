package ezdlc.screens.clickgui;

import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fStack;

public final class GuiDrawContext {

    private final DrawContext context;
    private float x;
    private float y;
    private float width;
    private float height;

    public GuiDrawContext(DrawContext context, float x, float y, float width, float height) {
        this.context = context;
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }

    public DrawContext getContext() {
        return context;
    }

    public float getX() {
        return x;
    }

    public float getY() {
        return y;
    }

    public float getWidth() {
        return width;
    }

    public float getHeight() {
        return height;
    }

    public GuiDrawContext setPosition(float x, float y) {
        this.x = x;
        this.y = y;
        return this;
    }

    public GuiDrawContext setSize(float width, float height) {
        this.width = width;
        this.height = height;
        return this;
    }

    public GuiDrawContext offset(float dx, float dy) {
        this.x += dx;
        this.y += dy;
        return this;
    }

    public GuiDrawContext inset(float pad) {
        this.x += pad;
        this.y += pad;
        this.width = Math.max(0.0F, this.width - pad * 2.0F);
        this.height = Math.max(0.0F, this.height - pad * 2.0F);
        return this;
    }

    public GuiDrawContext sub(float relX, float relY, float subW, float subH) {
        return new GuiDrawContext(this.context, this.x + relX, this.y + relY, subW, subH);
    }

    public GuiDrawContext fill(int color, CornerRadius radius) {
        if (width <= 0.0F || height <= 0.0F || (color >>> 24) == 0) {
            return this;
        }
        Render2D.rect(x, y, width, height, color,
                radius.getTopLeft(), radius.getTopRight(), radius.getBottomRight(), radius.getBottomLeft());
        return this;
    }

    public GuiDrawContext fill(int color) {
        return fill(color, CornerRadius.zero());
    }

    public GuiDrawContext gradient(int topColor, int bottomColor, CornerRadius radius) {
        if (width <= 0.0F || height <= 0.0F) {
            return this;
        }
        int[] colors = {topColor, topColor, bottomColor, bottomColor};
        Render2D.gradientRect(x, y, width, height, colors,
                radius.getTopLeft(), radius.getTopRight(), radius.getBottomRight(), radius.getBottomLeft());
        return this;
    }

    public GuiDrawContext border(float thickness, int color, CornerRadius radius) {
        if (width <= 0.0F || height <= 0.0F || (color >>> 24) == 0) {
            return this;
        }
        Render2D.outline(x, y, width, height, thickness, color,
                radius.getTopLeft(), radius.getTopRight(), radius.getBottomRight(), radius.getBottomLeft());
        return this;
    }

    public GuiDrawContext shadow(float shadowSize, int color, CornerRadius radius) {
        if (width <= 0.0F || height <= 0.0F || (color >>> 24) == 0) {
            return this;
        }
        Render2D.shadow(x, y, width, height,
                radius.getTopLeft(), radius.getTopRight(), radius.getBottomRight(), radius.getBottomLeft(),
                shadowSize, color);
        return this;
    }

    public GuiDrawContext text(String text, float relX, float relY, int color, float size) {
        if (text == null || text.isEmpty() || (color >>> 24) == 0) {
            return this;
        }
        Fonts.DEFAULT.draw(text, this.x + relX, this.y + relY, size, color);
        return this;
    }

    public GuiDrawContext textBold(String text, float relX, float relY, int color, float size) {
        if (text == null || text.isEmpty() || (color >>> 24) == 0) {
            return this;
        }
        Fonts.BOLD.draw(text, this.x + relX, this.y + relY, size, color);
        return this;
    }

    public GuiDrawContext textInter(String text, float relX, float relY, int color, float size) {
        if (text == null || text.isEmpty() || (color >>> 24) == 0) {
            return this;
        }
        Fonts.INTER.draw(text, this.x + relX, this.y + relY, size, color);
        return this;
    }

    public GuiDrawContext textCentered(String text, float relY, int color, float size) {
        if (text == null || text.isEmpty() || (color >>> 24) == 0) {
            return this;
        }
        float tw = Fonts.DEFAULT.getWidth(text, size);
        float tx = this.x + (this.width - tw) / 2.0F;
        Fonts.DEFAULT.draw(text, tx, this.y + relY, size, color);
        return this;
    }

    public GuiDrawContext textRight(String text, float rightPad, float relY, int color, float size) {
        if (text == null || text.isEmpty() || (color >>> 24) == 0) {
            return this;
        }
        float tw = Fonts.DEFAULT.getWidth(text, size);
        float tx = this.x + this.width - rightPad - tw;
        Fonts.DEFAULT.draw(text, tx, this.y + relY, size, color);
        return this;
    }

    public GuiDrawContext texture(Identifier id, float relX, float relY, float iconW, float iconH, int color) {
        if (id == null || iconW <= 0.0F || iconH <= 0.0F || (color >>> 24) == 0) {
            return this;
        }
        Render2D.texture(id, this.x + relX, this.y + relY, iconW, iconH, color);
        return this;
    }

    public GuiDrawContext textureLinear(Identifier id, float relX, float relY, float iconW, float iconH, int color) {
        if (id == null || iconW <= 0.0F || iconH <= 0.0F || (color >>> 24) == 0) {
            return this;
        }
        Render2D.textureLinear(id, this.x + relX, this.y + relY, iconW, iconH, color);
        return this;
    }

    public boolean contains(double mouseX, double mouseY) {
        return mouseX >= this.x && mouseX <= this.x + this.width && mouseY >= this.y && mouseY <= this.y + this.height;
    }

    public static void drawCaret(DrawContext context, float cx, float cy, float size, float rotationDeg, int color) {
        if ((color >>> 24) == 0 || size <= 0.0F) {
            return;
        }
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(cx, cy);
        if (rotationDeg != 0.0F) {
            matrices.rotate((float) Math.toRadians(rotationDeg));
        }
        float h = size * 0.5F;
        float w = size * 0.35F;
        Render2D.rect(-w, -h, w * 2.0F, 1.2F, color);
        Render2D.rect(w - 1.2F, -h, 1.2F, h * 2.0F, color);
        matrices.popMatrix();
    }
}
