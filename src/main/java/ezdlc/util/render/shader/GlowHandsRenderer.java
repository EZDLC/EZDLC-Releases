package ezdlc.util.render.shader;

import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import ezdlc.modules.impl.render.GlowHands;
import ezdlc.util.render.pipeline.HandsDepthMaskPipeline;
import ezdlc.util.render.pipeline.HandsEspGlowPipeline;
import ezdlc.util.render.pipeline.HandsGaussianBlurPipeline;
import lombok.Getter;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import org.lwjgl.glfw.GLFW;

public class GlowHandsRenderer {

    private static GlowHandsRenderer instance;

    private final MinecraftClient client;
    private HandsGaussianBlurPipeline gaussianBlur;
    private HandsDepthMaskPipeline depthMask;
    private HandsEspGlowPipeline handsEspGlow;

    private GpuTexture depthBeforeTexture;
    private GpuTextureView depthBeforeTextureView;
    private GpuTexture maskTexture;
    private GpuTextureView maskTextureView;

    private int lastWidth = 0;
    private int lastHeight = 0;

    private boolean capturing = false;
    @Getter
    private boolean enabled = false;
    private boolean initialized = false;

    public GlowHandsRenderer() {
        this.client = MinecraftClient.getInstance();
        instance = this;
    }

    public static GlowHandsRenderer getInstance() {
        if (instance == null) {
            instance = new GlowHandsRenderer();
        }
        return instance;
    }

    public static void resetInstance() {
        if (instance != null) {
            instance.close();
            instance.initialized = false;
        }
    }

    private void ensureInitialized() {
        if (initialized) return;

        if (gaussianBlur != null) gaussianBlur.close();
        if (depthMask != null) depthMask.close();
        if (handsEspGlow != null) handsEspGlow.close();

        this.gaussianBlur = new HandsGaussianBlurPipeline();
        this.depthMask = new HandsDepthMaskPipeline();
        this.handsEspGlow = new HandsEspGlowPipeline();

        lastWidth = 0;
        lastHeight = 0;
        initialized = true;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        if (enabled) {
            ensureInitialized();
        }
    }

    private void ensureTextures(int width, int height) {
        if (width == lastWidth && height == lastHeight && depthBeforeTexture != null) return;

        cleanupTextures();

        depthBeforeTexture = RenderSystem.getDevice().createTexture(
                () -> "ezdlc:glow_hands_depth_before",
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                TextureFormat.DEPTH32,
                width, height, 1, 1
        );
        depthBeforeTextureView = RenderSystem.getDevice().createTextureView(depthBeforeTexture);

        maskTexture = RenderSystem.getDevice().createTexture(
                () -> "ezdlc:glow_hands_mask",
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT,
                TextureFormat.RGBA8,
                width, height, 1, 1
        );
        maskTextureView = RenderSystem.getDevice().createTextureView(maskTexture);

        lastWidth = width;
        lastHeight = height;
    }

    private void cleanupTextures() {
        if (depthBeforeTextureView != null) {
            depthBeforeTextureView.close();
            depthBeforeTextureView = null;
        }
        if (depthBeforeTexture != null) {
            depthBeforeTexture.close();
            depthBeforeTexture = null;
        }
        if (maskTextureView != null) {
            maskTextureView.close();
            maskTextureView = null;
        }
        if (maskTexture != null) {
            maskTexture.close();
            maskTexture = null;
        }
    }

    public void captureSceneBeforeHands() {
        if (!enabled) return;

        ensureInitialized();

        Framebuffer fb = client.getFramebuffer();
        if (fb == null || fb.getDepthAttachment() == null) return;

        int width = fb.textureWidth;
        int height = fb.textureHeight;

        ensureTextures(width, height);

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.copyTextureToTexture(
                fb.getDepthAttachment(),
                depthBeforeTexture,
                0, 0, 0, 0, 0,
                width, height
        );

        capturing = true;
    }

    public void renderGlowEffect() {
        if (!enabled || !capturing) return;

        Framebuffer fb = client.getFramebuffer();
        if (fb == null || fb.getColorAttachment() == null || fb.getDepthAttachment() == null) {
            capturing = false;
            return;
        }

        GlowHands module = GlowHands.getInstance();
        if (module == null || !module.isState()) {
            capturing = false;
            return;
        }

        depthMask.createMask(
                maskTextureView,
                depthBeforeTextureView,
                fb.getDepthAttachmentView()
        );

        float radius = module.getGlowRadius().getValue() * 1.75f;

        GpuTextureView blurredView = gaussianBlur.blur(
                maskTextureView,
                lastWidth, lastHeight,
                radius
        );

        if (blurredView == null) {
            capturing = false;
            return;
        }

        int rgb = module.getGlowColorRgb();
        float r = ((rgb >> 16) & 0xFF) / 255.0f;
        float g = ((rgb >> 8) & 0xFF) / 255.0f;
        float b = (rgb & 0xFF) / 255.0f;

        float styleIndex = switch (module.getGlowStyle().getSelected()) {
            case "Neon" -> 1.0f;
            case "Pulse" -> 2.0f;
            case "Chroma" -> 3.0f;
            default -> 0.0f;
        };

        handsEspGlow.render(
                fb.getColorAttachmentView(),
                blurredView,
                maskTextureView,
                r, g, b,
                module.getGlowIntensity().getValue(),
                module.getGlowFalloff().getValue(),
                module.getGlowRim().getValue(),
                module.getGlowInner().getValue(),
                styleIndex,
                (float) GLFW.glfwGetTime(),
                module.getGlowPulseSpeed().getValue()
        );

        capturing = false;
    }

    public void close() {
        cleanupTextures();
        if (gaussianBlur != null) {
            gaussianBlur.close();
            gaussianBlur = null;
        }
        if (depthMask != null) {
            depthMask.close();
            depthMask = null;
        }
        if (handsEspGlow != null) {
            handsEspGlow.close();
            handsEspGlow = null;
        }
        initialized = false;
    }
}
