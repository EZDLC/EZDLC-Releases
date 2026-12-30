package ezdlc.util.render.shader;

import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import ezdlc.modules.impl.render.FireHands;
import ezdlc.util.render.pipeline.HandsFirePipeline;
import ezdlc.util.render.pipeline.HandsGlowPipeline;
import ezdlc.util.render.pipeline.KawaseBlurPipeline;
import ezdlc.util.render.pipeline.MaskDiffPipeline;
import ezdlc.util.render.pipeline.TrailAdvectPipeline;
import lombok.Getter;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

public class FireHandsRenderer {

    private static FireHandsRenderer instance;

    private final MinecraftClient client;
    private KawaseBlurPipeline kawaseBlur;
    private MaskDiffPipeline maskDiff;
    private TrailAdvectPipeline trailAdvect;
    private HandsFirePipeline handsFire;
    private HandsGlowPipeline handsGlow;

    private GpuTexture sceneBeforeTexture;
    private GpuTextureView sceneBeforeTextureView;
    private GpuTexture depthBeforeTexture;
    private GpuTextureView depthBeforeTextureView;
    private GpuTexture maskTexture;
    private GpuTextureView maskTextureView;

    private GpuTexture trailATexture;
    private GpuTextureView trailATextureView;
    private GpuTexture trailBTexture;
    private GpuTextureView trailBTextureView;

    private int lastWidth = 0;
    private int lastHeight = 0;
    private int trailWidth = 0;
    private int trailHeight = 0;

    private boolean capturing = false;
    @Getter
    private boolean enabled = false;
    private boolean initialized = false;
    private boolean renderedThisFrame = false;

    private double lastTimeSec = 0.0;
    private float prevYaw = 0f;
    private float prevPitch = 0f;
    private boolean hasPrevCam = false;

    public FireHandsRenderer() {
        this.client = MinecraftClient.getInstance();
        instance = this;
    }

    public static FireHandsRenderer getInstance() {
        if (instance == null) {
            instance = new FireHandsRenderer();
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
        if (maskDiff != null) maskDiff.close();
        if (trailAdvect != null) trailAdvect.close();
        if (handsFire != null) handsFire.close();
        if (handsGlow != null) handsGlow.close();

        this.kawaseBlur = new KawaseBlurPipeline();
        this.maskDiff = new MaskDiffPipeline();
        this.trailAdvect = new TrailAdvectPipeline();
        this.handsFire = new HandsFirePipeline();
        this.handsGlow = new HandsGlowPipeline();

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
        if (width == lastWidth && height == lastHeight && sceneBeforeTexture != null) return;

        cleanupTextures();

        sceneBeforeTexture = RenderSystem.getDevice().createTexture(
                () -> "minecraft:fire_scene_before",
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                TextureFormat.RGBA8,
                width, height, 1, 1
        );
        sceneBeforeTextureView = RenderSystem.getDevice().createTextureView(sceneBeforeTexture);

        depthBeforeTexture = RenderSystem.getDevice().createTexture(
                () -> "minecraft:fire_depth_before",
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                TextureFormat.DEPTH32,
                width, height, 1, 1
        );
        depthBeforeTextureView = RenderSystem.getDevice().createTextureView(depthBeforeTexture);

        maskTexture = RenderSystem.getDevice().createTexture(
                () -> "minecraft:fire_mask",
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT,
                TextureFormat.RGBA8,
                width, height, 1, 1
        );
        maskTextureView = RenderSystem.getDevice().createTextureView(maskTexture);

        trailWidth = Math.max(1, width / 2);
        trailHeight = Math.max(1, height / 2);

        trailATexture = RenderSystem.getDevice().createTexture(
                () -> "minecraft:fire_trail_a",
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT,
                TextureFormat.RGBA8,
                trailWidth, trailHeight, 1, 1
        );
        trailATextureView = RenderSystem.getDevice().createTextureView(trailATexture);

        trailBTexture = RenderSystem.getDevice().createTexture(
                () -> "minecraft:fire_trail_b",
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT,
                TextureFormat.RGBA8,
                trailWidth, trailHeight, 1, 1
        );
        trailBTextureView = RenderSystem.getDevice().createTextureView(trailBTexture);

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
        if (trailATextureView != null) {
            trailATextureView.close();
            trailATextureView = null;
        }
        if (trailATexture != null) {
            trailATexture.close();
            trailATexture = null;
        }
        if (trailBTextureView != null) {
            trailBTextureView.close();
            trailBTextureView = null;
        }
        if (trailBTexture != null) {
            trailBTexture.close();
            trailBTexture = null;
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

    public void renderFireEffect() {
        if (!enabled || !capturing) return;

        Framebuffer fb = client.getFramebuffer();
        if (fb == null || fb.getColorAttachment() == null || fb.getDepthAttachment() == null) {
            capturing = false;
            return;
        }

        FireHands module = FireHands.getInstance();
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
                lastWidth, lastHeight,
                false
        );

        double now = GLFW.glfwGetTime();
        double rawDt = this.lastTimeSec > 0.0 ? now - this.lastTimeSec : 1.0 / 60.0;
        this.lastTimeSec = now;
        if (rawDt <= 0.0 || rawDt > 0.1) {
            rawDt = 1.0 / 60.0;
        }
        float dt = (float) rawDt;
        float time = (float) now;

        float camShiftX = 0f;
        float camShiftY = 0f;
        if (client.gameRenderer != null && client.gameRenderer.getCamera() != null) {
            float yaw = client.gameRenderer.getCamera().getYaw();
            float pitch = client.gameRenderer.getCamera().getPitch();
            if (hasPrevCam) {
                float dYaw = MathHelper.wrapDegrees(yaw - prevYaw);
                float dPitch = pitch - prevPitch;
                double fovDeg = client.options.getFov().getValue();
                float fovRad = (float) Math.toRadians(Math.max(1.0, fovDeg));
                float tanHalf = (float) Math.tan(fovRad * 0.5f);
                float aspect = lastHeight > 0 ? (float) lastWidth / (float) lastHeight : 1f;
                camShiftX = (float) Math.toRadians(dYaw) / (2f * tanHalf * aspect);
                camShiftY = -(float) Math.toRadians(dPitch) / (2f * tanHalf);
                camShiftX = Math.max(-0.25f, Math.min(0.25f, camShiftX));
                camShiftY = Math.max(-0.25f, Math.min(0.25f, camShiftY));
            }
            prevYaw = yaw;
            prevPitch = pitch;
            hasPrevCam = true;
        }

        boolean isGlowMode = module.getShader().isSelected("Glow");
        float effectiveCamShiftX = isGlowMode ? camShiftX * 0.20f : camShiftX;
        float effectiveCamShiftY = isGlowMode ? camShiftY * 0.20f : camShiftY;

        boolean trailEnabled = module.getFlameTrail().isValue();
        float motionWeight = trailEnabled ? 1.0f : 0.0f;
        float length = module.getTrailLength().getValue();
        float fadeVal = trailEnabled
                ? (float) (1.0 / Math.max(0.015, Math.pow(length, 1.3) * 0.95 + 0.01))
                : 1000.0f;
        float trailStrength = trailEnabled
                ? module.getTrailStrength().getValue()
                : 0.0f;

        if (!isGlowMode || (trailEnabled && trailStrength > 0.001f)) {
            trailAdvect.advect(
                    trailBTextureView,
                    trailATextureView,
                    maskTextureView,
                    trailWidth, trailHeight,
                    effectiveCamShiftX, effectiveCamShiftY,
                    time, dt, fadeVal,
                    trailStrength,
                    motionWeight,
                    isGlowMode
            );

            GpuTexture tempTex = trailATexture;
            GpuTextureView tempView = trailATextureView;
            trailATexture = trailBTexture;
            trailATextureView = trailBTextureView;
            trailBTexture = tempTex;
            trailBTextureView = tempView;
        }

        GpuTexture sourceTex = isGlowMode ? maskTexture : trailATexture;
        GpuTextureView sourceView = isGlowMode ? maskTextureView : trailATextureView;

        GpuTextureView blurredView = kawaseBlur.blur(
                sourceTex, sourceView,
                lastWidth, lastHeight,
                4, module.getGlow().getValue()
        );

        if (blurredView == null) {
            capturing = false;
            return;
        }

        if (isGlowMode) {
            float[] glowColor1 = module.getFireGlowColor();
            float[] glowColor2 = module.getSecondaryGlowColor();

            handsGlow.render(
                    fb.getColorAttachmentView(),
                    blurredView,
                    maskTextureView,
                    trailATextureView,
                    lastWidth, lastHeight,
                    glowColor1,
                    glowColor2,
                    time,
                    module.getIntensity().getValue(),
                    module.getRimSharpness().getValue(),
                    module.getInnerGlow().getValue(),
                    module.getGlow().getValue(),
                    trailStrength,
                    module.getSpeed().getValue()
            );
        } else {
            float[] fireGlow = module.getFireGlowColor();
            float[] color2 = module.getFireSecondaryColor(fireGlow);

            handsFire.render(
                    fb.getColorAttachmentView(),
                    blurredView,
                    maskTextureView,
                    lastWidth, lastHeight,
                    fireGlow,
                    color2,
                    time,
                    module.getHeight().getValue(),
                    module.getSpeed().getValue(),
                    module.getIntensity().getValue(),
                    module.getWind().getValue(),
                    module.getWave().getValue(),
                    camShiftX, camShiftY
            );
        }

        capturing = false;
    }

    public boolean isRenderedThisFrame() {
        return renderedThisFrame;
    }

    public void setRenderedThisFrame(boolean renderedThisFrame) {
        this.renderedThisFrame = renderedThisFrame;
    }

    public void resetCameraTracking() {
        hasPrevCam = false;
        lastTimeSec = 0.0;
        capturing = false;
    }

    public void invalidate() {
        cleanupTextures();
        if (kawaseBlur != null) kawaseBlur.close();
        if (maskDiff != null) maskDiff.close();
        if (trailAdvect != null) trailAdvect.close();
        if (handsFire != null) handsFire.close();
        if (handsGlow != null) handsGlow.close();
        kawaseBlur = null;
        maskDiff = null;
        trailAdvect = null;
        handsFire = null;
        handsGlow = null;
        lastWidth = 0;
        lastHeight = 0;
        initialized = false;
        capturing = false;
        hasPrevCam = false;
        lastTimeSec = 0.0;
    }

    public void close() {
        invalidate();
    }
}
