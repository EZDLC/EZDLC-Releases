package ezdlc.util.render.shader;

import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import ezdlc.modules.impl.render.ShaderHands;
import ezdlc.util.render.pipeline.KawaseBlurPipeline;
import ezdlc.util.render.pipeline.MaskDiffPipeline;
import ezdlc.util.render.pipeline.ShaderHandsPipeline;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import org.lwjgl.glfw.GLFW;

public class ShaderHandsRenderer {

    private static ShaderHandsRenderer instance;

    private final MinecraftClient client;
    private KawaseBlurPipeline kawaseBlur;
    private ShaderHandsPipeline shaderHands;
    private MaskDiffPipeline maskDiff;

    private GpuTexture sceneBeforeTexture;
    private GpuTextureView sceneBeforeTextureView;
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
    @Getter
    @Setter
    private boolean renderedThisFrame = false;

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        if (enabled) {
            ensureInitialized();
        }
    }

    public ShaderHandsRenderer() {
        this.client = MinecraftClient.getInstance();
        instance = this;
    }

    public static ShaderHandsRenderer getInstance() {
        if (instance == null) {
            instance = new ShaderHandsRenderer();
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

        if (kawaseBlur != null) kawaseBlur.close();
        if (shaderHands != null) shaderHands.close();
        if (maskDiff != null) maskDiff.close();

        this.kawaseBlur = new KawaseBlurPipeline();
        this.shaderHands = new ShaderHandsPipeline();
        this.maskDiff = new MaskDiffPipeline();

        lastWidth = 0;
        lastHeight = 0;

        initialized = true;
    }

    public boolean isCapturing() {
        return capturing;
    }

    private void ensureTextures(int width, int height) {
        if (width == lastWidth && height == lastHeight && sceneBeforeTexture != null) return;

        cleanupTextures();

        sceneBeforeTexture = RenderSystem.getDevice().createTexture(
                () -> "minecraft:shader_hands_scene_before",
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                TextureFormat.RGBA8,
                width, height, 1, 1
        );
        sceneBeforeTextureView = RenderSystem.getDevice().createTextureView(sceneBeforeTexture);

        depthBeforeTexture = RenderSystem.getDevice().createTexture(
                () -> "minecraft:shader_hands_depth_before",
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                TextureFormat.DEPTH32,
                width, height, 1, 1
        );
        depthBeforeTextureView = RenderSystem.getDevice().createTextureView(depthBeforeTexture);

        maskTexture = RenderSystem.getDevice().createTexture(
                () -> "minecraft:shader_hands_mask",
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT,
                TextureFormat.RGBA8,
                width, height, 1, 1
        );
        maskTextureView = RenderSystem.getDevice().createTextureView(maskTexture);

        lastWidth = width;
        lastHeight = height;
    }

    private void cleanupTextures() {
        if (sceneBeforeTextureView != null) {
            sceneBeforeTextureView.close();
            sceneBeforeTextureView = null;
        }
        if (sceneBeforeTexture != null) {
            sceneBeforeTexture.close();
            sceneBeforeTexture = null;
        }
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
        if (fb == null || fb.getColorAttachment() == null) return;

        int width = fb.textureWidth;
        int height = fb.textureHeight;

        ensureTextures(width, height);

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();

        encoder.copyTextureToTexture(
                fb.getColorAttachment(),
                sceneBeforeTexture,
                0, 0, 0, 0, 0,
                width, height
        );

        if (fb.getDepthAttachment() != null) {
            encoder.copyTextureToTexture(
                    fb.getDepthAttachment(),
                    depthBeforeTexture,
                    0, 0, 0, 0, 0,
                    width, height
            );
        }

        capturing = true;
    }

    public void renderShaderEffect() {
        if (!enabled || !capturing) return;

        Framebuffer fb = client.getFramebuffer();
        if (fb == null || fb.getColorAttachment() == null || fb.getDepthAttachment() == null) {
            capturing = false;
            return;
        }

        ShaderHands module = ShaderHands.getInstance();
        if (module == null || !module.isState()) {
            capturing = false;
            return;
        }

        maskDiff.createMask(
                maskTextureView,
                sceneBeforeTextureView,
                fb.getColorAttachmentView(),
                depthBeforeTextureView,
                fb.getDepthAttachmentView(),
                lastWidth, lastHeight
        );

        float time = (float) GLFW.glfwGetTime();
        int mode = module.getShaderModeIndex();

        GpuTextureView blurredView;
        if (mode == 0 || mode == 7) {
            int blurIterations = module.getBlurIterationsCount(mode);
            float blurRadius = module.getBlurRadiusValue(mode);

            blurredView = kawaseBlur.blur(
                    sceneBeforeTexture, sceneBeforeTextureView,
                    lastWidth, lastHeight,
                    blurIterations, blurRadius
            );

            if (blurredView == null) {
                capturing = false;
                return;
            }
        } else {
            blurredView = sceneBeforeTextureView;
        }

        float[] c1 = module.getColor1(mode);
        float[] c2 = module.getColor2(mode);
        float[] c3 = module.getColor3(mode);
        float[] p1 = module.getParams1(mode);
        float[] p2 = module.getParams2(mode);

        float blurStrength = module.getBlurRadiusValue(mode);
        float saturation = module.getSaturationValue(mode);
        float edgeGlow = module.getEdgeGlowValue(mode);
        float effectAlpha = 1.0f;

        shaderHands.render(
                fb.getColorAttachmentView(),
                sceneBeforeTextureView,
                blurredView,
                maskTextureView,
                lastWidth, lastHeight,
                time, mode,
                c1, c2, c3,
                p1, p2,
                blurStrength, saturation, edgeGlow, effectAlpha
        );

        capturing = false;
    }

    public void invalidate() {
        cleanupTextures();
        if (kawaseBlur != null) kawaseBlur.close();
        if (shaderHands != null) shaderHands.close();
        if (maskDiff != null) maskDiff.close();
        kawaseBlur = null;
        shaderHands = null;
        maskDiff = null;
        lastWidth = 0;
        lastHeight = 0;
        initialized = false;
        capturing = false;
        renderedThisFrame = false;
    }

    public void close() {
        invalidate();
    }
}
