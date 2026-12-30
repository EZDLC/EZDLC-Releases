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
import java.nio.ByteOrder;
import java.util.OptionalInt;

public class HandsGaussianBlurPipeline {

    private static final Identifier PIPELINE_ID = Identifier.of("ezdlc", "pipeline/hands_gaussian_blur");
    private static final Identifier VERTEX_SHADER = Identifier.of("ezdlc", "core/hands_gaussian_blur");
    private static final Identifier FRAGMENT_SHADER = Identifier.of("ezdlc", "core/hands_gaussian_blur");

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
                    .withUniform("GaussianBlurData", UniformType.UNIFORM_BUFFER)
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
    private static final int BUFFER_SIZE = 32;

    private GpuBuffer uniformBufferH;
    private GpuBuffer uniformBufferV;
    private GpuBuffer dummyVertexBuffer;
    private ByteBuffer dataBuffer;

    private GpuTexture tempTexture;
    private GpuTextureView tempTextureView;
    private GpuTexture outTexture;
    private GpuTextureView outTextureView;
    private int lastWidth = 0;
    private int lastHeight = 0;
    private float lastScaledRadius = Float.NaN;
    private boolean uniformsDirty = true;
    private boolean initialized = false;

    private void ensureInitialized() {
        if (initialized) return;

        this.dataBuffer = MemoryUtil.memAlloc(BUFFER_SIZE).order(ByteOrder.nativeOrder());

        ByteBuffer dummyData = MemoryUtil.memAlloc(4);
        dummyData.putInt(0);
        dummyData.flip();
        this.dummyVertexBuffer = RenderSystem.getDevice().createBuffer(
                () -> "ezdlc:hands_gaussian_dummy_vertex",
                GpuBuffer.USAGE_VERTEX,
                dummyData
        );
        MemoryUtil.memFree(dummyData);

        this.uniformBufferH = RenderSystem.getDevice().createBuffer(
                () -> "ezdlc:hands_gaussian_uniform_h",
                GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                BUFFER_SIZE
        );
        this.uniformBufferV = RenderSystem.getDevice().createBuffer(
                () -> "ezdlc:hands_gaussian_uniform_v",
                GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                BUFFER_SIZE
        );

        initialized = true;
    }

    private void ensureTextures(int width, int height) {
        if (width == lastWidth && height == lastHeight && tempTexture != null) return;

        cleanupTextures();

        tempTexture = RenderSystem.getDevice().createTexture(
                () -> "ezdlc:hands_gaussian_temp",
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT,
                TextureFormat.RGBA8,
                width, height, 1, 1
        );
        tempTextureView = RenderSystem.getDevice().createTextureView(tempTexture);

        outTexture = RenderSystem.getDevice().createTexture(
                () -> "ezdlc:hands_gaussian_out",
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT,
                TextureFormat.RGBA8,
                width, height, 1, 1
        );
        outTextureView = RenderSystem.getDevice().createTextureView(outTexture);

        lastWidth = width;
        lastHeight = height;
        uniformsDirty = true;
    }

    private void cleanupTextures() {
        if (tempTextureView != null) {
            tempTextureView.close();
            tempTextureView = null;
        }
        if (tempTexture != null) {
            tempTexture.close();
            tempTexture = null;
        }
        if (outTextureView != null) {
            outTextureView.close();
            outTextureView = null;
        }
        if (outTexture != null) {
            outTexture.close();
            outTexture = null;
        }
    }

    public GpuTextureView blur(GpuTextureView sourceView, int width, int height, float radius) {
        if (width <= 0 || height <= 0 || sourceView == null) return null;

        int blurW = Math.max(1, width / 2);
        int blurH = Math.max(1, height / 2);

        ensureInitialized();
        ensureTextures(blurW, blurH);

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        GpuSampler sampler = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);

        float scaledRadius = Math.max(1.0f, radius * 0.5f);

        if (uniformsDirty || scaledRadius != lastScaledRadius) {
            float texelX = 1.0f / blurW;
            float texelY = 1.0f / blurH;
            writeUniforms(encoder, uniformBufferH, 1.0f, 0.0f, scaledRadius, texelX, texelY);
            writeUniforms(encoder, uniformBufferV, 0.0f, 1.0f, scaledRadius, texelX, texelY);
            lastScaledRadius = scaledRadius;
            uniformsDirty = false;
        }

        GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms()
                .write(RenderSystem.getModelViewMatrix(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);

        runPass(encoder, tempTextureView, sourceView, sampler, dynamicTransforms, uniformBufferH, "ezdlc:hands_gaussian_h");
        runPass(encoder, outTextureView, tempTextureView, sampler, dynamicTransforms, uniformBufferV, "ezdlc:hands_gaussian_v");

        return outTextureView;
    }

    private void writeUniforms(CommandEncoder encoder, GpuBuffer targetBuffer,
                               float dirX, float dirY, float radius, float texelX, float texelY) {
        dataBuffer.clear();
        dataBuffer.putFloat(dirX);
        dataBuffer.putFloat(dirY);
        dataBuffer.putFloat(radius);
        dataBuffer.putFloat(0.0f);
        dataBuffer.putFloat(texelX);
        dataBuffer.putFloat(texelY);
        dataBuffer.putFloat(0.0f);
        dataBuffer.putFloat(0.0f);
        dataBuffer.flip();
        encoder.writeToBuffer(targetBuffer.slice(), dataBuffer);
    }

    private void runPass(CommandEncoder encoder, GpuTextureView targetView, GpuTextureView sourceView,
                         GpuSampler sampler, GpuBufferSlice dynamicTransforms, GpuBuffer uniformBuffer, String name) {
        try (RenderPass renderPass = encoder.createRenderPass(
                () -> name,
                targetView,
                OptionalInt.empty())) {
            renderPass.setPipeline(PIPELINE);
            renderPass.setVertexBuffer(0, dummyVertexBuffer);
            renderPass.bindTexture("Sampler0", sourceView, sampler);

            RenderSystem.bindDefaultUniforms(renderPass);
            renderPass.setUniform("DynamicTransforms", dynamicTransforms);
            renderPass.setUniform("GaussianBlurData", uniformBuffer);

            renderPass.draw(0, 6);
        }
    }

    public void close() {
        cleanupTextures();
        if (uniformBufferH != null) {
            uniformBufferH.close();
            uniformBufferH = null;
        }
        if (uniformBufferV != null) {
            uniformBufferV.close();
            uniformBufferV = null;
        }
        if (dummyVertexBuffer != null) {
            dummyVertexBuffer.close();
            dummyVertexBuffer = null;
        }
        if (dataBuffer != null) {
            MemoryUtil.memFree(dataBuffer);
            dataBuffer = null;
        }
        lastWidth = 0;
        lastHeight = 0;
        lastScaledRadius = Float.NaN;
        uniformsDirty = true;
        initialized = false;
    }
}
