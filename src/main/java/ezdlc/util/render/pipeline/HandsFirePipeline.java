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

public class HandsFirePipeline {

    private static final Identifier PIPELINE_ID = Identifier.of("ezdlc", "pipeline/hands_fire");
    private static final Identifier VERTEX_SHADER = Identifier.of("ezdlc", "core/hands_fire");
    private static final Identifier FRAGMENT_SHADER = Identifier.of("ezdlc", "core/hands_fire");

    private static final BlendFunction FIRE_BLEND = new BlendFunction(
            SourceFactor.SRC_ALPHA, DestFactor.ONE,
            SourceFactor.ZERO, DestFactor.ONE
    );

    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(PIPELINE_ID)
                    .withVertexShader(VERTEX_SHADER)
                    .withFragmentShader(FRAGMENT_SHADER)
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .withUniform("FireData", UniformType.UNIFORM_BUFFER)
                    .withSampler("SmokeSampler")
                    .withSampler("MaskSampler")
                    .withBlend(FIRE_BLEND)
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
    private boolean initialized = false;

    public HandsFirePipeline() {
    }

    private void ensureInitialized() {
        if (initialized) return;

        this.dataBuffer = MemoryUtil.memAlloc(BUFFER_SIZE).order(ByteOrder.nativeOrder());

        ByteBuffer dummyData = MemoryUtil.memAlloc(4);
        dummyData.putInt(0);
        dummyData.flip();
        this.dummyVertexBuffer = RenderSystem.getDevice().createBuffer(
                () -> "minecraft:hands_fire_dummy_vertex",
                GpuBuffer.USAGE_VERTEX,
                dummyData
        );
        MemoryUtil.memFree(dummyData);

        this.uniformBuffer = RenderSystem.getDevice().createBuffer(
                () -> "minecraft:hands_fire_uniform",
                GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                BUFFER_SIZE
        );

        initialized = true;
    }

    public void render(GpuTextureView targetView, GpuTextureView smokeView,
                       GpuTextureView maskView, int width, int height,
                       float[] color1, float[] color2, float time,
                       float flameHeight, float speed, float intensity,
                       float windStrength, float waveStrength,
                       float camShiftX, float camShiftY) {

        ensureInitialized();

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        GpuSampler sampler = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);

        prepareUniformData(color1, color2, time, flameHeight, speed, intensity, windStrength, waveStrength, camShiftX, camShiftY);
        encoder.writeToBuffer(uniformBuffer.slice(), dataBuffer);

        GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms()
                .write(RenderSystem.getModelViewMatrix(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);

        try (RenderPass renderPass = encoder.createRenderPass(
                () -> "minecraft:hands_fire_pass",
                targetView,
                OptionalInt.empty())) {

            renderPass.setPipeline(PIPELINE);
            renderPass.setVertexBuffer(0, dummyVertexBuffer);
            renderPass.bindTexture("SmokeSampler", smokeView, sampler);
            renderPass.bindTexture("MaskSampler", maskView, sampler);

            RenderSystem.bindDefaultUniforms(renderPass);
            renderPass.setUniform("DynamicTransforms", dynamicTransforms);
            renderPass.setUniform("FireData", uniformBuffer);

            renderPass.draw(0, 6);
        }
    }

    private void prepareUniformData(float[] color1, float[] color2, float time,
                                    float flameHeight, float speed, float intensity,
                                    float windStrength, float waveStrength,
                                    float camShiftX, float camShiftY) {
        dataBuffer.clear();

        dataBuffer.putFloat(color1[0]);
        dataBuffer.putFloat(color1[1]);
        dataBuffer.putFloat(color1[2]);
        dataBuffer.putFloat(1f);

        dataBuffer.putFloat(color2[0]);
        dataBuffer.putFloat(color2[1]);
        dataBuffer.putFloat(color2[2]);
        dataBuffer.putFloat(1f);

        dataBuffer.putFloat(time);
        dataBuffer.putFloat(flameHeight);
        dataBuffer.putFloat(speed);
        dataBuffer.putFloat(intensity);

        dataBuffer.putFloat(windStrength);
        dataBuffer.putFloat(waveStrength);
        dataBuffer.putFloat(camShiftX);
        dataBuffer.putFloat(camShiftY);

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
