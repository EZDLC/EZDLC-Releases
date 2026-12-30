package ezdlc.mixin;

import ezdlc.screens.menu.MainMenuScreen;
import ezdlc.util.config.impl.proxy.ProxyConfig;
import ezdlc.util.proxy.GuiProxy;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;
import ezdlc.util.window.StreamproofManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TitleScreen.class)
public class TitleScreenMixin {

    @Unique
    private static boolean redirected = false;

    @Unique
    private static final float BTN_X = 8.0f;

    @Unique
    private static final float BTN_Y = 8.0f;

    @Unique
    private static final float BTN_H = 18.0f;

    @Unique
    private static final float BTN_GAP = 5.0f;

    @Unique
    private static final float ALT_BTN_W = 72.0f;

    @Unique
    private static final float PROXY_BTN_W = 54.0f;

    @Inject(method = "init", at = @At("HEAD"), cancellable = true)
    private void onInit(CallbackInfo ci) {
        if (!redirected && !StreamproofManager.getInstance().isActive()) {
            redirected = true;
            ci.cancel();
            MinecraftClient.getInstance().setScreen(new MainMenuScreen());
        }
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void onRenderTail(DrawContext context, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
        StreamproofManager streamproof = StreamproofManager.getInstance();
        if (!streamproof.isActive() || MinecraftClient.getInstance().currentScreen != (Object) this) {
            return;
        }

        streamproof.beginCapture();
        try {
            boolean altHover = isHovered(mouseX, mouseY, BTN_X, BTN_Y, ALT_BTN_W, BTN_H);
            float proxyX = BTN_X + ALT_BTN_W + BTN_GAP;
            boolean proxyHover = isHovered(mouseX, mouseY, proxyX, BTN_Y, PROXY_BTN_W, BTN_H);

            drawStreamproofButton(BTN_X, BTN_Y, ALT_BTN_W, BTN_H, "AltManager", altHover, false, false);

            ProxyConfig config = ProxyConfig.getInstance();
            boolean proxyActive = config.isProxyEnabled() && !config.getDefaultProxy().isEmpty();
            drawStreamproofButton(proxyX, BTN_Y, PROXY_BTN_W, BTN_H, "Proxy", proxyHover, true, proxyActive);
        } finally {
            streamproof.endCapture();
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void onMouseClicked(Click click, boolean doubled, CallbackInfoReturnable<Boolean> cir) {
        if (!StreamproofManager.getInstance().isActive() || click.button() != 0) {
            return;
        }

        double mx = click.x();
        double my = click.y();
        TitleScreen self = (TitleScreen) (Object) this;

        if (isHovered(mx, my, BTN_X, BTN_Y, ALT_BTN_W, BTN_H)) {
            MinecraftClient.getInstance().setScreen(new MainMenuScreen(self));
            cir.setReturnValue(true);
            return;
        }

        float proxyX = BTN_X + ALT_BTN_W + BTN_GAP;
        if (isHovered(mx, my, proxyX, BTN_Y, PROXY_BTN_W, BTN_H)) {
            MinecraftClient.getInstance().setScreen(new GuiProxy(self));
            cir.setReturnValue(true);
        }
    }

    @Unique
    private static boolean isHovered(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    @Unique
    private static void drawStreamproofButton(float x, float y, float w, float h, String label, boolean hovered, boolean hasDot, boolean dotActive) {
        int bgColor = hovered ? 0xCC1E222E : 0xAA12151E;
        int borderColor = hovered ? 0xCC6B8CFF : 0x6640485C;
        Render2D.rect(x, y, w, h, bgColor, 4.0f);
        Render2D.outline(x, y, w, h, 0.75f, borderColor, 4.0f);

        float textSize = 6.5f;
        float textY = y + (h - textSize) * 0.5f - 0.5f;
        if (hasDot) {
            float dotSize = 4.0f;
            float totalW = dotSize + 4.0f + Fonts.INTER_SEMIBOLD.getWidth(label, textSize);
            float startX = x + (w - totalW) * 0.5f;
            int dotColor = dotActive ? 0xFF4ADE80 : 0xFF71717A;
            Render2D.rect(startX, y + (h - dotSize) * 0.5f, dotSize, dotSize, dotColor, dotSize * 0.5f);
            Fonts.INTER_SEMIBOLD.draw(label, startX + dotSize + 4.0f, textY, textSize, 0xFFF4F4F5);
        } else {
            Fonts.INTER_SEMIBOLD.drawCentered(label, x + w * 0.5f, textY, textSize, 0xFFF4F4F5);
        }
    }
}