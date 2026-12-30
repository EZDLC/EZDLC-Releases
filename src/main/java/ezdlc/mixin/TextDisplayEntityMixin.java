package ezdlc.mixin;

import ezdlc.modules.impl.misc.NameProtect;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DisplayEntity.TextDisplayEntity.class)
public class TextDisplayEntityMixin {

    @Inject(method = "getData", at = @At("RETURN"), cancellable = true)
    private void onGetData(CallbackInfoReturnable<DisplayEntity.TextDisplayEntity.Data> cir) {
        if (NameProtect.isEnabled()) {
            DisplayEntity.TextDisplayEntity.Data data = cir.getReturnValue();
            if (data != null && data.text() != null) {
                Text filtered = NameProtect.filterText(data.text());
                if (filtered != data.text()) {
                    cir.setReturnValue(new DisplayEntity.TextDisplayEntity.Data(
                            filtered, data.lineWidth(), data.textOpacity(), data.backgroundColor(), data.flags()
                    ));
                }
            }
        }
    }
}
