package ezdlc.util.render.shader;

import net.minecraft.client.MinecraftClient;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import ezdlc.util.render.font.FontRenderer;
import ezdlc.util.render.font.Fonts;
import ezdlc.util.render.pipeline.*;

public class RenderCore {

    private final RectPipeline rectPipeline;
    private final OutlinePipeline outlinePipeline;
    private final GlowOutlinePipeline glowOutlinePipeline;
    private final ShadowPipeline shadowPipeline;
    private final TexturePipeline texturePipeline;
    private final BlurPipeline blurPipeline;
    private final KawaseBlurPipeline kawaseBlurPipeline;
    private final GlassCompositePipeline glassCompositePipeline;
    private final ShaderHandsRenderer shaderHandsRenderer;
    private final FireHandsRenderer fireHandsRenderer;
    private final HudGlassRenderer hudGlassRenderer;
    private final FontRenderer fontRenderer;
    private final MaskDiffPipeline maskDiffPipeline;
    private final SaturationPipeline saturationPipeline;

    private boolean fontsLoaded = false;
    private boolean arcInitialized = false;
    private boolean arcOutlineInitialized = false;

    public RenderCore() {
        this.rectPipeline = new RectPipeline();
        this.outlinePipeline = new OutlinePipeline();
        this.glowOutlinePipeline = new GlowOutlinePipeline();
        this.shadowPipeline = new ShadowPipeline();
        this.texturePipeline = new TexturePipeline();
        this.blurPipeline = new BlurPipeline();
        this.kawaseBlurPipeline = new KawaseBlurPipeline();
        this.glassCompositePipeline = new GlassCompositePipeline();
        this.shaderHandsRenderer = new ShaderHandsRenderer();
        this.fireHandsRenderer = new FireHandsRenderer();
        this.hudGlassRenderer = new HudGlassRenderer();
        this.maskDiffPipeline = new MaskDiffPipeline();
        this.saturationPipeline = new SaturationPipeline();
        this.fontRenderer = new FontRenderer();
    }

    private void ensureFontsLoaded() {
        if (fontsLoaded) return;
        fontsLoaded = true;
        fontRenderer.loadAllFonts(Fonts.getRegistry());
    }

    private void ensureArcInitialized() {
        if (arcInitialized) return;
        arcInitialized = true;
        Arc2D.init();
    }

    private void ensureArcOutlineInitialized() {
        if (arcOutlineInitialized) return;
        arcOutlineInitialized = true;
        ArcOutline2D.init();
    }

    public void setupOverlayState() {
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(false);
        GL11.glEnable(GL11.GL_BLEND);
        GL14.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
    }

    public void restoreState() {
        GL11.glDepthMask(true);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
    }

    public void clearDepthBuffer() {
        GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
    }

    public void initArc() {
        ensureArcInitialized();
    }

    public void initArcOutline() {
        ensureArcOutlineInitialized();
    }

    public void warmUp(MinecraftClient client) {
        texturePipeline.ensureInitialized();
        shadowPipeline.ensureInitialized();
        if (client != null && client.getFramebuffer() != null) {
            int w = client.getFramebuffer().textureWidth;
            int h = client.getFramebuffer().textureHeight;
            blurPipeline.warmUp(w, h);
        } else {
            blurPipeline.warmUp(0, 0);
        }
    }

    public RectPipeline getRectPipeline() {
        return rectPipeline;
    }

    public OutlinePipeline getOutlinePipeline() {
        return outlinePipeline;
    }

    public GlowOutlinePipeline getGlowOutlinePipeline() {
        return glowOutlinePipeline;
    }

    public ShadowPipeline getShadowPipeline() {
        return shadowPipeline;
    }

    public TexturePipeline getTexturePipeline() {
        return texturePipeline;
    }

    public BlurPipeline getBlurPipeline() {
        return blurPipeline;
    }

    public KawaseBlurPipeline getKawaseBlurPipeline() {
        return kawaseBlurPipeline;
    }

    public GlassCompositePipeline getGlassCompositePipeline() {
        return glassCompositePipeline;
    }

    public ShaderHandsRenderer getShaderHandsRenderer() {
        return shaderHandsRenderer;
    }

    public FireHandsRenderer getFireHandsRenderer() {
        return fireHandsRenderer;
    }

    public HudGlassRenderer getHudGlassRenderer() {
        return hudGlassRenderer;
    }

    public FontRenderer getFontRenderer() {
        ensureFontsLoaded();
        return fontRenderer;
    }

    public MaskDiffPipeline getMaskDiffPipeline() {
        return maskDiffPipeline;
    }

    public SaturationPipeline getSaturationPipeline() {
        return saturationPipeline;
    }

    public MinecraftClient getClient() {
        return MinecraftClient.getInstance();
    }

    public void close() {
        rectPipeline.close();
        outlinePipeline.close();
        glowOutlinePipeline.close();
        shadowPipeline.close();
        texturePipeline.close();
        blurPipeline.close();
        kawaseBlurPipeline.close();
        glassCompositePipeline.close();
        shaderHandsRenderer.close();
        fireHandsRenderer.close();
        GlowHandsRenderer.getInstance().close();
        hudGlassRenderer.close();
        maskDiffPipeline.close();
        saturationPipeline.close();
        fontRenderer.close();
        ezdlc.util.render.wet.WetSurfaceRenderer.getInstance().close();
        Arc2D.shutdown();
        ArcOutline2D.shutdown();
    }
}