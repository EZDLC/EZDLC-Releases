package ezdlc.mixin;

import ezdlc.IMinecraft;
import ezdlc.events.api.EventManager;
import ezdlc.events.impl.CameraEvent;
import ezdlc.events.impl.CameraPositionEvent;
import ezdlc.modules.impl.render.CameraSettings;
import ezdlc.util.ray.Angle;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraMixin implements IMinecraft {

    @Shadow private Vec3d pos;
    @Shadow @Final private BlockPos.Mutable blockPos;
    @Shadow protected abstract void setRotation(float yaw, float pitch);
    @Shadow protected abstract void moveBy(float f, float g, float h);
    @Shadow protected abstract float clipToSpace(float f);
    @Shadow private float yaw;
    @Shadow private float pitch;

    @Unique
    private boolean prevThirdPerson = false;
    @Unique
    private float animatedDistance = 4.0f;
    @Unique
    private float animationTarget = 4.0f;
    @Unique
    private long animationStartTime = 0;

    @Unique
    private float getAnimatedDistance() {
        long elapsed = System.currentTimeMillis() - animationStartTime;
        float t = Math.min(1.0f, elapsed / getAnimationDurationMs());
        float eased = 1 - (1 - t) * (1 - t);
        return animatedDistance + (animationTarget - animatedDistance) * eased;
    }

    @Unique
    private float getAnimationDurationMs() {
        return CameraSettings.getInstance().getAnimationDuration().getValue();
    }

    @Inject(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/Camera;setPos(DDD)V", shift = At.Shift.AFTER), cancellable = true)
    private void updateHook(World area, Entity focusedEntity, boolean thirdPerson, boolean inverseView, float tickProgress, CallbackInfo ci) {
        CameraEvent event = new CameraEvent(false, 4, 0, new Angle(yaw, pitch));
        EventManager.callEvent(event);
        Angle angle = event.getAngle();

        if (event.isCancelled() && thirdPerson && focusedEntity != null) {
            float newPitch = inverseView ? -angle.getPitch() : angle.getPitch();
            float newYaw = angle.getYaw() - (inverseView ? 180 : 0);
            float yOffset = event.getYOffset();
            float distance;

            CameraSettings cs = CameraSettings.getInstance();
            if (cs != null && cs.isState() && cs.getCameraAnimation().isValue()) {
                if (!prevThirdPerson) {
                    animatedDistance = 0.0f;
                    animationTarget = event.getDistance();
                    animationStartTime = System.currentTimeMillis();
                } else if (Math.abs(event.getDistance() - animationTarget) > 0.001f) {
                    animatedDistance = getAnimatedDistance();
                    animationTarget = event.getDistance();
                    animationStartTime = System.currentTimeMillis();
                }
                distance = getAnimatedDistance();
            } else {
                distance = event.getDistance();
            }

            if (focusedEntity == mc.player) {
                setRotation(newYaw, newPitch);
            } else {
                setRotation(mc.player.getYaw(), mc.player.getPitch());
            }

            moveBy(event.isCameraClip() ? -distance : -clipToSpace(distance), yOffset, 0.0F);
            ci.cancel();
        }

        prevThirdPerson = thirdPerson;
    }

    @Inject(method = "setPos(Lnet/minecraft/util/math/Vec3d;)V", at = @At("HEAD"), cancellable = true)
    private void posHook(Vec3d pos, CallbackInfo ci) {
        CameraPositionEvent event = new CameraPositionEvent(pos);
        EventManager.callEvent(event);
        this.pos = pos = event.getPos();
        blockPos.set(pos.x, pos.y, pos.z);
        ci.cancel();
    }
}