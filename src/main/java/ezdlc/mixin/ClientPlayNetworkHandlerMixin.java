package ezdlc.mixin;

import ezdlc.IMinecraft;
import ezdlc.Initialization;
import ezdlc.countermine.trackers.gun.GunDetector;
import ezdlc.events.api.EventManager;
import ezdlc.events.impl.ChatEvent;
import ezdlc.events.impl.GameLeftEvent;
import ezdlc.events.impl.WorldChangeEvent;
import ezdlc.modules.impl.legit.NoRecoil;
import ezdlc.modules.impl.rage.AntiAim;
import ezdlc.util.math.TaskPriority;
import ezdlc.util.ray.Angle;
import ezdlc.util.ray.AngleConfig;
import ezdlc.util.ray.AngleConnection;
import ezdlc.util.ray.impl.IdentityConstructor;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.recipebook.ClientRecipeBook;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.client.world.DataCache;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.c2s.play.ClientTickEndC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.*;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayNetworkHandler.class)
public abstract class ClientPlayNetworkHandlerMixin implements IMinecraft {

    @Shadow
    private ClientWorld world;

    @Shadow public abstract void refreshSearchManager();

    @Shadow public abstract void registerForCleaning(DataCache<?, ?> dataCache);

    @Shadow
    protected abstract void refreshRecipeBook(ClientRecipeBook recipeBook);

    @Unique
    private boolean worldNotNull;

    @Unique private float lastYaw = 0;
    @Unique private float lastPitch = 0;
    @Unique private boolean currentPacketIsRecoil = false;
    @Unique private PlayerPositionLookS2CPacket lastRecoilPacket = null;

    @Inject(method = "onPlayerPositionLook", at = @At("HEAD"))
    private void onPlayerPositionLookHead(PlayerPositionLookS2CPacket packet, CallbackInfo ci) {
        currentPacketIsRecoil = NoRecoil.isRecoilPacket(packet);
        lastRecoilPacket = packet;
        if (mc.player == null) return;

        lastYaw = mc.player.getYaw();
        lastPitch = mc.player.getPitch();
    }

    @Redirect(method = "onPlayerPositionLook", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/player/PlayerEntity;getYaw()F"))
    private float hookPositionLookYaw(PlayerEntity player) {
        if (!currentPacketIsRecoil) {
            return player.getYaw();
        }
        NoRecoil nr = NoRecoil.getInstance();
        if (nr != null && nr.isState() && NoRecoil.shouldWork()) {
            if (nr.getSilentAim().isValue()) {
                if (nr.isControlling()) {
                    return MathHelper.wrapDegrees(lastYaw - nr.getTotalRecoilYaw());
                }
                return lastYaw;
            } else {
                float deltaYaw = lastRecoilPacket != null ? lastRecoilPacket.change().yaw() : 0f;
                return MathHelper.wrapDegrees(lastYaw - deltaYaw);
            }
        }
        return player.getYaw();
    }

    @Redirect(method = "onPlayerPositionLook", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/player/PlayerEntity;getPitch()F"))
    private float hookPositionLookPitch(PlayerEntity player) {
        if (!currentPacketIsRecoil) {
            return player.getPitch();
        }
        NoRecoil nr = NoRecoil.getInstance();
        if (nr != null && nr.isState() && NoRecoil.shouldWork()) {
            GunDetector detector = Initialization.getInstance().getManager().getGunDetector();
            if (detector.getCurrentGun() != null && detector.getCurrentGun().isSniper()) {
                return lastPitch;
            }

            if (nr.getSilentAim().isValue()) {
                if (nr.isControlling()) {
                    return MathHelper.clamp(lastPitch - nr.getTotalRecoilPitch(), -89.9f, 89.9f);
                }
                return lastPitch;
            } else {
                float deltaPitch = lastRecoilPacket != null ? lastRecoilPacket.change().pitch() : 0f;
                return MathHelper.clamp(lastPitch - deltaPitch, -89.9f, 89.9f);
            }
        }
        return player.getPitch();
    }

    @Inject(method = "onPlayerPositionLook", at = @At("RETURN"))
    private void onPlayerPositionLookReturn(PlayerPositionLookS2CPacket packet, CallbackInfo ci) {
        if (mc.currentScreen != null || mc.player == null || mc.world == null) return;

        if (currentPacketIsRecoil) {
            NoRecoil nr = NoRecoil.getInstance();
            GunDetector detector = Initialization.getInstance().getManager().getGunDetector();

            boolean isNoRecoil = nr != null && nr.isState() && NoRecoil.shouldWork();
            boolean isNoShake = nr != null && nr.isState() && detector.getCurrentGun() != null && detector.getCurrentGun().isSniper();

            if (isNoRecoil || isNoShake) {
                mc.player.setYaw(lastYaw);
                mc.player.setPitch(lastPitch);
                if (!nr.getSilentAim().isValue() && AngleConnection.INSTANCE.getCurrentAngle() == null) {
                    Angle nsrAngle = new Angle(lastYaw, lastPitch);
                    AngleConfig identityConfig = new AngleConfig(new IdentityConstructor(), false, false, false);
                    AngleConnection.INSTANCE.rotateTo(nsrAngle, identityConfig, 1, TaskPriority.NO_RECOIL);
                }
            }
            return;
        }

        if (mc.player.age < 20) return;

        AntiAim antiAim = AntiAim.getInstance();
        boolean isAntiAim = antiAim != null && antiAim.isState();
        if (isAntiAim || AngleConnection.INSTANCE.getCurrentAngle() != null) {
            if (!packet.relatives().contains(PositionFlag.Y_ROT)) {
                mc.player.setYaw(lastYaw);
            }
            if (!packet.relatives().contains(PositionFlag.X_ROT)) {
                mc.player.setPitch(lastPitch);
            }
            mc.player.updateLastAngles();
        }
    }

    @Inject(method = "onPlayerRotation", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/NetworkThreadUtils;forceMainThread(Lnet/minecraft/network/packet/Packet;Lnet/minecraft/network/listener/PacketListener;Lnet/minecraft/network/PacketApplyBatcher;)V", shift = At.Shift.AFTER), cancellable = true)
    private void onPlayerRotationHead(PlayerRotationS2CPacket packet, CallbackInfo ci) {
        if (mc.currentScreen != null || mc.player == null || mc.world == null) return;

        if (NoRecoil.isRecoilPacket(packet)) {
            NoRecoil nr = NoRecoil.getInstance();
            GunDetector detector = Initialization.getInstance().getManager().getGunDetector();

            boolean isNoRecoil = nr != null && nr.isState() && NoRecoil.shouldWork();
            boolean isNoShake = nr != null && nr.isState() && detector.getCurrentGun() != null && detector.getCurrentGun().isSniper();

            if (isNoRecoil || isNoShake) {
                ci.cancel();
            }
            return;
        }

        if (mc.player.age < 20) return;

        AntiAim antiAim = AntiAim.getInstance();
        boolean isAntiAim = antiAim != null && antiAim.isState();
        if (isAntiAim || AngleConnection.INSTANCE.getCurrentAngle() != null) {
            float targetYaw = packet.relativeYaw() ? mc.player.getYaw() + packet.yaw() : packet.yaw();
            float targetPitch = packet.relativePitch() ? mc.player.getPitch() + packet.pitch() : packet.pitch();
            ((ClientPlayNetworkHandler) (Object) this).sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(targetYaw, targetPitch, mc.player.isOnGround(), mc.player.horizontalCollision));
            ((ClientPlayNetworkHandler) (Object) this).sendPacket(ClientTickEndC2SPacket.INSTANCE);
            ci.cancel();
        }
    }

    @Unique
    private boolean ezdlc$bypassChatEvent = false;

    @Inject(method = "sendChatMessage", at = @At("HEAD"), cancellable = true)
    private void onSendChatMessage(String message, CallbackInfo ci) {
        if (ezdlc$bypassChatEvent) {
            return;
        }
        ChatEvent event = new ChatEvent(message);
        EventManager.callEvent(event);
        if (event.isCancelled()) {
            ci.cancel();
            return;
        }
        String modified = event.getMessage();
        if (modified != null && !modified.equals(message)) {
            ci.cancel();
            ezdlc$bypassChatEvent = true;
            try {
                ((ClientPlayNetworkHandler) (Object) this).sendChatMessage(modified);
            } finally {
                ezdlc$bypassChatEvent = false;
            }
        }
    }

    @Inject(method = "onGameJoin", at = @At("HEAD"))
    private void onGameJoinHead(GameJoinS2CPacket packet, CallbackInfo info) {
        worldNotNull = world != null;
    }

    @Inject(method = "onGameJoin", at = @At("TAIL"))
    private void onGameJoinTail(GameJoinS2CPacket packet, CallbackInfo info) {
        if (worldNotNull) {
            EventManager.callEvent(GameLeftEvent.get());
        }
    }

    @Inject(method = "onGameJoin", at = @At("RETURN"))
    private void onGameJoin(GameJoinS2CPacket packet, CallbackInfo ci) {
        EventManager.callEvent(WorldChangeEvent.get());
    }

    @Inject(method = "onPlayerRespawn", at = @At("RETURN"))
    private void onPlayerRespawn(PlayerRespawnS2CPacket packet, CallbackInfo ci) {
        EventManager.callEvent(WorldChangeEvent.get());
    }

    /*@Inject(method = "onEntityStatus", at = @At("HEAD"), cancellable = true)
    private void onEntityStatus(EntityStatusS2CPacket packet, CallbackInfo ci) {
        if (packet.getStatus() == 35) {
            Entity entity = packet.getEntity(mc.world);
            if (entity != null) {
                Particles particlesMod = Particles.getInstance();
                if (particlesMod != null && particlesMod.isState() && particlesMod.triggers.isSelected("Тотем")) {
                    particlesMod.onTotemPop(entity);

                    mc.world.playSoundClient(entity.getX(), entity.getY(), entity.getZ(), SoundEvents.ITEM_TOTEM_USE, entity.getSoundCategory(), 1.0F, 1.0F, false);

                    if (entity == mc.player) {
                        mc.gameRenderer.showFloatingItem(getActiveDeathProtector(mc.player));
                    }

                    ci.cancel();
                }
            }
        }
    }*/
}