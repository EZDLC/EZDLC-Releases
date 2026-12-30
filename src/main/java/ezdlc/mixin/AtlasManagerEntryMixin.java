package ezdlc.mixin;

import ezdlc.countermine.skinchanger.SkinAtlas;
import net.minecraft.client.texture.AtlasManager;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.texture.SpriteLoader;
import net.minecraft.resource.ResourceManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

@Mixin(targets = "net.minecraft.client.texture.AtlasManager$Entry")
public class AtlasManagerEntryMixin {
    @Shadow
    @Final
    private SpriteAtlasTexture atlas;

    @Shadow
    @Final
    private AtlasManager.Metadata metadata;

    @Inject(method = "load", at = @At("HEAD"), cancellable = true)
    private void onLoadHead(
            ResourceManager resourceManager,
            Executor executor,
            int mipmapLevels,
            CallbackInfoReturnable<CompletableFuture<SpriteLoader.StitchResult>> cir
    ) {
        if (this.metadata != null && SkinAtlas.ATLAS_ID.equals(this.metadata.definitionId()) && SkinAtlas.canReuseCached(this.atlas)) {
            cir.setReturnValue(CompletableFuture.completedFuture(SkinAtlas.getCachedStitchResult()));
        }
    }

    @Inject(method = "load", at = @At("RETURN"), cancellable = true)
    private void onLoadReturn(
            ResourceManager resourceManager,
            Executor executor,
            int mipmapLevels,
            CallbackInfoReturnable<CompletableFuture<SpriteLoader.StitchResult>> cir
    ) {
        if (this.metadata != null && SkinAtlas.ATLAS_ID.equals(this.metadata.definitionId()) && !SkinAtlas.canReuseCached(this.atlas)) {
            CompletableFuture<SpriteLoader.StitchResult> future = cir.getReturnValue();
            if (future != null) {
                cir.setReturnValue(future.thenApply(result -> {
                    SkinAtlas.cacheStitchResult(result);
                    return result;
                }));
            }
        }
    }
}
