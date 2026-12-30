package ezdlc.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import ezdlc.countermine.debuggers.HudExtraDebugger;
import ezdlc.modules.impl.misc.NameProtect;
import ezdlc.modules.impl.render.Crosshair;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DrawContext.class)
public class DrawContextMixin {

    @Unique
    private static final ThreadLocal<Boolean> SUPPRESS_ORDERED_TEXT = ThreadLocal.withInitial(() -> false);

    @ModifyVariable(method = "drawText(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/text/Text;IIIZ)V", at = @At("HEAD"), argsOnly = true)
    private Text modifyDrawText(Text text) {
        Text filtered = NameProtect.filterText(text);
        Crosshair crosshair = Crosshair.getInstance();

        if (crosshair != null && crosshair.shouldReplaceVanillaCrosshair()) {
            filtered = HudExtraDebugger.getInstance().getDecoder().stripServerCrosshair(filtered);
        }

        return filtered;
    }

    @ModifyVariable(method = "drawText(Lnet/minecraft/client/font/TextRenderer;Ljava/lang/String;IIIZ)V", at = @At("HEAD"), argsOnly = true)
    private String modifyDrawString(String text) {
        return NameProtect.filter(text);
    }

    @Inject(method = "drawText(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/text/Text;IIIZ)V", at = @At("HEAD"))
    private void onDrawTextHead(TextRenderer textRenderer, Text text, int x, int y, int color, boolean shadow, CallbackInfo ci) {
        if (!HudExtraDebugger.isCapturing()) return;
        SUPPRESS_ORDERED_TEXT.set(true);
        HudExtraDebugger.recordHudDrawText((DrawContext) (Object) this, text, x, y, color);
    }

    @Inject(method = "drawText(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/text/Text;IIIZ)V", at = @At("RETURN"))
    private void onDrawTextReturn(TextRenderer textRenderer, Text text, int x, int y, int color, boolean shadow, CallbackInfo ci) {
        if (SUPPRESS_ORDERED_TEXT.get()) {
            SUPPRESS_ORDERED_TEXT.set(false);
        }
    }

    @Inject(method = "drawText(Lnet/minecraft/client/font/TextRenderer;Ljava/lang/String;IIIZ)V", at = @At("HEAD"))
    private void onDrawStringHead(TextRenderer textRenderer, String text, int x, int y, int color, boolean shadow, CallbackInfo ci) {
        if (!HudExtraDebugger.isCapturing() || text == null || text.isEmpty()) return;
        SUPPRESS_ORDERED_TEXT.set(true);
        HudExtraDebugger.recordHudDrawText((DrawContext) (Object) this, Text.literal(text), x, y, color);
    }

    @Inject(method = "drawText(Lnet/minecraft/client/font/TextRenderer;Ljava/lang/String;IIIZ)V", at = @At("RETURN"))
    private void onDrawStringReturn(TextRenderer textRenderer, String text, int x, int y, int color, boolean shadow, CallbackInfo ci) {
        if (SUPPRESS_ORDERED_TEXT.get()) {
            SUPPRESS_ORDERED_TEXT.set(false);
        }
    }

    @Inject(method = "drawText(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/text/OrderedText;IIIZ)V", at = @At("HEAD"))
    private void onDrawOrderedTextHead(TextRenderer textRenderer, OrderedText text, int x, int y, int color, boolean shadow, CallbackInfo ci) {
        if (!HudExtraDebugger.isCapturing() || SUPPRESS_ORDERED_TEXT.get()) return;
        HudExtraDebugger.recordHudDrawOrderedText((DrawContext) (Object) this, text, x, y, color);
    }

    @Inject(method = "drawGuiTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIIII)V", at = @At("HEAD"))
    private void onDrawGuiTexture(RenderPipeline pipeline, Identifier sprite, int x, int y, int width, int height, int color, CallbackInfo ci) {
        if (!HudExtraDebugger.isCapturing()) return;
        HudExtraDebugger.recordHudDrawTexture((DrawContext) (Object) this, "GuiSprite", sprite, x, y, width, height, color);
    }

    @Inject(method = "drawGuiTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIIIIIIII)V", at = @At("HEAD"))
    private void onDrawGuiTextureRegion(RenderPipeline pipeline, Identifier sprite, int textureWidth, int textureHeight, int u, int v, int x, int y, int width, int height, int color, CallbackInfo ci) {
        if (!HudExtraDebugger.isCapturing()) return;
        HudExtraDebugger.recordHudDrawTexture((DrawContext) (Object) this, "GuiSpriteRegion", sprite, x, y, width, height, color);
    }

    @Inject(method = "drawTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIFFIIIIIII)V", at = @At("HEAD"))
    private void onDrawTexture(RenderPipeline pipeline, Identifier texture, int x, int y, float u, float v, int width, int height, int regionWidth, int regionHeight, int textureWidth, int textureHeight, int color, CallbackInfo ci) {
        if (!HudExtraDebugger.isCapturing()) return;
        HudExtraDebugger.recordHudDrawTexture((DrawContext) (Object) this, "Texture", texture, x, y, width, height, color);
    }

    @Inject(method = "drawTexturedQuad(Lnet/minecraft/util/Identifier;IIIIFFFF)V", at = @At("HEAD"))
    private void onDrawTexturedQuad(Identifier texture, int x1, int x2, int y1, int y2, float u1, float u2, float v1, float v2, CallbackInfo ci) {
        if (!HudExtraDebugger.isCapturing()) return;
        HudExtraDebugger.recordHudDrawTexturedQuad((DrawContext) (Object) this, texture, x1, x2, y1, y2);
    }
}
