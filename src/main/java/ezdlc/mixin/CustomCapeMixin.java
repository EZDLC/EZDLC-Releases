package ezdlc.mixin;

import ezdlc.modules.impl.misc.Settings;
import ezdlc.util.render.fakeplayer.FakePlayer;
import ezdlc.util.render.fakeplayer.FakePlayerManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.util.AssetInfo;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractClientPlayerEntity.class)
public class CustomCapeMixin {

    @Unique
    private static final Identifier CAPE_ID = Identifier.of("ezdlc", "capes/cape");
    @Unique
    private static final AssetInfo.TextureAssetInfo CAPE_ASSET = new AssetInfo.TextureAssetInfo(CAPE_ID);

    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void replaceCape(CallbackInfoReturnable<SkinTextures> cir) {
        if (!Settings.getInstance().getCustomCape().isValue()) return;

        AbstractClientPlayerEntity player = (AbstractClientPlayerEntity) (Object) this;
        MinecraftClient client = MinecraftClient.getInstance();

        boolean shouldReplace = client.player != null && player.getUuid().equals(client.player.getUuid());

        FakePlayer fp = FakePlayerManager.getInstance().getFakePlayer();
        if (fp != null && player.getUuid().equals(fp.getFakeEntity().getUuid())) {
            shouldReplace = true;
        }

        if (!shouldReplace) return;

        SkinTextures old = cir.getReturnValue();
        SkinTextures newSkin = new SkinTextures(
                old.body(),
                CAPE_ASSET,
                CAPE_ASSET,
                old.model(),
                old.secure()
        );
        cir.setReturnValue(newSkin);
    }
}