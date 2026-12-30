package ezdlc.mixin;

import ezdlc.countermine.skinchanger.SkinAtlas;
import net.minecraft.client.render.model.SimpleModel;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteLoader;
import net.minecraft.client.util.SpriteIdentifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.client.render.model.BakedModelManager$1")
public class BakedModelManagerSpriteGetterMixin {
    @Inject(method = "get", at = @At("HEAD"), cancellable = true)
    private void onGetSprite(SpriteIdentifier spriteId, SimpleModel model, CallbackInfoReturnable<Sprite> cir) {
        if (spriteId != null && SkinAtlas.isSkinTexture(spriteId.getTextureId())) {
            SpriteLoader.StitchResult stitch = SkinAtlas.getStitchResult();
            if (stitch != null) {
                Sprite sprite = stitch.getSprite(spriteId.getTextureId());
                if (sprite != null) {
                    cir.setReturnValue(sprite);
                }
            }
        }
    }
}
