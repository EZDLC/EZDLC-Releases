package ezdlc.mixin;

import ezdlc.Initialization;
import ezdlc.UserProfile;
import ezdlc.events.api.EventManager;
import ezdlc.events.impl.*;
import ezdlc.modules.impl.misc.DiscordRPC;
import ezdlc.modules.impl.player.AntiAFK;
import ezdlc.modules.impl.render.HUD;
import ezdlc.screens.clickgui.ClickGui;
import ezdlc.screens.menu.MainMenuScreen;
import ezdlc.util.config.ConfigSystem;
import ezdlc.util.move.KeyBindUtil;
import ezdlc.util.render.font.FontRenderer;
import ezdlc.util.session.SessionChanger;
import ezdlc.util.window.StreamproofManager;
import ezdlc.util.window.WindowStyle;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.session.Session;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.boss.BossBarManager;
import net.minecraft.item.BowItem;
import net.minecraft.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
    @Shadow
    @Nullable
    public ClientPlayerEntity player;

    @Shadow
    public ClientWorld world;

    @Unique
    private static boolean fontsInitialized = false;

    @Final
    @Shadow
    @Mutable
    private Session session;

    @Unique
    private long lastTitleSwitch = 0;

    @Unique
    private int titleIndex = 0;
    @Unique
    private static final String[] TITLES = {
            "EZDLC | By Murk",
            "EZDLC | Made with <3"
    };
    @Unique
    private static final long SWITCH_DELAY_MS = 5000;

    private void setSession(Session newSession) {
        this.session = newSession;
    }

    @Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
    private void onDoAttack(CallbackInfoReturnable<Boolean> cir) {
        if (player == null) return;

        ClickEvent event = new ClickEvent(ClickEvent.ClickType.ATTACK);
        EventManager.callEvent(event);

        if (event.isCancelled()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
    private void onDoItemUse(CallbackInfo ci) {
        if (player == null) return;

        ClickEvent event = new ClickEvent(ClickEvent.ClickType.USE);
        EventManager.callEvent(event);

        if (event.isCancelled()) {
            ci.cancel();
        }
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void onInit(CallbackInfo ci) {
        new Initialization().init();
        SessionChanger.setSessionSetter(this::setSession);

        DiscordRPC rpc = DiscordRPC.getInstance();
        if (rpc.isState())
            rpc.show();
    }

    @Inject(method = "stop", at = @At("HEAD"))
    private void onStop(CallbackInfo ci) {
        ConfigSystem configSystem = ConfigSystem.getInstance();
        if (configSystem != null) {
            configSystem.shutdown();
        }
    }

    @Inject(method = "setScreen", at = @At("HEAD"))
    private void onSetScreen(Screen screen, CallbackInfo ci) {
        if (!fontsInitialized && screen != null) {
            try {
                FontRenderer fontRenderer = Initialization.getInstance().getManager().getRenderCore().getFontRenderer();
                if (fontRenderer != null && !fontRenderer.isInitialized()) {
                    fontRenderer.initialize();
                }
                ezdlc.screens.clickgui.GuiTextures.preload();
                ezdlc.util.render.gif.GifRender.preload();
                MinecraftClient mc = (MinecraftClient) (Object) this;
                Initialization.getInstance().getManager().getRenderCore().warmUp(mc);
                ezdlc.screens.clickgui.ClickGui.INSTANCE.initModules();
                fontsInitialized = true;
            } catch (Exception ignored) {
            }
        }
    }

    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void redirectTitleScreen(Screen screen, CallbackInfo ci) {
        if (!StreamproofManager.getInstance().isActive() && screen instanceof TitleScreen && !(screen instanceof MainMenuScreen)) {
            ci.cancel();
            ((MinecraftClient) (Object) this).setScreen(new MainMenuScreen());
        }
    }

    @Inject(method = "disconnect(Lnet/minecraft/client/gui/screen/Screen;Z)V", at = @At("HEAD"))
    private void onDisconnect(Screen screen, boolean transferring, CallbackInfo info) {
        if (world != null) {
            EventManager.callEvent(GameLeftEvent.get());
        }
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void onTick(CallbackInfo ci) {
        ezdlc.util.render.UiScaleManager.tick();
        EventManager.callEvent(new GlobalTickEvent());

        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null) return;

        HUD hud = HUD.getInstance();
        if (hud != null && hud.isState()) {
            if (Initialization.getInstance() != null
                    && Initialization.getInstance().getManager() != null
                    && Initialization.getInstance().getManager().getHudManager() != null) {
                Initialization.getInstance().getManager().getHudManager().tick();
            }
        }

        long now = System.currentTimeMillis();
        if (now - lastTitleSwitch >= SWITCH_DELAY_MS) {
            lastTitleSwitch = now;
            titleIndex = (titleIndex + 1) % TITLES.length;
        }
    }

    @Inject(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayNetworkHandler;sendPacket(Lnet/minecraft/network/packet/Packet;)V", shift = At.Shift.AFTER))
    private void onClientTickEnd(CallbackInfo ci) {
        if (player != null && world != null) {
            EventManager.callEvent(new PostMovementEvent());
        }
    }

    @Inject(method = "setScreen", at = @At(value = "HEAD"), cancellable = true)
    public void setScreenHook(Screen screen, CallbackInfo ci) {
        MinecraftClient client = (MinecraftClient) (Object) this;

        if (client.currentScreen instanceof ClickGui clickGui) {
            if (clickGui.isClosing() && screen == null) {
                ci.cancel();
                return;
            }
        }

        SetScreenEvent event = new SetScreenEvent(screen);
        EventManager.callEvent(event);

        Screen eventScreen = event.getScreen();
        if (screen != eventScreen) {
            MinecraftClient.getInstance().setScreen(eventScreen);
            ci.cancel();
        }
    }

    @Inject(method = "setScreen", at = @At("TAIL"))
    private void onSetScreenTail(Screen screen, CallbackInfo ci) {
        if (screen == null) {
            KeyBindUtil.updateAllKeyStates();
        }
    }

    @Inject(method = "getWindowTitle", at = @At("RETURN"), cancellable = true)
    private void getWindowTitle(CallbackInfoReturnable<String> cir) {
        if (StreamproofManager.getInstance().isActive()) {
            return;
        }
        UserProfile userProfile = UserProfile.getInstance();
        String role = DiscordRPC.resolveRole();
        String id = userProfile.profile("username");

        String baseTitle = TITLES[titleIndex];
        String fullTitle = baseTitle + " (" + role + " - " + id + ")";
        cir.setReturnValue(fullTitle);
    }

    @Inject(method = "handleInputEvents", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;getInventory()Lnet/minecraft/entity/player/PlayerInventory;"), cancellable = true)
    public void handleInputEventsHook(CallbackInfo ci) {
        HotBarUpdateEvent event = new HotBarUpdateEvent();
        EventManager.callEvent(event);
        if (event.isCancelled()) ci.cancel();
    }

    @Inject(method = "onResolutionChanged", at = @At("TAIL"))
    private void applyDarkMode(CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        WindowStyle.setDarkMode(client.getWindow().getHandle());
    }

    @Inject(method = "isPaused", at = @At("HEAD"), cancellable = true)
    private void onIsPaused(CallbackInfoReturnable<Boolean> cir) {
        AntiAFK antiAfk = AntiAFK.getInstance();
        if (antiAfk != null && antiAfk.isState()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "getFramebuffer", at = @At("HEAD"), cancellable = true)
    private void onGetFramebuffer(CallbackInfoReturnable<Framebuffer> cir) {
        StreamproofManager manager = StreamproofManager.getInstance();
        if (manager.isCapturing()) {
            cir.setReturnValue(manager.getCaptureFramebuffer());
        }
    }
}