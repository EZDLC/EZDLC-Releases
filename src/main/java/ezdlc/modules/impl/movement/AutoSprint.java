package ezdlc.modules.impl.movement;

import ezdlc.events.api.EventHandler;
import ezdlc.util.move.AutoStop;
import ezdlc.events.impl.InputEvent;
import ezdlc.events.impl.PacketEvent;
import ezdlc.events.impl.TickEvent;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.util.Instance;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.util.Identifier;
import net.minecraft.world.GameMode;

public class AutoSprint extends ModuleStructure {
    public static AutoSprint getInstance() {
        return Instance.get(AutoSprint.class);
    }

    private static final Identifier SPRINTING_SPEED_BOOST_ID = Identifier.of("sprinting_speed_boost");
    private static final EntityAttributeModifier SPRINTING_SPEED_BOOST =
            new EntityAttributeModifier(
                    SPRINTING_SPEED_BOOST_ID,
                    0.3D,
                    EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
            );

    private volatile boolean serverSprintState = false;

    BooleanSetting omniSprint = new BooleanSetting("Omni Sprint", "Спринт во все стороны")
            .setValue(false);

    public AutoSprint() {
        super("AutoSprint", "Automatically sprints when moving", ModuleCategory.MOVEMENT);
    }

    @EventHandler
    public void onInput(InputEvent e) {
        if (mc.player == null || mc.player.getGameMode() == GameMode.SPECTATOR) return;
        if (AutoStop.getInstance().isStop()) return;

        boolean horizontal = mc.player.horizontalCollision && !mc.player.collidedSoftly;
        boolean sneaking = mc.player.isSneaking() && !mc.player.isSwimming();
        if (sneaking || horizontal) return;

        if (mc.player.forwardSpeed > 0 || e.forward() > 0) {
            e.setSprinting(true);
        }
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (mc.player == null || mc.player.getGameMode() == GameMode.SPECTATOR) return;

        if (event.getType() != PacketEvent.Type.SEND) return;

        if (!(event.getPacket() instanceof ClientCommandC2SPacket packet)) return;

        if (packet.getMode() == ClientCommandC2SPacket.Mode.START_SPRINTING) {
            serverSprintState = true;
        } else if (packet.getMode() == ClientCommandC2SPacket.Mode.STOP_SPRINTING) {
            serverSprintState = false;
        }
    }

    public boolean isServerSprinting() {
        return serverSprintState;
    }

    public void resetServerState() {
        serverSprintState = false;
    }

    @EventHandler
    public void onTick(TickEvent e) {
        processSprint();
    }

    private void processSprint() {
        if (mc.player == null || mc.player.getGameMode() == GameMode.SPECTATOR) return;
        if (AutoStop.getInstance().isStop()) return;

        boolean horizontal = mc.player.horizontalCollision && !mc.player.collidedSoftly;
        boolean sneaking = mc.player.isSneaking() && !mc.player.isSwimming();
        boolean canSprint = !horizontal && mc.player.forwardSpeed > 0;

        if (sneaking) return;

        if (omniSprint.isValue() && !mc.player.isTouchingWater() && !Speed.getInstance().isState() && !Flight.getInstance().isState()) {
            handleOmniSprint();
            return;
        }

        if (canSprint && !mc.player.isSprinting()) {
            mc.player.setSprinting(true);
        }
    }

    private void handleOmniSprint() {
        float forward = mc.player.input.getMovementInput().y;
        float strafe = mc.player.input.getMovementInput().x;

        boolean isMoving = Math.abs(forward) > 0.01f || Math.abs(strafe) > 0.01f;

        if (isMoving) {
            if (forward > 0) {
                mc.player.setSprinting(true);
                removeSpeedModifier();
            } else if (strafe != 0 || forward < 0) {
                mc.player.setSprinting(true);
                applySpeedModifier();
            }
        } else {
            mc.player.setSprinting(false);
            removeSpeedModifier();
        }
    }

    private void applySpeedModifier() {
        EntityAttributeInstance speed = mc.player.getAttributeInstance(EntityAttributes.MOVEMENT_SPEED);
        if (speed == null) return;

        if (!speed.hasModifier(SPRINTING_SPEED_BOOST_ID)) {
            speed.addPersistentModifier(SPRINTING_SPEED_BOOST);
        }
    }

    private void removeSpeedModifier() {
        EntityAttributeInstance speed = mc.player.getAttributeInstance(EntityAttributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(SPRINTING_SPEED_BOOST_ID);
        }
    }

    @Override
    public void deactivate() {
        resetServerState();
    }
}