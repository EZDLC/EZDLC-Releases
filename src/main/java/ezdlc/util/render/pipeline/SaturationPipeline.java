package ezdlc.util.render.pipeline;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.platform.DestFactor;
import com.mojang.blaze3d.platform.SourceFactor;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.GpuSampler;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.OptionalDouble;
import java.util.OptionalInt;

public class SaturationPipeline {

    private static final Identifier PIPELINE_ID = Identifier.of("ezdlc", "pipeline/saturation");
    private static final Identifier VERTEX_SHADER = Identifier.of("ezdlc", "core/saturation");
    private static final Identifier FRAGMENT_SHADER = Identifier.of("ezdlc", "core/saturation");

    private static final BlendFunction REPLACE_BLEND = new BlendFunction(
            SourceFactor.ONE, DestFactor.ZERO,
            SourceFactor.ONE, DestFactor.ZERO
    );

    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(PIPELINE_ID)
                    .withVertexShader(VERTEX_SHADER)
                    .withFragmentShader(FRAGMENT_SHADER)
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .withUniform("SaturationData", UniformType.UNIFORM_BUFFER)
                    .withSampler("Sampler0")
                    .withBlend(REPLACE_BLEND)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .build()
    );

    private static final Vector4f COLOR_MODULATOR = new Vector4f(1f, 1f, 1f, 1f);
    private static final Vector3f MODEL_OFFSET = new Vector3f(0, 0, 0);
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();
    private static final int BUFFER_SIZE = 64;

    private GpuBuffer uniformBuffer;
    private GpuBuffer dummyVertexBuffer;
    private ByteBuffer dataBuffer;

    private GpuTexture copyTexture;
    private GpuTextureView copyTextureView;
    private int lastWidth = 0;
    private int lastHeight = 0;

    private boolean initialized = false;

    private void ensureInitialized() {
        if (initialized) return;

        this.dataBuffer = MemoryUtil.memAlloc(BUFFER_SIZE);

        ByteBuffer dummyData = MemoryUtil.memAlloc(4);
        dummyData.putInt(0);
        dummyData.flip();
        this.dummyVertexBuffer = RenderSystem.getDevice().createBuffer(
                () -> "minecraft:saturation_dummy_vertex",
                GpuBuffer.USAGE_VERTEX,
                dummyData
        );
        MemoryUtil.memFree(dummyData);

        this.uniformBuffer = RenderSystem.getDevice().createBuffer(
                () -> "minecraft:saturation_uniform",
                GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                BUFFER_SIZE
        );

        initialized = true;
    }

    private void ensureCopyTexture(int width, int height) {
        if (copyTexture == null || lastWidth != width || lastHeight != height) {
            if (copyTextureView != null) {
                copyTextureView.close();
                copyTextureView = null;
            }
            if (copyTexture != null) {
                copyTexture.close();
                copyTexture = null;
            }

            copyTexture = RenderSystem.getDevice().createTexture(
                    () -> "minecraft:saturation_copy",
                    GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                    TextureFormat.RGBA8,
                    width, height, 1, 1
            );
            copyTextureView = RenderSystem.getDevice().createTextureView(copyTexture);

            lastWidth = width;
            lastHeight = height;
        }
    }

    public void render(float saturation, float vibrance, float contrast, float brightness,
                       float exposure, float temperature, float gamma, boolean invert,
                       int tintColor, float tintStrength,
                       boolean vignette, float vignetteRadius, float vignetteSmoothness, float vignetteStrength) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) return;
        Framebuffer framebuffer = client.getFramebuffer();
        if (framebuffer == null || framebuffer.getColorAttachment() == null || framebuffer.getColorAttachmentView() == null) {
            return;
        }

        ensureInitialized();

        int fbWidth = framebuffer.textureWidth;
        int fbHeight = framebuffer.textureHeight;
        if (fbWidth <= 0 || fbHeight <= 0) return;

        ensureCopyTexture(fbWidth, fbHeight);

        prepareUniformData(saturation, vibrance, contrast, brightness,
                exposure, temperature, gamma, invert,
                tintColor, tintStrength,
                vignette, vignetteRadius, vignetteSmoothness, vignetteStrength);

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();

        encoder.copyTextureToTexture(
                framebuffer.getColorAttachment(),
                copyTexture,
                0, 0, 0, 0, 0,
                fbWidth, fbHeight
        );

        encoder.writeToBuffer(uniformBuffer.slice(), dataBuffer);

        GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms()
                .write(RenderSystem.getModelViewMatrix(),
                        COLOR_MODULATOR,
                        MODEL_OFFSET,
                        TEXTURE_MATRIX);

        GpuSampler sampler = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);

        try (RenderPass renderPass = encoder.createRenderPass(
                () -> "minecraft:saturation_pass",
                framebuffer.getColorAttachmentView(),
                OptionalInt.empty(),
                framebuffer.getDepthAttachmentView(),
                OptionalDouble.empty())) {

            renderPass.setPipeline(PIPELINE);
            renderPass.setVertexBuffer(0, dummyVertexBuffer);
            renderPass.bindTexture("Sampler0", copyTextureView, sampler);

            RenderSystem.bindDefaultUniforms(renderPass);
            renderPass.setUniform("DynamicTransforms", dynamicTransforms);
            renderPass.setUniform("SaturationData", uniformBuffer);

            renderPass.draw(0, 6);
        }
    }

    private void prepareUniformData(float saturation, float vibrance, float contrast, float brightness,
                                    float exposure, float temperature, float gamma, boolean invert,
                                    int tintColor, float tintStrength,
                                    boolean vignette, float vignetteRadius, float vignetteSmoothness, float vignetteStrength) {
        dataBuffer.clear();

        dataBuffer.putFloat(saturation);
        dataBuffer.putFloat(vibrance);
        dataBuffer.putFloat(contrast);
        dataBuffer.putFloat(brightness);

        dataBuffer.putFloat(exposure);
        dataBuffer.putFloat(temperature);
        dataBuffer.putFloat(gamma);
        dataBuffer.putFloat(invert ? 1.0f : 0.0f);

        float tr = ((tintColor >> 16) & 0xFF) / 255.0f;
        float tg = ((tintColor >> 8) & 0xFF) / 255.0f;
        float tb = (tintColor & 0xFF) / 255.0f;
        dataBuffer.putFloat(tr);
        dataBuffer.putFloat(tg);
        dataBuffer.putFloat(tb);
        dataBuffer.putFloat(tintStrength);

        dataBuffer.putFloat(vignette ? 1.0f : 0.0f);
        dataBuffer.putFloat(vignetteRadius);
        dataBuffer.putFloat(vignetteSmoothness);
        dataBuffer.putFloat(vignetteStrength);

        dataBuffer.flip();
    }

    public void close() {
        if (uniformBuffer != null) {
            uniformBuffer.close();
            uniformBuffer = null;
        }
        if (dummyVertexBuffer != null) {
            dummyVertexBuffer.close();
            dummyVertexBuffer = null;
        }
        if (dataBuffer != null) {
            MemoryUtil.memFree(dataBuffer);
            dataBuffer = null;
        }
        if (copyTextureView != null) {
            copyTextureView.close();
            copyTextureView = null;
        }
        if (copyTexture != null) {
            copyTexture.close();
            copyTexture = null;
        }
        lastWidth = 0;
        lastHeight = 0;
        initialized = false;
    }
}
