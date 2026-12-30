package ezdlc.mixin;

import net.minecraft.client.Keyboard;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ezdlc.events.api.EventManager;
import ezdlc.events.impl.KeyEvent;
import ezdlc.screens.clickgui.ClickGui;
import ezdlc.screens.menu.MainMenuScreen;
import ezdlc.util.config.impl.bind.BindConfig;
import net.minecraft.client.gui.screen.TitleScreen;

@Mixin(Keyboard.class)
public class KeyboardMixin {

    @Final
    @Shadow
    private MinecraftClient client;

    @Inject(method = "onKey", at = @At("HEAD"), cancellable = true)
    private void onKey(long window, int action, KeyInput input, CallbackInfo ci) {
        if (input.key() != GLFW.GLFW_KEY_UNKNOWN && window == client.getWindow().getHandle()) {
            if (ezdlc.util.render.UiScaleManager.handleKey(input.key(), action)) {
                ci.cancel();
                return;
            }
            if (action == 0 && input.key() == BindConfig.getInstance().getBindKey() && canOpenClickGui()) {
                ClickGui.INSTANCE.openGui();
            }

            KeyEvent event = new KeyEvent(client.currentScreen, InputUtil.Type.KEYSYM, input.key(), action);
            EventManager.callEvent(event);
            if (event.isCancelled()) ci.cancel();
        }
    }

    private boolean canOpenClickGui() {
        if (client.currentScreen instanceof TitleScreen || client.currentScreen instanceof MainMenuScreen) {
            return true;
        }
        if (client.world == null || client.player == null) return false;
        if (client.currentScreen != null) return false;
        return true;
    }
}