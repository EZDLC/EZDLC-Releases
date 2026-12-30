package ezdlc.mixin;

import ezdlc.modules.impl.render.ESP;
import ezdlc.util.render.ChamsData;
import ezdlc.util.render.ChamsEntityRenderTracker;
import ezdlc.util.render.ShaderHandsEntityRenderTracker;
import ezdlc.util.render.SmokeGlowRenderTracker;
import ezdlc.util.render.ViewModelEntityRenderTracker;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.command.BatchingRenderCommandQueue;
import net.minecraft.client.render.command.OrderedRenderCommandQueueImpl;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(BatchingRenderCommandQueue.class)
public class BatchingRenderCommandQueueMixin {

    @Shadow
    @Final
    private List<OrderedRenderCommandQueueImpl.ItemCommand> itemCommands;

    @Inject(method = "submitItem", at = @At("TAIL"))
    private void onSubmitItem(MatrixStack matrices, ItemDisplayContext displayContext, int light, int overlay, int outlineColors, int[] tintLayers, List<BakedQuad> quads, RenderLayer renderLayer, ItemRenderState.Glint glintType, CallbackInfo ci) {
        Entity chamsEntity = ChamsEntityRenderTracker.getCurrentItemDisplayEntity();
        if (chamsEntity != null && !itemCommands.isEmpty()) {
            OrderedRenderCommandQueueImpl.ItemCommand command = itemCommands.get(itemCommands.size() - 1);
            ESP esp = ESP.getInstance();
            ChamsData data = esp != null ? esp.getChamsData(chamsEntity.getUuid()) : null;
            ChamsEntityRenderTracker.markItemCommand(command, chamsEntity, data);
        }

        Entity entity = ShaderHandsEntityRenderTracker.getCurrentItemDisplayEntity();
        if (entity != null && !itemCommands.isEmpty()) {
            OrderedRenderCommandQueueImpl.ItemCommand command = itemCommands.get(itemCommands.size() - 1);
            ShaderHandsEntityRenderTracker.markItemCommand(command);
        }

        if (SmokeGlowRenderTracker.isSubmitting() && !itemCommands.isEmpty()) {
            SmokeGlowRenderTracker.markCommand(itemCommands.get(itemCommands.size() - 1));
        }
    }

    @Inject(method = "clear", at = @At("TAIL"))
    private void onClear(CallbackInfo ci) {
        ChamsEntityRenderTracker.clear();
        ShaderHandsEntityRenderTracker.clear();
        ViewModelEntityRenderTracker.clear();
        SmokeGlowRenderTracker.clear();
    }
}