package ezdlc.mixin;

import ezdlc.countermine.model.ModelUtil;
import ezdlc.IMinecraft;
import ezdlc.Initialization;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.countermine.trackers.EffectTracker;
import ezdlc.modules.impl.render.NoRender;
import ezdlc.modules.impl.render.ESP;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.world.GameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(EntityRenderer.class)
public class EntityRenderMixin<T extends Entity> implements IMinecraft {

    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void onShouldRender(T entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
        ESP esp = ESP.getInstance();

        if (entity instanceof DisplayEntity.ItemDisplayEntity display) {
            if (esp != null && esp.shouldForceRenderChamsEntity(display.getUuid())) {
                cir.setReturnValue(true);
                return;
            }

            if (!mc.options.getPerspective().isFirstPerson()) {
                if (display.getVehicle() == mc.player || display.getRootVehicle() == mc.player) {
                    cir.setReturnValue(false);
                    return;
                }

                if (mc.player.getGameMode() == GameMode.SPECTATOR) {
                    Entity cameraEntity = mc.getCameraEntity();
                    if (cameraEntity instanceof PlayerEntity playerEntity && (entity.getVehicle() == playerEntity || entity.getRootVehicle() == playerEntity)) {
                        cir.setReturnValue(false);
                        return;
                    }
                }
            }
        }

        NoRender noRender = NoRender.getInstance();
        if (noRender == null || !noRender.isState()) return;

        EffectTracker effectTracker = EffectTracker.getInstance();

        if (entity instanceof DisplayEntity.ItemDisplayEntity display
                && noRender.getRemoveBlood().isValue()
                && effectTracker != null
                && effectTracker.isBloodEntity(display)) {
            cir.setReturnValue(false);
            return;
        }

        if (entity instanceof DisplayEntity.ItemDisplayEntity
                && noRender.getRemoveDead().isValue()
                && (esp != null && esp.getChamsColor(entity.getUuid()) == null)) {
            CMData cmData = Initialization.getInstance().getManager().getCmData();
            var parts = cmData.getPlayerParts();

            for (CMPlayer player : cmData.getPlayersMap().values()) {
                if (player.isAlive()) continue;

                List<DisplayEntity.ItemDisplayEntity> playerParts = parts.get(player.getUuid());
                if (playerParts != null && playerParts.contains(entity)) {
                    cir.setReturnValue(false);
                    return;
                }
            }
        }

        if (noRender.getAntiFlash().isValue()
                && effectTracker != null
                && effectTracker.isFlashed()) {
            if (entity instanceof DisplayEntity.ItemDisplayEntity ent && entity.isInRange(mc.player, 2.0)) {
                Box box = ModelUtil.getVisualBBox(ent);
                if (box == null) return;

                float len = Math.round(box.getAverageSideLength() * 1000000F) / 1000000F;
                if (Math.abs(len - 1.0f) < 0.0001f) {
                    cir.setReturnValue(false);
                    return;
                }
            }
        }

        if (entity instanceof DisplayEntity.ItemDisplayEntity display && effectTracker != null) {
            if (noRender.getRemoveSmoke().isValue() && effectTracker.isSmokeEntity(display)) {
                if (!noRender.isSmokeGlowActive() || !effectTracker.isOuterSmokeEntity(display)) {
                    cir.setReturnValue(false);
                }
            } else if (noRender.getRemoveArms().isValue() && effectTracker.isArmsEntity(display)) {
                cir.setReturnValue(false);
            }
        }
    }
}