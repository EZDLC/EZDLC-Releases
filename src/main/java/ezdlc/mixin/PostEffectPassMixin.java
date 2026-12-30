package ezdlc.mixin;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderSystem;
import ezdlc.modules.impl.render.ESP;
import net.minecraft.client.gl.PostEffectPass;
import net.minecraft.client.render.FrameGraphBuilder;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashMap;
import java.util.Map;

@Mixin(PostEffectPass.class)
public class PostEffectPassMixin {

    @Shadow
    @Final
    @Mutable
    private Map<String, GpuBuffer> uniformBuffers;

    @Shadow
    @Final
    private String id;

    @Shadow
    @Final
    private Identifier outputTargetId;

    @Unique
    private static final ByteBuffer BUFFER = ByteBuffer.allocateDirect(16).order(ByteOrder.nativeOrder());

    @Unique
    private static final ByteBuffer GLOW_STYLE_BUFFER = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder());

    @Unique
    private GpuBuffer customBlurBuffer;

    @Unique
    private GpuBuffer customGlowStyleBuffer;

    @Unique
    private float lastRadius = -1.0f;

    @Inject(method = "render", at = @At("HEAD"))
    private void onRender(FrameGraphBuilder builder, Map<?, ?> targets, GpuBufferSlice dynamicTransforms, CallbackInfo ci) {
        if (id == null || !id.contains("entity_outline")) return;
        if (uniformBuffers == null) return;

        ESP esp = ESP.getInstance();
        boolean espGlowActive = esp != null && esp.isState() && esp.getRender().isSelected("Chams") && esp.getChamsGlow().isValue();

        if (uniformBuffers.containsKey("BlurConfig")) {
            if (outputTargetId == null) return;
            String path = outputTargetId.getPath();

            float blurDirX = path.contains("swap") ? 0.0f : 1.0f;
            float blurDirY = path.contains("swap") ? 1.0f : 0.0f;

            float radius = espGlowActive ? esp.getGlowRadius().getValue() : 5.0f;

            if (customBlurBuffer == null || radius != lastRadius) {
                lastRadius = radius;
                synchronized (BUFFER) {
                    BUFFER.clear();
                    BUFFER.putFloat(blurDirX);
                    BUFFER.putFloat(blurDirY);
                    BUFFER.putFloat(radius);
                    BUFFER.putFloat(0.0f);
                    BUFFER.flip();

                    if (customBlurBuffer == null) {
                        customBlurBuffer = RenderSystem.getDevice().createBuffer(
                                () -> "minecraft:blur_config_writable",
                                GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                                BUFFER
                        );
                        Map<String, GpuBuffer> newMap = new HashMap<>(uniformBuffers);
                        newMap.put("BlurConfig", customBlurBuffer);
                        this.uniformBuffers = newMap;
                    } else {
                        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
                        encoder.writeToBuffer(customBlurBuffer.slice(), BUFFER);
                    }
                }
            }
        } else if (uniformBuffers.containsKey("GlowStyle")) {
            float intensity = espGlowActive ? esp.getGlowIntensity().getValue() : 1.2f;
            float falloff = espGlowActive ? esp.getGlowFalloff().getValue() : 1.15f;
            float rim = espGlowActive ? esp.getGlowRim().getValue() : 1.0f;
            float inner = espGlowActive ? esp.getGlowInner().getValue() : 0.25f;
            float styleIndex = espGlowActive ? resolveStyleIndex(esp.getGlowStyle().getSelected()) : 0.0f;
            float animSpeed = espGlowActive ? esp.getGlowPulseSpeed().getValue() : 1.5f;

            float time = (float) GLFW.glfwGetTime();
            synchronized (GLOW_STYLE_BUFFER) {
                GLOW_STYLE_BUFFER.clear();
                GLOW_STYLE_BUFFER.putFloat(intensity);
                GLOW_STYLE_BUFFER.putFloat(falloff);
                GLOW_STYLE_BUFFER.putFloat(rim);
                GLOW_STYLE_BUFFER.putFloat(inner);
                GLOW_STYLE_BUFFER.putFloat(styleIndex);
                GLOW_STYLE_BUFFER.putFloat(time);
                GLOW_STYLE_BUFFER.putFloat(animSpeed);
                GLOW_STYLE_BUFFER.putFloat(0.0f);
                GLOW_STYLE_BUFFER.flip();

                if (customGlowStyleBuffer == null) {
                    customGlowStyleBuffer = RenderSystem.getDevice().createBuffer(
                            () -> "ezdlc:glow_style_writable",
                            GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                            GLOW_STYLE_BUFFER
                    );
                    Map<String, GpuBuffer> newMap = new HashMap<>(uniformBuffers);
                    newMap.put("GlowStyle", customGlowStyleBuffer);
                    this.uniformBuffers = newMap;
                } else {
                    CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
                    encoder.writeToBuffer(customGlowStyleBuffer.slice(), GLOW_STYLE_BUFFER);
                }
            }
        }
    }

    @Unique
    private static float resolveStyleIndex(String style) {
        if (style == null) return 0.0f;
        return switch (style) {
            case "Neon" -> 1.0f;
            case "Pulse" -> 2.0f;
            case "Chroma" -> 3.0f;
            default -> 0.0f;
        };
    }
}
