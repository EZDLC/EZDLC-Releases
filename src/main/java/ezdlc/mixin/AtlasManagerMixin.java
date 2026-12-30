package ezdlc.mixin;

import ezdlc.countermine.skinchanger.SkinAtlas;
import net.minecraft.client.texture.AtlasManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

@Mixin(AtlasManager.class)
public class AtlasManagerMixin {
    @Mutable
    @Shadow
    @Final
    private static List<AtlasManager.Metadata> ATLAS_METADATA;

    @Inject(method = "<clinit>", at = @At("TAIL"))
    private static void onClinit(CallbackInfo ci) {
        List<AtlasManager.Metadata> updated = new ArrayList<>(ATLAS_METADATA);
        updated.add(new AtlasManager.Metadata(SkinAtlas.ATLAS_TEXTURE, SkinAtlas.ATLAS_ID, false));
        ATLAS_METADATA = List.copyOf(updated);
    }
}
