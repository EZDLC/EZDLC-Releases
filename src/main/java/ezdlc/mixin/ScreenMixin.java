package ezdlc.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.text.ClickEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ezdlc.command.CommandManager;
import ezdlc.screens.clickgui.ClickGui;
import ezdlc.util.interfaces.IGameRenderer;
import ezdlc.util.proxy.ProxyServer;
import ezdlc.util.window.StreamproofManager;

@Mixin(Screen.class)
public class ScreenMixin {

    @Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
    private void disableBackgroundBlurAndDimming(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if ((Object) this instanceof ClickGui) {
            ci.cancel();
        }
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void onScreenRenderTail(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (!((Object) this instanceof MultiplayerScreen)) {
            return;
        }
        StreamproofManager streamproof = StreamproofManager.getInstance();
        if (!streamproof.isActive() || ProxyServer.proxyMenuButton == null) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.gameRenderer instanceof IGameRenderer gr) {
            gr.ezdlcFlushGui();
        }
        streamproof.beginCapture();
        try {
            ProxyServer.proxyMenuButton.render(context, mouseX, mouseY, delta);
            if (client.gameRenderer instanceof IGameRenderer gr) {
                gr.ezdlcFlushGui();
            }
        } finally {
            streamproof.endCapture();
        }
    }

    @Inject(method = "handleClickEvent", at = @At("HEAD"), cancellable = true)
    private static void onHandleClickEvent(ClickEvent clickEvent, MinecraftClient client, Screen screenAfterRun, CallbackInfo ci) {
        if (clickEvent instanceof ClickEvent.RunCommand runCommand) {
            String command = runCommand.command();
            CommandManager manager = CommandManager.getInstance();

            if (manager != null && command != null && command.startsWith(manager.getPrefix())) {
                manager.execute(command.substring(manager.getPrefix().length()));
                ci.cancel();
            }
        }
    }
}