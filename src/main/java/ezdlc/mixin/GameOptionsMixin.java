package ezdlc.mixin;

import ezdlc.util.window.StreamproofManager;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.Perspective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameOptions.class)
public class GameOptionsMixin {

    @Shadow
    private Perspective perspective;

    @Inject(method = "setPerspective", at = @At("HEAD"), cancellable = true)
    private void onSetPerspective(Perspective perspective, CallbackInfo ci) {
        if (StreamproofManager.getInstance().isActive() && perspective != Perspective.FIRST_PERSON) {
            this.perspective = Perspective.FIRST_PERSON;
            ci.cancel();
        }
    }

    @Inject(method = "getPerspective", at = @At("HEAD"), cancellable = true)
    private void onGetPerspective(CallbackInfoReturnable<Perspective> cir) {
        if (StreamproofManager.getInstance().isActive() && this.perspective != Perspective.FIRST_PERSON) {
            this.perspective = Perspective.FIRST_PERSON;
            cir.setReturnValue(Perspective.FIRST_PERSON);
        }
    }
}
