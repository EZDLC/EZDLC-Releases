package ezdlc.mixin;

import ezdlc.modules.impl.misc.Spoofer;
import net.minecraft.client.ClientBrandRetriever;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({ClientBrandRetriever.class})
public class MixinClientBrandRetriever {
    @Inject(method = "getClientModName", at = {@At("HEAD")}, cancellable = true, remap = false)
    private static void getClientModNameHook(CallbackInfoReturnable<String> cir) {
        Spoofer spoofer = Spoofer.getInstance();
        if (spoofer == null || !spoofer.isState() || !spoofer.brand.isValue()) return;

        String fakeBrand = spoofer.brandName.getText();
        cir.setReturnValue(fakeBrand);
    }
}