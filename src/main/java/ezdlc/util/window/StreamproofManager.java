package ezdlc.util.window;

import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.sun.jna.Platform;
import ezdlc.modules.impl.misc.Streamproof;
import ezdlc.util.render.clientpipeline.ClientPipelines;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.texture.GlTexture;

import java.util.OptionalInt;

public final class StreamproofManager {

    private static final StreamproofManager INSTANCE = new StreamproofManager();

    private SimpleFramebuffer captureFramebuffer;
    private int captureDepth = 0;
    private boolean framePrepared = false;
    private boolean hookFailed = false;

    private StreamproofManager() {
    }

    public static StreamproofManager getInstance() {
        return INSTANCE;
    }

    public boolean isActive() {
        if (!Platform.isWindows() || hookFailed) {
            return false;
        }
        Streamproof module = Streamproof.getInstance();
        return module != null && module.isState();
    }

    public boolean isCapturing() {
        return captureDepth > 0 && captureFramebuffer != null && isActive();
    }

    public Framebuffer getCaptureFramebuffer() {
        return captureFramebuffer;
    }

    public Framebuffer getMainFramebuffer() {
        int savedDepth = captureDepth;
        captureDepth = 0;
        try {
            return MinecraftClient.getInstance().getFramebuffer();
        } finally {
            captureDepth = savedDepth;
        }
    }

    public void beginFrame() {
        framePrepared = false;
        captureDepth = 0;
        if (!isActive()) {
            StreamproofNative.updateFrame(false, 0, 0, 0);
            return;
        }
        if (!StreamproofNative.ensureLoadedAndHooked()) {
            hookFailed = true;
            return;
        }
        ensureCaptureFramebuffer();
        clearCaptureFramebuffer();
    }

    public void beginCapture() {
        if (!isActive()) {
            return;
        }
        if (!framePrepared) {
            ensureCaptureFramebuffer();
            clearCaptureFramebuffer();
        }
        if (captureFramebuffer != null) {
            captureDepth++;
        }
    }

    public void endCapture() {
        if (captureDepth > 0) {
            captureDepth--;
        }
    }

    public int suspendCapture() {
        int saved = captureDepth;
        captureDepth = 0;
        return saved;
    }

    public void resumeCapture(int savedDepth) {
        captureDepth = savedDepth;
    }

    public void syncDepthFromMain() {
        if (!isActive()) {
            return;
        }
        ensureCaptureFramebuffer();
        MinecraftClient client = MinecraftClient.getInstance();
        Framebuffer mainFb = client.getFramebuffer();
        if (captureFramebuffer != null && mainFb != null && mainFb != captureFramebuffer && mainFb.getDepthAttachment() != null) {
            captureFramebuffer.copyDepthFrom(mainFb);
        }
    }

    private void ensureCaptureFramebuffer() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getWindow() == null) {
            return;
        }
        int width = Math.max(1, client.getWindow().getFramebufferWidth());
        int height = Math.max(1, client.getWindow().getFramebufferHeight());
        if (captureFramebuffer == null) {
            captureFramebuffer = new SimpleFramebuffer("ezdlc_streamproof", width, height, true);
        } else if (captureFramebuffer.textureWidth != width || captureFramebuffer.textureHeight != height) {
            captureFramebuffer.resize(width, height);
        }
    }

    private void clearCaptureFramebuffer() {
        if (captureFramebuffer == null || captureFramebuffer.getColorAttachment() == null) {
            return;
        }
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        if (captureFramebuffer.getDepthAttachment() != null) {
            encoder.clearColorAndDepthTextures(
                    captureFramebuffer.getColorAttachment(),
                    0,
                    captureFramebuffer.getDepthAttachment(),
                    1.0
            );
        } else {
            encoder.clearColorTexture(captureFramebuffer.getColorAttachment(), 0);
        }
        framePrepared = true;
    }

    public void presentAndSync() {
        if (!isActive()) {
            StreamproofNative.updateFrame(false, 0, 0, 0);
            return;
        }
        if (captureFramebuffer == null || !(captureFramebuffer.getColorAttachment() instanceof GlTexture glTexture)) {
            StreamproofNative.updateFrame(false, 0, 0, 0);
            return;
        }
        int texId = glTexture.getGlId();
        if (texId == 0) {
            StreamproofNative.updateFrame(false, 0, 0, 0);
            return;
        }
        StreamproofNative.updateFrame(true, texId, captureFramebuffer.textureWidth, captureFramebuffer.textureHeight);
    }

    public void hideOverlay() {
        StreamproofNative.updateFrame(false, 0, 0, 0);
    }

    public void blitOutlineToCapture(Framebuffer outlineFb) {
        if (!isActive() || outlineFb == null || outlineFb.getColorAttachmentView() == null) {
            return;
        }
        ensureCaptureFramebuffer();
        if (captureFramebuffer == null || captureFramebuffer.getColorAttachmentView() == null) {
            return;
        }
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        try (RenderPass pass = encoder.createRenderPass(
                () -> "ezdlc:streamproof_outline_blit",
                captureFramebuffer.getColorAttachmentView(),
                OptionalInt.empty())) {
            pass.setPipeline(ClientPipelines.STREAMPROOF_OUTLINE_BLIT_PIPELINE);
            RenderSystem.bindDefaultUniforms(pass);
            pass.bindTexture(
                    "InSampler",
                    outlineFb.getColorAttachmentView(),
                    RenderSystem.getSamplerCache().get(FilterMode.NEAREST)
            );
            pass.draw(0, 3);
        }
    }

    public void close() {
        captureDepth = 0;
        StreamproofNative.updateFrame(false, 0, 0, 0);
        StreamproofNative.uninstall();
        if (captureFramebuffer != null) {
            captureFramebuffer.delete();
            captureFramebuffer = null;
        }
    }
}
