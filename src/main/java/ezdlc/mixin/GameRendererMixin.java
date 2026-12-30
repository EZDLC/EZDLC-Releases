package ezdlc.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.systems.RenderSystem;
import ezdlc.IMinecraft;
import ezdlc.Initialization;
import ezdlc.client.draggables.Drag;
import ezdlc.events.api.EventManager;
import ezdlc.events.impl.FireHandsRenderEvent;
import ezdlc.events.impl.FovEvent;
import ezdlc.events.impl.ShaderHandsRenderEvent;
import ezdlc.events.impl.WorldRenderEvent;
import ezdlc.modules.impl.rage.autoshoot.AutoShoot;
import ezdlc.modules.impl.render.AspectRatio;
import ezdlc.modules.impl.render.FireHands;
import ezdlc.modules.impl.render.ShaderHands;
import ezdlc.modules.impl.render.HUD;
import ezdlc.modules.impl.render.Saturation;
import ezdlc.screens.clickgui.ClickGui;
import ezdlc.util.interfaces.IGameRenderer;
import ezdlc.util.render.Render3D;
import ezdlc.util.window.StreamproofManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.fog.FogRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin implements IMinecraft, IGameRenderer {

    @Shadow
    private float viewDistanceBlocks;

    @Shadow
    @Final
    private MinecraftClient client;

    @Shadow
    @Final
    private Camera camera;

    @Shadow
    @Final
    GuiRenderState guiState;

    @Shadow
    @Final
    private GuiRenderer guiRenderer;

    @Shadow
    @Final
    private FogRenderer fogRenderer;

    @Unique
    private final MatrixStack matrices = new MatrixStack();

    @Unique
    private final Matrix4f ezdlcTempInvMat = new Matrix4f();

    @Shadow
    protected abstract void bobView(MatrixStack matrices, float tickDelta);

    @Shadow
    protected abstract void tiltViewWhenHurt(MatrixStack matrices, float tickDelta);

    @Shadow
    public abstract float getFov(Camera camera, float tickDelta, boolean changingFov);

    @Override
    public void ezdlcFlushGui() {
        guiRenderer.render(fogRenderer.getFogBuffer(FogRenderer.FogType.NONE));
        guiState.clear();
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void onRenderHead(RenderTickCounter tickCounter, boolean tick, CallbackInfo ci) {
        StreamproofManager.getInstance().beginFrame();
    }

    @Inject(method = "close", at = @At("RETURN"))
    private void onClose(CallbackInfo ci) {
        StreamproofManager.getInstance().close();
        if (Initialization.getInstance() != null && Initialization.getInstance().getManager() != null && Initialization.getInstance().getManager().getRenderCore() != null) {
            Initialization.getInstance().getManager().getRenderCore().close();
        }
    }

    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void hookGetFov(Camera camera, float tickDelta, boolean changingFov, CallbackInfoReturnable<Float> cir) {
        if (!changingFov) return;
        FovEvent event = new FovEvent(cir.getReturnValue());
        EventManager.callEvent(event);
        event.updateSmooth();
        if (event.isCancelled()) {
            cir.setReturnValue(event.getFov());
        }
    }

    @Inject(at = @At("HEAD"), method = "getBasicProjectionMatrix", cancellable = true)
    public void getBasicProjectionMatrix(float fovDegrees, CallbackInfoReturnable<Matrix4f> cir) {
        AspectRatio aspectRatio = AspectRatio.getInstance();
        if (aspectRatio == null || !aspectRatio.isState()) return;

        cir.cancel();

        float ratio = aspectRatio.getAspectRatio();

        cir.setReturnValue(new Matrix4f().setPerspective((float) Math.toRadians(fovDegrees), ratio, 0.05F, this.viewDistanceBlocks * 4.0F));
    }

    @Inject(method = "renderWorld", at = @At(value = "INVOKE_STRING", target = "Lnet/minecraft/util/profiler/Profiler;swap(Ljava/lang/String;)V", args = {"ldc=hand"}))
    public void hookWorldRender(RenderTickCounter tickCounter, CallbackInfo ci, @Local(ordinal = 0) Matrix4f projection, @Local(ordinal = 1) Matrix4f view, @Local(ordinal = 0) float tickDelta, @Local MatrixStack matrixStack) {
        if (client.world == null || client.player == null) return;

        Render3D.lastProjMat.set(client.gameRenderer.getBasicProjectionMatrix(getFov(camera, tickDelta, true)));
        Render3D.lastModMat.set(RenderSystem.getModelViewMatrix());
        Render3D.lastWorldSpaceMatrix.identity()
                .rotateX((float) Math.toRadians(camera.getPitch()))
                .rotateY((float) Math.toRadians(camera.getYaw() + 180.0F));

        Render3D.setLastWorldSpaceEntry(matrixStack.peek());
        Render3D.setLastTickDelta(tickDelta);
        Render3D.setLastCameraPos(camera.getCameraPos());
        Render3D.lastCameraRotation.set(camera.getRotation());

        Matrix4fStack modelViewStack = RenderSystem.getModelViewStack();
        modelViewStack.pushMatrix().mul(view);

        matrices.push();
        tiltViewWhenHurt(matrices, camera.getLastTickProgress());
        if (client.options.getBobView().getValue()) {
            bobView(matrices, camera.getLastTickProgress());
        }
        modelViewStack.mul(matrices.peek().getPositionMatrix().invert(ezdlcTempInvMat));
        matrices.pop();

        StreamproofManager streamproof = StreamproofManager.getInstance();
        boolean streamproofActive = streamproof.isActive();
        if (streamproofActive) {
            streamproof.syncDepthFromMain();
            streamproof.beginCapture();
        }
        try {
            WorldRenderEvent event = new WorldRenderEvent(matrixStack, tickDelta, view, projection);
            EventManager.callEvent(event);
            Render3D.onWorldRender(event);
        } finally {
            if (streamproofActive) {
                streamproof.endCapture();
            }
        }

        modelViewStack.popMatrix();
    }

    @Inject(method = "renderWorld", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/VertexConsumerProvider$Immediate;draw()V", shift = At.Shift.AFTER))
    private void onFirstPersonHandPost(RenderTickCounter tickCounter, CallbackInfo ci) {
        ShaderHands shaderHands = ShaderHands.getInstance();
        if (shaderHands != null && shaderHands.isState() && shaderHands.getShaderModeIndex() == 0
                && !ezdlc.util.render.shader.ShaderHandsRenderer.getInstance().isRenderedThisFrame()
                && ezdlc.util.render.shader.ShaderHandsRenderer.getInstance().isCapturing()) {
            shaderHands.renderPost();
        }
        FireHands fireHands = FireHands.getInstance();
        if (fireHands != null && fireHands.isState() && !ezdlc.util.render.shader.FireHandsRenderer.getInstance().isRenderedThisFrame()) {
            fireHands.renderPost();
        }
    }

    @Inject(method = "renderWorld", at = @At("RETURN"))
    private void onRenderWorldEnd(RenderTickCounter tickCounter, CallbackInfo ci) {
        ezdlc.util.render.shader.ShaderHandsRenderer.getInstance().setRenderedThisFrame(false);
        ezdlc.util.render.shader.FireHandsRenderer.getInstance().setRenderedThisFrame(false);
        Saturation saturation = Saturation.getInstance();
        if (saturation != null && saturation.isState() && !saturation.isAffectGui()) {
            saturation.renderPostProcess();
        }
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void onRenderEnd(RenderTickCounter tickCounter, boolean tick, CallbackInfo ci) {
        Saturation saturation = Saturation.getInstance();
        if (saturation != null && saturation.isState() && saturation.isAffectGui()) {
            saturation.renderPostProcess();
        }
        ezdlc.util.render.ChamsEntityRenderTracker.clear();
        ezdlc.util.render.ShaderHandsEntityRenderTracker.clear();
        ezdlc.util.render.ViewModelEntityRenderTracker.clear();
        ezdlc.util.render.SmokeGlowRenderTracker.clear();
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/GuiRenderer;render(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V", shift = At.Shift.AFTER))
    private void afterGuiRender(RenderTickCounter tickCounter, boolean tick, CallbackInfo ci) {
        ezdlc.screens.clickgui.newgui.ThemeManager.get().tick();
        if ((client.world == null || client.player == null) && !(client.currentScreen instanceof ClickGui)) return;
        if (isLoadingScreen(client.currentScreen)) return;
        if (client.getOverlay() != null) return;
        if (!shouldRenderOnTop(client.currentScreen)) return;

        guiState.clear();

        int mouseX = (int) client.mouse.getScaledX(client.getWindow());
        int mouseY = (int) client.mouse.getScaledY(client.getWindow());
        float tickDelta = tickCounter.getTickProgress(false);

        DrawContext context = new DrawContext(client, guiState, mouseX, mouseY);

        StreamproofManager streamproof = StreamproofManager.getInstance();
        streamproof.beginCapture();
        try {
            if (client.world != null && client.player != null) {
                HUD hud = HUD.getInstance();
                if (hud != null && hud.isState()) {
                    boolean isChatScreen = client.currentScreen instanceof ChatScreen;
                    Drag.onDraw(context, mouseX, mouseY, tickDelta, isChatScreen);
                }
            }

            if (client.currentScreen instanceof ClickGui clickGui) {
                clickGui.setContextFlusher(() -> guiRenderer.render(fogRenderer.getFogBuffer(FogRenderer.FogType.NONE)));
                clickGui.renderOverlay(context, tickCounter);
            }

            guiRenderer.render(fogRenderer.getFogBuffer(FogRenderer.FogType.NONE));
        } finally {
            streamproof.endCapture();
        }
    }

    @Unique
    private boolean shouldRenderOnTop(Screen screen) {
        return screen instanceof ClickGui;
    }

    @Unique
    private boolean isLoadingScreen(Screen screen) {
        if (screen == null) return false;
        String className = screen.getClass().getSimpleName().toLowerCase();
        String fullName = screen.getClass().getName().toLowerCase();
        if (className.contains("loading")) return true;
        if (className.contains("progress")) return true;
        if (className.contains("connecting")) return true;
        if (className.contains("downloading")) return true;
        if (className.contains("terrain")) return true;
        if (className.contains("generating")) return true;
        if (className.contains("saving")) return true;
        if (className.contains("reload")) return true;
        if (className.contains("resource")) return true;
        if (className.contains("pack")) return true;
        if (fullName.contains("mojang")) return true;
        return false;
    }
}