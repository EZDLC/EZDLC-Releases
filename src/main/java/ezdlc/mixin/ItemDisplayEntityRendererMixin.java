package ezdlc.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import ezdlc.IMinecraft;
import ezdlc.Initialization;
import ezdlc.countermine.skinchanger.SkinChanger;
import ezdlc.modules.impl.render.FireHands;
import ezdlc.modules.impl.render.GlowHands;
import ezdlc.modules.impl.render.NoRender;
import ezdlc.modules.impl.render.ShaderHands;
import ezdlc.modules.impl.render.ESP;
import ezdlc.modules.impl.render.ViewModel;
import ezdlc.util.render.ShaderHandsEntityRenderTracker;
import ezdlc.util.render.ChamsEntityRenderTracker;
import ezdlc.util.render.SmokeGlowRenderTracker;
import ezdlc.util.render.ViewModelEntityRenderTracker;
import ezdlc.util.window.StreamproofManager;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.state.ItemDisplayEntityRenderState;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.client.render.entity.DisplayEntityRenderer$ItemDisplayEntityRenderer")
public class ItemDisplayEntityRendererMixin implements IMinecraft {

    @Inject(
            method = "updateRenderState(Lnet/minecraft/entity/decoration/DisplayEntity$ItemDisplayEntity;Lnet/minecraft/client/render/entity/state/ItemDisplayEntityRenderState;F)V",
            at = @At("TAIL")
    )
    private void onUpdateRenderStateTail(
            DisplayEntity.ItemDisplayEntity entity,
            ItemDisplayEntityRenderState state,
            float tickProgress,
            CallbackInfo ci
    ) {
        SkinChanger.getInstance().applyCustomSkin(entity, state);
    }

    @WrapOperation(method = "render(Lnet/minecraft/client/render/entity/state/ItemDisplayEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;IF)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/item/ItemRenderState;render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;III)V"))
    private void onRenderItemDisplay(ItemRenderState itemRenderState, MatrixStack matrices, OrderedRenderCommandQueue queue, int light, int overlay, int outlineColor, Operation<Void> original, ItemDisplayEntityRenderState state, MatrixStack originalMatrices, OrderedRenderCommandQueue originalQueue, int originalLight, float tickProgress) {
        if (SmokeGlowRenderTracker.removeState(state)) {
            NoRender noRender = NoRender.getInstance();
            int smokeOutline = (noRender != null && noRender.isSmokeGlowActive())
                    ? noRender.getSmokeGlowOutlineColor()
                    : 0;
            if (smokeOutline != 0) {
                SmokeGlowRenderTracker.beginSubmit();
                try {
                    original.call(itemRenderState, matrices, queue, light, overlay, smokeOutline);
                } finally {
                    SmokeGlowRenderTracker.endSubmit();
                }
            }
            return;
        }

        ShaderHands shaderHands = ShaderHands.getInstance();
        FireHands fireHands = FireHands.getInstance();
        GlowHands glowHands = GlowHands.getInstance();

        Entity entity = ShaderHandsEntityRenderTracker.get(state);
        if (entity == null) {
            entity = ChamsEntityRenderTracker.get(state);
        }
        if (entity == null) {
            entity = ViewModelEntityRenderTracker.get(state);
        }
        if (!(entity instanceof DisplayEntity.ItemDisplayEntity ent)) {
            original.call(itemRenderState, matrices, queue, light, overlay, outlineColor);
            return;
        }

        boolean passenger = mc.player != null && (ent.getVehicle() == mc.player || ent.getRootVehicle() == mc.player);

        boolean shaderActive = shaderHands != null && shaderHands.isState();
        boolean fireActive = fireHands != null && fireHands.isState();
        boolean glowActive = glowHands != null && glowHands.isState();

        ViewModel viewModel = ViewModel.getInstance();
        boolean applyVm = passenger && viewModel != null && viewModel.isState() && mc.options.getPerspective().isFirstPerson();

        if (passenger && mc.options.getPerspective().isFirstPerson()
                && (applyVm || shaderActive || fireActive || glowActive)
                && state.displayRenderState != null
                && Initialization.getInstance() != null
                && Initialization.getInstance().getManager() != null
                && Initialization.getInstance().getManager().getServerManager() != null
                && Initialization.getInstance().getManager().getServerManager().isBigCraft()) {
            int brightness = state.displayRenderState.brightnessOverride();
            if (brightness == LightmapTextureManager.pack(15, 14)) {
                return;
            }
        }

        if (applyVm) {
            matrices.push();
            float s = viewModel.getSize().getValue();
            if (s != 1.0F) {
                matrices.scale(s, s, s);
            }
        }

        try {
            ESP esp = ESP.getInstance();
            Integer chamsColor = esp != null ? esp.getChamsColor(ent.getUuid()) : null;
            if (chamsColor != null) {
                ChamsEntityRenderTracker.beginItemDisplayRender(ent);
                try {
                    int outline = (!StreamproofManager.getInstance().isActive() && esp.getChamsGlow().isValue() && esp.shouldGlow(ent))
                            ? esp.getGlowColorFor(ent.getUuid(), chamsColor)
                            : 0;
                    original.call(itemRenderState, matrices, queue, light, overlay, outline);
                    return;
                } finally {
                    ChamsEntityRenderTracker.endItemDisplayRender();
                }
            }

            if ((!shaderActive && !fireActive && !glowActive) || !passenger) {
                original.call(itemRenderState, matrices, queue, light, overlay, outlineColor);
                return;
            }

            ShaderHandsEntityRenderTracker.beginItemDisplayRender(ent);
            try {
                original.call(itemRenderState, matrices, queue, light, overlay, outlineColor);
            } finally {
                ShaderHandsEntityRenderTracker.endItemDisplayRender();
            }
        } finally {
            if (applyVm) {
                matrices.pop();
            }
        }
    }
}