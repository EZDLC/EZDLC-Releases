package ezdlc.mixin;

import ezdlc.countermine.skinchanger.SkinAtlas;
import net.minecraft.client.render.model.BakedModelManager;
import net.minecraft.client.texture.AtlasManager;
import net.minecraft.resource.ResourceReloader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

@Mixin(BakedModelManager.class)
public class BakedModelManagerMixin {
    @Inject(method = "reload", at = @At("HEAD"))
    private void onReloadHead(
            ResourceReloader.Store store,
            Executor prepareExecutor,
            ResourceReloader.Synchronizer synchronizer,
            Executor applyExecutor,
            CallbackInfoReturnable<CompletableFuture<Void>> cir
    ) {
        AtlasManager.Stitch stitch = store.getOrThrow(AtlasManager.stitchKey);
        SkinAtlas.setStitchFuture(stitch.getPreparations(SkinAtlas.ATLAS_ID));
    }
}
