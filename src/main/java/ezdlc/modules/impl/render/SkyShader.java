package ezdlc.modules.impl.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.WorldRenderEvent;
import ezdlc.util.window.StreamproofManager;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.ColorSetting;
import ezdlc.modules.module.setting.implement.SelectSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.experimental.FieldDefaults;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.UniformType;
import net.minecraft.util.Identifier;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.OptionalInt;

@FieldDefaults(level = AccessLevel.PRIVATE)
public class SkyShader extends ModuleStructure {
    static final int SKY_UNIFORM_SIZE = 64;
    static final Map<String, String> MODE_SHADERS = Map.of(
            "Water", "core/sky/water",
            "Caustic", "core/sky/caustic",
            "Sunset", "core/sky/sunset",
            "Aurora", "core/sky/aurora",
            "Clouds", "core/sky/clouds",
            "Night", "core/sky/night",
            "Storm", "core/sky/storm"
    );

    @Getter
    static SkyShader instance;
    static final Map<String, RenderPipeline> PIPELINES = new LinkedHashMap<>();
    static GpuBuffer uniformBuffer;
    static ByteBuffer uniformDataBuffer;

    final SelectSetting mode = new SelectSetting("Mode", "Sky shader type")
            .value("Water", "Caustic", "Sunset", "Aurora", "Clouds", "Night", "Storm")
            .selected("Water");

    final SliderSettings speed = new SliderSettings("Speed", "Animation speed")
            .range(0.1f, 5.0f)
            .setValue(1.0f);

    final SliderSettings scale = new SliderSettings("Scale", "Pattern scale")
            .range(1.0f, 20.0f)
            .setValue(5.0f);

    final SliderSettings intensity = new SliderSettings("Intensity", "Glow strength")
            .range(0.001f, 0.05f)
            .setValue(0.01f);

    final SliderSettings alpha = new SliderSettings("Opacity", "Shader opacity")
            .range(0.3f, 1.0f)
            .setValue(1.0f);

    final ColorSetting color = new ColorSetting("Color", "Shader color");

    long startMillis = -1L;

    public SkyShader() {
        super("SkyShader", "Shader sky overlay", ModuleCategory.RENDER);
        instance = this;
        settings(mode, speed, scale, intensity, alpha, color);
    }

    public int getColorRgb() {
        return color.getColorNoAlpha();
    }

    public float getOpacityValue() {
        return alpha.getValue();
    }

    @Override
    public void deactivate() {
        startMillis = -1L;
    }

    @EventHandler
    public void onWorldRender(WorldRenderEvent event) {
        renderSkyShader();
    }

    public void renderSkyShader() {
        if (!isState() || mc.player == null || mc.world == null) {
            return;
        }

        ensurePipeline();
        RenderPipeline pipeline = PIPELINES.getOrDefault(mode.getSelected(), PIPELINES.get("Water"));
        if (pipeline == null || uniformBuffer == null) {
            return;
        }

        if (startMillis < 0L) {
            startMillis = System.currentTimeMillis();
        }

        updateUniformData();
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.writeToBuffer(uniformBuffer.slice(), uniformDataBuffer);

        MinecraftClient client = MinecraftClient.getInstance();
        Framebuffer framebuffer = StreamproofManager.getInstance().isCapturing()
                ? StreamproofManager.getInstance().getMainFramebuffer()
                : client.getFramebuffer();
        if (framebuffer == null) {
            return;
        }

        try (RenderPass pass = encoder.createRenderPass(
                () -> "ezdlc:sky_shader",
                framebuffer.getColorAttachmentView(),
                OptionalInt.empty(),
                framebuffer.getDepthAttachmentView(),
                OptionalDouble.empty())) {
            pass.setPipeline(pipeline);
            pass.setUniform("SkyData", uniformBuffer);
            pass.draw(0, 6);
        }
    }

    private void updateUniformData() {
        float time = (System.currentTimeMillis() - startMillis) / 1000.0f;
        float fw = mc.getWindow().getFramebufferWidth();
        float fh = mc.getWindow().getFramebufferHeight();
        int shaderColor = color.getColorNoAlpha();

        float cr = ((shaderColor >> 16) & 0xFF) / 255f;
        float cg = ((shaderColor >> 8) & 0xFF) / 255f;
        float cb = (shaderColor & 0xFF) / 255f;

        net.minecraft.client.render.Camera camera = mc.gameRenderer.getCamera();
        float yawRad = (float) Math.toRadians(-camera.getYaw());
        float pitchRad = (float) Math.toRadians(camera.getPitch());
        float fov = (float) mc.options.getFov().getValue().intValue();

        uniformDataBuffer.clear();
        uniformDataBuffer.putFloat(fw).putFloat(fh).putFloat(time).putFloat(fov);
        uniformDataBuffer.putFloat(cr).putFloat(cg).putFloat(cb).putFloat(alpha.getValue());
        uniformDataBuffer.putFloat(speed.getValue()).putFloat(scale.getValue()).putFloat(intensity.getValue()).putFloat(0f);
        uniformDataBuffer.putFloat(yawRad).putFloat(pitchRad).putFloat(0f).putFloat(0f);
        uniformDataBuffer.flip();
    }

    private static void ensurePipeline() {
        if (PIPELINES.size() == MODE_SHADERS.size() && uniformBuffer != null && uniformDataBuffer != null) {
            return;
        }

        for (Map.Entry<String, String> entry : MODE_SHADERS.entrySet()) {
            PIPELINES.computeIfAbsent(
                    entry.getKey(),
                    key -> createPipeline(key.toLowerCase(), Identifier.of("ezdlc", entry.getValue()))
            );
        }
        if (uniformBuffer == null) {
            uniformBuffer = RenderSystem.getDevice().createBuffer(
                    () -> "ezdlc:sky_shader_uniform",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                    SKY_UNIFORM_SIZE);
        }
        if (uniformDataBuffer == null) {
            uniformDataBuffer = MemoryUtil.memAlloc(SKY_UNIFORM_SIZE);
        }
    }

    private static RenderPipeline createPipeline(String name, Identifier fragmentShader) {
        return RenderPipeline.builder()
                .withLocation(Identifier.of("ezdlc", "pipeline/sky_shader_" + name))
                .withVertexShader(Identifier.of("ezdlc", "core/sky/sky"))
                .withFragmentShader(fragmentShader)
                .withVertexFormat(VertexFormat.builder().build(), VertexFormat.DrawMode.TRIANGLES)
                .withUniform("SkyData", UniformType.UNIFORM_BUFFER)
                .withBlend(BlendFunction.TRANSLUCENT)
                .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                .withDepthWrite(false)
                .withCull(false)
                .build();
    }
}