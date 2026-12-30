package ezdlc.util.render.clientpipeline;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.platform.DestFactor;
import com.mojang.blaze3d.platform.SourceFactor;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.OutputTarget;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;

import java.util.function.Function;

import static net.minecraft.client.gl.RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET;

public class ClientPipelines {
    private static final BlendFunction ADDITIVE_PRESERVE_ALPHA = new BlendFunction(
            SourceFactor.SRC_ALPHA, DestFactor.ONE,
            SourceFactor.ZERO, DestFactor.ONE
    );

    public static final RenderPipeline CHAMS_BEHIND_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POSITION_COLOR_SNIPPET)
                    .withLocation(Identifier.of("ezdlc", "chams_behind"))
                    .withVertexFormat(VertexFormats.POSITION_COLOR, VertexFormat.DrawMode.QUADS)
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.GREATER_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .build()
    );

    public static final RenderLayer CHAMS_BEHIND = RenderLayer.of(
            "chams_behind",
            RenderSetup.builder(CHAMS_BEHIND_PIPELINE)
                    .translucent()
                    .expectedBufferSize(8192)
                    .build()
    );

    public static final RenderPipeline CHAMS_TEXTURED_BEHIND_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("ezdlc", "chams_textured_behind"))
                    .withVertexShader("core/position_tex_color")
                    .withFragmentShader("core/position_tex_color")
                    .withSampler("Sampler0")
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .withDepthTestFunction(DepthTestFunction.GREATER_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .build()
    );

    public static final Function<Identifier, RenderLayer> CHAMS_TEXTURED_BEHIND =
            Util.memoize(texture -> {
                RenderSetup setup = RenderSetup.builder(CHAMS_TEXTURED_BEHIND_PIPELINE)
                        .texture("Sampler0", texture)
                        .translucent()
                        .expectedBufferSize(8192)
                        .build();
                return RenderLayer.of("chams_textured_behind", setup);
            });

    public static final RenderPipeline CHAMS_FLAT_DEPTH_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POSITION_COLOR_SNIPPET)
                    .withLocation(Identifier.of("ezdlc", "chams_flat_depth"))
                    .withVertexFormat(VertexFormats.POSITION_COLOR, VertexFormat.DrawMode.QUADS)
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .build()
    );

    public static final RenderLayer CHAMS_FLAT_DEPTH = RenderLayer.of(
            "chams_flat_depth",
            RenderSetup.builder(CHAMS_FLAT_DEPTH_PIPELINE)
                    .translucent()
                    .expectedBufferSize(8192)
                    .build()
    );

    public static final RenderPipeline CHAMS_FLAT_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POSITION_COLOR_SNIPPET)
                    .withLocation(Identifier.of("ezdlc", "chams_flat"))
                    .withVertexFormat(VertexFormats.POSITION_COLOR, VertexFormat.DrawMode.QUADS)
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .build()
    );

    public static final RenderLayer CHAMS_FLAT = RenderLayer.of(
            "chams_flat",
            RenderSetup.builder(CHAMS_FLAT_PIPELINE)
                    .translucent()
                    .expectedBufferSize(8192)
                    .build()
    );

    // textured depth
    public static final RenderPipeline CHAMS_TEXTURED_DEPTH_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("ezdlc", "chams_textured_depth"))
                    .withVertexShader("core/position_tex_color")
                    .withFragmentShader("core/position_tex_color")
                    .withSampler("Sampler0")
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .build()
    );

    public static final Function<Identifier, RenderLayer> CHAMS_TEXTURED_DEPTH =
            Util.memoize(texture -> {
                RenderSetup setup = RenderSetup.builder(CHAMS_TEXTURED_DEPTH_PIPELINE)
                        .texture("Sampler0", texture)
                        .translucent()
                        .expectedBufferSize(8192)
                        .build();
                return RenderLayer.of("chams_textured_depth", setup);
            });


    // textured not depth
    public static final RenderPipeline CHAMS_TEXTURED_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("ezdlc", "chams_textured"))
                    .withVertexShader("core/position_tex_color")
                    .withFragmentShader("core/position_tex_color")
                    .withSampler("Sampler0")
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .build()
    );

    public static final Function<Identifier, RenderLayer> CHAMS_TEXTURED =
            Util.memoize(texture -> {
                RenderSetup setup = RenderSetup.builder(CHAMS_TEXTURED_PIPELINE)
                        .texture("Sampler0", texture)
                        .translucent()
                        .expectedBufferSize(8192)
                        .build();
                return RenderLayer.of("chams_textured", setup);
            });

    public static final RenderPipeline STREAMPROOF_OUTLINE_BLIT_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder()
                    .withLocation(Identifier.of("ezdlc", "pipeline/streamproof_outline_blit"))
                    .withVertexShader(Identifier.of("minecraft", "core/screenquad"))
                    .withFragmentShader(Identifier.of("minecraft", "core/blit_screen"))
                    .withSampler("InSampler")
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .build()
    );

    public static final RenderPipeline STREAMPROOF_COMPOSITE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder()
                    .withLocation(Identifier.of("ezdlc", "pipeline/streamproof_composite"))
                    .withVertexShader(Identifier.of("minecraft", "core/screenquad"))
                    .withFragmentShader(Identifier.of("minecraft", "core/blit_screen"))
                    .withSampler("InSampler")
                    .withBlend(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .build()
    );

    public enum ChamsDepthMode {
        NO_DEPTH,
        DEPTH,
        BEHIND
    }

    public static final RenderPipeline CHAMS_ADDITIVE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("ezdlc", "chams_additive"))
                    .withVertexShader(Identifier.of("ezdlc", "core/chams"))
                    .withFragmentShader(Identifier.of("ezdlc", "core/chams_additive"))
                    .withSampler("Sampler0")
                    .withBlend(ADDITIVE_PRESERVE_ALPHA)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .build()
    );

    public static final Function<Identifier, RenderLayer> CHAMS_ADDITIVE =
            Util.memoize(texture -> {
                RenderSetup setup = RenderSetup.builder(CHAMS_ADDITIVE_PIPELINE)
                        .texture("Sampler0", texture)
                        .translucent()
                        .expectedBufferSize(8192)
                        .build();
                return RenderLayer.of("chams_additive", setup);
            });

    public static final RenderPipeline CHAMS_ADDITIVE_DEPTH_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("ezdlc", "chams_additive_depth"))
                    .withVertexShader(Identifier.of("ezdlc", "core/chams"))
                    .withFragmentShader(Identifier.of("ezdlc", "core/chams_additive"))
                    .withSampler("Sampler0")
                    .withBlend(ADDITIVE_PRESERVE_ALPHA)
                    .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .build()
    );

    public static final Function<Identifier, RenderLayer> CHAMS_ADDITIVE_DEPTH =
            Util.memoize(texture -> {
                RenderSetup setup = RenderSetup.builder(CHAMS_ADDITIVE_DEPTH_PIPELINE)
                        .texture("Sampler0", texture)
                        .translucent()
                        .expectedBufferSize(8192)
                        .build();
                return RenderLayer.of("chams_additive_depth", setup);
            });

    public static final RenderPipeline CHAMS_ADDITIVE_BEHIND_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("ezdlc", "chams_additive_behind"))
                    .withVertexShader(Identifier.of("ezdlc", "core/chams"))
                    .withFragmentShader(Identifier.of("ezdlc", "core/chams_additive"))
                    .withSampler("Sampler0")
                    .withBlend(ADDITIVE_PRESERVE_ALPHA)
                    .withDepthTestFunction(DepthTestFunction.GREATER_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .build()
    );

    public static final Function<Identifier, RenderLayer> CHAMS_ADDITIVE_BEHIND =
            Util.memoize(texture -> {
                RenderSetup setup = RenderSetup.builder(CHAMS_ADDITIVE_BEHIND_PIPELINE)
                        .texture("Sampler0", texture)
                        .translucent()
                        .expectedBufferSize(8192)
                        .build();
                return RenderLayer.of("chams_additive_behind", setup);
            });

    public static final RenderPipeline CHAMS_METALLIC_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("ezdlc", "chams_metallic"))
                    .withVertexShader(Identifier.of("ezdlc", "core/chams"))
                    .withFragmentShader(Identifier.of("ezdlc", "core/chams_metallic"))
                    .withSampler("Sampler0")
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .build()
    );

    public static final Function<Identifier, RenderLayer> CHAMS_METALLIC =
            Util.memoize(texture -> {
                RenderSetup setup = RenderSetup.builder(CHAMS_METALLIC_PIPELINE)
                        .texture("Sampler0", texture)
                        .translucent()
                        .expectedBufferSize(8192)
                        .build();
                return RenderLayer.of("chams_metallic", setup);
            });

    public static final RenderPipeline CHAMS_METALLIC_DEPTH_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("ezdlc", "chams_metallic_depth"))
                    .withVertexShader(Identifier.of("ezdlc", "core/chams"))
                    .withFragmentShader(Identifier.of("ezdlc", "core/chams_metallic"))
                    .withSampler("Sampler0")
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .build()
    );

    public static final Function<Identifier, RenderLayer> CHAMS_METALLIC_DEPTH =
            Util.memoize(texture -> {
                RenderSetup setup = RenderSetup.builder(CHAMS_METALLIC_DEPTH_PIPELINE)
                        .texture("Sampler0", texture)
                        .translucent()
                        .expectedBufferSize(8192)
                        .build();
                return RenderLayer.of("chams_metallic_depth", setup);
            });

    public static final RenderPipeline CHAMS_METALLIC_BEHIND_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("ezdlc", "chams_metallic_behind"))
                    .withVertexShader(Identifier.of("ezdlc", "core/chams"))
                    .withFragmentShader(Identifier.of("ezdlc", "core/chams_metallic"))
                    .withSampler("Sampler0")
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .withDepthTestFunction(DepthTestFunction.GREATER_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .build()
    );

    public static final Function<Identifier, RenderLayer> CHAMS_METALLIC_BEHIND =
            Util.memoize(texture -> {
                RenderSetup setup = RenderSetup.builder(CHAMS_METALLIC_BEHIND_PIPELINE)
                        .texture("Sampler0", texture)
                        .translucent()
                        .expectedBufferSize(8192)
                        .build();
                return RenderLayer.of("chams_metallic_behind", setup);
            });

    public static final RenderPipeline CHAMS_MATERIAL_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("ezdlc", "chams_material"))
                    .withVertexShader(Identifier.of("ezdlc", "core/chams"))
                    .withFragmentShader(Identifier.of("ezdlc", "core/chams_material"))
                    .withSampler("Sampler0")
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .build()
    );

    public static final Function<Identifier, RenderLayer> CHAMS_MATERIAL =
            Util.memoize(texture -> {
                RenderSetup setup = RenderSetup.builder(CHAMS_MATERIAL_PIPELINE)
                        .texture("Sampler0", texture)
                        .translucent()
                        .expectedBufferSize(8192)
                        .build();
                return RenderLayer.of("chams_material", setup);
            });

    public static final RenderPipeline CHAMS_MATERIAL_DEPTH_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("ezdlc", "chams_material_depth"))
                    .withVertexShader(Identifier.of("ezdlc", "core/chams"))
                    .withFragmentShader(Identifier.of("ezdlc", "core/chams_material"))
                    .withSampler("Sampler0")
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .build()
    );

    public static final Function<Identifier, RenderLayer> CHAMS_MATERIAL_DEPTH =
            Util.memoize(texture -> {
                RenderSetup setup = RenderSetup.builder(CHAMS_MATERIAL_DEPTH_PIPELINE)
                        .texture("Sampler0", texture)
                        .translucent()
                        .expectedBufferSize(8192)
                        .build();
                return RenderLayer.of("chams_material_depth", setup);
            });

    public static final RenderPipeline CHAMS_MATERIAL_BEHIND_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("ezdlc", "chams_material_behind"))
                    .withVertexShader(Identifier.of("ezdlc", "core/chams"))
                    .withFragmentShader(Identifier.of("ezdlc", "core/chams_material"))
                    .withSampler("Sampler0")
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .withDepthTestFunction(DepthTestFunction.GREATER_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .build()
    );

    public static final Function<Identifier, RenderLayer> CHAMS_MATERIAL_BEHIND =
            Util.memoize(texture -> {
                RenderSetup setup = RenderSetup.builder(CHAMS_MATERIAL_BEHIND_PIPELINE)
                        .texture("Sampler0", texture)
                        .translucent()
                        .expectedBufferSize(8192)
                        .build();
                return RenderLayer.of("chams_material_behind", setup);
            });

    public static RenderLayer getChamsLayer(String mode, ChamsDepthMode depthMode, Identifier textureId) {
        if ("Textured".equalsIgnoreCase(mode)) {
            return switch (depthMode) {
                case NO_DEPTH -> CHAMS_TEXTURED.apply(textureId);
                case DEPTH -> CHAMS_TEXTURED_DEPTH.apply(textureId);
                case BEHIND -> CHAMS_TEXTURED_BEHIND.apply(textureId);
            };
        }
        if ("Additive".equalsIgnoreCase(mode)) {
            return switch (depthMode) {
                case NO_DEPTH -> CHAMS_ADDITIVE.apply(textureId);
                case DEPTH -> CHAMS_ADDITIVE_DEPTH.apply(textureId);
                case BEHIND -> CHAMS_ADDITIVE_BEHIND.apply(textureId);
            };
        }
        if ("Metallic".equalsIgnoreCase(mode)) {
            return switch (depthMode) {
                case NO_DEPTH -> CHAMS_METALLIC.apply(textureId);
                case DEPTH -> CHAMS_METALLIC_DEPTH.apply(textureId);
                case BEHIND -> CHAMS_METALLIC_BEHIND.apply(textureId);
            };
        }
        if ("Material".equalsIgnoreCase(mode)) {
            return switch (depthMode) {
                case NO_DEPTH -> CHAMS_MATERIAL.apply(textureId);
                case DEPTH -> CHAMS_MATERIAL_DEPTH.apply(textureId);
                case BEHIND -> CHAMS_MATERIAL_BEHIND.apply(textureId);
            };
        }
        return switch (depthMode) {
            case NO_DEPTH -> CHAMS_FLAT;
            case DEPTH -> CHAMS_FLAT_DEPTH;
            case BEHIND -> CHAMS_BEHIND;
        };
    }

    public static final RenderPipeline ROMB_ESP_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation("pipeline/wtex")
                    .withVertexShader("core/position_tex_color")
                    .withFragmentShader("core/position_tex_color")
                    .withSampler("Sampler0")
                    .withBlend(ADDITIVE_PRESERVE_ALPHA)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withCull(false)
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .build()
    );

    public static final Function<Identifier, RenderLayer> ROMB_ESP =
            Util.memoize(texture -> {
                RenderSetup setup = RenderSetup.builder(ROMB_ESP_PIPELINE)
                        .texture("Sampler0", texture)
                        .translucent()
                        .expectedBufferSize(1536)
                        .build();
                return RenderLayer.of("wtex", setup);
            });

    public static final RenderPipeline GHOSTS_ESP_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation("pipeline/wtex")
                    .withVertexShader("core/position_tex_color")
                    .withFragmentShader("core/position_tex_color")
                    .withSampler("Sampler0")
                    .withBlend(ADDITIVE_PRESERVE_ALPHA)
                    .withDepthTestFunction(DepthTestFunction.LESS_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .build()
    );

    public static final Function<Identifier, RenderLayer> GHOSTS_ESP =
            Util.memoize(texture -> {
                RenderSetup setup = RenderSetup.builder(GHOSTS_ESP_PIPELINE)
                        .texture("Sampler0", texture)
                        .translucent()
                        .expectedBufferSize(1536)
                        .build();
                return RenderLayer.of("wtex", setup);
            });

    public static final RenderPipeline CHAIN_ESP_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation("pipeline/wtex")
                    .withVertexShader("core/position_tex_color")
                    .withFragmentShader("core/position_tex_color")
                    .withSampler("Sampler0")
                    .withBlend(ADDITIVE_PRESERVE_ALPHA)
                    .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .build()
    );

    public static final Function<Identifier, RenderLayer> CHAIN_ESP =
            Util.memoize(texture -> {
                RenderSetup setup = RenderSetup.builder(CHAIN_ESP_PIPELINE)
                        .texture("Sampler0", texture)
                        .translucent()
                        .expectedBufferSize(1536)
                        .build();
                return RenderLayer.of("wtex", setup);
            });

    public static final RenderPipeline CRYSTAL_FILLED_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation("pipeline/crystal_filled")
                    .withVertexShader("core/position_color")
                    .withFragmentShader("core/position_color")
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .withVertexFormat(VertexFormats.POSITION_COLOR, VertexFormat.DrawMode.QUADS)
                    .build()
    );

    public static final RenderLayer CRYSTAL_FILLED = RenderLayer.of(
            "crystal_filled",
            RenderSetup.builder(CRYSTAL_FILLED_PIPELINE)
                    .translucent()
                    .expectedBufferSize(8192)
                    .build()
    );

    public static final RenderPipeline CRYSTAL_GLOW_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation("pipeline/crystal_glow")
                    .withVertexShader("core/position_color")
                    .withFragmentShader("core/position_color")
                    .withBlend(ADDITIVE_PRESERVE_ALPHA)
                    .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .withVertexFormat(VertexFormats.POSITION_COLOR, VertexFormat.DrawMode.QUADS)
                    .build()
    );

    public static final RenderLayer CRYSTAL_GLOW = RenderLayer.of(
            "crystal_glow",
            RenderSetup.builder(CRYSTAL_GLOW_PIPELINE)
                    .translucent()
                    .expectedBufferSize(4096)
                    .build()
    );

    public static final RenderPipeline BLOOM_ESP_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation("pipeline/bloom_esp")
                    .withVertexShader("core/position_tex_color")
                    .withFragmentShader("core/position_tex_color")
                    .withSampler("Sampler0")
                    .withBlend(ADDITIVE_PRESERVE_ALPHA)
                    .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .build()
    );

    public static final Function<Identifier, RenderLayer> BLOOM_ESP =
            Util.memoize(texture -> {
                RenderSetup setup = RenderSetup.builder(BLOOM_ESP_PIPELINE)
                        .texture("Sampler0", texture)
                        .translucent()
                        .expectedBufferSize(2048)
                        .build();
                return RenderLayer.of("bloom_esp", setup);
            });

    public static final RenderPipeline BLOOM_ESP_NO_DEPTH_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation("pipeline/bloom_esp_no_depth")
                    .withVertexShader("core/position_tex_color")
                    .withFragmentShader("core/position_tex_color")
                    .withSampler("Sampler0")
                    .withBlend(ADDITIVE_PRESERVE_ALPHA)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .build()
    );

    public static final Function<Identifier, RenderLayer> BLOOM_ESP_NO_DEPTH =
            Util.memoize(texture -> {
                RenderSetup setup = RenderSetup.builder(BLOOM_ESP_NO_DEPTH_PIPELINE)
                        .texture("Sampler0", texture)
                        .translucent()
                        .expectedBufferSize(2048)
                        .build();
                return RenderLayer.of("bloom_esp_no_depth", setup);
            });

    public static final RenderPipeline CHINA_HAT_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation("pipeline/china_hat")
                    .withVertexShader("core/position_color")
                    .withFragmentShader("core/position_color")
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(true)
                    .withCull(false)
                    .withVertexFormat(VertexFormats.POSITION_COLOR, VertexFormat.DrawMode.TRIANGLE_FAN)
                    .build()
    );

    public static final RenderLayer CHINA_HAT = RenderLayer.of(
            "china_hat",
            RenderSetup.builder(CHINA_HAT_PIPELINE)
                    .translucent()
                    .expectedBufferSize(8192)
                    .build()
    );

    public static final RenderPipeline CHINA_HAT_OUTLINE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation("pipeline/china_hat_outline")
                    .withVertexShader("core/position_color")
                    .withFragmentShader("core/position_color")
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(true)
                    .withCull(false)
                    .withVertexFormat(VertexFormats.POSITION_COLOR, VertexFormat.DrawMode.DEBUG_LINE_STRIP)
                    .build()
    );

    public static final RenderLayer CHINA_HAT_OUTLINE = RenderLayer.of(
            "china_hat_outline",
            RenderSetup.builder(CHINA_HAT_OUTLINE_PIPELINE)
                    .translucent()
                    .expectedBufferSize(4096)
                    .build()
    );

    public static final RenderPipeline WORLD_PARTICLES_COLOR_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POSITION_COLOR_SNIPPET)
                    .withLocation(Identifier.of("ezdlc", "world_particles_color"))
                    .withVertexFormat(VertexFormats.POSITION_COLOR, VertexFormat.DrawMode.QUADS)
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(ADDITIVE_PRESERVE_ALPHA)
                    .build()
    );

    public static final RenderLayer WORLD_PARTICLES_QUADS = RenderLayer.of(
            "world_particles_cube",
            RenderSetup.builder(WORLD_PARTICLES_COLOR_PIPELINE)
                    .translucent()
                    .expectedBufferSize(2048)
                    .build()
    );

    public static final RenderPipeline WORLD_PARTICLES_LINES_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POSITION_COLOR_SNIPPET)
                    .withLocation(Identifier.of("ezdlc", "world_particles_lines"))
                    .withVertexFormat(VertexFormats.POSITION_COLOR, VertexFormat.DrawMode.DEBUG_LINES)
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(ADDITIVE_PRESERVE_ALPHA)
                    .build()
    );

    public static final RenderLayer WORLD_PARTICLES_LINES = RenderLayer.of(
            "world_particles_lines",
            RenderSetup.builder(WORLD_PARTICLES_LINES_PIPELINE)
                    .translucent()
                    .expectedBufferSize(2048)
                    .build()
    );

    public static final RenderPipeline WORLD_PARTICLES_GLOW_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POSITION_TEX_COLOR_SNIPPET)
                    .withLocation(Identifier.of("ezdlc", "world_particles_glow"))
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(ADDITIVE_PRESERVE_ALPHA)
                    .withSampler("Sampler0")
                    .build()
    );

    public static final Function<Identifier, RenderLayer> WORLD_PARTICLES_GLOW =
            Util.memoize(texture -> {
                RenderSetup setup = RenderSetup.builder(WORLD_PARTICLES_GLOW_PIPELINE)
                        .texture("Sampler0", texture)
                        .translucent()
                        .expectedBufferSize(2048)
                        .build();
                return RenderLayer.of("world_particles_glow", setup);
            });

    public static final RenderPipeline WORLD_PARTICLES_GLOW_NO_DEPTH_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POSITION_TEX_COLOR_SNIPPET)
                    .withLocation(Identifier.of("ezdlc", "world_particles_glow_no_depth"))
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(ADDITIVE_PRESERVE_ALPHA)
                    .withSampler("Sampler0")
                    .build()
    );

    public static final Function<Identifier, RenderLayer> WORLD_PARTICLES_GLOW_NO_DEPTH =
            Util.memoize(texture -> {
                RenderSetup setup = RenderSetup.builder(WORLD_PARTICLES_GLOW_NO_DEPTH_PIPELINE)
                        .texture("Sampler0", texture)
                        .translucent()
                        .expectedBufferSize(2048)
                        .build();
                return RenderLayer.of("world_particles_glow_no_depth", setup);
            });

    public static final RenderPipeline GUI_ARROW_BLEND_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation("pipeline/gui_arrow_blend")
                    .withVertexShader("core/position_tex_color")
                    .withFragmentShader("core/position_tex_color")
                    .withSampler("Sampler0")
                    .withBlend(ADDITIVE_PRESERVE_ALPHA)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withCull(false)
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .build()
    );

    public static final Function<Identifier, RenderLayer> GUI_ARROW_BLEND =
            Util.memoize(texture -> {
                RenderSetup setup = RenderSetup.builder(GUI_ARROW_BLEND_PIPELINE)
                        .texture("Sampler0", texture)
                        .translucent()
                        .expectedBufferSize(256)
                        .build();
                return RenderLayer.of("gui_arrow_blend", setup);
            });

    public static final RenderPipeline ESP_NO_DEPTH_LINES_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POSITION_COLOR_SNIPPET)
                    .withLocation(Identifier.of("ezdlc", "esp_no_depth_lines"))
                    .withVertexFormat(VertexFormats.POSITION_COLOR, VertexFormat.DrawMode.DEBUG_LINES)
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .build()
    );

    public static final RenderLayer ESP_NO_DEPTH_LINES = RenderLayer.of(
            "esp_no_depth_lines",
            RenderSetup.builder(ESP_NO_DEPTH_LINES_PIPELINE)
                    .translucent()
                    .expectedBufferSize(65536)
                    .build()
    );

    public static final RenderPipeline ESP_NO_DEPTH_QUADS_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POSITION_COLOR_SNIPPET)
                    .withLocation(Identifier.of("ezdlc", "esp_no_depth_quads"))
                    .withVertexFormat(VertexFormats.POSITION_COLOR, VertexFormat.DrawMode.QUADS)
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .build()
    );

    public static final RenderLayer ESP_NO_DEPTH_QUADS = RenderLayer.of(
            "esp_no_depth_quads",
            RenderSetup.builder(ESP_NO_DEPTH_QUADS_PIPELINE)
                    .translucent()
                    .expectedBufferSize(65536)
                    .build()
    );

    public static final RenderPipeline OUTLINE_DEPTH_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("ezdlc", "outline_depth"))
                    .withVertexShader("core/rendertype_outline")
                    .withFragmentShader("core/rendertype_outline")
                    .withSampler("Sampler0")
                    .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .build()
    );

    public static final Function<Identifier, RenderLayer> OUTLINE_DEPTH =
            Util.memoize(texture -> {
                RenderSetup setup = RenderSetup.builder(OUTLINE_DEPTH_PIPELINE)
                        .texture("Sampler0", texture)
                        .outputTarget(OutputTarget.OUTLINE_TARGET)
                        .outlineMode(RenderSetup.OutlineMode.IS_OUTLINE)
                        .build();
                return RenderLayer.of("outline_depth", setup);
            });

    public static final RenderPipeline OUTLINE_BEHIND_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("ezdlc", "outline_behind"))
                    .withVertexShader("core/rendertype_outline")
                    .withFragmentShader("core/rendertype_outline")
                    .withSampler("Sampler0")
                    .withDepthTestFunction(DepthTestFunction.GREATER_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .build()
    );

    public static final Function<Identifier, RenderLayer> OUTLINE_BEHIND =
            Util.memoize(texture -> {
                RenderSetup setup = RenderSetup.builder(OUTLINE_BEHIND_PIPELINE)
                        .texture("Sampler0", texture)
                        .outputTarget(OutputTarget.OUTLINE_TARGET)
                        .outlineMode(RenderSetup.OutlineMode.IS_OUTLINE)
                        .build();
                return RenderLayer.of("outline_behind", setup);
            });

    public static final RenderPipeline OUTLINE_FLAT_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("ezdlc", "outline_flat"))
                    .withVertexShader("core/rendertype_outline")
                    .withFragmentShader("core/rendertype_outline")
                    .withSampler("Sampler0")
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .build()
    );

    public static final Function<Identifier, RenderLayer> OUTLINE_FLAT =
            Util.memoize(texture -> {
                RenderSetup setup = RenderSetup.builder(OUTLINE_FLAT_PIPELINE)
                        .texture("Sampler0", texture)
                        .outputTarget(OutputTarget.OUTLINE_TARGET)
                        .outlineMode(RenderSetup.OutlineMode.IS_OUTLINE)
                        .build();
                return RenderLayer.of("outline_flat", setup);
            });

    public static final RenderPipeline SHADER_HANDS_3D_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("ezdlc", "shader_hands_3d"))
                    .withVertexShader(Identifier.of("ezdlc", "core/shader_hands_3d"))
                    .withFragmentShader(Identifier.of("ezdlc", "core/shader_hands_3d"))
                    .withSampler("Sampler0")
                    .withSampler("Sampler1")
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(true)
                    .withCull(false)
                    .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS)
                    .build()
    );

    public static final Function<Identifier, RenderLayer> SHADER_HANDS_3D =
            Util.memoize(texture -> {
                RenderSetup setup = RenderSetup.builder(SHADER_HANDS_3D_PIPELINE)
                        .texture("Sampler0", texture)
                        .texture("Sampler1", ezdlc.util.render.shader.ShaderHands3DData.DATA_TEXTURE_ID)
                        .expectedBufferSize(8192)
                        .build();
                return RenderLayer.of("shader_hands_3d", setup);
            });
}