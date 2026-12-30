package ezdlc.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import ezdlc.modules.impl.render.ViewModel;
import ezdlc.util.render.ViewModelEntityRenderTracker;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.EntityRenderManager;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.DisplayEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderManager.class)
public class ViewModelEntityRenderDispatcherMixin {

    @Inject(method = "getAndUpdateRenderState", at = @At("RETURN"))
    private void onGetAndUpdateRenderState(Entity entity, float tickProgress, CallbackInfoReturnable<EntityRenderState> cir) {
        if (entity == null) {
            return;
        }

        ViewModel viewModel = ViewModel.getInstance();
        if (viewModel == null || !viewModel.isState()) {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || !mc.options.getPerspective().isFirstPerson() || mc.player.isSpectator()) {
            return;
        }

        if (!isPassengerOfPlayer(entity, mc)) {
            return;
        }

        EntityRenderState state = cir.getReturnValue();
        if (state != null) {
            ViewModelEntityRenderTracker.link(state, entity);
        }
    }

    @WrapOperation(
        method = "render(Lnet/minecraft/client/render/entity/state/EntityRenderState;Lnet/minecraft/client/render/state/CameraRenderState;DDDLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/util/math/MatrixStack;translate(DDD)V", ordinal = 0)
    )
    private void onTranslateEntity(
        MatrixStack matrices,
        double dx,
        double dy,
        double dz,
        Operation<Void> original,
        @Local(argsOnly = true) EntityRenderState renderState
    ) {
        ViewModel viewModel = ViewModel.getInstance();
        if (viewModel != null && viewModel.isState()) {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.player != null && mc.options.getPerspective().isFirstPerson() && !mc.player.isSpectator()) {
                Entity entity = ViewModelEntityRenderTracker.get(renderState);
                if (entity != null && entity != mc.player && isPassengerOfPlayer(entity, mc)) {
                    original.call(
                        matrices,
                        dx + viewModel.getOffsetX().getValue(),
                        dy + viewModel.getOffsetY().getValue(),
                        dz + viewModel.getOffsetZ().getValue()
                    );
                    if (!(entity instanceof DisplayEntity.ItemDisplayEntity)) {
                        float s = viewModel.getSize().getValue();
                        if (s != 1.0F) {
                            matrices.scale(s, s, s);
                        }
                    }
                    return;
                }
            }
        }
        original.call(matrices, dx, dy, dz);
    }

    @Inject(
        method = "render(Lnet/minecraft/client/render/entity/state/EntityRenderState;Lnet/minecraft/client/render/state/CameraRenderState;DDDLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;)V",
        at = @At("TAIL")
    )
    private void onRenderEntityPost(EntityRenderState renderState, CameraRenderState cameraState, double offsetX, double offsetY, double offsetZ, MatrixStack matrices, OrderedRenderCommandQueue queue, CallbackInfo ci) {
        if (renderState != null) {
            ViewModelEntityRenderTracker.remove(renderState);
        }
    }

    @Unique
    private static boolean isPassengerOfPlayer(Entity entity, MinecraftClient mc) {
        if (entity == null || mc.player == null || entity == mc.player) return false;
        return entity.getVehicle() == mc.player || entity.getRootVehicle() == mc.player;
    }
}
