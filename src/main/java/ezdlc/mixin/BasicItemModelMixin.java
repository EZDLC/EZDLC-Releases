package ezdlc.mixin;

import ezdlc.countermine.skinchanger.SkinAtlas;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.item.model.BasicItemModel;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.function.Function;

@Mixin(BasicItemModel.class)
public class BasicItemModelMixin {
    @Inject(method = "findRenderLayerGetter", at = @At("HEAD"), cancellable = true)
    private static void onFindRenderLayerGetter(List<BakedQuad> quads, CallbackInfoReturnable<Function<ItemStack, RenderLayer>> cir) {
        for (BakedQuad quad : quads) {
            if (quad != null && quad.sprite() != null && SkinAtlas.ATLAS_TEXTURE.equals(quad.sprite().getAtlasId())) {
                cir.setReturnValue(stack -> SkinAtlas.getRenderLayer());
                return;
            }
        }
    }
}
