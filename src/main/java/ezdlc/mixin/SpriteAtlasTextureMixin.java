package ezdlc.mixin;

import ezdlc.countermine.skinchanger.SkinAtlas;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.texture.SpriteLoader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SpriteAtlasTexture.class)
public class SpriteAtlasTextureMixin {
    @Inject(method = "create", at = @At("HEAD"), cancellable = true)
    private void onCreateHead(SpriteLoader.StitchResult result, CallbackInfo ci) {
        SpriteAtlasTexture self = (SpriteAtlasTexture) (Object) this;
        if (SkinAtlas.ATLAS_TEXTURE.equals(self.getId())
                && result == SkinAtlas.getCachedStitchResult()
                && SkinAtlas.isAtlasAlive(self)) {
            ci.cancel();
        }
    }
}
