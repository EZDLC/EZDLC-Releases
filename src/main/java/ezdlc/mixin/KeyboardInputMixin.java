package ezdlc.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import ezdlc.events.api.EventManager;
import ezdlc.events.impl.InputEvent;
import ezdlc.events.impl.InputEventSecond;
import ezdlc.screens.clickgui.ClickGui;
import ezdlc.util.move.KeyBindUtil;
import ezdlc.util.ray.Angle;
import ezdlc.util.ray.AngleConnection;
import ezdlc.util.ray.AngleConstructor;
import net.minecraft.client.input.KeyboardInput;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import static ezdlc.IMinecraft.mc;

@Mixin(KeyboardInput.class)
public class KeyboardInputMixin {

    @Inject(method = "tick", at = @At("HEAD"))
    private void onTickHead(CallbackInfo ci) {
        if (mc.currentScreen instanceof ClickGui clickGui) {
            if (clickGui.canMove()) {
                KeyBindUtil.updateMovementKeys();
            } else {
                KeyBindUtil.resetMovementKeys();
            }
        }
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void onTick(CallbackInfo ci) {
        InputEventSecond event = new InputEventSecond();
        EventManager.callEvent(event);
    }

    @ModifyExpressionValue(method = "tick", at = @At(value = "NEW", target = "(ZZZZZZZ)Lnet/minecraft/util/PlayerInput;"))
    private PlayerInput tickHook(PlayerInput original) {
        InputEvent event = new InputEvent(original);
        EventManager.callEvent(event);
        return transformInput(event.getInput());
    }

    @Unique
    private PlayerInput transformInput(PlayerInput input) {
        AngleConnection rotationController = AngleConnection.INSTANCE;
        Angle angle = rotationController.getCurrentAngle();
        AngleConstructor configurable = rotationController.getActiveSmoothPlan();

        if (mc.player == null || angle == null || configurable == null || !configurable.isMoveCorrection()) {
            return input;
        }

        if (configurable.isFreeCorrection()) {
            float deltaYaw = mc.player.getYaw() - angle.getYaw();
            float z = KeyboardInput.getMovementMultiplier(input.forward(), input.backward());
            float x = KeyboardInput.getMovementMultiplier(input.left(), input.right());
            float newX = x * MathHelper.cos(deltaYaw * 0.017453292f) - z * MathHelper.sin(deltaYaw * 0.017453292f);
            float newZ = z * MathHelper.cos(deltaYaw * 0.017453292f) + x * MathHelper.sin(deltaYaw * 0.017453292f);
            int movementSideways = Math.round(newX);
            int movementForward = Math.round(newZ);

            return new PlayerInput(
                    movementForward > 0F,
                    movementForward < 0F,
                    movementSideways > 0F,
                    movementSideways < 0F,
                    input.jump(),
                    input.sneak(),
                    input.sprint()
            );
        }

        if (configurable.isOverrideInput()) {
            Vec3d dir = configurable.getTargetDirection();
            if (dir.lengthSquared() > 0.001) {
                float targetYaw = (float) (MathHelper.wrapDegrees(Math.toDegrees(Math.atan2(dir.z, dir.x)) - 90));
                float currentYaw = mc.player.getYaw();
                float deltaYaw = MathHelper.wrapDegrees(targetYaw - currentYaw);
                double deltaRad = Math.toRadians(deltaYaw);
                double forwardComponent = Math.cos(deltaRad);
                double rightComponent = Math.sin(deltaRad);

                final double THRESHOLD = 0.3;
                boolean forward = forwardComponent > THRESHOLD;
                boolean back = forwardComponent < -THRESHOLD;
                boolean right = rightComponent > THRESHOLD;
                boolean left = rightComponent < -THRESHOLD;

                if (!forward && !back && !left && !right) {
                    forward = true;
                }

                return new PlayerInput(
                        forward,
                        back,
                        right,
                        left,
                        input.jump(),
                        input.sneak(),
                        input.sprint()
                );
            }
        }

        return input;
    }
}