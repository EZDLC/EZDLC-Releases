package ezdlc.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import ezdlc.IMinecraft;
import ezdlc.Initialization;
import ezdlc.events.api.EventManager;
import ezdlc.events.impl.EntityColorEvent;
import ezdlc.util.ray.AngleConnection;
import ezdlc.util.render.ViewModelEntityRenderTracker;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@SuppressWarnings("unchecked")
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin<S extends LivingEntityRenderState, M extends EntityModel<? super S>> implements IMinecraft {

    @Shadow
    @Nullable
    protected abstract RenderLayer getRenderLayer(S state, boolean showBody, boolean translucent, boolean showOutline);

    @Inject(method = "updateRenderState(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
    private void onUpdateRenderState(LivingEntity entity, LivingEntityRenderState state, float delta, CallbackInfo ci) {
        if (mc.player != null && entity.equals(mc.player)) {
            ViewModelEntityRenderTracker.link(state, entity);
            state.invisible = false;
            state.invisibleToPlayer = false;

            if (!(mc.currentScreen instanceof HandledScreen)) {
                ezdlc.modules.impl.rage.autoshoot.AutoShoot as = ezdlc.modules.impl.rage.autoshoot.AutoShoot.getInstance();
                ezdlc.modules.impl.rage.autoshoot.rotations.SmoothRotation smoothRotation = (as != null && as.isState() && as.getRotationMode().isSelected("Smooth") && as.getSilentAim().isValue())
                        ? as.getRotationManager().getSmoothRotation()
                        : null;
                boolean isSmoothSilent = smoothRotation != null && (smoothRotation.isInitialized() || smoothRotation.isReturning()) && smoothRotation.getSmoothSilentAngle() != null;

                if (isSmoothSilent) {
                    ezdlc.util.ray.Angle angle = smoothRotation.getSmoothSilentAngle();
                    float yaw = angle.getYaw();
                    float pitch = angle.getPitch();
                    float bodyYaw = mc.player.bodyYaw;

                    if (!ezdlc.util.move.MoveUtil.hasPlayerMovement()) {
                        float offset = MathHelper.wrapDegrees(yaw - bodyYaw);
                        if (Math.abs(offset) > 50.0F) {
                            bodyYaw += offset - Math.signum(offset) * 50.0F;
                        }
                    }

                    state.pitch = MathHelper.clamp(pitch, -90.0F, 90.0F);
                    state.bodyYaw = bodyYaw;
                    state.relativeHeadYaw = MathHelper.wrapDegrees(yaw - bodyYaw);
                } else {
                    AngleConnection controller = AngleConnection.INSTANCE;
                    if (controller.isHasRenderAngle()) {
                        float yaw = MathHelper.lerpAngleDegrees(delta, controller.getPrevRenderYaw(), controller.getCurrentRenderYaw());
                        float pitch = MathHelper.lerp(delta, controller.getPrevRenderPitch(), controller.getCurrentRenderPitch());
                        float bodyYaw = MathHelper.lerpAngleDegrees(delta, controller.getPrevRenderBodyYaw(), controller.getCurrentRenderBodyYaw());

                        state.pitch = MathHelper.clamp(pitch, -90.0F, 90.0F);
                        state.bodyYaw = bodyYaw;
                        state.relativeHeadYaw = MathHelper.wrapDegrees(yaw - bodyYaw);
                    }
                }
            }
        }
    }

    @Redirect(method = "render(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/entity/LivingEntityRenderer;getRenderLayer(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;ZZZ)Lnet/minecraft/client/render/RenderLayer;"))
    private RenderLayer renderLayerHook(LivingEntityRenderer<?, ?, ?> instance, LivingEntityRenderState state, boolean showBody, boolean translucent, boolean showOutline) {
        if (isLocalPlayer(state) && isScoped()) {
            translucent = true;
        } else if (!translucent && state.width == 0.6F) {
            EntityColorEvent event = new EntityColorEvent(-1);
            EventManager.callEvent(event);
            if (event.isCancelled()) {
                translucent = true;
            }
        }
        return this.getRenderLayer((S) state, showBody, translucent, showOutline);
    }

    @ModifyArg(method = "render(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/RenderLayer;IIILnet/minecraft/client/texture/Sprite;ILnet/minecraft/client/render/command/ModelCommandRenderer$CrumblingOverlayCommand;)V"), index = 6)
    private int modifyColor(int color, @Local(argsOnly = true) S renderState) {
        if (isLocalPlayer(renderState) && isScoped()) {
            return (128 << 24) | (color & 0x00FFFFFF);
        }
        if (renderState.invisibleToPlayer) {
            EntityColorEvent event = new EntityColorEvent(color);
            EventManager.callEvent(event);
            return event.getColor();
        }
        return color;
    }

    @Unique
    private boolean isLocalPlayer(LivingEntityRenderState state) {
        if (mc.player == null || state == null) return false;
        Entity entity = ViewModelEntityRenderTracker.get(state);
        return entity == mc.player;
    }

    @Unique
    private boolean isScoped() {
        try {
            if (Initialization.getInstance() == null) return false;
            var manager = Initialization.getInstance().getManager();
            if (manager == null) return false;
            var gunDetector = manager.getGunDetector();
            if (gunDetector == null) return false;
            return gunDetector.getScopeType().inScope();
        } catch (Exception e) {
            return false;
        }
    }
}