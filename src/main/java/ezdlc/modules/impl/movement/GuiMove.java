package ezdlc.modules.impl.movement;

import ezdlc.events.api.EventHandler;
import ezdlc.util.move.AutoStop;
import ezdlc.events.impl.*;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.SelectSetting;
import ezdlc.util.inventory.MovementController;
import ezdlc.util.move.KeyBindUtil;
import ezdlc.util.move.MoveUtil;
import ezdlc.util.string.PlayerInteractionHelper;
import lombok.Getter;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.ingame.AbstractCommandBlockScreen;
import net.minecraft.client.gui.screen.ingame.AnvilScreen;
import net.minecraft.client.gui.screen.ingame.SignEditScreen;
import net.minecraft.client.gui.screen.ingame.StructureBlockScreen;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
import net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket;
import net.minecraft.network.packet.s2c.play.CloseScreenS2CPacket;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.PlayerInput;

import java.util.ArrayList;
import java.util.List;

@Getter
public class GuiMove extends ModuleStructure {
    private final List<Packet<?>> packets = new ArrayList<>();

    SelectSetting mode = new SelectSetting("Режим", "Режим передвижения в инвентаре")
            .value("Vanilla"/*, "Legit"*/)
            .selected("Vanilla");

    BooleanSetting grimBypass = new BooleanSetting("Обход Grim", "Остановка движения при закрытии инвентаря")
            .setValue(false);

    enum MovePhase {
        READY,
        ALLOW_MOVEMENT,
        STOPPING,
        WAIT_STOP,
        SLOWING_DOWN,
        SEND_PACKETS,
        SPEEDING_UP,
        RESUMING,
        CLOSE_INVENTORY,
        FINISHED
    }

    final MovementController movement = new MovementController();

    MovePhase movePhase = MovePhase.READY;
    long actionStartTime = 0L;
    int currentDelay = 0;
    boolean wasForwardPressed, wasBackPressed, wasLeftPressed, wasRightPressed, wasJumpPressed;
    boolean keysOverridden = false;
    boolean inventoryOpened = false;
    boolean packetsHeld = false;
    boolean pendingClose = false;
    int closeScreenSyncId = -1;

    public GuiMove() {
        super("GuiMove", "Allows moving while screens and inventories are open", ModuleCategory.MOVEMENT);
        //settings(mode, grimBypass);
        setWorkOnSafeMod(false);
    }

    @Override
    public void deactivate() {
        resetState();
    }

    @EventHandler
    public void onInput(InputEvent e) {
        if (mc.player == null || AutoStop.getInstance().isStop()) return;

        if (movement.isBlocked()) {
            e.setDirectionalLow(false, false, false, false);
            e.setJumping(false);
        }
    }

    @EventHandler
    public void onPacket(PacketEvent e) {
        if (mode.isSelected("Legit")) {
            handleLegitPackets(e);
        }
    }

    private void handleLegitPackets(PacketEvent e) {
        if (e.getPacket() instanceof ClickSlotC2SPacket slot) {
            if ((packetsHeld || MoveUtil.hasPlayerMovement()) && shouldSkipExecution()) {
                packets.add(slot);
                e.cancel();
                packetsHeld = true;
            }
        } else if (e.getPacket() instanceof CloseScreenS2CPacket screen) {
            if (screen.getSyncId() == 0) {
                e.cancel();
            }
        }
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.player == null) return;

        if (mode.isSelected("Legit")) {
            processLegitMovement();
        } else {
            if (/*!isServerScreen() && */shouldSkipExecution()) {
                updateMoveKeys();
            }
        }
    }

    private void processLegitMovement() {
        if (AutoStop.getInstance().isStop()) return;

        boolean hasOpenScreen = mc.currentScreen != null;

        if (hasOpenScreen && !inventoryOpened && movePhase == MovePhase.READY) {
            startLegitMovement();
            inventoryOpened = true;
        }

        if (pendingClose) {
            handlePendingClose();
            return;
        }

        if (!hasOpenScreen && inventoryOpened && movePhase != MovePhase.READY) {
            inventoryOpened = false;
            if (movePhase == MovePhase.ALLOW_MOVEMENT) {
                resetState();
            }
            return;
        }

        if (movePhase != MovePhase.READY) {
            handleMovementStates();
        }
    }

    private void handlePendingClose() {
        long elapsed = System.currentTimeMillis() - actionStartTime;

        switch (movePhase) {
            case STOPPING -> {
                movement.block();
                movement.stopSprint();
                movePhase = MovePhase.WAIT_STOP;
                actionStartTime = System.currentTimeMillis();
            }
            case WAIT_STOP -> {
                movement.block();
                boolean stopped = isPlayerStopped();
                if (stopped || elapsed >= 100) {
                    if (packetsHeld) {
                        movePhase = MovePhase.SEND_PACKETS;
                    } else {
                        movePhase = MovePhase.CLOSE_INVENTORY;
                    }
                    actionStartTime = System.currentTimeMillis();
                }
            }
            case SLOWING_DOWN -> {
                blockMovementInput();
                if (elapsed > 1) {
                    movePhase = MovePhase.SEND_PACKETS;
                    actionStartTime = System.currentTimeMillis();
                }
            }
            case SEND_PACKETS -> {
                sendHeldPackets();
                movePhase = MovePhase.CLOSE_INVENTORY;
                actionStartTime = System.currentTimeMillis();
            }
            case CLOSE_INVENTORY -> {
                closeInventoryNow();
                movePhase = MovePhase.RESUMING;
                currentDelay = 20 + (int)(Math.random() * 30);
                actionStartTime = System.currentTimeMillis();
            }
            case RESUMING -> {
                if (elapsed >= currentDelay) {
                    if (movement.isBlocked()) {
                        movement.restoreFromCurrent();
                    }
                    if (keysOverridden) {
                        restoreKeyStates();
                    }
                    movePhase = MovePhase.FINISHED;
                }
            }
            case FINISHED -> resetState();
        }
    }

    private boolean isPlayerStopped() {
        if (mc.player == null) return true;
        double vx = Math.abs(mc.player.getVelocity().x);
        double vz = Math.abs(mc.player.getVelocity().z);
        return vx < 0.03 && vz < 0.03;
    }

    private void blockMovementInput() {
        if (mc.player != null && mc.player.input != null) {
            mc.player.input.playerInput = new PlayerInput(false, false, false, false,
                    mc.player.input.playerInput.jump(), mc.player.input.playerInput.sneak(), mc.player.input.playerInput.sprint());
        }
        if (!keysOverridden) {
            mc.options.forwardKey.setPressed(false);
            mc.options.backKey.setPressed(false);
            mc.options.leftKey.setPressed(false);
            mc.options.rightKey.setPressed(false);
            mc.options.jumpKey.setPressed(false);
            keysOverridden = true;
        }
    }

    private void sendHeldPackets() {
        if (!packets.isEmpty()) {
            packets.forEach(PlayerInteractionHelper::sendPacketWithOutEvent);
            packets.clear();
            updateSlots();
        }
        packetsHeld = false;
    }

    private void closeInventoryNow() {
        if (mc.player == null || mc.getNetworkHandler() == null) return;

        if (closeScreenSyncId != -1) {
            mc.getNetworkHandler().sendPacket(new CloseHandledScreenC2SPacket(closeScreenSyncId));
        }

        if (mc.currentScreen != null) {
            mc.currentScreen.close();
        }

        pendingClose = false;
        inventoryOpened = false;
        closeScreenSyncId = -1;
    }

    private void startLegitMovement() {
        wasForwardPressed = isKeyPressed(KeyBindUtil.getBoundKey(mc.options.forwardKey).getCode());
        wasBackPressed = isKeyPressed(KeyBindUtil.getBoundKey(mc.options.backKey).getCode());
        wasLeftPressed = isKeyPressed(KeyBindUtil.getBoundKey(mc.options.leftKey).getCode());
        wasRightPressed = isKeyPressed(KeyBindUtil.getBoundKey(mc.options.rightKey).getCode());
        wasJumpPressed = isKeyPressed(KeyBindUtil.getBoundKey(mc.options.jumpKey).getCode());
        movePhase = MovePhase.ALLOW_MOVEMENT;
        keysOverridden = false;
        packetsHeld = false;
        pendingClose = false;
        closeScreenSyncId = -1;
    }

    private void handleMovementStates() {
        long elapsed = System.currentTimeMillis() - actionStartTime;

        switch (movePhase) {
            case ALLOW_MOVEMENT -> {
                if (/*!isServerScreen() && */shouldSkipExecution()) updateMoveKeys();
            }
            case SPEEDING_UP -> {
                if (keysOverridden) restoreKeyStates();
                if (mc.player != null && elapsed > 1 && isKeyPressed(KeyBindUtil.getBoundKey(mc.options.forwardKey).getCode()) && !mc.player.isSprinting()) {
                    mc.player.setSprinting(true);
                }
                if (elapsed > 1) movePhase = MovePhase.FINISHED;
            }
            case RESUMING -> {
                if (elapsed >= currentDelay) {
                    movement.restoreFromCurrent();
                    movePhase = MovePhase.FINISHED;
                }
            }
            case FINISHED -> resetState();
        }
    }

    private void restoreKeyStates() {
        mc.options.forwardKey.setPressed(wasForwardPressed && isKeyPressed(KeyBindUtil.getBoundKey(mc.options.forwardKey).getCode()));
        mc.options.backKey.setPressed(wasBackPressed && isKeyPressed(KeyBindUtil.getBoundKey(mc.options.backKey).getCode()));
        mc.options.leftKey.setPressed(wasLeftPressed && isKeyPressed(KeyBindUtil.getBoundKey(mc.options.leftKey).getCode()));
        mc.options.rightKey.setPressed(wasRightPressed && isKeyPressed(KeyBindUtil.getBoundKey(mc.options.rightKey).getCode()));
        mc.options.jumpKey.setPressed(wasJumpPressed && isKeyPressed(KeyBindUtil.getBoundKey(mc.options.jumpKey).getCode()));
        keysOverridden = false;
    }

    private void resetState() {
        if (movement.isBlocked()) movement.restoreFromCurrent();
        if (keysOverridden) restoreKeyStates();
        movePhase = MovePhase.READY;
        inventoryOpened = false;
        packetsHeld = false;
        pendingClose = false;
        closeScreenSyncId = -1;
        packets.clear();
    }

    @EventHandler
    public void onClickSlot(ClickSlotEvent e) {
        if (mode.isSelected("Legit")) {
            SlotActionType actionType = e.getActionType();
            if ((packetsHeld || MoveUtil.hasPlayerMovement()) &&
                    ((e.getButton() == 1 && !actionType.equals(SlotActionType.SWAP) && !actionType.equals(SlotActionType.THROW))
                            || actionType.equals(SlotActionType.PICKUP_ALL))) {
                e.cancel();
            }
        }
    }

    @EventHandler
    public void onCloseScreen(CloseScreenEvent e) {
        if (!mode.isSelected("Legit")) return;
        if (movePhase != MovePhase.ALLOW_MOVEMENT) return;
        if (!shouldSkipExecution()) return;

        boolean needsStop = grimBypass.isValue() && MoveUtil.hasPlayerMovement();
        boolean hasPackets = packetsHeld;

        if (needsStop || hasPackets) {
            e.cancel();

            pendingClose = true;
            closeScreenSyncId = mc.player != null ? mc.player.currentScreenHandler.syncId : 0;

            if (needsStop) {
                movePhase = MovePhase.STOPPING;
            } else {
                movePhase = MovePhase.SLOWING_DOWN;
            }
            actionStartTime = System.currentTimeMillis();
        }
    }

    private static boolean isKeyPressed(int keyCode) {
        return KeyBindUtil.isPressed(keyCode);
    }

    public static void updateMoveKeys() {
        KeyBindUtil.updateMovementKeys();
    }

    private boolean shouldSkipExecution() {
        return mc.currentScreen != null && !(mc.currentScreen instanceof ChatScreen) && !(mc.currentScreen instanceof SignEditScreen)
                && !(mc.currentScreen instanceof AnvilScreen) && !(mc.currentScreen instanceof AbstractCommandBlockScreen) && !(mc.currentScreen instanceof StructureBlockScreen);
    }

    private boolean isServerScreen() {
        return mc.player != null && mc.player.currentScreenHandler.slots.size() != 46;
    }

    private void updateSlots() {
        if (mc.player == null || mc.interactionManager == null) return;
        mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, 0, 0, SlotActionType.PICKUP_ALL, mc.player);
    }
}