package ezdlc.util.render;

import ezdlc.util.render.font.Fonts;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteContents;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import ezdlc.Initialization;
import ezdlc.util.ColorUtil;
import ezdlc.util.render.pipeline.Arc2D;
import ezdlc.util.render.pipeline.ArcOutline2D;

import java.util.ArrayList;
import java.util.List;

public class Render2D {

    private static boolean inOverlayMode = false;
    private static boolean savedDepthTest = false;
    private static boolean savedDepthMask = false;
    private static boolean savedBlend = false;

    private static final Identifier BACKGROUND_TEXTURE = Identifier.of("ezdlc", "textures/menu/backmenu.png");

    private static final List<Runnable> OVERRIDE_TASKS = new ArrayList<>();
    private static final float Z_OVERRIDE = 0.0f;
    private static final float FIXED_GUI_SCALE = 2.0f;

    public static int getFixedScaledWidth() {
        var window = MinecraftClient.getInstance().getWindow();
        return (int) Math.ceil((double) window.getFramebufferWidth() / getFixedGuiScale());
    }

    public static int getFixedScaledHeight() {
        var window = MinecraftClient.getInstance().getWindow();
        return (int) Math.ceil((double) window.getFramebufferHeight() / getFixedGuiScale());
    }

    public static float getFixedGuiScale() {
        float base = FIXED_GUI_SCALE * UiScaleManager.getScaleMultiplier();
        var window = MinecraftClient.getInstance().getWindow();
        if (window == null || window.getWidth() <= 0) {
            return base;
        }
        float contentScale = (float) window.getFramebufferWidth() / (float) window.getWidth();
        if (contentScale > 1.25f) {
            return base * contentScale;
        }
        return base;
    }

    public static float getScaleMultiplier() {
        MinecraftClient client = MinecraftClient.getInstance();
        float currentScale = (float) client.getWindow().getScaleFactor();
        return getFixedGuiScale() / currentScale;
    }

    public static float toFixedCoord(double realCoord) {
        MinecraftClient client = MinecraftClient.getInstance();
        float currentScale = (float) client.getWindow().getScaleFactor();
        return (float) (realCoord * currentScale / getFixedGuiScale());
    }

    public static void beginOverlay() {
        inOverlayMode = true;

        savedDepthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        savedDepthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        savedBlend = GL11.glIsEnabled(GL11.GL_BLEND);

        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(false);
        GL11.glEnable(GL11.GL_BLEND);
        GL14.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
    }

    public static void endOverlay() {
        if (savedDepthMask) {
            GL11.glDepthMask(true);
        }
        if (savedDepthTest) {
            GL11.glEnable(GL11.GL_DEPTH_TEST);
        } else {
            GL11.glDisable(GL11.GL_DEPTH_TEST);
        }
        if (!savedBlend) {
            GL11.glDisable(GL11.GL_BLEND);
        }

        inOverlayMode = false;
    }

    public static void clearDepth() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.getFramebuffer() != null) {
            GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
        }
    }

    public static void enableBlend() {
        GL11.glEnable(GL11.GL_BLEND);
        GL14.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
    }

    public static void disableBlend() {
        GL11.glDisable(GL11.GL_BLEND);
    }

    public static void enableDepthTest() {
        GL11.glEnable(GL11.GL_DEPTH_TEST);
    }

    public static void disableDepthTest() {
        GL11.glDisable(GL11.GL_DEPTH_TEST);
    }

    public static void depthMask(boolean mask) {
        GL11.glDepthMask(mask);
    }

    public static void backgroundImage(float opacity) {
        backgroundImage(opacity, 1.0f);
    }

    public static void centeredText(String text) {
        centeredText(text, 9f, 10, (0x00FFFFFF) | 0xFF000000);
    }

    public static void centeredText(String text, int color) {
        centeredText(text, 9f, 10, color);
    }

    public static void centeredText(String text, float fontSize) {
        centeredText(text, fontSize, 10, (0x00FFFFFF) | 0xFF000000);
    }

    public static void centeredText(String text, float fontSize, int color) {
        centeredText(text, fontSize, 10, color);
    }

    public static void centeredText(String text, float fontSize, float y, int color) {
        int centerX = getFixedScaledWidth() / 2;
        float textX = centerX - Fonts.DEFAULT.getWidth(text, fontSize) / 2f;

        Fonts.DEFAULT.draw(text, textX, getFixedScaledHeight() / 2f + y, fontSize, color);
    }

    public static void centeredText(String text, float fontSize, float y) {
        centeredText(text, fontSize, y, (0x00FFFFFF) | 0xFF000000);
    }

    public static void backgroundImage(float opacity, float zoom) {
        int screenWidth = getFixedScaledWidth();
        int screenHeight = getFixedScaledHeight();

        float zoomedWidth = screenWidth * zoom;
        float zoomedHeight = screenHeight * zoom;
        float offsetX = (screenWidth - zoomedWidth) / 2f;
        float offsetY = (screenHeight - zoomedHeight) / 2f;

        int alpha = (int) (opacity * 255);
        int color = (alpha << 24) | 0xFFFFFF;
        texture(BACKGROUND_TEXTURE, offsetX, offsetY, zoomedWidth, zoomedHeight, color);
    }

    public static void backgroundImage(float x, float y, float width, float height, float opacity) {
        int alpha = (int) (opacity * 255);
        int color = (alpha << 24) | 0xFFFFFF;
        texture(BACKGROUND_TEXTURE, x, y, width, height, color);
    }

    public static void rect(float x, float y, float width, float height, int color) {
        int[] colors = ColorUtil.solid(color);
        float[] radii = {0, 0, 0, 0};
        Initialization.getInstance().getManager().getRenderCore().getRectPipeline()
                .drawRect(x, y, width, height, colors, radii);
    }

    public static void rect(float x, float y, float width, float height, int color, float radius) {
        int[] colors = ColorUtil.solid(color);
        float[] radii = {radius, radius, radius, radius};
        Initialization.getInstance().getManager().getRenderCore().getRectPipeline()
                .drawRect(x, y, width, height, colors, radii);
    }

    public static void rect(float x, float y, float width, float height, int color,
                            float topLeft, float topRight, float bottomRight, float bottomLeft) {
        int[] colors = ColorUtil.solid(color);
        float[] radii = {topLeft, topRight, bottomRight, bottomLeft};
        Initialization.getInstance().getManager().getRenderCore().getRectPipeline()
                .drawRect(x, y, width, height, colors, radii);
    }

    public static void gradientRect(float x, float y, float width, float height,
                                    int[] colors, float radius) {
        float[] radii = {radius, radius, radius, radius};
        Initialization.getInstance().getManager().getRenderCore().getRectPipeline()
                .drawRect(x, y, width, height, colors, radii);
    }

    public static void gradientRect(float x, float y, float width, float height,
                                    int[] colors, float topLeft, float topRight,
                                    float bottomRight, float bottomLeft) {
        float[] radii = {topLeft, topRight, bottomRight, bottomLeft};
        Initialization.getInstance().getManager().getRenderCore().getRectPipeline()
                .drawRect(x, y, width, height, colors, radii);
    }

    public static void gradientRect9(float x, float y, float width, float height,
                                     int topLeft, int topCenter, int topRight,
                                     int leftCenter, int center, int rightCenter,
                                     int bottomLeft, int bottomCenter, int bottomRight,
                                     float radius) {
        int[] colors = {topLeft, topCenter, topRight, leftCenter, center, rightCenter, bottomLeft, bottomCenter, bottomRight};
        float[] radii = {radius, radius, radius, radius};
        Initialization.getInstance().getManager().getRenderCore().getRectPipeline()
                .drawRect(x, y, width, height, colors, radii);
    }

    public static void gradientRect9(float x, float y, float width, float height,
                                     int[] colors9, float radius) {
        float[] radii = {radius, radius, radius, radius};
        Initialization.getInstance().getManager().getRenderCore().getRectPipeline()
                .drawRect(x, y, width, height, colors9, radii);
    }

    public static void gradientRect9(float x, float y, float width, float height,
                                     int[] colors9, float topLeft, float topRight,
                                     float bottomRight, float bottomLeft) {
        float[] radii = {topLeft, topRight, bottomRight, bottomLeft};
        Initialization.getInstance().getManager().getRenderCore().getRectPipeline()
                .drawRect(x, y, width, height, colors9, radii);
    }

    public static void gradientRect9(float x, float y, float width, float height,
                                     int topLeft, int topCenter, int topRight,
                                     int leftCenter, int center, int rightCenter,
                                     int bottomLeft, int bottomCenter, int bottomRight,
                                     float radius, float innerBlur) {
        int[] colors = {topLeft, topCenter, topRight, leftCenter, center, rightCenter, bottomLeft, bottomCenter, bottomRight};
        float[] radii = {radius, radius, radius, radius};
        Initialization.getInstance().getManager().getRenderCore().getRectPipeline()
                .drawRect(x, y, width, height, colors, radii, innerBlur);
    }

    public static void gradientRect9(float x, float y, float width, float height,
                                     int[] colors9, float radius, float innerBlur) {
        float[] radii = {radius, radius, radius, radius};
        Initialization.getInstance().getManager().getRenderCore().getRectPipeline()
                .drawRect(x, y, width, height, colors9, radii, innerBlur);
    }

    public static void outline(float x, float y, float width, float height, float thickness, int color) {
        int[] colors = ColorUtil.solid8(color);
        float[] thicknesses = {thickness, thickness, thickness, thickness, thickness, thickness, thickness, thickness};
        float[] radii = {0, 0, 0, 0};
        Initialization.getInstance().getManager().getRenderCore().getOutlinePipeline()
                .drawOutline(x, y, width, height, colors, thicknesses, radii, 1.0f);
    }

    public static void drawCircle(float centerX, float centerY, float radius, float thickness, int color) {
        outline(centerX - radius, centerY - radius, radius * 2.0F, radius * 2.0F, thickness, color, radius);
    }

    public static void drawCircleFilled(float centerX, float centerY, float radius, int color) {
        rect(centerX - radius, centerY - radius, radius * 2.0F, radius * 2.0F, color, radius);
    }

    public static void drawArc(float centerX, float centerY, float radius, float thickness, float startAngleDeg, float sweepAngleDeg, int color) {
        if (sweepAngleDeg <= 0.0F) return;
        if (sweepAngleDeg >= 359.5F) {
            drawCircle(centerX, centerY, radius, thickness, color);
            return;
        }
        float size = radius * 2.0F;
        float x = centerX - radius;
        float y = centerY - radius;
        float rot = startAngleDeg + sweepAngleDeg * 0.5F;
        arc(x, y, size, thickness, sweepAngleDeg, rot, color);
    }

    public static void drawProgressCircle(float centerX, float centerY, float radius, float thickness, float progress, int trackColor, int progressColor) {
        if (trackColor != 0) {
            drawCircle(centerX, centerY, radius, thickness, trackColor);
        }
        if (progress > 0.001F) {
            float sweep = Math.min(360.0F, Math.max(0.0F, progress * 360.0F));
            drawArc(centerX, centerY, radius, thickness, -90.0F, sweep, progressColor);
        }
    }

    public static void outline(float x, float y, float width, float height, float thickness, int color, float radius) {
        int[] colors = ColorUtil.solid8(color);
        float[] thicknesses = {thickness, thickness, thickness, thickness, thickness, thickness, thickness, thickness};
        float[] radii = {radius, radius, radius, radius};
        Initialization.getInstance().getManager().getRenderCore().getOutlinePipeline()
                .drawOutline(x, y, width, height, colors, thicknesses, radii, 1.0f);
    }

    public static void outline(float x, float y, float width, float height, float thickness, int color,
                               float topLeft, float topRight, float bottomRight, float bottomLeft) {
        int[] colors = ColorUtil.solid8(color);
        float[] thicknesses = {thickness, thickness, thickness, thickness, thickness, thickness, thickness, thickness};
        float[] radii = {topLeft, topRight, bottomRight, bottomLeft};
        Initialization.getInstance().getManager().getRenderCore().getOutlinePipeline()
                .drawOutline(x, y, width, height, colors, thicknesses, radii, 1.0f);
    }

    public static void gradientOutline(float x, float y, float width, float height, float thickness,
                                       int[] colors, float radius) {
        float[] thicknesses = {thickness, thickness, thickness, thickness, thickness, thickness, thickness, thickness};
        float[] radii = {radius, radius, radius, radius};
        Initialization.getInstance().getManager().getRenderCore().getOutlinePipeline()
                .drawOutline(x, y, width, height, colors, thicknesses, radii, 1.0f);
    }

    public static void blur(float x, float y, float width, float height, float blurRadius, int tintColor) {
        float[] radii = {0, 0, 0, 0};
        Initialization.getInstance().getManager().getRenderCore().getBlurPipeline()
                .drawBlur(x, y, width, height, blurRadius, radii, tintColor);
    }

    public static void blur(float x, float y, float width, float height, float blurRadius, float cornerRadius, int tintColor) {
        float[] radii = {cornerRadius, cornerRadius, cornerRadius, cornerRadius};
        Initialization.getInstance().getManager().getRenderCore().getBlurPipeline()
                .drawBlur(x, y, width, height, blurRadius, radii, tintColor);
    }

    public static void blur(float x, float y, float width, float height, float blurRadius,
                            float topLeft, float topRight, float bottomRight, float bottomLeft, int tintColor) {
        float[] radii = {topLeft, topRight, bottomRight, bottomLeft};
        Initialization.getInstance().getManager().getRenderCore().getBlurPipeline()
                .drawBlur(x, y, width, height, blurRadius, radii, tintColor);
    }

    public static void texture(Identifier id, float x, float y, float width, float height, int color) {
        texture(id, x, y, width, height, 0, 0, 1, 1, color, 1f, 0f);
    }

    public static void textureRotated(Identifier id, float x, float y, float width, float height, float rotation, int color) {
        int[] colors = {color, color, color, color};
        float[] radii = {0f, 0f, 0f, 0f};
        Initialization.getInstance().getManager().getRenderCore().getTexturePipeline()
                .drawTexture(id, x, y, width, height, 0, 0, 1, 1, colors, radii, 1f, rotation);
    }

    public static void textureRotated(Identifier id, float x, float y, float width, float height,
                                      float u0, float v0, float u1, float v1, float rotation, int color) {
        int[] colors = {color, color, color, color};
        float[] radii = {0f, 0f, 0f, 0f};
        Initialization.getInstance().getManager().getRenderCore().getTexturePipeline()
                .drawTexture(id, x, y, width, height, u0, v0, u1, v1, colors, radii, 1f, rotation);
    }

    public static void textureLinear(Identifier id, float x, float y, float width, float height, int color) {
        int[] colors = {color, color, color, color};
        float[] radii = {0f, 0f, 0f, 0f};
        Initialization.getInstance().getManager().getRenderCore().getTexturePipeline()
                .drawTextureLinear(id, x, y, width, height, 0, 0, 1, 1, colors, radii, 1f);
    }

    public static void textureLinear(Identifier id, float x, float y, float width, float height, float rotation, int color) {
        int[] colors = {color, color, color, color};
        float[] radii = {0f, 0f, 0f, 0f};
        Initialization.getInstance().getManager().getRenderCore().getTexturePipeline()
                .drawTextureLinear(id, x, y, width, height, 0, 0, 1, 1, colors, radii, 1f, rotation);
    }

    public static void texture(Identifier id, float x, float y, float width, float height, float smoothness, int color) {
        texture(id, x, y, width, height, 0, 0, 1, 1, color, smoothness, 0f);
    }

    public static void texture(Identifier id, float x, float y, float width, float height, float smoothness, float radius, int color) {
        texture(id, x, y, width, height, 0, 0, 1, 1, color, smoothness, radius);
    }

    public static void texture(Identifier id, float x, float y, float width, float height,
                               float u0, float v0, float u1, float v1, int color) {
        texture(id, x, y, width, height, u0, v0, u1, v1, color, 1f, 0f);
    }

    public static void texture(Identifier id, float x, float y, float width, float height,
                               float u0, float v0, float u1, float v1, int color, float radius) {
        texture(id, x, y, width, height, u0, v0, u1, v1, color, 1f, radius);
    }

    public static void texture(Identifier id, float x, float y, float width, float height,
                               float u0, float v0, float u1, float v1, int color, float smoothness, float radius) {
        int[] colors = {color, color, color, color};
        float[] radii = {radius, radius, radius, radius};
        Initialization.getInstance().getManager().getRenderCore().getTexturePipeline()
                .drawTexture(id, x, y, width, height, u0, v0, u1, v1, colors, radii, smoothness);
    }

    public static void drawTexture(DrawContext context, Identifier id,
                                   float x, float y, float width, float height,
                                   float u, float v, float regionWidth, float regionHeight,
                                   float textureWidth, float textureHeight,
                                   int color) {
        float u0 = u / textureWidth;
        float v0 = v / textureHeight;
        float u1 = (u + regionWidth) / textureWidth;
        float v1 = (v + regionHeight) / textureHeight;

        texture(id, x, y, width, height, u0, v0, u1, v1, color, 1f, 0f);
    }

    public static void drawTexture(DrawContext context, Identifier id,
                                   float x, float y, float width, float height,
                                   float u, float v, float regionWidth, float regionHeight,
                                   float textureWidth, float textureHeight,
                                   int color, float radius) {
        float u0 = u / textureWidth;
        float v0 = v / textureHeight;
        float u1 = (u + regionWidth) / textureWidth;
        float v1 = (v + regionHeight) / textureHeight;

        texture(id, x, y, width, height, u0, v0, u1, v1, color, 1f, radius);
    }

    public static void drawSprite(Sprite sprite, float x, float y, float width, float height, int color) {
        drawSprite(sprite, x, y, width, height, color, true);
    }

    public static void drawSprite(Sprite sprite, float x, float y, float width, float height, int color, boolean pixelPerfect) {
        if (sprite == null || width == 0 || height == 0) return;

        float smoothness = pixelPerfect ? 1f : 0f;
        texture(sprite.getAtlasId(), x, y, width, height,
                sprite.getMinU(), sprite.getMinV(),
                sprite.getMaxU(), sprite.getMaxV(),
                color, smoothness, 0f);
    }

    public static void drawSpriteSmooth(Sprite sprite, float x, float y, float width, float height, int color) {
        drawSprite(sprite, x, y, width, height, color, false);
    }

    public static void drawFramebufferTexture(int textureId, float x, float y, float width, float height,
                                              float r, float g, float b, float a) {
        int color = ((int)(a * 255) << 24) | ((int)(r * 255) << 16) | ((int)(g * 255) << 8) | (int)(b * 255);
        int[] colors = {color, color, color, color};
        float[] radii = {0, 0, 0, 0};

        Initialization.getInstance().getManager().getRenderCore().getTexturePipeline()
                .drawFramebufferTexture(textureId, x, y, width, height, colors, radii, a);
    }

    public static void glowOutline(float x, float y, float width, float height, float thickness,
                                   int color, float radius, float progress, float baseAlpha) {
        float[] radii = {radius, radius, radius, radius};
        Initialization.getInstance().getManager().getRenderCore().getGlowOutlinePipeline()
                .drawGlowOutline(x, y, width, height, color, thickness, radii, progress, baseAlpha);
    }

    public static void glowOutline(float x, float y, float width, float height, float thickness,
                                   int color, float topLeft, float topRight, float bottomRight, float bottomLeft,
                                   float progress, float baseAlpha) {
        float[] radii = {topLeft, topRight, bottomRight, bottomLeft};
        Initialization.getInstance().getManager().getRenderCore().getGlowOutlinePipeline()
                .drawGlowOutline(x, y, width, height, color, thickness, radii, progress, baseAlpha);
    }

    public static void shadow(float x, float y, float width, float height, float radius, float shadowSize, int color) {
        Initialization.getInstance().getManager().getRenderCore().getShadowPipeline()
                .drawShadow(x, y, width, height, radius, shadowSize, color);
    }

    public static void shadow(float x, float y, float width, float height, float[] radii, float shadowSize, int color) {
        Initialization.getInstance().getManager().getRenderCore().getShadowPipeline()
                .drawShadow(x, y, width, height, radii, shadowSize, color);
    }

    public static void shadow(float x, float y, float width, float height,
                              float topLeft, float topRight, float bottomRight, float bottomLeft,
                              float shadowSize, int color) {
        float[] radii = {topLeft, topRight, bottomRight, bottomLeft};
        Initialization.getInstance().getManager().getRenderCore().getShadowPipeline()
                .drawShadow(x, y, width, height, radii, shadowSize, color);
    }

    public static Matrix4f createProjection() {
        int width = getFixedScaledWidth();
        int height = getFixedScaledHeight();
        return new Matrix4f().ortho(0, width, height, 0, -1000, 1000);
    }

    public static void arc(DrawContext context, float x, float y, float size, float thickness, float degree,
                           float rotation, int color, boolean overrideContext) {
        arc(createProjection(), x, y, size, thickness, degree, rotation, color, overrideContext);
    }

    public static void arc(DrawContext context, float x, float y, float size, float thickness, float degree,
                           float rotation, boolean overrideContext, int... colors) {
        arc(createProjection(), x, y, size, thickness, degree, rotation, overrideContext, colors);
    }

    public static void arc(Matrix4f matrix, float x, float y, float size, float thickness, float degree, float rotation,
                           int color, boolean overrideContext) {
        if (overrideContext) {
            OVERRIDE_TASKS.add(() -> Arc2D.draw(matrix, x, y, size, thickness, degree, rotation, Z_OVERRIDE, color));
            return;
        }
        Arc2D.draw(matrix, x, y, size, thickness, degree, rotation, Z_OVERRIDE, color);
    }

    public static void arc(Matrix4f matrix, float x, float y, float size, float thickness, float degree, float rotation,
                           boolean overrideContext, int... colors) {
        if (overrideContext) {
            OVERRIDE_TASKS.add(() -> Arc2D.draw(matrix, x, y, size, thickness, degree, rotation, Z_OVERRIDE, colors));
            return;
        }
        Arc2D.draw(matrix, x, y, size, thickness, degree, rotation, Z_OVERRIDE, colors);
    }

    public static void arc(float x, float y, float size, float thickness, float degree, float rotation, int color) {
        Arc2D.draw(createProjection(), x, y, size, thickness, degree, rotation, Z_OVERRIDE, color);
    }

    public static void arc(float x, float y, float size, float thickness, float degree, float rotation, int... colors) {
        Arc2D.draw(createProjection(), x, y, size, thickness, degree, rotation, Z_OVERRIDE, colors);
    }

    public static void arcOutline(float x, float y, float size, float arcThickness, float degree,
                                  float rotation, float outlineThickness, int fillColor, int outlineColor) {
        ArcOutline2D.draw(createProjection(), x, y, size, arcThickness, degree, rotation, outlineThickness, fillColor, outlineColor, Z_OVERRIDE);
    }

    public static void arcOutline(DrawContext context, float x, float y, float size, float arcThickness, float degree,
                                  float rotation, float outlineThickness, int fillColor, int outlineColor, boolean overrideContext) {
        Matrix4f matrix = createProjection();
        if (overrideContext) {
            OVERRIDE_TASKS.add(() -> ArcOutline2D.draw(matrix, x, y, size, arcThickness, degree, rotation, outlineThickness, fillColor, outlineColor, Z_OVERRIDE));
            return;
        }
        ArcOutline2D.draw(matrix, x, y, size, arcThickness, degree, rotation, outlineThickness, fillColor, outlineColor, Z_OVERRIDE);
    }

    public static void arcOutline(Matrix4f matrix, float x, float y, float size, float arcThickness, float degree,
                                  float rotation, float outlineThickness, int fillColor, int outlineColor) {
        ArcOutline2D.draw(matrix, x, y, size, arcThickness, degree, rotation, outlineThickness, fillColor, outlineColor, Z_OVERRIDE);
    }

    public static void flushOverrideTasks() {
        for (Runnable task : OVERRIDE_TASKS) {
            task.run();
        }
        OVERRIDE_TASKS.clear();
    }

    public static boolean isInOverlayMode() {
        return inOverlayMode;
    }

    public static void cleanup() {
        OVERRIDE_TASKS.clear();
        Arc2D.shutdown();
        ArcOutline2D.shutdown();
    }
}