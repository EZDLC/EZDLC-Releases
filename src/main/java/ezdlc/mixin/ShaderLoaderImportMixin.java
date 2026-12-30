package ezdlc.mixin;

import ezdlc.util.render.shader.BcsShaderOptimizer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.client.gl.ShaderLoader$1")
public class ShaderLoaderImportMixin {

    @Inject(method = "loadImport", at = @At("RETURN"), cancellable = true)
    private void onLoadImport(boolean inline, String name, CallbackInfoReturnable<String> cir) {
        String source = cir.getReturnValue();
        if (source != null) {
            String optimized = BcsShaderOptimizer.optimizeIfNeeded(name, source);
            if (optimized != source) {
                cir.setReturnValue(optimized);
            }
        }
    }
}
