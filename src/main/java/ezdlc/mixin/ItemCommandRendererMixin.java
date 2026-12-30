package ezdlc.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import ezdlc.events.api.EventManager;
import ezdlc.events.impl.FireHandsRenderEvent;
import ezdlc.events.impl.ShaderHandsRenderEvent;
import ezdlc.modules.impl.render.FireHands;
import ezdlc.modules.impl.render.GlowHands;
import ezdlc.modules.impl.render.ShaderHands;
import ezdlc.modules.impl.render.ESP;
import ezdlc.util.render.ChamsData;
import ezdlc.util.render.shader.FireHandsRenderer;
import ezdlc.util.render.shader.FlatColorVertexConsumerProvider;
import ezdlc.util.render.HandsPartDetector;
import ezdlc.util.render.ShaderHandsEntityRenderTracker;
import ezdlc.util.render.ChamsEntityRenderTracker;
import ezdlc.util.render.SmokeGlowRenderTracker;
import ezdlc.util.render.clientpipeline.ClientPipelines;
import ezdlc.util.window.StreamproofManager;
import net.minecraft.client.render.OutlineVertexConsumerProvider;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.command.BatchingRenderCommandQueue;
import net.minecraft.client.render.command.ItemCommandRenderer;
import net.minecraft.client.render.command.OrderedRenderCommandQueueImpl;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

@Mixin(ItemCommandRenderer.class)
public class ItemCommandRendererMixin {

    @Shadow
    @Final
    private MatrixStack matrices;

    private record ChamsBatchItem(
            OrderedRenderCommandQueueImpl.ItemCommand command,
            ChamsData chamsData,
            Identifier textureId
    ) {}

    @Unique
    private static final List<ChamsBatchItem> chamsBatch = new ArrayList<>();
    @Unique
    private static final Set<OrderedRenderCommandQueueImpl.ItemCommand> chamsCommands = Collections.newSetFromMap(new IdentityHashMap<>());
    @Unique
    private static final FlatColorVertexConsumerProvider behindProvider = new FlatColorVertexConsumerProvider();
    @Unique
    private static final FlatColorVertexConsumerProvider visibleProvider = new FlatColorVertexConsumerProvider();

    @Unique
    private record PassengerBatchItem(OrderedRenderCommandQueueImpl.ItemCommand command, int mask) {}

    @Unique
    private static final List<PassengerBatchItem> passengerBatch = new ArrayList<>();
    @Unique
    private static final Set<OrderedRenderCommandQueueImpl.ItemCommand> passengerCommands = Collections.newSetFromMap(new IdentityHashMap<>());
    @Unique
    private static boolean allShaderHandsCached = false;
    @Unique
    private static boolean allFireCached = false;
    @Unique
    private static boolean allGlowCached = false;
    @Unique
    private static boolean shaderHandsActiveCached = false;
    @Unique
    private static boolean fireActiveCached = false;
    @Unique
    private static boolean glowActiveCached = false;
    @Unique
    private static boolean streamproofActiveCached = false;
    @Unique
    private static int passengerMaskPresence = 0;
    @Unique
    private static long lastDepthCopyNano = 0;

    @Inject(method = "render", at = @At("HEAD"))
    private void onRenderHead(BatchingRenderCommandQueue queue, VertexConsumerProvider.Immediate vertexConsumers, OutlineVertexConsumerProvider outlineVertexConsumers, CallbackInfo ci) {
        chamsBatch.clear();
        chamsCommands.clear();
        passengerBatch.clear();
        passengerCommands.clear();
        passengerMaskPresence = 0;

        streamproofActiveCached = StreamproofManager.getInstance().isActive();

        ShaderHands shaderHands = ShaderHands.getInstance();
        shaderHandsActiveCached = shaderHands != null && shaderHands.isState();
        allShaderHandsCached = shaderHandsActiveCached && shaderHands.isAllPartsSelected();

        FireHands fireHands = FireHands.getInstance();
        fireActiveCached = fireHands != null && fireHands.isState();
        allFireCached = fireActiveCached && fireHands.isAllPartsSelected();

        GlowHands glowHands = GlowHands.getInstance();
        glowActiveCached = glowHands != null && glowHands.isState();
        allGlowCached = glowActiveCached && glowHands.isAllPartsSelected();
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void onRenderTail(BatchingRenderCommandQueue queue, VertexConsumerProvider.Immediate vertexConsumers, OutlineVertexConsumerProvider outlineVertexConsumers, CallbackInfo ci) {
        if (!chamsBatch.isEmpty() && streamproofActiveCached) {
            StreamproofManager.getInstance().syncDepthFromMain();
        }
        renderPassengerBatches(vertexConsumers, outlineVertexConsumers);
        renderChamsBatch(vertexConsumers, outlineVertexConsumers);
    }

    private void renderChamsBatch(VertexConsumerProvider.Immediate vertexConsumers, OutlineVertexConsumerProvider outlineVertexConsumers) {
        if (chamsBatch.isEmpty()) {
            chamsCommands.clear();
            return;
        }

        ESP esp = ESP.getInstance();
        if (esp == null || !esp.isState()) {
            chamsBatch.clear();
            chamsCommands.clear();
            return;
        }

        boolean isDynamic = esp.getChamsColorMode().isSelected("Dynamic");
        boolean onlyVisible = esp.getOnlyVisible().isValue();
        String chamsModeName = esp.getChamsLayer().getSelected();
        StreamproofManager streamproof = StreamproofManager.getInstance();
        boolean streamproofActive = streamproof.isActive();
        boolean glow = esp.getChamsGlow().isValue() && outlineVertexConsumers != null;

        if (streamproofActive) {
            vertexConsumers.draw();
            streamproof.beginCapture();
        }
        try {

        if (isDynamic) {
            if (!onlyVisible) {
                for (ChamsBatchItem item : chamsBatch) {
                    boolean sameColor = item.chamsData().notVisibleColor() == item.chamsData().visibleColor();
                    Identifier tex = item.textureId() != null ? item.textureId() : SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE;
                    RenderLayer layer = ClientPipelines.getChamsLayer(
                            chamsModeName,
                            sameColor ? ClientPipelines.ChamsDepthMode.NO_DEPTH : ClientPipelines.ChamsDepthMode.BEHIND,
                            tex
                    );

                    behindProvider.update(vertexConsumers, item.chamsData().notVisibleColor(), item.chamsData().alpha());

                    matrices.push();
                    matrices.peek().copy(item.command().positionMatrix());
                    ItemRenderer.renderItem(
                            item.command().displayContext(),
                            matrices,
                            behindProvider,
                            item.command().lightCoords(),
                            item.command().overlayCoords(),
                            item.command().tintLayers(),
                            item.command().quads(),
                            layer,
                            item.command().glintType()
                    );
                    matrices.pop();
                }
                vertexConsumers.draw();
            }

            for (ChamsBatchItem item : chamsBatch) {
                if (!onlyVisible && item.chamsData().notVisibleColor() == item.chamsData().visibleColor()) {
                    continue;
                }

                Identifier tex = item.textureId() != null ? item.textureId() : SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE;
                RenderLayer visibleLayer = ClientPipelines.getChamsLayer(
                        chamsModeName,
                        ClientPipelines.ChamsDepthMode.DEPTH,
                        tex
                );

                visibleProvider.update(vertexConsumers, item.chamsData().visibleColor(), item.chamsData().alpha());

                matrices.push();
                matrices.peek().copy(item.command().positionMatrix());
                ItemRenderer.renderItem(
                        item.command().displayContext(),
                        matrices,
                        visibleProvider,
                        item.command().lightCoords(),
                        item.command().overlayCoords(),
                        item.command().tintLayers(),
                        item.command().quads(),
                        visibleLayer,
                        item.command().glintType()
                );
                matrices.pop();
            }
            vertexConsumers.draw();
        } else {
            boolean depth = esp.getOnlyVisible().isValue();
            for (ChamsBatchItem item : chamsBatch) {
                Identifier tex = item.textureId() != null ? item.textureId() : SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE;
                RenderLayer chamsLayer = ClientPipelines.getChamsLayer(
                        chamsModeName,
                        depth ? ClientPipelines.ChamsDepthMode.DEPTH : ClientPipelines.ChamsDepthMode.NO_DEPTH,
                        tex
                );

                visibleProvider.update(vertexConsumers, item.chamsData().visibleColor(), item.chamsData().alpha());

                matrices.push();
                matrices.peek().copy(item.command().positionMatrix());
                ItemRenderer.renderItem(
                        item.command().displayContext(),
                        matrices,
                        visibleProvider,
                        item.command().lightCoords(),
                        item.command().overlayCoords(),
                        item.command().tintLayers(),
                        item.command().quads(),
                        chamsLayer,
                        item.command().glintType()
                );
                matrices.pop();
            }
            vertexConsumers.draw();
        }

        if (glow) {
            boolean needsDepth = onlyVisible;
            if (!needsDepth) {
                for (ChamsBatchItem item : chamsBatch) {
                    if (item.chamsData().glowNotVisibleColor() != item.chamsData().glowVisibleColor()) {
                        needsDepth = true;
                        break;
                    }
                }
            }

            if (needsDepth) {
                MinecraftClient client = MinecraftClient.getInstance();
                if (client.worldRenderer != null && client.getFramebuffer() != null) {
                    Framebuffer outlineFb = client.worldRenderer.getEntityOutlinesFramebuffer();
                    if (outlineFb != null && outlineFb.getDepthAttachment() != null && client.getFramebuffer().getDepthAttachment() != null) {
                        long now = System.nanoTime();
                        if (now - lastDepthCopyNano > 2_000_000L) {
                            outlineFb.copyDepthFrom(client.getFramebuffer());
                            lastDepthCopyNano = now;
                        }
                    }
                }
            }

            if (onlyVisible) {
                for (ChamsBatchItem item : chamsBatch) {
                    int visGlow = item.chamsData().glowVisibleColor();
                    if (visGlow == 0) continue;

                    Identifier tex = item.textureId() != null
                            ? item.textureId()
                            : SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE;

                    RenderLayer outlineDepthLayer = ClientPipelines.OUTLINE_DEPTH.apply(tex);

                    outlineVertexConsumers.setColor(visGlow);

                    matrices.push();
                    matrices.peek().copy(item.command().positionMatrix());
                    ItemRenderer.renderItem(
                            item.command().displayContext(),
                            matrices,
                            outlineVertexConsumers,
                            item.command().lightCoords(),
                            item.command().overlayCoords(),
                            item.command().tintLayers(),
                            item.command().quads(),
                            outlineDepthLayer,
                            ItemRenderState.Glint.NONE
                    );
                    matrices.pop();
                }
                outlineVertexConsumers.draw();
            } else {
                for (ChamsBatchItem item : chamsBatch) {
                    int notVisGlow = item.chamsData().glowNotVisibleColor();
                    int visGlow = item.chamsData().glowVisibleColor();
                    if (notVisGlow == 0 && visGlow == 0) continue;

                    Identifier tex = item.textureId() != null
                            ? item.textureId()
                            : SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE;

                    int colorToDraw = notVisGlow != 0 ? notVisGlow : visGlow;
                    RenderLayer outlineFlatLayer = ClientPipelines.OUTLINE_FLAT.apply(tex);

                    outlineVertexConsumers.setColor(colorToDraw);

                    matrices.push();
                    matrices.peek().copy(item.command().positionMatrix());
                    ItemRenderer.renderItem(
                            item.command().displayContext(),
                            matrices,
                            outlineVertexConsumers,
                            item.command().lightCoords(),
                            item.command().overlayCoords(),
                            item.command().tintLayers(),
                            item.command().quads(),
                            outlineFlatLayer,
                            ItemRenderState.Glint.NONE
                    );
                    matrices.pop();
                }
                outlineVertexConsumers.draw();

                boolean hasDifferentVisible = false;
                for (ChamsBatchItem item : chamsBatch) {
                    int notVisGlow = item.chamsData().glowNotVisibleColor();
                    int visGlow = item.chamsData().glowVisibleColor();
                    if (visGlow != 0 && visGlow != notVisGlow) {
                        hasDifferentVisible = true;
                        break;
                    }
                }

                if (hasDifferentVisible) {
                    for (ChamsBatchItem item : chamsBatch) {
                        int notVisGlow = item.chamsData().glowNotVisibleColor();
                        int visGlow = item.chamsData().glowVisibleColor();
                        if (visGlow == 0 || visGlow == notVisGlow) continue;

                        Identifier tex = item.textureId() != null
                                ? item.textureId()
                                : SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE;

                        RenderLayer outlineDepthLayer = ClientPipelines.OUTLINE_DEPTH.apply(tex);

                        outlineVertexConsumers.setColor(visGlow);

                        matrices.push();
                        matrices.peek().copy(item.command().positionMatrix());
                        ItemRenderer.renderItem(
                                item.command().displayContext(),
                                matrices,
                                outlineVertexConsumers,
                                item.command().lightCoords(),
                                item.command().overlayCoords(),
                                item.command().tintLayers(),
                                item.command().quads(),
                                outlineDepthLayer,
                                ItemRenderState.Glint.NONE
                        );
                        matrices.pop();
                    }
                    outlineVertexConsumers.draw();
                }
            }
        }
        } finally {
            if (streamproofActive) {
                streamproof.endCapture();
            }
        }

        chamsBatch.clear();
        chamsCommands.clear();
    }

    private void renderPassengerBatches(VertexConsumerProvider.Immediate vertexConsumers, OutlineVertexConsumerProvider outlineVertexConsumers) {
        if (passengerBatch.isEmpty() || passengerMaskPresence == 0) {
            return;
        }

        ShaderHands shaderHands = ShaderHands.getInstance();
        FireHands fireHands = FireHands.getInstance();
        GlowHands glowHands = GlowHands.getInstance();
        boolean use3DShader = shaderHands != null && shaderHands.getShaderModeIndex() != 0;

        for (int mask = 1; mask < 8; mask++) {
            if ((passengerMaskPresence & (1 << mask)) == 0) continue;

            boolean doShader = (mask & 1) != 0;
            boolean doFire = (mask & 2) != 0;
            boolean doGlow = (mask & 4) != 0;

            vertexConsumers.draw();
            if (outlineVertexConsumers != null) {
                outlineVertexConsumers.draw();
            }

            if (doGlow && glowHands != null) {
                glowHands.renderPre();
            }
            if (doShader) {
                if (use3DShader) {
                    ezdlc.util.render.shader.ShaderHands3DData.update(shaderHands);
                } else if (shaderHands != null) {
                    shaderHands.renderPre();
                }
            }
            if (doFire && fireHands != null) {
                fireHands.renderPre();
            }

            for (int i = 0, size = passengerBatch.size(); i < size; i++) {
                PassengerBatchItem item = passengerBatch.get(i);
                if (item.mask() != mask) continue;
                if (doShader && use3DShader) {
                    renderShaderHands3DCommand(item.command(), vertexConsumers, outlineVertexConsumers);
                } else {
                    renderSingleItemCommand(item.command(), vertexConsumers, outlineVertexConsumers);
                }
            }

            vertexConsumers.draw();
            if (outlineVertexConsumers != null) {
                outlineVertexConsumers.draw();
            }

            if (doShader && !use3DShader && shaderHands != null) {
                shaderHands.renderPost();
                ezdlc.util.render.shader.ShaderHandsRenderer.getInstance().setRenderedThisFrame(true);
            }
            if (doFire && fireHands != null) {
                fireHands.renderPost();
                FireHandsRenderer.getInstance().setRenderedThisFrame(true);
            }
            if (doGlow && glowHands != null) {
                glowHands.renderPost();
            }
        }

        passengerBatch.clear();
        passengerCommands.clear();
        passengerMaskPresence = 0;
    }

    private void renderSingleItemCommand(OrderedRenderCommandQueueImpl.ItemCommand cmd, VertexConsumerProvider.Immediate vertexConsumers, OutlineVertexConsumerProvider outlineVertexConsumers) {
        matrices.push();
        matrices.peek().copy(cmd.positionMatrix());
        ItemRenderer.renderItem(
                cmd.displayContext(),
                matrices,
                vertexConsumers,
                cmd.lightCoords(),
                cmd.overlayCoords(),
                cmd.tintLayers(),
                cmd.quads(),
                cmd.renderLayer(),
                cmd.glintType()
        );
        if (cmd.outlineColor() != 0 && outlineVertexConsumers != null) {
            outlineVertexConsumers.setColor(cmd.outlineColor());
            ItemRenderer.renderItem(
                    cmd.displayContext(),
                    matrices,
                    outlineVertexConsumers,
                    cmd.lightCoords(),
                    cmd.overlayCoords(),
                    cmd.tintLayers(),
                    cmd.quads(),
                    cmd.renderLayer(),
                    ItemRenderState.Glint.NONE
            );
        }
        matrices.pop();
    }

    private void renderShaderHands3DCommand(OrderedRenderCommandQueueImpl.ItemCommand cmd, VertexConsumerProvider.Immediate vertexConsumers, OutlineVertexConsumerProvider outlineVertexConsumers) {
        Identifier tex = null;
        if (!cmd.quads().isEmpty()) {
            net.minecraft.client.texture.Sprite sprite = cmd.quads().getFirst().sprite();
            if (sprite != null) {
                tex = sprite.getAtlasId();
            }
        }
        if (tex == null) {
            tex = SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE;
        }
        RenderLayer layer = ClientPipelines.SHADER_HANDS_3D.apply(tex);

        matrices.push();
        matrices.peek().copy(cmd.positionMatrix());
        ItemRenderer.renderItem(
                cmd.displayContext(),
                matrices,
                vertexConsumers,
                cmd.lightCoords(),
                cmd.overlayCoords(),
                cmd.tintLayers(),
                cmd.quads(),
                layer,
                ItemRenderState.Glint.NONE
        );
        if (cmd.outlineColor() != 0 && outlineVertexConsumers != null) {
            outlineVertexConsumers.setColor(cmd.outlineColor());
            ItemRenderer.renderItem(
                    cmd.displayContext(),
                    matrices,
                    outlineVertexConsumers,
                    cmd.lightCoords(),
                    cmd.overlayCoords(),
                    cmd.tintLayers(),
                    cmd.quads(),
                    cmd.renderLayer(),
                    ItemRenderState.Glint.NONE
            );
        }
        matrices.pop();
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/item/ItemRenderer;renderItem(Lnet/minecraft/item/ItemDisplayContext;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;II[ILjava/util/List;Lnet/minecraft/client/render/RenderLayer;Lnet/minecraft/client/render/item/ItemRenderState$Glint;)V", ordinal = 0))
    private void onRenderItem(ItemDisplayContext displayContext, MatrixStack matrices, VertexConsumerProvider vertexConsumers,
                              int light, int overlay, int[] tintLayers, List<BakedQuad> quads,
                              RenderLayer renderLayer, ItemRenderState.Glint glintType, Operation<Void> original,
                              @Local(ordinal = 0) OrderedRenderCommandQueueImpl.ItemCommand itemCommand) {
        if (SmokeGlowRenderTracker.removeCommand(itemCommand)) {
            return;
        }

        ChamsEntityRenderTracker.ItemCommandInfo chamsItemInfo = ChamsEntityRenderTracker.removeItemCommandInfo(itemCommand);

        if (chamsItemInfo != null && chamsItemInfo.entity() != null) {
            chamsCommands.add(itemCommand);
            ChamsData data = chamsItemInfo.chamsData();
            if (data == null) {
                ESP esp = ESP.getInstance();
                if (esp != null) {
                    data = esp.getChamsData(chamsItemInfo.entity().getUuid());
                }
            }

            if (data == null) {
                original.call(displayContext, matrices, vertexConsumers, light, overlay, tintLayers, quads, renderLayer, glintType);
                return;
            }

            Identifier textureId = null;
            if (!quads.isEmpty()) {
                net.minecraft.client.texture.Sprite sprite = quads.getFirst().sprite();
                if (sprite != null) {
                    textureId = sprite.getAtlasId();
                }
            }
            if (textureId == null) {
                textureId = SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE;
            }

            chamsBatch.add(new ChamsBatchItem(itemCommand, data, textureId));
            if (streamproofActiveCached) {
                original.call(displayContext, matrices, vertexConsumers, light, overlay, tintLayers, quads, renderLayer, glintType);
            }
            return;
        }

        if (!shaderHandsActiveCached && !fireActiveCached && !glowActiveCached) {
            original.call(displayContext, matrices, vertexConsumers, light, overlay, tintLayers, quads, renderLayer, glintType);
            return;
        }

        Entity entity = ShaderHandsEntityRenderTracker.removeEntityForCommand(itemCommand);
        if (entity == null) {
            original.call(displayContext, matrices, vertexConsumers, light, overlay, tintLayers, quads, renderLayer, glintType);
            return;
        }

        boolean shaderTarget = allShaderHandsCached;
        boolean fireTarget = allFireCached;
        boolean glowTarget = allGlowCached;

        boolean needDetect = (!allShaderHandsCached && shaderHandsActiveCached)
                || (!allFireCached && fireActiveCached)
                || (!allGlowCached && glowActiveCached);

        if (needDetect) {
            HandsPartDetector.HandsPart part = HandsPartDetector.detect(entity);
            if (!allShaderHandsCached && shaderHandsActiveCached) {
                ShaderHands shaderHands = ShaderHands.getInstance();
                shaderTarget = shaderHands != null && shaderHands.isPartSelected(part);
            }
            if (!allFireCached && fireActiveCached) {
                FireHands fireHands = FireHands.getInstance();
                fireTarget = fireHands != null && fireHands.isPartSelected(part);
            }
            if (!allGlowCached && glowActiveCached) {
                GlowHands glowHands = GlowHands.getInstance();
                glowTarget = glowHands != null && glowHands.isPartSelected(part);
            }
        }

        int mask = (shaderTarget ? 1 : 0) | (fireTarget ? 2 : 0) | (glowTarget ? 4 : 0);
        if (mask != 0) {
            passengerBatch.add(new PassengerBatchItem(itemCommand, mask));
            passengerCommands.add(itemCommand);
            passengerMaskPresence |= (1 << mask);
            return;
        }

        original.call(displayContext, matrices, vertexConsumers, light, overlay, tintLayers, quads, renderLayer, glintType);
    }

    @Unique
    private static boolean isPassengerHandCommand(OrderedRenderCommandQueueImpl.ItemCommand itemCommand) {
        return passengerCommands.contains(itemCommand);
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/item/ItemRenderer;renderItem(Lnet/minecraft/item/ItemDisplayContext;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;II[ILjava/util/List;Lnet/minecraft/client/render/RenderLayer;Lnet/minecraft/client/render/item/ItemRenderState$Glint;)V", ordinal = 1))
    private void onRenderOutlineItem(ItemDisplayContext displayContext, MatrixStack matrices, VertexConsumerProvider vertexConsumers,
                                     int light, int overlay, int[] tintLayers, List<BakedQuad> quads,
                                     RenderLayer renderLayer, ItemRenderState.Glint glintType, Operation<Void> original,
                                     @Local(ordinal = 0) OrderedRenderCommandQueueImpl.ItemCommand itemCommand) {
        if ((chamsCommands.contains(itemCommand) && !streamproofActiveCached) || isPassengerHandCommand(itemCommand)) {
            return;
        }
        original.call(displayContext, matrices, vertexConsumers, light, overlay, tintLayers, quads, renderLayer, glintType);
    }
}