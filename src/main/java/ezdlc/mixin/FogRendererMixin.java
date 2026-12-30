package ezdlc.mixin;

import ezdlc.modules.impl.render.CustomFog;
import net.minecraft.block.enums.CameraSubmersionType;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.fog.FogData;
import net.minecraft.client.render.fog.FogRenderer;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

@Mixin(FogRenderer.class)
public class FogRendererMixin {

    @Inject(
            method = "applyFog(Lnet/minecraft/client/render/Camera;ILnet/minecraft/client/render/RenderTickCounter;FLnet/minecraft/client/world/ClientWorld;)Lorg/joml/Vector4f;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/fog/FogRenderer;applyFog(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V", shift = At.Shift.BEFORE),
            locals = LocalCapture.CAPTURE_FAILSOFT
    )
    private void modifyFogParameters(Camera camera, int viewDistance, RenderTickCounter renderTickCounter, float skyDarkness, ClientWorld world,
                                     CallbackInfoReturnable<Vector4f> cir, float tickProgress, Vector4f fogColor,
                                     float maxDistance, CameraSubmersionType submersionType, Entity entity, FogData fogData) {
        CustomFog fogChanger = CustomFog.getInstance();
        if (fogChanger == null || !fogChanger.isState()) return;

        int fogType = fogChanger.getFogType();
        if (fogType > 0) {
            if ((fogType == 1 && submersionType != CameraSubmersionType.NONE) ||
                    (fogType == 2 && submersionType != CameraSubmersionType.WATER) ||
                    (fogType == 3 && submersionType != CameraSubmersionType.LAVA)) {
                return;
            }
        }

        float multiplier = fogChanger.fogMultiplier.getValue();
        float startOffset = fogChanger.fogStartOffset.getValue();
        float endOffset = fogChanger.fogEndOffset.getValue();

        if (fogChanger.isUnderwaterFogEnabled() && submersionType == CameraSubmersionType.WATER) {
            multiplier *= fogChanger.getUnderwaterMultiplier();
        }

        if (fogChanger.isExponentialFog()) {
            fogData.renderDistanceStart = 0;
            fogData.renderDistanceEnd = (int) (96 * multiplier);
            return;
        }

        if (multiplier <= 0.01f) {
            fogData.renderDistanceStart = Float.MAX_VALUE;
            fogData.renderDistanceEnd = Float.MAX_VALUE;
        } else if (multiplier != 1.0f || startOffset != 0.0f || endOffset != 0.0f) {
            float newStart = fogData.renderDistanceStart * multiplier + startOffset;
            float newEnd = fogData.renderDistanceEnd * multiplier + endOffset;

            if (newStart >= newEnd) {
                newStart = Math.max(0, newEnd - 1.0f);
            }

            fogData.renderDistanceStart = newStart;
            fogData.renderDistanceEnd = newEnd;
        }
    }

    @Inject(method = "getFogColor", at = @At("RETURN"), cancellable = true)
    private void modifyFogColor(Camera camera, float tickProgress, ClientWorld world, int viewDistance, float skyDarkness, CallbackInfoReturnable<Vector4f> cir) {
        CustomFog fogChanger = CustomFog.getInstance();
        if (fogChanger == null || !fogChanger.isState()) return;

        int fogType = fogChanger.getFogType();
        if (fogType > 0) {
            CameraSubmersionType submersionType = camera.getSubmersionType();
            if ((fogType == 1 && submersionType != CameraSubmersionType.NONE) ||
                    (fogType == 2 && submersionType != CameraSubmersionType.WATER) ||
                    (fogType == 3 && submersionType != CameraSubmersionType.LAVA)) {
                return;
            }
        }

        int color = fogChanger.getFogColor();

        float r = ((color >> 16) & 0xFF) / 255.0f;
        float g = ((color >> 8) & 0xFF) / 255.0f;
        float b = (color & 0xFF) / 255.0f;
        float a = ((color >> 24) & 0xFF) / 255.0f;

        cir.setReturnValue(new Vector4f(r, g, b, a));
    }
}