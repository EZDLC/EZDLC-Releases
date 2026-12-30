package ezdlc.mixin;

import ezdlc.modules.impl.render.SoundESP;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundManager;
import net.minecraft.client.sound.SoundSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SoundManager.class)
public class SoundManagerMixin {

    @Inject(method = "play(Lnet/minecraft/client/sound/SoundInstance;)Lnet/minecraft/client/sound/SoundSystem$PlayResult;", at = @At("HEAD"))
    private void onPlaySound(SoundInstance sound, CallbackInfoReturnable<SoundSystem.PlayResult> cir) {
        if (sound == null) return;
        SoundESP soundESP = SoundESP.getInstance();
        if (soundESP != null && soundESP.isState()) {
            soundESP.onPlaySound(sound);
        }
    }

    @Inject(method = "play(Lnet/minecraft/client/sound/SoundInstance;I)V", at = @At("HEAD"))
    private void onPlaySoundDelayed(SoundInstance sound, int delay, CallbackInfo ci) {
        if (sound == null) return;
        SoundESP soundESP = SoundESP.getInstance();
        if (soundESP != null && soundESP.isState()) {
            soundESP.onPlaySound(sound);
        }
    }
}
