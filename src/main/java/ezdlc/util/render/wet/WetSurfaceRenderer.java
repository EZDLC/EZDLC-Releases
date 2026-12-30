package ezdlc.util.render.wet;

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
import ezdlc.modules.impl.render.CustomFog;
import ezdlc.modules.impl.render.SkyShader;
import net.minecraft.block.enums.CameraSubmersionType;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.GpuSampler;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.attribute.EnvironmentAttributes;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.OptionalInt;

public final class WetSurfaceRenderer implements AutoCloseable {
    private static final WetSurfaceRenderer INSTANCE = new WetSurfaceRenderer();
    private static final float EPSILON = 1.0E-4f;
    private static final int BUFFER_SIZE = 368;
    private static final int SKY_GRID_SIZE = 128;
    private static final int SKY_GRID_HALF = SKY_GRID_SIZE / 2;
    private static final int SKY_HEIGHT_OFFSET = 2048;
    private static final long START_NANOS = System.nanoTime();

    private static final Identifier PIPELINE_ID = Identifier.of("ezdlc", "pipeline/wet_surface");
    private static final Identifier VERTEX_SHADER = Identifier.of("ezdlc", "core/wet_surface");
    private static final Identifier FRAGMENT_SHADER = Identifier.of("ezdlc", "core/wet_surface");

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
                    .withUniform("WetData", UniformType.UNIFORM_BUFFER)
                    .withSampler("SceneSampler")
                    .withSampler("DepthSampler")
                    .withSampler("SkyHeightSampler")
                    .withBlend(REPLACE_BLEND)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .build()
    );

    private static final Vector4f COLOR_MODULATOR = new Vector4f(1.0f, 1.0f, 1.0f, 1.0f);
    private static final Vector3f MODEL_OFFSET = new Vector3f(0.0f, 0.0f, 0.0f);
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();

    private GpuBuffer uniformBuffer;
    private GpuBuffer dummyVertexBuffer;
    private ByteBuffer dataBuffer;

    private GpuTexture copyColorTexture;
    private GpuTextureView copyColorTextureView;
    private GpuTexture copyDepthTexture;
    private GpuTextureView copyDepthTextureView;

    private GpuTexture skyGridTexture;
    private GpuTextureView skyGridTextureView;
    private NativeImage skyGridImage;

    private int lastWidth;
    private int lastHeight;
    private int lastGridOriginX = Integer.MIN_VALUE;
    private int lastGridOriginZ = Integer.MIN_VALUE;
    private int gridRefreshCounter;
    private boolean initialized;

    private final Matrix4f scratchInvProj = new Matrix4f();
    private final Matrix4f scratchInvView = new Matrix4f();
    private final float[] scratchEnvColors = new float[6];

    private WetSurfaceRenderer() {
    }

    public static WetSurfaceRenderer getInstance() {
        return INSTANCE;
    }

    public static final class Parameters {
        public float wetness = 1.0f;
        public float puddleCoverage = 0.82f;
        public float reflectionStrength = 1.25f;
        public float maxDistance = 56.0f;
        public float rippleStrength = 0.8f;
        public float rainAmount = 1.0f;
        public int reflectionSteps = 20;
        public boolean ripples = true;
        public float ambient = 1.0f;
        public float time = -1.0f;
        public float lightningFlash = 0.0f;
        public float windSpeed = 1.0f;
        public boolean skyCheck = true;
        public float rippleSize = 1.0f;
        public float rippleSpeed = 1.0f;
        public float rippleDensity = 0.85f;
        public float rippleWidth = 1.0f;
    }

    private void ensureInitialized() {
        if (this.initialized) return;

        this.dataBuffer = MemoryUtil.memAlloc(BUFFER_SIZE).order(ByteOrder.nativeOrder());

        ByteBuffer dummyData = MemoryUtil.memAlloc(4);
        dummyData.putInt(0);
        dummyData.flip();
        this.dummyVertexBuffer = RenderSystem.getDevice().createBuffer(
                () -> "minecraft:wet_surface_dummy_vertex",
                GpuBuffer.USAGE_VERTEX,
                dummyData
        );
        MemoryUtil.memFree(dummyData);

        this.uniformBuffer = RenderSystem.getDevice().createBuffer(
                () -> "minecraft:wet_surface_uniform",
                GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                BUFFER_SIZE
        );

        this.skyGridImage = new NativeImage(SKY_GRID_SIZE, SKY_GRID_SIZE, false);
        this.skyGridTexture = RenderSystem.getDevice().createTexture(
                () -> "minecraft:wet_surface_sky_grid",
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                TextureFormat.RGBA8,
                SKY_GRID_SIZE, SKY_GRID_SIZE, 1, 1
        );
        this.skyGridTextureView = RenderSystem.getDevice().createTextureView(this.skyGridTexture);

        this.initialized = true;
    }

    private void ensureTextures(int width, int height) {
        if (this.copyColorTexture != null && this.lastWidth == width && this.lastHeight == height) {
            return;
        }

        cleanupTextures();

        this.copyColorTexture = RenderSystem.getDevice().createTexture(
                () -> "minecraft:wet_surface_color",
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT,
                TextureFormat.RGBA8,
                width, height, 1, 1
        );
        this.copyColorTextureView = RenderSystem.getDevice().createTextureView(this.copyColorTexture);

        this.copyDepthTexture = RenderSystem.getDevice().createTexture(
                () -> "minecraft:wet_surface_depth",
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT,
                TextureFormat.DEPTH32,
                width, height, 1, 1
        );
        this.copyDepthTextureView = RenderSystem.getDevice().createTextureView(this.copyDepthTexture);

        this.lastWidth = width;
        this.lastHeight = height;
    }

    private void updateSkyHeightGrid(MinecraftClient mc, CommandEncoder encoder, int originX, int originZ, boolean skyCheck) {
        if (!skyCheck) {
            return;
        }
        boolean moved = originX != this.lastGridOriginX || originZ != this.lastGridOriginZ;
        if (!moved && ++this.gridRefreshCounter < 16) {
            return;
        }
        this.gridRefreshCounter = 0;
        this.lastGridOriginX = originX;
        this.lastGridOriginZ = originZ;

        int endX = originX + SKY_GRID_SIZE - 1;
        int endZ = originZ + SKY_GRID_SIZE - 1;
        int minChunkX = originX >> 4;
        int maxChunkX = endX >> 4;
        int minChunkZ = originZ >> 4;
        int maxChunkZ = endZ >> 4;

        for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
            int zStart = Math.max(originZ, cz << 4);
            int zEnd = Math.min(endZ, (cz << 4) + 15);
            for (int cx = minChunkX; cx <= maxChunkX; cx++) {
                int xStart = Math.max(originX, cx << 4);
                int xEnd = Math.min(endX, (cx << 4) + 15);
                boolean loaded = mc.world.isChunkLoaded(cx, cz);
                if (!loaded) {
                    for (int wz = zStart; wz <= zEnd; wz++) {
                        int gz = wz - originZ;
                        for (int wx = xStart; wx <= xEnd; wx++) {
                            this.skyGridImage.setColorArgb(wx - originX, gz, 0);
                        }
                    }
                    continue;
                }
                for (int wz = zStart; wz <= zEnd; wz++) {
                    int gz = wz - originZ;
                    for (int wx = xStart; wx <= xEnd; wx++) {
                        int topY = mc.world.getTopY(Heightmap.Type.MOTION_BLOCKING, wx, wz);
                        int encoded = MathHelper.clamp(topY + SKY_HEIGHT_OFFSET, 0, 65535);
                        int r = (encoded >> 8) & 0xFF;
                        int g = encoded & 0xFF;
                        int argb = (0xFF << 24) | (r << 16) | (g << 8);
                        this.skyGridImage.setColorArgb(wx - originX, gz, argb);
                    }
                }
            }
        }

        encoder.writeToTexture(this.skyGridTexture, this.skyGridImage);
    }

    public void apply(MinecraftClient mc, Camera camera, Matrix4f viewMatrix,
                      Matrix4f projectionMatrix, Parameters parameters) {
        if (mc == null || camera == null || viewMatrix == null || projectionMatrix == null || parameters == null) {
            return;
        }
        if (mc.world == null || mc.player == null) {
            return;
        }
        if (camera.getSubmersionType() != CameraSubmersionType.NONE) {
            return;
        }
        if (parameters.wetness <= EPSILON || parameters.reflectionStrength <= EPSILON) {
            return;
        }

        Framebuffer fb = mc.getFramebuffer();
        if (fb == null || fb.getColorAttachment() == null || fb.getDepthAttachment() == null || fb.getColorAttachmentView() == null) {
            return;
        }

        int width = fb.textureWidth;
        int height = fb.textureHeight;
        if (width <= 1 || height <= 1) {
            return;
        }

        if (!viewMatrix.isFinite() || !projectionMatrix.isFinite()) {
            return;
        }

        Matrix4f inverseProjection = scratchInvProj.set(projectionMatrix).invert();
        Matrix4f inverseView = scratchInvView.set(viewMatrix).invert();
        if (!inverseProjection.isFinite() || !inverseView.isFinite()) {
            return;
        }

        Vec3d cameraPos = camera.getCameraPos();
        inverseView.m30((float) cameraPos.x);
        inverseView.m31((float) cameraPos.y);
        inverseView.m32((float) cameraPos.z);

        int gridOriginX = MathHelper.floor(cameraPos.x) - SKY_GRID_HALF;
        int gridOriginZ = MathHelper.floor(cameraPos.z) - SKY_GRID_HALF;

        float[] envColors = resolveEnvironmentColors(mc, cameraPos, scratchEnvColors);

        try {
            ensureInitialized();
            ensureTextures(width, height);

            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            updateSkyHeightGrid(mc, encoder, gridOriginX, gridOriginZ, parameters.skyCheck);

            encoder.copyTextureToTexture(
                    fb.getColorAttachment(),
                    this.copyColorTexture,
                    0, 0, 0, 0, 0,
                    width, height
            );
            encoder.copyTextureToTexture(
                    fb.getDepthAttachment(),
                    this.copyDepthTexture,
                    0, 0, 0, 0, 0,
                    width, height
            );

            prepareUniformData(
                    viewMatrix,
                    projectionMatrix,
                    inverseProjection,
                    inverseView,
                    width,
                    height,
                    gridOriginX,
                    gridOriginZ,
                    envColors,
                    parameters
            );

            encoder.writeToBuffer(this.uniformBuffer.slice(), this.dataBuffer);

            GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms()
                    .write(RenderSystem.getModelViewMatrix(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);

            GpuSampler linearSampler = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
            GpuSampler nearestSampler = RenderSystem.getSamplerCache().get(FilterMode.NEAREST);

            try (RenderPass renderPass = encoder.createRenderPass(
                    () -> "minecraft:wet_surface_pass",
                    fb.getColorAttachmentView(),
                    OptionalInt.empty())) {

                renderPass.setPipeline(PIPELINE);
                renderPass.setVertexBuffer(0, this.dummyVertexBuffer);
                renderPass.bindTexture("SceneSampler", this.copyColorTextureView, linearSampler);
                renderPass.bindTexture("DepthSampler", this.copyDepthTextureView, nearestSampler);
                renderPass.bindTexture("SkyHeightSampler", this.skyGridTextureView, nearestSampler);

                RenderSystem.bindDefaultUniforms(renderPass);
                renderPass.setUniform("DynamicTransforms", dynamicTransforms);
                renderPass.setUniform("WetData", this.uniformBuffer);

                renderPass.draw(0, 6);
            }
        } catch (Throwable ignored) {
        }
    }

    private static float[] resolveEnvironmentColors(MinecraftClient mc, Vec3d cameraPos, float[] out) {
        float skyR = 0.44f, skyG = 0.52f, skyB = 0.64f;
        float fogR = 0.34f, fogG = 0.39f, fogB = 0.46f;

        try {
            Integer skyInt = mc.world.getEnvironmentAttributes().getAttributeValue(
                    EnvironmentAttributes.SKY_COLOR_VISUAL, cameraPos);
            if (skyInt != null) {
                skyR = ((skyInt >> 16) & 0xFF) / 255.0f;
                skyG = ((skyInt >> 8) & 0xFF) / 255.0f;
                skyB = (skyInt & 0xFF) / 255.0f;
            }
        } catch (Throwable ignored) {
        }

        try {
            CustomFog customFog = CustomFog.getInstance();
            if (customFog != null && customFog.isState() && customFog.getFogType() <= 1) {
                int fogInt = customFog.getFogColor();
                fogR = ((fogInt >> 16) & 0xFF) / 255.0f;
                fogG = ((fogInt >> 8) & 0xFF) / 255.0f;
                fogB = (fogInt & 0xFF) / 255.0f;
            } else {
                Integer fogInt = mc.world.getEnvironmentAttributes().getAttributeValue(
                        EnvironmentAttributes.FOG_COLOR_VISUAL, cameraPos);
                if (fogInt != null) {
                    fogR = ((fogInt >> 16) & 0xFF) / 255.0f;
                    fogG = ((fogInt >> 8) & 0xFF) / 255.0f;
                    fogB = (fogInt & 0xFF) / 255.0f;
                }
            }
        } catch (Throwable ignored) {
        }

        try {
            SkyShader skyShader = SkyShader.getInstance();
            if (skyShader != null && skyShader.isState()) {
                int sc = skyShader.getColorRgb();
                float sr = ((sc >> 16) & 0xFF) / 255.0f;
                float sg = ((sc >> 8) & 0xFF) / 255.0f;
                float sb = (sc & 0xFF) / 255.0f;
                float blend = clamp(skyShader.getOpacityValue(), 0.2f, 1.0f) * 0.65f;
                skyR = skyR + (sr * 0.72f - skyR) * blend;
                skyG = skyG + (sg * 0.72f - skyG) * blend;
                skyB = skyB + (sb * 0.72f - skyB) * blend;
                fogR = fogR + (sr * 0.45f - fogR) * (blend * 0.65f);
                fogG = fogG + (sg * 0.45f - fogG) * (blend * 0.65f);
                fogB = fogB + (sb * 0.45f - fogB) * (blend * 0.65f);
            }
        } catch (Throwable ignored) {
        }

        out[0] = skyR;
        out[1] = skyG;
        out[2] = skyB;
        out[3] = fogR;
        out[4] = fogG;
        out[5] = fogB;
        return out;
    }

    private void prepareUniformData(Matrix4f viewMatrix, Matrix4f projectionMatrix,
                                    Matrix4f invProjMatrix, Matrix4f invViewMatrix,
                                    int width, int height, int gridOriginX, int gridOriginZ,
                                    float[] envColors, Parameters p) {
        this.dataBuffer.clear();

        putMatrix(this.dataBuffer, viewMatrix);
        putMatrix(this.dataBuffer, projectionMatrix);
        putMatrix(this.dataBuffer, invProjMatrix);
        putMatrix(this.dataBuffer, invViewMatrix);

        float time = p.time >= 0.0f && Float.isFinite(p.time)
                ? p.time
                : (float) ((System.nanoTime() - START_NANOS) / 1_000_000_000.0);

        this.dataBuffer.putFloat((float) width);
        this.dataBuffer.putFloat((float) height);
        this.dataBuffer.putFloat(time);
        this.dataBuffer.putFloat(clamp(p.wetness, 0.0f, 2.0f));

        this.dataBuffer.putFloat(clamp(p.puddleCoverage, 0.0f, 1.0f));
        this.dataBuffer.putFloat(clamp(p.reflectionStrength, 0.0f, 2.5f));
        this.dataBuffer.putFloat(clamp(p.maxDistance, 4.0f, 128.0f));
        this.dataBuffer.putFloat(clamp(p.rippleStrength, 0.0f, 2.0f));

        this.dataBuffer.putFloat(clamp(p.rainAmount, 0.0f, 2.0f));
        this.dataBuffer.putFloat((float) Math.max(4, Math.min(64, p.reflectionSteps)));
        this.dataBuffer.putFloat(p.ripples ? 1.0f : 0.0f);
        this.dataBuffer.putFloat(clamp(p.ambient, 0.1f, 1.0f));

        this.dataBuffer.putFloat(clamp(envColors[0], 0.0f, 1.0f));
        this.dataBuffer.putFloat(clamp(envColors[1], 0.0f, 1.0f));
        this.dataBuffer.putFloat(clamp(envColors[2], 0.0f, 1.0f));
        this.dataBuffer.putFloat(clamp(p.lightningFlash, 0.0f, 1.5f));

        this.dataBuffer.putFloat(clamp(envColors[3], 0.0f, 1.0f));
        this.dataBuffer.putFloat(clamp(envColors[4], 0.0f, 1.0f));
        this.dataBuffer.putFloat(clamp(envColors[5], 0.0f, 1.0f));
        this.dataBuffer.putFloat(clamp(p.windSpeed, 0.0f, 5.0f));

        this.dataBuffer.putFloat((float) gridOriginX);
        this.dataBuffer.putFloat((float) gridOriginZ);
        this.dataBuffer.putFloat((float) SKY_GRID_SIZE);
        this.dataBuffer.putFloat(p.skyCheck ? 1.0f : 0.0f);

        this.dataBuffer.putFloat(clamp(p.rippleSize, 0.25f, 3.0f));
        this.dataBuffer.putFloat(clamp(p.rippleSpeed, 0.1f, 3.0f));
        this.dataBuffer.putFloat(clamp(p.rippleDensity, 0.0f, 1.0f));
        this.dataBuffer.putFloat(clamp(p.rippleWidth, 0.3f, 2.5f));

        this.dataBuffer.flip();
    }

    private static void putMatrix(ByteBuffer buffer, Matrix4f m) {
        buffer.putFloat(m.m00());
        buffer.putFloat(m.m01());
        buffer.putFloat(m.m02());
        buffer.putFloat(m.m03());

        buffer.putFloat(m.m10());
        buffer.putFloat(m.m11());
        buffer.putFloat(m.m12());
        buffer.putFloat(m.m13());

        buffer.putFloat(m.m20());
        buffer.putFloat(m.m21());
        buffer.putFloat(m.m22());
        buffer.putFloat(m.m23());

        buffer.putFloat(m.m30());
        buffer.putFloat(m.m31());
        buffer.putFloat(m.m32());
        buffer.putFloat(m.m33());
    }

    private static float clamp(float value, float min, float max) {
        return !Float.isFinite(value) ? min : Math.max(min, Math.min(max, value));
    }

    public void reset() {
        this.lastGridOriginX = Integer.MIN_VALUE;
        this.lastGridOriginZ = Integer.MIN_VALUE;
        this.gridRefreshCounter = 0;
    }

    private void cleanupTextures() {
        if (this.copyColorTextureView != null) {
            this.copyColorTextureView.close();
            this.copyColorTextureView = null;
        }
        if (this.copyColorTexture != null) {
            this.copyColorTexture.close();
            this.copyColorTexture = null;
        }
        if (this.copyDepthTextureView != null) {
            this.copyDepthTextureView.close();
            this.copyDepthTextureView = null;
        }
        if (this.copyDepthTexture != null) {
            this.copyDepthTexture.close();
            this.copyDepthTexture = null;
        }
        this.lastWidth = 0;
        this.lastHeight = 0;
    }

    @Override
    public void close() {
        if (this.uniformBuffer != null) {
            this.uniformBuffer.close();
            this.uniformBuffer = null;
        }
        if (this.dummyVertexBuffer != null) {
            this.dummyVertexBuffer.close();
            this.dummyVertexBuffer = null;
        }
        if (this.dataBuffer != null) {
            MemoryUtil.memFree(this.dataBuffer);
            this.dataBuffer = null;
        }
        if (this.skyGridTextureView != null) {
            this.skyGridTextureView.close();
            this.skyGridTextureView = null;
        }
        if (this.skyGridTexture != null) {
            this.skyGridTexture.close();
            this.skyGridTexture = null;
        }
        if (this.skyGridImage != null) {
            this.skyGridImage.close();
            this.skyGridImage = null;
        }
        cleanupTextures();
        this.initialized = false;
    }
}
