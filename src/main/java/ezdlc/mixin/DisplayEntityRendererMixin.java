package ezdlc.mixin;

import ezdlc.modules.impl.render.SmoothAnimations;
import net.minecraft.client.render.entity.DisplayEntityRenderer;
import net.minecraft.client.render.entity.state.DisplayEntityRenderState;
import net.minecraft.entity.decoration.DisplayEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DisplayEntityRenderer.class)
public abstract class DisplayEntityRendererMixin {

    @Inject(
            method = "updateRenderState(Lnet/minecraft/entity/decoration/DisplayEntity;Lnet/minecraft/client/render/entity/state/DisplayEntityRenderState;F)V",
            at = @At("TAIL")
    )
    private void onUpdateRenderStateTail(
            DisplayEntity displayEntity,
            DisplayEntityRenderState displayEntityRenderState,
            float tickProgress,
            CallbackInfo ci
    ) {
        SmoothAnimations smoothAnimations = SmoothAnimations.getInstance();
        if (smoothAnimations != null) {
            smoothAnimations.apply(displayEntity, displayEntityRenderState);
        }
    }
}
