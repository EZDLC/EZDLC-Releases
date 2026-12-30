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
import com.mojang.blaze3d.textures.GpuTextureView;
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

public class ShaderHandsPipeline {

    private static final Identifier PIPELINE_ID = Identifier.of("ezdlc", "pipeline/shader_hands");
    private static final Identifier VERTEX_SHADER = Identifier.of("ezdlc", "core/shader_hands");
    private static final Identifier FRAGMENT_SHADER = Identifier.of("ezdlc", "core/shader_hands");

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
                    .withUniform("ShaderHandsData", UniformType.UNIFORM_BUFFER)
                    .withSampler("SceneSampler")
                    .withSampler("BlurSampler")
                    .withSampler("MaskSampler")
                    .withBlend(REPLACE_BLEND)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .build()
    );

    private static final Vector4f COLOR_MODULATOR = new Vector4f(1f, 1f, 1f, 1f);
    private static final Vector3f MODEL_OFFSET = new Vector3f(0, 0, 0);
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();
    private static final int BUFFER_SIZE = 112;

    private GpuBuffer uniformBuffer;
    private GpuBuffer dummyVertexBuffer;
    private ByteBuffer dataBuffer;
    private boolean initialized = false;

    public ShaderHandsPipeline() {
    }

    private void ensureInitialized() {
        if (initialized) return;

        this.dataBuffer = MemoryUtil.memAlloc(BUFFER_SIZE).order(ByteOrder.nativeOrder());

        ByteBuffer dummyData = MemoryUtil.memAlloc(4);
        dummyData.putInt(0);
        dummyData.flip();
        this.dummyVertexBuffer = RenderSystem.getDevice().createBuffer(
                () -> "minecraft:shader_hands_dummy_vertex",
                GpuBuffer.USAGE_VERTEX,
                dummyData
        );
        MemoryUtil.memFree(dummyData);

        this.uniformBuffer = RenderSystem.getDevice().createBuffer(
                () -> "minecraft:shader_hands_uniform",
                GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                BUFFER_SIZE
        );

        initialized = true;
    }

    public void render(GpuTextureView targetView, GpuTextureView sceneView,
                       GpuTextureView blurView, GpuTextureView maskView,
                       int width, int height, float time, int mode,
                       float[] c1, float[] c2, float[] c3,
                       float[] p1, float[] p2,
                       float blurStrength, float saturation, float edgeGlow, float effectAlpha) {

        ensureInitialized();

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        GpuSampler sampler = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);

        prepareUniformData(width, height, time, mode, c1, c2, c3, p1, p2, blurStrength, saturation, edgeGlow, effectAlpha);
        encoder.writeToBuffer(uniformBuffer.slice(), dataBuffer);

        GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms()
                .write(RenderSystem.getModelViewMatrix(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);

        try (RenderPass renderPass = encoder.createRenderPass(
                () -> "minecraft:shader_hands_pass",
                targetView,
                OptionalInt.empty())) {

            renderPass.setPipeline(PIPELINE);
            renderPass.setVertexBuffer(0, dummyVertexBuffer);
            renderPass.bindTexture("SceneSampler", sceneView, sampler);
            renderPass.bindTexture("BlurSampler", blurView, sampler);
            renderPass.bindTexture("MaskSampler", maskView, sampler);

            RenderSystem.bindDefaultUniforms(renderPass);
            renderPass.setUniform("DynamicTransforms", dynamicTransforms);
            renderPass.setUniform("ShaderHandsData", uniformBuffer);

            renderPass.draw(0, 6);
        }
    }

    private void prepareUniformData(int width, int height, float time, int mode,
                                    float[] c1, float[] c2, float[] c3,
                                    float[] p1, float[] p2,
                                    float blurStrength, float saturation, float edgeGlow, float effectAlpha) {
        dataBuffer.clear();

        dataBuffer.putFloat(width);
        dataBuffer.putFloat(height);
        dataBuffer.putFloat(time);
        dataBuffer.putFloat(mode);

        dataBuffer.putFloat(c1[0]);
        dataBuffer.putFloat(c1[1]);
        dataBuffer.putFloat(c1[2]);
        dataBuffer.putFloat(c1.length > 3 ? c1[3] : 1f);

        dataBuffer.putFloat(c2[0]);
        dataBuffer.putFloat(c2[1]);
        dataBuffer.putFloat(c2[2]);
        dataBuffer.putFloat(c2.length > 3 ? c2[3] : 1f);

        dataBuffer.putFloat(c3[0]);
        dataBuffer.putFloat(c3[1]);
        dataBuffer.putFloat(c3[2]);
        dataBuffer.putFloat(c3.length > 3 ? c3[3] : 1f);

        dataBuffer.putFloat(p1[0]);
        dataBuffer.putFloat(p1[1]);
        dataBuffer.putFloat(p1[2]);
        dataBuffer.putFloat(p1[3]);

        dataBuffer.putFloat(p2[0]);
        dataBuffer.putFloat(p2[1]);
        dataBuffer.putFloat(p2[2]);
        dataBuffer.putFloat(p2[3]);

        dataBuffer.putFloat(blurStrength);
        dataBuffer.putFloat(saturation);
        dataBuffer.putFloat(edgeGlow);
        dataBuffer.putFloat(effectAlpha);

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
        initialized = false;
    }
}
