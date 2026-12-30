package ezdlc.modules.impl.rage;

import ezdlc.modules.impl.rage.autoshoot.AutoShoot;
import ezdlc.Initialization;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.*;
import ezdlc.modules.impl.movement.Speed;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.*;
import ezdlc.util.ColorUtil;
import ezdlc.util.Instance;
import ezdlc.util.render.Render3D;
import ezdlc.util.string.PlayerInteractionHelper;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.CommonPongC2SPacket;
import net.minecraft.network.packet.c2s.common.KeepAliveC2SPacket;
import net.minecraft.network.packet.c2s.play.*;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;

@Getter
public final class FakeLag extends ModuleStructure {
    public static FakeLag getInstance() {
        return Instance.get(FakeLag.class);
    }

    private final Queue<DelayedPacket> packetQueue = new ConcurrentLinkedQueue<>();
    private final Queue<Packet<?>> storedTransactions = new ConcurrentLinkedQueue<>();
    private final AtomicBoolean sending = new AtomicBoolean(false);
    private final Random random = new Random();

    @Setter
    private int stopTicks = 0;

    private Vec3d renderPosition = null;
    private Vec3d prevRenderPosition = null;
    private Vec3d lastSentPosition = null;
    private long lastSendTime = 0;
    private long lastFlyingSendTime = 0;
    private boolean firstPacketSent = false;

    private boolean hadTarget = false;
    private CMPlayer lastTarget = null;

    private boolean lastSpeed = false;

    SliderSettings lagDelay = new SliderSettings("Delay (Ticks)", "Base delay for sending packets in ticks")
            .range(1, 30)
            .setValue(10);

    SliderSettings randomDelayOffset = new SliderSettings("Random Delay", "Random offset from base delay (ms)")
            .range(0, 100)
            .setValue(0);

    BooleanSetting renderServerPos = new BooleanSetting("Render Server Position", "Show server-side position")
            .setValue(true);

    ColorSetting renderColor = new ColorSetting("Render Color", "Server position box color")
            .value(0xFFAA44FF);

    SliderSettings renderAlpha = new SliderSettings("Opacity", "Fill transparency")
            .setValue(0.4F).range(0.1F, 1.0F);

    public FakeLag() {
        super("FakeLag", "Delays packet sending", ModuleCategory.RAGE);
        settings(
                new SeparatorSetting("Main"),
                lagDelay,
                new SeparatorSetting("Render"),
                renderServerPos, renderColor, renderAlpha
        );
        setUnregisterEvents(false);
    }

    @EventHandler
    public void on(AutoShootEvent e) {
        flushAllImmediately();
        clear();
        setStopTicks(20);
    }

    @EventHandler
    public void on(ShootEvent e) {
        flushAllImmediately();
        clear();
        setStopTicks(20);
    }

    @Override
    public void activate() {
        clear();
    }

    @Override
    public void deactivate() {
        flushAllImmediately();
    }

    public void flushAllImmediately() {
        sending.set(true);
        while (!storedTransactions.isEmpty()) {
            PlayerInteractionHelper.sendPacketWithOutEvent(storedTransactions.poll());
        }
        while (!packetQueue.isEmpty()) {
            DelayedPacket dp = packetQueue.poll();
            PlayerInteractionHelper.sendPacketWithOutEvent(dp.packet);
            if (dp.packet instanceof PlayerMoveC2SPacket movePacket && movePacket.changesPosition()) {
                lastSentPosition = new Vec3d(
                        movePacket.getX(mc.player.getX()),
                        movePacket.getY(mc.player.getY()),
                        movePacket.getZ(mc.player.getZ())
                );
                firstPacketSent = true;
            }
        }
        sending.set(false);

        clear();
    }

    public void cancel() {
        if (renderPosition != null) {
            mc.player.setPosition(renderPosition);
        }
        sending.set(true);
        while (!storedTransactions.isEmpty()) {
            PlayerInteractionHelper.sendPacketWithOutEvent(storedTransactions.poll());
        }
        sending.set(false);
        packetQueue.clear();
        storedTransactions.clear();
        setState(false);
        if (ezdlc.modules.impl.movement.BunnyHop.getInstance() != null) {
            ezdlc.modules.impl.movement.BunnyHop.getInstance().stopLag();
        }
    }

    private void clear() {
        packetQueue.clear();
        storedTransactions.clear();
        renderPosition = null;
        prevRenderPosition = null;
        lastSentPosition = null;
        lastSendTime = 0;
        lastFlyingSendTime = 0;
        stopTicks = 0;
        firstPacketSent = false;
        hadTarget = false;
        lastTarget = null;
        sending.set(false);
    }

    @EventHandler
    public void on(TickEvent e) {
        if (mc.player == null) return;

        boolean bhopLag = ezdlc.modules.impl.movement.BunnyHop.getInstance() != null && ezdlc.modules.impl.movement.BunnyHop.getInstance().isLagging();
        if (!isState() && !bhopLag) return;

        boolean speed = Speed.getInstance().isState();
        if (speed && !lastSpeed)
            flushAllImmediately();
        lastSpeed = speed;
        if (speed) return;

        if (stopTicks > 0) {
            stopTicks--;
            return;
        }

        long now = System.currentTimeMillis();
        while (!packetQueue.isEmpty()) {
            DelayedPacket dp = packetQueue.peek();
            if (now >= dp.sendTime) {
                packetQueue.poll();
                PlayerInteractionHelper.sendPacketWithOutEvent(dp.packet);
                lastSendTime = now;
                if (dp.packet instanceof PlayerMoveC2SPacket movePacket && movePacket.changesPosition()) {
                    lastSentPosition = new Vec3d(
                            movePacket.getX(mc.player.getX()),
                            movePacket.getY(mc.player.getY()),
                            movePacket.getZ(mc.player.getZ())
                    );
                    firstPacketSent = true;
                }
            } else {
                break;
            }
        }

        updateRenderPosition();
    }

    private void updateRenderPosition() {
        if (firstPacketSent && lastSentPosition != null) {
            prevRenderPosition = renderPosition;
            renderPosition = lastSentPosition;
        } else if (!packetQueue.isEmpty()) {
            DelayedPacket first = packetQueue.peek();
            if (first.packet instanceof PlayerMoveC2SPacket movePacket && movePacket.changesPosition()) {
                Vec3d firstPos = new Vec3d(
                        movePacket.getX(mc.player.getX()),
                        movePacket.getY(mc.player.getY()),
                        movePacket.getZ(mc.player.getZ())
                );
                prevRenderPosition = renderPosition;
                renderPosition = firstPos;
            }
        } else {
            prevRenderPosition = renderPosition;
            renderPosition = mc.player.getEntityPos();
        }
    }

    @EventHandler
    public void on(WorldRenderEvent e) {
        if (!isState()) return;
        if (!renderServerPos.isValue()) return;
        if (mc.player == null) return;
        if (stopTicks > 0) return;
        if (renderPosition == null) return;
        if (Speed.getInstance().isState()) return;

        float tickDelta = e.getPartialTicks();
        Vec3d renderPos = getInterpolatedRenderPosition(tickDelta);
        if (renderPos == null) renderPos = renderPosition;

        float width = 0.6f;
        float height = 1.8f;
        Box box = new Box(
                renderPos.x - width / 2,
                renderPos.y,
                renderPos.z - width / 2,
                renderPos.x + width / 2,
                renderPos.y + height,
                renderPos.z + width / 2
        );

        int color = renderColor.getColor();
        int alpha = (int) (renderAlpha.getValue() * 255);
        int fillColor = (color & 0x00FFFFFF) | (alpha << 24);
        int outlineColor = color | 0xFF000000;

        Render3D.drawBox(box, ColorUtil.multAlpha(fillColor, 0.3f), outlineColor, 1.2f, false);
    }

    private Vec3d getInterpolatedRenderPosition(float tickDelta) {
        if (renderPosition == null) return null;
        if (prevRenderPosition == null) return renderPosition;

        double interpX = MathHelper.lerp(tickDelta, prevRenderPosition.x, renderPosition.x);
        double interpY = MathHelper.lerp(tickDelta, prevRenderPosition.y, renderPosition.y);
        double interpZ = MathHelper.lerp(tickDelta, prevRenderPosition.z, renderPosition.z);

        return new Vec3d(interpX, interpY, interpZ);
    }

    @EventHandler
    public void on(PacketEvent e) {
        if (e.getType() != PacketEvent.Type.SEND) return;
        if (mc.player == null) return;
        if (stopTicks > 0) return;
        if (sending.get()) return;
        if (Speed.getInstance().isState()) return;

        boolean bhopLag = ezdlc.modules.impl.movement.BunnyHop.getInstance() != null && ezdlc.modules.impl.movement.BunnyHop.getInstance().isLagging();
        if (!isState() && !bhopLag) return;

        Packet<?> packet = e.getPacket();

        if (packet instanceof PlayerPositionLookS2CPacket) {
            cancel();
            setStopTicks(10);
            return;
        }

        if (packet instanceof CommonPongC2SPacket) {
            storedTransactions.add(packet);
            return;
        }

        if (packet instanceof ChatMessageC2SPacket
                || packet instanceof KeepAliveC2SPacket
                || packet instanceof TeleportConfirmC2SPacket
                || packet instanceof AdvancementTabC2SPacket
                || packet instanceof ClientStatusC2SPacket) {
            return;
        }

        e.cancel();

        long totalDelay;
        if (bhopLag) {
            totalDelay = 700L;
        } else {
            long baseDelay = (long) lagDelay.getValue() * 50L;
            long extra = randomDelayOffset.getInt() > 0 ? random.nextInt(randomDelayOffset.getInt()) : 0;
            totalDelay = Math.max(0, baseDelay + (random.nextBoolean() ? extra : -extra / 2));
        }
        long sendTime = System.currentTimeMillis() + totalDelay;
        if (packet instanceof PlayerMoveC2SPacket) {
            lastFlyingSendTime = sendTime;
        } else if (packet instanceof ClientTickEndC2SPacket && lastFlyingSendTime > 0L) {
            sendTime = lastFlyingSendTime;
        }

        packetQueue.add(new DelayedPacket(packet, sendTime));
    }

    private record DelayedPacket(Packet<?> packet, long sendTime) {
    }
}