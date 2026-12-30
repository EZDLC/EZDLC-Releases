package ezdlc.util.render.shader;

import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import ezdlc.util.render.pipeline.GlassCompositePipeline;
import ezdlc.util.render.pipeline.KawaseBlurPipeline;
import ezdlc.util.render.pipeline.RectPipeline;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;

public final class HudGlassRenderer {

    private final KawaseBlurPipeline kawaseBlur = new KawaseBlurPipeline();
    private final GlassCompositePipeline glassComposite = new GlassCompositePipeline();

    private GpuTexture sceneTexture;
    private GpuTextureView sceneView;
    private GpuTexture maskTexture;
    private GpuTextureView maskView;

    private int lastWidth = 0;
    private int lastHeight = 0;

    private int blurIterations = 2;
    private float blurOffset = 1.2f;

    private boolean frameReady = false;
    private GpuTextureView frameBlurView = null;
    private int frameWidth = 0;
    private int frameHeight = 0;

    public HudGlassRenderer() {
        glassComposite.setDiscardOutsideMask(true);
    }

    public void setBlur(int iterations, float offset) {
        this.blurIterations = Math.max(1, Math.min(8, iterations));
        this.blurOffset = offset;
    }

    public boolean beginFrame() {
        frameReady = false;
        frameBlurView = null;

        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) return false;
        Framebuffer fb = client.getFramebuffer();
        if (fb == null || fb.getColorAttachment() == null || fb.getColorAttachmentView() == null) return false;

        int width = fb.textureWidth;
        int height = fb.textureHeight;
        if (!ensureTextures(width, height)) return false;

        try {
            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            encoder.copyTextureToTexture(
                    fb.getColorAttachment(), sceneTexture,
                    0, 0, 0, 0, 0,
                    width, height
            );

            GpuTextureView blurredView = kawaseBlur.blur(
                    sceneTexture, sceneView,
                    width, height,
                    blurIterations, blurOffset
            );
            if (blurredView == null) return false;

            frameBlurView = blurredView;
            frameWidth = width;
            frameHeight = height;
            frameReady = true;
            return true;
        } catch (Throwable t) {
            frameReady = false;
            return false;
        }
    }

    public void endFrame() {
        frameReady = false;
        frameBlurView = null;
    }

    public boolean isFrameActive() {
        return frameReady;
    }

    private boolean ensureTextures(int width, int height) {
        if (width <= 0 || height <= 0) return false;
        if (width == lastWidth && height == lastHeight && sceneTexture != null && maskTexture != null) {
            return true;
        }

        cleanupTextures();

        sceneTexture = RenderSystem.getDevice().createTexture(
                () -> "minecraft:hud_glass_scene",
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT,
                TextureFormat.RGBA8,
                width, height, 1, 1
        );
        sceneView = RenderSystem.getDevice().createTextureView(sceneTexture);

        maskTexture = RenderSystem.getDevice().createTexture(
                () -> "minecraft:hud_glass_mask",
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT,
                TextureFormat.RGBA8,
                width, height, 1, 1
        );
        maskView = RenderSystem.getDevice().createTextureView(maskTexture);

        lastWidth = width;
        lastHeight = height;
        return true;
    }

    public boolean renderCard(RectPipeline rect,
                              float x, float y, float w, float h, float radius,
                              int tintColor, float tintIntensity,
                              float fresnelPower, float distortPx, float domePx,
                              float convexity, float effectAlpha) {
        if (rect == null || effectAlpha <= 0f) return false;
        if (!frameReady || frameBlurView == null) return false;

        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) return false;
        Framebuffer fb = client.getFramebuffer();
        if (fb == null || fb.getColorAttachmentView() == null) return false;

        try {
            rect.drawRectToTarget(
                    maskView, true,
                    x, y, w, h,
                    new int[]{0xFFFFFFFF},
                    new float[]{radius, radius, radius, radius},
                    frameWidth, frameHeight
            );

            float scale = ezdlc.util.render.Render2D.getFixedGuiScale();
            float cardCx = (x + w * 0.5f) * scale;
            float cardCy = frameHeight - (y + h * 0.5f) * scale;
            glassComposite.composite(
                    fb.getColorAttachmentView(),
                    sceneView,
                    frameBlurView,
                    maskView,
                    frameWidth, frameHeight,
                    distortPx,
                    true,
                    tintColor,
                    tintIntensity,
                    fresnelPower,
                    convexity,
                    Math.max(0f, Math.min(1f, effectAlpha)),
                    cardCx, cardCy,
                    w * 0.5f * scale, h * 0.5f * scale,
                    radius * scale,
                    domePx
            );
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private void cleanupTextures() {
        if (sceneView != null) { sceneView.close(); sceneView = null; }
        if (sceneTexture != null) { sceneTexture.close(); sceneTexture = null; }
        if (maskView != null) { maskView.close(); maskView = null; }
        if (maskTexture != null) { maskTexture.close(); maskTexture = null; }
    }

    public void close() {
        cleanupTextures();
        kawaseBlur.close();
        glassComposite.close();
        lastWidth = 0;
        lastHeight = 0;
    }
}
