package ezdlc.mixin;

import ezdlc.IMinecraft;
import ezdlc.modules.impl.render.FireHands;
import ezdlc.modules.impl.render.GlowHands;
import ezdlc.modules.impl.render.NoRender;
import ezdlc.modules.impl.render.ShaderHands;
import ezdlc.countermine.trackers.EffectTracker;
import ezdlc.modules.impl.render.ESP;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.EntityRenderManager;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.DisplayEntity;
import ezdlc.util.render.ShaderHandsEntityRenderTracker;
import ezdlc.util.render.ChamsEntityRenderTracker;
import ezdlc.util.render.SmokeGlowRenderTracker;
import ezdlc.util.window.StreamproofManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderManager.class)
public class EntityRenderDispatcherMixin implements IMinecraft {

    @Inject(method = "getAndUpdateRenderState", at = @At("RETURN"))
    private void onGetAndUpdateRenderState(Entity entity, float tickProgress, CallbackInfoReturnable<EntityRenderState> cir) {
        if (!(entity instanceof DisplayEntity.ItemDisplayEntity display)) {
            return;
        }

        EntityRenderState state = cir.getReturnValue();
        if (state == null) return;

        NoRender noRender = NoRender.getInstance();
        EffectTracker effectTracker = EffectTracker.getInstance();
        if (noRender != null && noRender.isState() && noRender.getRemoveSmoke().isValue()
                && noRender.isSmokeGlowActive()
                && effectTracker != null
                && effectTracker.isSmokeEntity(display)
                && effectTracker.isOuterSmokeEntity(display)) {
            SmokeGlowRenderTracker.markState(state);
            state.outlineColor = noRender.getSmokeGlowOutlineColor();
            return;
        }

        ShaderHands shaderHands = ShaderHands.getInstance();
        FireHands fireHands = FireHands.getInstance();
        GlowHands glowHands = GlowHands.getInstance();
        ESP wallHack = ESP.getInstance();
        boolean handsActive = (shaderHands != null && shaderHands.isState())
                || (fireHands != null && fireHands.isState())
                || (glowHands != null && glowHands.isState());
        boolean chamsActive = wallHack != null && wallHack.isChamsActive();

        if (!handsActive && !chamsActive) return;

        if (handsActive) {
            ShaderHandsEntityRenderTracker.link(state, entity);
        }
        if (chamsActive) {
            ChamsEntityRenderTracker.link(state, entity);
            if (wallHack.getChamsGlow().isValue() && wallHack.shouldGlow(entity)) {
                state.outlineColor = wallHack.getGlowColorFor(entity);
            } else {
                state.outlineColor = 0;
            }
        }
    }

    @Inject(method = "render(Lnet/minecraft/client/render/entity/state/EntityRenderState;Lnet/minecraft/client/render/state/CameraRenderState;DDDLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;)V", at = @At("HEAD"))
    private void onRenderEntityPre(EntityRenderState renderState, CameraRenderState cameraState, double offsetX, double offsetY, double offsetZ, MatrixStack matrices, OrderedRenderCommandQueue queue, CallbackInfo ci) {
        Entity entity = ShaderHandsEntityRenderTracker.get(renderState);
        if (entity == null) {
            entity = ChamsEntityRenderTracker.get(renderState);
            if (entity instanceof DisplayEntity.ItemDisplayEntity ent) {
                ShaderHandsEntityRenderTracker.link(renderState, ent);
            }
        } else if (entity instanceof DisplayEntity.ItemDisplayEntity ent) {
            if (ChamsEntityRenderTracker.get(renderState) == null) {
                ChamsEntityRenderTracker.link(renderState, ent);
            }
        }
    }

    @Inject(method = "render(Lnet/minecraft/client/render/entity/state/EntityRenderState;Lnet/minecraft/client/render/state/CameraRenderState;DDDLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;)V", at = @At("TAIL"))
    private void onRenderEntityPost(EntityRenderState renderState, CameraRenderState cameraState, double offsetX, double offsetY, double offsetZ, MatrixStack matrices, OrderedRenderCommandQueue queue, CallbackInfo ci) {
        ShaderHandsEntityRenderTracker.remove(renderState);
        ChamsEntityRenderTracker.remove(renderState);
    }
}
