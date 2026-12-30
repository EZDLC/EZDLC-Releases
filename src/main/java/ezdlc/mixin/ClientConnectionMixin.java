package ezdlc.mixin;

import ezdlc.util.proxy.Proxy;
import io.netty.channel.ChannelPipeline;
import io.netty.handler.proxy.Socks4ProxyHandler;
import io.netty.handler.proxy.Socks5ProxyHandler;
import ezdlc.util.ray.Angle;
import ezdlc.util.ray.AngleConnection;
import ezdlc.modules.impl.misc.Spoofer;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.handler.PacketSizeLogger;
import net.minecraft.network.listener.PacketListener;
import net.minecraft.network.packet.BrandCustomPayload;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.CustomPayloadC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ezdlc.events.api.EventManager;
import ezdlc.events.impl.PacketEvent;
import ezdlc.util.config.impl.proxy.ProxyConfig;

import java.net.InetSocketAddress;

@Mixin(ClientConnection.class)
public class ClientConnectionMixin {

    @Inject(method = "handlePacket", at = @At("HEAD"), cancellable = true)
    private static <T extends PacketListener> void handlePacketPre(Packet<T> packet, PacketListener listener, CallbackInfo info) {
        PacketEvent packetEvent = new PacketEvent(packet, PacketEvent.Type.RECEIVE);
        EventManager.callEvent(packetEvent);
        if (packetEvent.isCancelled()) {
            info.cancel();
        }
    }

    @Inject(method = "send(Lnet/minecraft/network/packet/Packet;Lio/netty/channel/ChannelFutureListener;Z)V", at = @At("HEAD"), cancellable = true)
    private void onSendPacket(Packet<?> packet, ChannelFutureListener listener, boolean flush, CallbackInfo info) {
        if (shouldBlockCustomPayload(packet)) {
            info.cancel();
        }
    }

    @ModifyVariable(method = "send(Lnet/minecraft/network/packet/Packet;Lio/netty/channel/ChannelFutureListener;Z)V", at = @At("HEAD"), argsOnly = true)
    private Packet<?> modifyOutgoingPacket(Packet<?> packet) {
        if (packet instanceof CustomPayloadC2SPacket(CustomPayload payload) && payload instanceof BrandCustomPayload) {
            Spoofer spoofer = Spoofer.getInstance();
            if (spoofer != null && spoofer.isState() && spoofer.brand.isValue()) {
                return new CustomPayloadC2SPacket(new BrandCustomPayload(spoofer.brandName.getText()));
            }
        }
        if (packet instanceof PlayerInteractItemC2SPacket interact) {
            Angle rot = AngleConnection.INSTANCE.getCurrentAngle();
            if (rot != null) {
                return new PlayerInteractItemC2SPacket(interact.getHand(), interact.getSequence(), rot.getYaw(), rot.getPitch());
            }
        }
        return packet;
    }

    private static boolean shouldBlockCustomPayload(Packet<?> packet) {
        if (!(packet instanceof CustomPayloadC2SPacket custom)) {
            return false;
        }
        Spoofer spoofer = Spoofer.getInstance();
        if (spoofer == null || !spoofer.isState() || !spoofer.hideChannels.isValue()) {
            return false;
        }
        CustomPayload payload = custom.payload();
        if (payload instanceof BrandCustomPayload) {
            return false;
        }
        Identifier id = payload.getId().id();
        String namespace = id.getNamespace();
        String path = id.getPath();
        return !namespace.equals("minecraft") || path.equals("register") || path.equals("unregister");
    }

    @Inject(method = "send(Lnet/minecraft/network/packet/Packet;)V", at = @At("HEAD"), cancellable = true)
    private void sendPre(Packet<?> packet, CallbackInfo info) {
        PacketEvent packetEvent = new PacketEvent(packet, PacketEvent.Type.SEND);
        EventManager.callEvent(packetEvent);
        if (packetEvent.isCancelled()) {
            info.cancel();
        }
    }

    @Inject(method = "addHandlers", at = @At("RETURN"))
    private static void addHandlersHook(ChannelPipeline pipeline, NetworkSide side, boolean local, PacketSizeLogger packetSizeLogger, CallbackInfo ci) {
        ProxyConfig config = ProxyConfig.getInstance();
        Proxy proxy = config.getDefaultProxy();

        if (proxy != null && config.isProxyEnabled() && !proxy.isEmpty() && side == NetworkSide.CLIENTBOUND && !local) {
            InetSocketAddress proxyAddress = new InetSocketAddress(proxy.getIp(), proxy.getPort());

            if (proxy.type == Proxy.ProxyType.SOCKS4) {
                if (proxy.username == null || proxy.username.isEmpty()) {
                    pipeline.addFirst("ezdlc_socks4_proxy", new Socks4ProxyHandler(proxyAddress));
                } else {
                    pipeline.addFirst("ezdlc_socks4_proxy", new Socks4ProxyHandler(proxyAddress, proxy.username));
                }
            } else {
                boolean hasCredentials = proxy.username != null && !proxy.username.isEmpty()
                        && proxy.password != null && !proxy.password.isEmpty();
                if (hasCredentials) {
                    pipeline.addFirst("ezdlc_socks5_proxy", new Socks5ProxyHandler(proxyAddress, proxy.username, proxy.password));
                } else {
                    pipeline.addFirst("ezdlc_socks5_proxy", new Socks5ProxyHandler(proxyAddress));
                }
            }

            config.setLastUsedProxy(new Proxy(proxy));
        }
    }
}