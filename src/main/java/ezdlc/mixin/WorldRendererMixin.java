package ezdlc.mixin;

import ezdlc.modules.impl.render.Rain;
import ezdlc.util.window.StreamproofManager;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.render.DefaultFramebufferSet;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldRenderer.class)
public abstract class WorldRendererMixin {

    @Shadow
    @Nullable
    private Framebuffer entityOutlineFramebuffer;

    @Shadow
    protected abstract boolean canDrawEntityOutlines();

    @Inject(method = "renderWeather", at = @At("HEAD"), cancellable = true)
    private void onRenderWeather(CallbackInfo ci) {
        Rain rain = Rain.getInstance();
        if (rain != null && rain.isState()) {
            ci.cancel();
        }
    }

    @Inject(method = "drawEntityOutlinesFramebuffer", at = @At("HEAD"), cancellable = true)
    private void onDrawEntityOutlines(CallbackInfo ci) {
        StreamproofManager streamproof = StreamproofManager.getInstance();
        if (streamproof.isActive()) {
            if (this.canDrawEntityOutlines() && this.entityOutlineFramebuffer != null) {
                streamproof.blitOutlineToCapture(this.entityOutlineFramebuffer);
            }
            ci.cancel();
        }
    }

    @ModifyArg(
        method = "render",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gl/ShaderLoader;loadPostEffect(Lnet/minecraft/util/Identifier;Ljava/util/Set;)Lnet/minecraft/client/gl/PostEffectProcessor;"
        ),
        index = 0
    )
    private Identifier redirectEntityOutlinePostEffect(Identifier id) {
        if (DefaultFramebufferSet.ENTITY_OUTLINE.equals(id)) {
            return Identifier.of("ezdlc", "entity_outline");
        }
        return id;
    }
}
