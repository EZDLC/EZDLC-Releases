package ezdlc.mixin;

import ezdlc.util.window.StreamproofManager;
import net.minecraft.client.util.Window;
import net.minecraft.client.util.tracy.TracyFrameCapturer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Window.class)
public class WindowMixin {

    @Inject(method = "swapBuffers", at = @At("HEAD"))
    private void onSwapBuffers(TracyFrameCapturer capturer, CallbackInfo ci) {
        StreamproofManager.getInstance().presentAndSync();
    }
}
